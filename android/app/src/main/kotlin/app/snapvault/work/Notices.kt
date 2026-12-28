package app.snapvault.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.snapvault.MainActivity
import app.snapvault.R
import app.snapvault.core.MainAction
import app.snapvault.core.News
import app.snapvault.data.PhonePictures
import app.snapvault.data.Reminder
import app.snapvault.data.Shot
import java.time.LocalDate
import java.util.Locale

/** All notifications of the app. */
object Notices {
    private const val QUIET = "found"
    private const val LOUD = "reminders"
    private const val SUMMARY = -1

    /** Reminders and finds of the same screenshot must not replace each other. */
    private const val REMINDER_TAG = "reminder"

    fun allowed(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    /** "Open Air, 14 June. Add to calendar?" It makes no sound. */
    suspend fun found(context: Context, shot: Shot, today: LocalDate) {
        val (title, question) = News.found(shot.kind, shot.title, shot.details, today, Locale.getDefault()) ?: return
        val act = when (shot.kind.action) {
            // These two need no screen, so the app stays closed.
            MainAction.SHOPPING, MainAction.RECEIPTS -> PendingIntent.getBroadcast(
                context, shot.id.toInt(), Intent(context, FolderReceiver::class.java).putExtra(MainActivity.SHOT, shot.id), FLAGS,
            )
            else -> open(context, shot.id, act = true)
        }
        show(context, null, shot.id.toInt(), QUIET, title, question, open(context, shot.id), shot) { addAction(0, shot.kind.action.label, act) }
    }

    suspend fun reminder(context: Context, reminder: Reminder, shot: Shot) {
        val line = if (shot.title == reminder.title) "Tap to see the screenshot." else shot.title
        show(context, REMINDER_TAG, reminder.id.toInt(), LOUD, reminder.title, line, open(context, shot.id), shot)
    }

    /** Shortly before an event or a flight, the screenshot comes up by itself. */
    suspend fun soon(context: Context, shot: Shot, line: String) =
        show(context, "soon", shot.id.toInt(), LOUD, line, "Here is your screenshot.", open(context, shot.id), shot)

    suspend fun summary(context: Context, title: String, line: String) = show(context, null, SUMMARY, QUIET, title, line, open(context, null), null)

    fun cancel(context: Context, shotId: Long) = NotificationManagerCompat.from(context).cancel(shotId.toInt())

    private fun open(context: Context, shotId: Long?, act: Boolean = false): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        shotId?.let { intent.putExtra(MainActivity.SHOT, it).putExtra(MainActivity.ACT, act) }
        val code = (shotId ?: 0).toInt() * 2 + if (act) 1 else 0
        return PendingIntent.getActivity(context, code, intent, FLAGS)
    }

    private suspend fun show(
        context: Context, tag: String?, id: Int, channel: String, title: String, line: String, tap: PendingIntent, shot: Shot?,
        more: NotificationCompat.Builder.() -> Unit = {},
    ) {
        if (!allowed(context)) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(QUIET, "Found in new screenshots", NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(LOUD, "Reminders", NotificationManager.IMPORTANCE_HIGH),
            ),
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand))
            .setContentTitle(title)
            .setContentText(line)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setLargeIcon(shot?.let { PhonePictures.load(context, it.uri, 200) })
            // The lock screen must not show what a private screenshot says.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .apply(more)
            .build()
        @Suppress("MissingPermission") // allowed() checked it above.
        NotificationManagerCompat.from(context).notify(tag, id, notification)
    }

    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
}
