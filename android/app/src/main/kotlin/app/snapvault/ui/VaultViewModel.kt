package app.snapvault.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.snapvault.core.Field
import app.snapvault.core.ShotKind
import app.snapvault.data.Access
import app.snapvault.data.Folder
import app.snapvault.data.LimitException
import app.snapvault.data.Reminder
import app.snapvault.data.ScanState
import app.snapvault.data.Settings
import app.snapvault.data.Shot
import app.snapvault.data.VaultException
import app.snapvault.data.VaultRepository
import app.snapvault.store.Store
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Loading : Screen
    data object Welcome : Screen
    data class Ready(val vault: Vault) : Screen
}

/** What the screens show, worked out from the saved data. */
data class Vault(
    val settings: Settings,
    val shots: List<Shot>,
    val folders: List<Folder>,
    val inFolders: Map<Long, List<Long>>,
    val reminders: List<Reminder>,
    val access: Access,
    val today: LocalDate,
    val now: Instant,
    val zone: ZoneId,
    val isPro: Boolean,
    val analysesLeft: Int,
    val canGetBonus: Boolean,
) {
    private val byId = shots.associateBy { it.id }
    private val openReminders = reminders.filter { !it.done }.associateBy { it.shotId }
    val new: Int = shots.count { !it.seen }
    val counts: Map<ShotKind, Int> = shots.groupingBy { it.kind }.eachCount()

    /** Events, flights and tasks of the next two weeks. */
    val comingUp: List<Shot> = shots
        .filter { it.kind == ShotKind.EVENT || it.kind == ShotKind.FLIGHT || it.kind == ShotKind.TASK }
        .filter { shot -> shot.date?.let { it >= today && it <= today.plusDays(14) } == true }
        .sortedWith(compareBy({ it.date }, { it.time ?: LocalTime.MAX }))

    fun shot(id: Long): Shot? = byId[id]
    fun reminder(shotId: Long): Reminder? = openReminders[shotId]
    fun shotsIn(folder: Folder): List<Shot> = inFolders[folder.id].orEmpty().mapNotNull { byId[it] }.sortedByDescending { it.takenAt }
    fun foldersOf(shotId: Long): List<Folder> = folders.filter { shotId in inFolders[it.id].orEmpty() }
}

/** Why the upgrade screen is open, so that it can start with what the person needs. */
enum class UpgradeReason(val text: String) {
    MENU("More details, more reminders and no ads."),
    FIRST_SCAN("Your screenshots are sorted. Pro reads the details in your old ones too."),
    ANALYSES("You have used this month's free AI analyses."),
    REMINDER("Free reminders come with the screenshots that the AI has read."),
}

data class SearchState(val typed: String = "", val found: Set<Long>? = null, val wide: Boolean = false)

/** A screenshot to open, for example from a notification. With [act], its main action starts right away. */
data class OpenRequest(val shotId: Long, val act: Boolean)

class VaultViewModel(private val repository: VaultRepository, store: Store) : ViewModel() {
    private val clock = MutableStateFlow(repository.clock.instant())
    private val library = combine(repository.shots, repository.folders, repository.inFolders, repository.reminders) { shots, folders, inside, reminders ->
        Vault(Settings(), shots, folders, inside, reminders, Access.NONE, LocalDate.MIN, Instant.MIN, repository.clock.zone, false, 0, false)
    }.conflate().transform {
        // During a scan the library changes many times a second, and the screens follow a few times.
        emit(it)
        if (repository.scan.value.running) delay(250)
    }

    val screen: StateFlow<Screen> = combine(library, repository.settings, store.pro, clock) { library, settings, pro, now ->
        if (!settings.welcomed) {
            Screen.Welcome
        } else {
            Screen.Ready(
                library.copy(
                    settings = settings, access = repository.access(), today = repository.today(), now = now, isPro = pro != null,
                    analysesLeft = repository.analysesLeft(settings, pro != null), canGetBonus = repository.canGetBonus(settings),
                ),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Screen.Loading)

    val scan: StateFlow<ScanState> = repository.scan
    val search = MutableStateFlow(SearchState())
    val open = MutableStateFlow<OpenRequest?>(null)
    val upgrade = MutableStateFlow<UpgradeReason?>(null)

    /** Something to tell, shown for a moment at the bottom of the screen. */
    val message = MutableStateFlow<String?>(null)

    /** Screenshots that the AI is reading now. */
    val asking = MutableStateFlow<Set<Long>>(emptySet())
    val aiError = MutableStateFlow<Pair<Long, String>?>(null)

    /** Older screenshots wait for the phone to charge. */
    val moreWaiting = MutableStateFlow(false)
    private var scanJob: Job? = null

    init {
        // Results follow the library, for example when a folder gets a new name.
        viewModelScope.launch {
            combine(search, repository.shots) { state, _ -> state.typed to state.wide }.collectLatest { (typed, wide) ->
                val found = repository.search(typed, wide)
                search.update { if (it.typed == typed && it.wide == wide) it.copy(found = found) else it }
            }
        }
    }

    /** The person came back to the app: the day may be another one, and there may be new screenshots. */
    fun refresh() {
        clock.value = repository.clock.instant()
        viewModelScope.launch { if (repository.settings.first().firstScanDone) startScan() }
    }

    fun finishWelcome(aiOn: Boolean) = viewModelScope.launch {
        repository.updateSettings { it.copy(welcomed = true, aiOn = aiOn) }
        clock.value = repository.clock.instant()
        startScan()
    }

    /** Called when the person has given access to more pictures. */
    fun startScan() {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            val first = !repository.settings.first().firstScanDone
            val added = repository.scan()
            // Old screenshots would use up the free analyses at once, so only new ones are read by themselves.
            if (!first) repository.readNew(added)
            moreWaiting.value = repository.hasMore()
        }
    }

    fun readAllNow() {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            while (repository.hasMore()) repository.scan()
            moreWaiting.value = false
        }
    }

    fun finishFirstScan() = viewModelScope.launch { repository.updateSettings { it.copy(firstScanDone = true) } }

    fun addPictures(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = repository.addPictures(uris)
            when {
                added.isEmpty() -> message.value = "This picture couldn't be opened. Try another one."
                added.size == 1 -> open.value = OpenRequest(added.single().id, act = false)
                else -> message.value = "${count(added.size, "screenshot")} added and sorted."
            }
            repository.updateSettings { it.copy(welcomed = true, firstScanDone = true) }
            repository.readNew(added.filter { !it.analysed })
        }
    }

    fun open(shotId: Long, act: Boolean) {
        open.value = OpenRequest(shotId, act)
    }

    fun seen(shotId: Long) = viewModelScope.launch { repository.markSeen(shotId) }
    suspend fun text(shotId: Long): String = repository.text(shotId)

    fun analyse(shotId: Long) {
        if (shotId in asking.value) return
        asking.update { it + shotId }
        aiError.value = null
        viewModelScope.launch {
            try {
                repository.analyse(shotId)
            } catch (_: LimitException) {
                offerOnceADay(UpgradeReason.ANALYSES)
                aiError.value = shotId to UpgradeReason.ANALYSES.text
            } catch (e: VaultException) {
                aiError.value = shotId to e.message.orEmpty()
            } finally {
                asking.update { it - shotId }
            }
        }
    }

    fun addBonus() = viewModelScope.launch {
        message.value = try {
            repository.addBonus()
            aiError.value = null
            "5 more AI analyses are yours."
        } catch (e: VaultException) {
            e.message
        }
    }

    /** The upgrade page opens by itself once a day at most, and never before the first result. */
    private suspend fun offerOnceADay(reason: UpgradeReason) {
        val today = repository.today()
        if (repository.settings.first().upgradeShownOn == today) return
        repository.updateSettings { it.copy(upgradeShownOn = today) }
        upgrade.value = reason
    }

    /** The person has opened a first result and is back in the library. */
    fun firstResultSeen() = viewModelScope.launch {
        if (repository.settings.first().firstOffered) return@launch
        repository.updateSettings { it.copy(firstOffered = true) }
        offerOnceADay(UpgradeReason.FIRST_SCAN)
    }

    fun setField(shotId: Long, field: Field, value: String) = viewModelScope.launch {
        if (!repository.setField(shotId, field, value)) message.value = "That doesn't look like a ${field.label.lowercase()}."
    }

    fun setKind(shotId: Long, kind: ShotKind) = viewModelScope.launch { repository.setKind(shotId, kind) }
    fun remove(ids: Collection<Long>) = viewModelScope.launch { repository.remove(ids) }

    fun type(text: String) = search.update { SearchState(text.take(80), it.found) }
    fun searchWider() = search.update { it.copy(wide = true, found = null) }

    fun createFolder(name: String, shotIds: Collection<Long> = emptyList()) {
        if (name.isBlank()) return
        viewModelScope.launch { repository.putInFolder(repository.createFolder(name), shotIds) }
    }

    fun renameFolder(folder: Folder, name: String) {
        if (name.isNotBlank()) viewModelScope.launch { repository.renameFolder(folder, name) }
    }

    fun deleteFolder(folder: Folder) = viewModelScope.launch { repository.deleteFolder(folder) }
    fun mergeFolders(from: Folder, into: Folder) = viewModelScope.launch { repository.mergeFolders(from, into) }

    fun putInFolder(folder: Folder, shotIds: Collection<Long>) = viewModelScope.launch {
        repository.putInFolder(folder.id, shotIds)
        message.value = "Saved to ${folder.name}."
    }

    fun putInFolder(role: Folder.Role, shotId: Long) = viewModelScope.launch {
        repository.putInFolder(role, shotId)
        message.value = "Saved to ${role.title}."
    }

    fun takeFromFolder(folder: Folder, shotIds: Collection<Long>) = viewModelScope.launch { repository.takeFromFolder(folder.id, shotIds) }

    fun setReminder(shotId: Long, title: String, at: Instant, then: (Reminder) -> Unit) = viewModelScope.launch {
        then(repository.setReminder(shotId, title.trim(), at))
    }

    fun deleteReminder(reminder: Reminder) = viewModelScope.launch { repository.deleteReminder(reminder.id) }

    fun updateSettings(change: (Settings) -> Settings) = viewModelScope.launch { repository.updateSettings(change) }
    suspend fun exportJson(): String = repository.exportJson()

    fun deleteEverything() = viewModelScope.launch {
        scanJob?.cancel()
        repository.deleteEverything()
        search.value = SearchState()
        moreWaiting.value = false
    }
}
