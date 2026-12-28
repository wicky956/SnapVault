package app.snapvault

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import app.snapvault.core.Detail
import app.snapvault.core.Field
import app.snapvault.core.ShotKind
import app.snapvault.data.Reminder
import app.snapvault.data.Shot
import app.snapvault.data.PhoneTextReader
import app.snapvault.data.PhoneTextReader.Line
import app.snapvault.ui.reminderIdeas
import app.snapvault.work.Actions
import app.snapvault.work.Notices
import app.snapvault.work.Reminders
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ActionsTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun allow() = shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun shot(kind: ShotKind, vararg fields: Pair<Field, String>) = Shot(
        7, "content://media/1", 1, "f", Instant.EPOCH, Instant.EPOCH, kind, details = fields.associate { it.first to Detail(it.second) },
    )

    private fun Intent.time(key: String) = Instant.ofEpochMilli(getLongExtra(key, 0)).toString()

    @Test
    fun theCalendarGetsTheRightDayAndTime() {
        val concert = shot(ShotKind.EVENT, Field.NAME to "Open Air", Field.DATE to "2027-06-14", Field.TIME to "19:30", Field.PLACE to "River Park")
        val timed = Actions.calendar(concert, ZoneOffset.ofHours(2))!!
        assertEquals("2027-06-14T17:30:00Z", timed.time(CalendarContract.EXTRA_EVENT_BEGIN_TIME))
        assertEquals("2027-06-14T19:30:00Z", timed.time(CalendarContract.EXTRA_EVENT_END_TIME))
        assertEquals("River Park", timed.getStringExtra(CalendarContract.Events.EVENT_LOCATION))
        val wholeDay = Actions.calendar(concert.copy(details = concert.details - Field.TIME), ZoneOffset.ofHours(-8))!!
        assertEquals("2027-06-14T00:00:00Z", wholeDay.time(CalendarContract.EXTRA_EVENT_BEGIN_TIME))
        assertEquals(true, wholeDay.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false))
        assertNull(Actions.calendar(shot(ShotKind.EVENT)))
    }

    @Test
    fun theMapLooksForNameAndAddress() {
        assertEquals("Nori House, 12 Mill Street", Actions.mapQuery(shot(ShotKind.PLACE, Field.NAME to "Nori House", Field.ADDRESS to "12 Mill Street")))
        assertEquals("geo:0,0?q=Caf%C3%A9%20%26%20Bar", Actions.map("Café & Bar").dataString)
        assertNull(Actions.mapQuery(shot(ShotKind.PRODUCT, Field.NAME to "Lamp")))
    }

    @Test
    fun aReminderRingsAndShowsItsTitle() = runBlocking {
        val reminder = Reminder(3, 7, "Send the lease", Instant.parse("2027-01-01T09:00:00Z"))
        Reminders.schedule(context, reminder)
        val alarm = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
        assertEquals(reminder.at.toEpochMilli(), alarm.triggerAtMs)

        Notices.reminder(context, reminder, shot(ShotKind.TASK, Field.NAME to "Lease"))
        val shown = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals("Send the lease", shown.extras.getString("android.title"))
    }

    @Test
    fun aFindOffersItsAction() = runBlocking {
        Notices.found(context, shot(ShotKind.OTHER, Field.NAME to "Note"), START)
        val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
        assertEquals(0, notifications.size())
        Notices.found(context, shot(ShotKind.EVENT, Field.NAME to "Open Air", Field.DATE to "2027-06-14"), START)
        val shown = notifications.allNotifications.single()
        assertEquals("Add to calendar?", shown.extras.getString("android.text"))
        val tap = shadowOf(shown.actions.single().actionIntent).savedIntent
        assertEquals(7L to true, tap.getLongExtra(MainActivity.SHOT, 0) to tap.getBooleanExtra(MainActivity.ACT, false))
    }

    @Test
    fun suggestsOnlyMomentsThatAreStillToCome() {
        val concert = shot(ShotKind.EVENT, Field.DATE to "2026-12-28", Field.TIME to "20:00")
        assertEquals(
            listOf("2 hours before" to "2026-12-28T18:00", "In 1 hour" to "2026-12-28T11:00", "This evening" to "2026-12-28T19:00", "Tomorrow morning" to "2026-12-29T09:00"),
            reminderIdeas(concert, LocalDateTime.parse("2026-12-28T10:00")).map { it.first to it.second.toString() },
        )
    }

    @Test
    fun wordsNextToEachOtherBecomeOneLine() = assertEquals(
        "Oat milk $4.20\nTotal $42.10",
        PhoneTextReader.inReadingOrder(listOf(Line("$42.10", 500, 100, 130), Line("Oat milk", 40, 50, 80), Line("Total", 40, 98, 132), Line("$4.20", 500, 52, 82))),
    )
}
