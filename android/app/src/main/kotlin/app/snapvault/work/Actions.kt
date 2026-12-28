package app.snapvault.work

import androidx.core.net.toUri
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import app.snapvault.core.Field
import app.snapvault.core.ShotKind
import app.snapvault.core.text
import app.snapvault.data.PhonePictures
import app.snapvault.data.Shot
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.ArrayList

/** Hands a screenshot over to other apps. Nothing is saved there before the person confirms it. */
object Actions {
    private const val HOUR = 3_600_000L

    /** Opens the phone's calendar with a filled-in event. Null without a date. */
    fun calendar(shot: Shot, zone: ZoneId = ZoneId.systemDefault()): Intent? {
        val date = shot.date ?: return null
        val time = shot.time
        val name = if (shot.kind == ShotKind.FLIGHT) "Flight ${shot.title}" else shot.title
        val notes = listOf(Field.GATE, Field.SEAT, Field.ASKED_BY).mapNotNull { f -> shot.details.text(f)?.let { "${f.label}: $it" } }
        return Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, name)
            .putExtra(CalendarContract.Events.DESCRIPTION, (notes + "Saved from a screenshot with SnapVault").joinToString("\n"))
            .apply {
                (shot.details.text(Field.PLACE) ?: shot.details.text(Field.ADDRESS))?.let { putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
                if (time == null) {
                    // The calendar counts whole days in UTC.
                    val begin = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
                    putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                    putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + 24 * HOUR)
                } else {
                    val begin = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
                    putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                    putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + 2 * HOUR)
                }
            }
    }

    /** What to look for on a map, or null when the screenshot names no place. */
    fun mapQuery(shot: Shot): String? {
        val where = shot.details.text(Field.ADDRESS) ?: shot.details.text(Field.PLACE)
        return when {
            shot.kind == ShotKind.PLACE -> listOfNotNull(shot.details.text(Field.NAME), where).joinToString(", ").ifEmpty { null }
            else -> where
        }
    }

    fun map(query: String) = Intent(Intent.ACTION_VIEW, "geo:0,0?q=${Uri.encode(query)}".toUri())

    /** The details as short lines, and the whole text when there are none. */
    fun words(shot: Shot, text: String): String =
        shot.kind.fields.mapNotNull { shot.details.text(it) }.joinToString("\n").ifEmpty { text }

    fun share(context: Context, shots: List<Shot>, words: String?): Intent {
        val uris = shots.map { PhonePictures.shareable(context, it.uri) }
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        words?.let { send.putExtra(Intent.EXTRA_TEXT, it) }
        send.type = "image/*"
        send.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, null)
    }

    fun copy(context: Context, words: String) =
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("SnapVault", words))

    /** Returns false when the phone has no app for it. */
    fun open(context: Context, intent: Intent): Boolean =
        try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
}
