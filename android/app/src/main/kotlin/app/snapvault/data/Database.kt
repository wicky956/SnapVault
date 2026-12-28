package app.snapvault.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import app.snapvault.core.Detail
import app.snapvault.core.Details
import app.snapvault.core.Field
import app.snapvault.core.ShotKind
import app.snapvault.core.text
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

/** A screenshot in the library. The picture itself stays where it is, and only its address is kept. */
@Entity(indices = [Index("fingerprint", unique = true), Index("mediaId"), Index("takenAt")])
data class Shot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    /** The number of the picture in the phone's photo library. Null for a picture that was shared or picked. */
    val mediaId: Long?,
    /** Two files with the same content have the same fingerprint, so no picture is read twice. */
    val fingerprint: String,
    val takenAt: Instant,
    val addedAt: Instant,
    val kind: ShotKind,
    val kindByHand: Boolean = false,
    val details: Details,
    /** True once the AI has read the text. */
    val analysed: Boolean = false,
    /** False until the person has opened it. */
    val seen: Boolean = false,
) {
    val title: String get() = details.text(kind.title) ?: details.text(Field.NAME) ?: "${kind.label} screenshot"
    val date: LocalDate? get() = details.text(Field.DATE)?.let(LocalDate::parse)
    val time: LocalTime? get() = details.text(Field.TIME)?.let(LocalTime::parse)
}

/** The words of a screenshot in SQLite's full-text index. The row id is the id of the [Shot]. */
@Fts4
@Entity
data class ShotText(
    @PrimaryKey @ColumnInfo(name = "rowid") val id: Long,
    /** What the picture says. */
    val body: String,
    /** The type, the details and the names of the folders. */
    val about: String,
)

/** Pictures of the photo library that are not in SnapVault on purpose: removed ones and copies. */
@Entity
data class Skipped(@PrimaryKey val mediaId: Long)

@Entity
data class Folder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Instant,
    /** The two ready-made folders have a role, so that they are found again after a new name. */
    val role: Role? = null,
) {
    enum class Role(val title: String) { SHOPPING("Shopping list"), RECEIPTS("Receipts") }
}

@Entity(
    primaryKeys = ["folderId", "shotId"],
    indices = [Index("shotId")],
    foreignKeys = [
        ForeignKey(Folder::class, ["id"], ["folderId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Shot::class, ["id"], ["shotId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class InFolder(val folderId: Long, val shotId: Long)

@Entity(
    indices = [Index("shotId", unique = true)],
    foreignKeys = [ForeignKey(Shot::class, ["id"], ["shotId"], onDelete = ForeignKey.CASCADE)],
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val shotId: Long,
    val title: String,
    val at: Instant,
    val done: Boolean = false,
)

@Entity
data class Settings(
    @PrimaryKey val id: Int = 1,
    val welcomed: Boolean = false,
    /** The text of screenshots may go to the AI. The person decides, and can change it at any time. */
    val aiOn: Boolean = false,
    /** Tell about dates, prices and tasks in new screenshots. */
    val newsOn: Boolean = true,
    val month: String = "",
    val analysesUsed: Int = 0,
    val bonusDay: LocalDate? = null,
    val bonuses: Int = 0,
    /** The upgrade page opens by itself at most once a day. */
    val upgradeShownOn: LocalDate? = null,
    val firstOffered: Boolean = false,
    /** The question about notifications was answered or closed. */
    val noticesAsked: Boolean = false,
    val firstScanDone: Boolean = false,
    /** Old screenshots that the AI has read for Pro. */
    val oldOnesRead: Int = 0,
    val weekShownOn: LocalDate? = null,
    val monthShown: String = "",
)

class Converters {
    @TypeConverter fun fromInstant(value: Instant): Long = value.toEpochMilli()
    @TypeConverter fun toInstant(value: Long): Instant = Instant.ofEpochMilli(value)
    @TypeConverter fun fromDate(value: LocalDate?): String? = value?.toString()
    @TypeConverter fun toDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun fromDetails(value: Details): String = JSONObject().apply {
        value.forEach { (field, detail) ->
            put(field.name, JSONObject().put("value", detail.value).put("sure", detail.sure).put("byHand", detail.byHand))
        }
    }.toString()

    @TypeConverter
    fun toDetails(value: String): Details {
        val json = JSONObject(value)
        return Field.entries.mapNotNull { field ->
            json.optJSONObject(field.name)?.let { field to Detail(it.getString("value"), it.getBoolean("sure"), it.getBoolean("byHand")) }
        }.toMap()
    }
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM Shot ORDER BY takenAt DESC, id DESC") fun shots(): Flow<List<Shot>>
    @Query("SELECT * FROM Shot WHERE id = :id") suspend fun shot(id: Long): Shot?
    @Query("SELECT id FROM Shot WHERE fingerprint = :fingerprint") suspend fun idOf(fingerprint: String): Long?
    @Query("SELECT mediaId FROM Shot WHERE mediaId IS NOT NULL UNION SELECT mediaId FROM Skipped") suspend fun knownMedia(): List<Long>
    @Query("SELECT * FROM Shot WHERE NOT analysed AND kind != 'OTHER' ORDER BY takenAt DESC LIMIT :most") suspend fun notAnalysed(most: Int): List<Shot>
    @Insert suspend fun add(shot: Shot): Long
    @Update suspend fun update(shot: Shot)
    @Query("UPDATE Shot SET seen = 1 WHERE id = :id AND NOT seen") suspend fun markSeen(id: Long)
    @Query("DELETE FROM Shot WHERE id = :id") suspend fun deleteShot(id: Long)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun skip(media: Skipped)

    @Insert suspend fun addText(text: ShotText)
    @Query("SELECT rowid, body, about FROM ShotText WHERE rowid = :id") suspend fun text(id: Long): ShotText?
    @Query("UPDATE ShotText SET about = :about WHERE rowid = :id") suspend fun updateAbout(id: Long, about: String)
    @Query("DELETE FROM ShotText WHERE rowid = :id") suspend fun deleteText(id: Long)
    @Query("SELECT rowid FROM ShotText WHERE ShotText MATCH :query LIMIT 500") suspend fun search(query: String): List<Long>

    @Query("SELECT * FROM Folder ORDER BY role IS NULL, name COLLATE NOCASE") fun folders(): Flow<List<Folder>>
    @Query("SELECT * FROM Folder WHERE role = :role") suspend fun folder(role: Folder.Role): Folder?
    @Query("SELECT name FROM Folder JOIN InFolder ON folderId = id WHERE shotId = :shotId") suspend fun foldersOf(shotId: Long): List<String>
    @Query("SELECT shotId FROM InFolder WHERE folderId = :folderId") suspend fun shotsIn(folderId: Long): List<Long>
    @Insert suspend fun add(folder: Folder): Long
    @Update suspend fun update(folder: Folder)
    @Query("DELETE FROM Folder WHERE id = :id") suspend fun deleteFolder(id: Long)
    @Query("SELECT * FROM InFolder") fun inFolders(): Flow<List<InFolder>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun put(links: List<InFolder>)
    @Query("DELETE FROM InFolder WHERE folderId = :folderId AND shotId IN (:shotIds)") suspend fun take(folderId: Long, shotIds: List<Long>)

    @Query("SELECT * FROM Reminder ORDER BY at") fun reminders(): Flow<List<Reminder>>
    @Query("SELECT * FROM Reminder WHERE id = :id") suspend fun reminder(id: Long): Reminder?
    @Query("SELECT * FROM Reminder WHERE shotId = :shotId") suspend fun reminderOf(shotId: Long): Reminder?
    @Upsert suspend fun save(reminder: Reminder): Long
    @Query("DELETE FROM Reminder WHERE id = :id") suspend fun deleteReminder(id: Long)

    @Query("SELECT * FROM Settings WHERE id = 1") fun settings(): Flow<Settings?>
    @Query("SELECT * FROM Settings WHERE id = 1") suspend fun settingsNow(): Settings?
    @Upsert suspend fun save(settings: Settings)
}

@Database(entities = [Shot::class, ShotText::class, Skipped::class, Folder::class, InFolder::class, Reminder::class, Settings::class], version = 1)
@TypeConverters(Converters::class)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun dao(): VaultDao
}
