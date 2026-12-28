package app.snapvault.data

import android.net.Uri
import androidx.room.withTransaction
import app.snapvault.core.Detail
import app.snapvault.core.Details
import app.snapvault.core.Field
import app.snapvault.core.FieldRules
import app.snapvault.core.Limits
import app.snapvault.core.Privacy
import app.snapvault.core.ShotKind
import app.snapvault.core.ShotReader
import app.snapvault.core.WordSearch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** How far a scan is. [left] counts what is still waiting in this scan. */
data class ScanState(val running: Boolean = false, val read: Int = 0, val left: Int = 0)

/** All data of the app. It stays on the phone. */
class VaultRepository(
    private val db: VaultDatabase,
    private val pictures: Pictures,
    private val reader: TextReader,
    private val services: AiServices,
    private val isPro: () -> Boolean,
    val clock: Clock,
    private val locale: () -> Locale = Locale::getDefault,
) {
    private val dao = db.dao()
    private val scanning = Mutex()
    private val asking = Mutex()

    val shots: Flow<List<Shot>> = dao.shots()
    val folders: Flow<List<Folder>> = dao.folders()
    val inFolders: Flow<Map<Long, List<Long>>> = dao.inFolders().map { links -> links.groupBy({ it.folderId }, { it.shotId }) }
    val reminders: Flow<List<Reminder>> = dao.reminders()
    val settings: Flow<Settings> = dao.settings().map { it ?: Settings() }
    val scan = MutableStateFlow(ScanState())

    fun today(): LocalDate = LocalDate.now(clock)
    fun access(): Access = pictures.access()
    suspend fun shot(id: Long): Shot? = dao.shot(id)
    suspend fun text(id: Long): String = dao.text(id)?.body.orEmpty()

    suspend fun updateSettings(change: (Settings) -> Settings) = db.withTransaction {
        dao.save(change(dao.settingsNow() ?: Settings()))
    }

    // Import

    /**
     * Reads screenshots that are not in the library yet, newest first, and returns the ones it added.
     * More than [most] wait for the next call.
     */
    suspend fun scan(most: Int = Limits.FIRST_SCAN): List<Shot> = scanning.withLock {
        val known = dao.knownMedia().toHashSet()
        val waiting = pictures.screenshots().filter { it.mediaId !in known }.take(most)
        if (waiting.isEmpty()) return@withLock emptyList()
        val added = mutableListOf<Shot>()
        try {
            scan.value = ScanState(running = true, left = waiting.size)
            waiting.forEachIndexed { i, found ->
                add(found)?.let(added::add)
                scan.value = ScanState(running = true, read = i + 1, left = waiting.size - i - 1)
            }
        } finally {
            scan.value = scan.value.copy(running = false)
        }
        added
    }

    /** True while screenshots of the photo library are not read yet. */
    suspend fun hasMore(): Boolean = dao.knownMedia().toHashSet().let { known -> pictures.screenshots().any { it.mediaId !in known } }

    /** Adds pictures that the person shared or picked. A picture that is already in the library is returned as it is. */
    suspend fun addPictures(uris: List<Uri>): List<Shot> = scanning.withLock {
        uris.mapNotNull { uri ->
            val copy = pictures.keep(uri) ?: return@mapNotNull null
            val id = pictures.fingerprint(copy.uri)?.let { dao.idOf(it) }
            if (id != null) {
                pictures.deleteCopy(copy.uri)
                dao.shot(id)
            } else {
                add(copy.copy(takenAt = clock.instant())).also { if (it == null) pictures.deleteCopy(copy.uri) }
            }
        }
    }

    private suspend fun add(found: Found): Shot? {
        val fingerprint = pictures.fingerprint(found.uri)
        val text = if (fingerprint == null || dao.idOf(fingerprint) != null) null else reader.read(found.uri)
        if (fingerprint == null || text == null) {
            // A copy of a known picture, or one that can't be opened. Next time it is passed over.
            found.mediaId?.let { dao.skip(Skipped(it)) }
            return null
        }
        val clean = ShotReader.clean(text)
        val reading = ShotReader.read(clean, day(found.takenAt), locale().country != "US")
        val shot = Shot(
            uri = found.uri, mediaId = found.mediaId, fingerprint = fingerprint, takenAt = found.takenAt, addedAt = clock.instant(),
            kind = reading.kind, details = reading.details,
        )
        return db.withTransaction {
            val id = dao.add(shot)
            shot.copy(id = id).also { dao.addText(ShotText(id, clean, about(it))) }
        }
    }

    private fun day(instant: Instant): LocalDate = instant.atZone(clock.zone).toLocalDate()

    private suspend fun about(shot: Shot): String =
        (listOf(shot.kind.label, shot.kind.plural) + shot.details.values.map { it.value } + dao.foldersOf(shot.id)).joinToString(" ")

    // AI details

    fun analysesLeft(settings: Settings, pro: Boolean): Int =
        (Limits.analyses(pro) - if (settings.month == month()) settings.analysesUsed else 0).coerceAtLeast(0)

    private fun month() = YearMonth.now(clock).toString()

    /**
     * Lets the AI read the text of a screenshot once. Card numbers, passwords and one-time codes are taken out first.
     * [old] is the pass over old screenshots that Pro includes, which does not count for the month.
     */
    suspend fun analyse(id: Long, old: Boolean = false): Shot = asking.withLock {
        val shot = dao.shot(id) ?: throw VaultException("This screenshot is no longer in your library.")
        if (shot.analysed) return@withLock shot
        val text = text(id)
        if (text.count(Char::isLetter) < 3) throw VaultException("There is no text in this screenshot to read. You can type the details yourself.")
        val now = dao.settingsNow() ?: Settings()
        if (!old && analysesLeft(now, isPro()) == 0) throw LimitException("You have used this month's AI analyses.")
        val answer = services.analyse(Privacy.hide(text), shot.kind, day(shot.takenAt), old)
        db.withTransaction {
            updateSettings {
                if (old) it.copy(oldOnesRead = it.oldOnesRead + 1)
                else it.copy(month = month(), analysesUsed = if (it.month == month()) it.analysesUsed + 1 else 1)
            }
            // The person may have changed something while the AI was reading.
            val current = dao.shot(id) ?: shot
            val kind = if (current.kindByHand) current.kind else answer.kind
            val known = if (kind == current.kind) current.details else ShotReader.details(text, kind, day(shot.takenAt), locale().country != "US") + byHand(current)
            save(current.copy(kind = kind, details = FieldRules.merge(kind, known, answer.fields, answer.unsure, text), analysed = true))
        }
    }

    /** Reads the next [most] old screenshots for Pro. False when nothing is left to do. */
    suspend fun readOldOnes(most: Int): Boolean {
        val settings = settings.first()
        val left = Limits.PRO_OLD_ONES - settings.oldOnesRead
        if (!isPro() || !settings.aiOn || left <= 0) return false
        val waiting = dao.notAnalysed(minOf(most, left))
        waiting.forEach {
            try {
                analyse(it.id, old = true)
            } catch (_: RefusedException) {
                dao.update(it.copy(analysed = true)) // So that the next round goes on with the others.
            }
        }
        return waiting.size == most
    }

    /** Lets the AI read new screenshots that seem useful, when the person allowed it. Without it, the phone's own reading stays. */
    suspend fun readNew(added: List<Shot>): List<Shot> {
        if (!settings.first().aiOn) return added
        var goOn = true
        return added.map { shot ->
            if (!goOn || shot.kind == ShotKind.OTHER || analysesLeft(settings.first(), isPro()) == 0) return@map shot
            try {
                analyse(shot.id)
            } catch (e: VaultException) {
                goOn = e is RefusedException // Without a connection or a free analysis, the others would fail too.
                shot
            }
        }
    }

    suspend fun addBonus() {
        services.addBonus()
        updateSettings {
            val sameDay = it.bonusDay == today()
            it.copy(
                month = month(),
                analysesUsed = (if (it.month == month()) it.analysesUsed else 0) - Limits.BONUS_ANALYSES,
                bonusDay = today(),
                bonuses = if (sameDay) it.bonuses + 1 else 1,
            )
        }
    }

    fun canGetBonus(settings: Settings): Boolean = settings.bonusDay != today() || settings.bonuses < Limits.BONUSES_A_DAY

    // Changes by hand

    private fun byHand(shot: Shot): Details = shot.details.filterValues { it.byHand }

    private suspend fun save(shot: Shot): Shot {
        dao.update(shot)
        dao.updateAbout(shot.id, about(shot))
        return shot
    }

    /** Returns false when the value does not fit the field. An empty value removes it. */
    suspend fun setField(id: Long, field: Field, value: String): Boolean {
        val shot = dao.shot(id) ?: return false
        val clean = FieldRules.clean(field, value)
        if (clean == null && value.isNotBlank()) return false
        db.withTransaction { save(shot.copy(details = if (clean == null) shot.details - field else shot.details + (field to Detail(clean, byHand = true)))) }
        return true
    }

    suspend fun setKind(id: Long, kind: ShotKind) {
        val shot = dao.shot(id) ?: return
        if (shot.kind == kind) return
        val read = ShotReader.details(text(id), kind, day(shot.takenAt), locale().country != "US")
        val keep = shot.details.filterKeys { it in kind.fields && it !in read } + byHand(shot).filterKeys { it in kind.fields }
        db.withTransaction { save(shot.copy(kind = kind, kindByHand = true, details = read + keep)) }
    }

    suspend fun markSeen(id: Long) = dao.markSeen(id)

    /** Takes screenshots out of the library. The pictures in the photo library stay. */
    suspend fun remove(ids: Collection<Long>) {
        val gone = ids.mapNotNull { dao.shot(it) }
        db.withTransaction {
            gone.forEach { shot ->
                shot.mediaId?.let { dao.skip(Skipped(it)) }
                dao.deleteText(shot.id)
                dao.deleteShot(shot.id)
            }
        }
        gone.forEach { pictures.deleteCopy(it.uri) }
    }

    // Search

    /** Ids of the screenshots that have the words, or null when nothing was typed. */
    suspend fun search(typed: String, wide: Boolean = false): Set<Long>? {
        val query = (if (wide) WordSearch.wide(typed) else WordSearch.strict(typed)) ?: return null
        return dao.search(query).toSet()
    }

    // Folders

    suspend fun createFolder(name: String): Long = dao.add(Folder(name = name.trim(), createdAt = clock.instant()))

    suspend fun renameFolder(folder: Folder, name: String) = db.withTransaction {
        dao.update(folder.copy(name = name.trim()))
        refresh(dao.shotsIn(folder.id))
    }

    suspend fun deleteFolder(folder: Folder) = db.withTransaction {
        val inside = dao.shotsIn(folder.id)
        dao.deleteFolder(folder.id)
        refresh(inside)
    }

    suspend fun mergeFolders(from: Folder, into: Folder) = db.withTransaction {
        val inside = dao.shotsIn(from.id)
        dao.put(inside.map { InFolder(into.id, it) })
        dao.deleteFolder(from.id)
        refresh(inside)
    }

    suspend fun putInFolder(folderId: Long, shotIds: Collection<Long>) = db.withTransaction {
        dao.put(shotIds.map { InFolder(folderId, it) })
        refresh(shotIds)
    }

    suspend fun takeFromFolder(folderId: Long, shotIds: Collection<Long>) = db.withTransaction {
        dao.take(folderId, shotIds.toList())
        refresh(shotIds)
    }

    /** Puts a screenshot in one of the two ready-made folders, which is created when it is first needed. */
    suspend fun putInFolder(role: Folder.Role, shotId: Long) {
        val id = dao.folder(role)?.id ?: dao.add(Folder(name = role.title, createdAt = clock.instant(), role = role))
        putInFolder(id, listOf(shotId))
    }

    private suspend fun refresh(shotIds: Collection<Long>) = shotIds.forEach { id -> dao.shot(id)?.let { dao.updateAbout(id, about(it)) } }

    // Reminders

    suspend fun reminder(id: Long): Reminder? = dao.reminder(id)

    /** One screenshot has one reminder, so a new time replaces the old one. */
    suspend fun setReminder(shotId: Long, title: String, at: Instant): Reminder {
        val new = Reminder(dao.reminderOf(shotId)?.id ?: 0, shotId, title, at)
        val id = dao.save(new)
        return if (new.id == 0L) new.copy(id = id) else new
    }

    suspend fun finishReminder(id: Long) {
        dao.reminder(id)?.let { dao.save(it.copy(done = true)) }
    }

    suspend fun deleteReminder(id: Long) = dao.deleteReminder(id)

    // Your data

    suspend fun exportJson(): String {
        val folders = folders.first().associateBy { it.id }
        val inside = inFolders.first().flatMap { (folder, ids) -> ids.map { it to folders[folder]?.name } }.groupBy({ it.first }, { it.second })
        val reminders = reminders.first().associateBy { it.shotId }
        return JSONObject().put("app", "SnapVault").put("exportedAt", clock.instant().toString()).put(
            "screenshots",
            JSONArray(shots.first().map { shot ->
                JSONObject()
                    .put("type", shot.kind.label)
                    .put("title", shot.title)
                    .put("takenAt", shot.takenAt.toString())
                    .put("details", JSONObject(shot.details.entries.associate { it.key.label to it.value.value }))
                    .put("text", text(shot.id))
                    .put("folders", JSONArray(inside[shot.id].orEmpty()))
                    .put("reminder", reminders[shot.id]?.at?.toString())
            }),
        ).toString(2)
    }

    suspend fun deleteEverything() {
        scanning.withLock {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            pictures.deleteAllCopies()
            scan.value = ScanState()
        }
    }
}
