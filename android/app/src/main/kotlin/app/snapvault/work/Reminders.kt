package app.snapvault.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.snapvault.MainActivity
import app.snapvault.SnapVaultApp
import app.snapvault.core.MainAction
import app.snapvault.data.Folder
import app.snapvault.data.Reminder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Rings the phone's alarm clock service for each reminder. Android may deliver it a few minutes late to save battery. */
object Reminders {
    private const val ID = "reminder"

    fun schedule(context: Context, reminder: Reminder) =
        alarms(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.at.toEpochMilli(), intent(context, reminder.id))

    fun cancel(context: Context, id: Long) = alarms(context).cancel(intent(context, id))

    /** Android forgets alarms when the phone restarts and when the app is updated. A missed one rings right away. */
    suspend fun scheduleAll(context: Context) =
        (context.applicationContext as SnapVaultApp).repository.reminders.first().filter { !it.done }.forEach { schedule(context, it) }

    private fun alarms(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun intent(context: Context, id: Long) = PendingIntent.getBroadcast(
        context, id.toInt(), Intent(context, ReminderReceiver::class.java).putExtra(ID, id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun id(intent: Intent) = intent.getLongExtra(ID, 0)
}

/** A receiver may work for a few seconds after onReceive when it says so. */
private fun BroadcastReceiver.work(context: Context, block: suspend (SnapVaultApp) -> Unit) {
    val app = context.applicationContext as SnapVaultApp
    val pending = goAsync()
    app.scope.launch {
        try {
            block(app)
        } finally {
            pending.finish()
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { app ->
        val reminder = app.repository.reminder(Reminders.id(intent)) ?: return@work
        val shot = app.repository.shot(reminder.shotId) ?: return@work
        if (reminder.done) return@work
        Notices.reminder(context, reminder, shot)
        app.repository.finishReminder(reminder.id)
    }
}

class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        work(context) { Reminders.scheduleAll(context) }
    }
}

/** The button "Add to shopping list" or "Save to receipts" on a notification. */
class FolderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { app ->
        val shot = app.repository.shot(intent.getLongExtra(MainActivity.SHOT, 0)) ?: return@work
        val role = if (shot.kind.action == MainAction.RECEIPTS) Folder.Role.RECEIPTS else Folder.Role.SHOPPING
        app.repository.putInFolder(role, shot.id)
        Notices.cancel(context, shot.id)
    }
}
