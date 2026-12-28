package app.snapvault.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.snapvault.SnapVaultApp
import app.snapvault.core.Field
import app.snapvault.core.Money
import app.snapvault.core.News
import app.snapvault.core.ShotKind
import app.snapvault.core.text
import app.snapvault.data.PhonePictures
import app.snapvault.data.VaultException
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.first

/** The work that goes on while the app is closed. */
object Background {
    private const val NEW = "new-screenshots"
    private const val REST = "older-screenshots"
    private const val AI = "older-details"
    private const val DAILY = "daily"

    fun start(context: Context) {
        val work = WorkManager.getInstance(context)
        watch(context, ExistingWorkPolicy.KEEP)
        val nine = ZonedDateTime.now().with(LocalTime.of(9, 0)).let { if (it.isAfter(ZonedDateTime.now())) it else it.plusDays(1) }
        work.enqueueUniquePeriodicWork(
            DAILY, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DailyWorker>(Duration.ofDays(1)).setInitialDelay(Duration.between(ZonedDateTime.now(), nine)).build(),
        )
    }

    /** Android starts the worker when the photo library changes, so nothing runs in between. */
    internal fun watch(context: Context, policy: ExistingWorkPolicy) {
        val change = Constraints.Builder()
            .addContentUriTrigger(PhonePictures.COLLECTION, true)
            .setTriggerContentUpdateDelay(Duration.ofSeconds(1))
            .setTriggerContentMaxDelay(Duration.ofSeconds(5))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NEW, policy, OneTimeWorkRequestBuilder<NewScreenshotsWorker>().setConstraints(change).build())
    }

    /** Reads the older screenshots, which can take long, while the phone charges. */
    fun readRest(context: Context) = WorkManager.getInstance(context).enqueueUniqueWork(
        REST, ExistingWorkPolicy.KEEP,
        OneTimeWorkRequestBuilder<OlderScreenshotsWorker>().setConstraints(Constraints.Builder().setRequiresCharging(true).build()).build(),
    )

    /** The one AI pass over old screenshots that Pro includes. */
    fun readOldDetails(context: Context) = WorkManager.getInstance(context).enqueueUniqueWork(
        AI, ExistingWorkPolicy.KEEP,
        OneTimeWorkRequestBuilder<OlderDetailsWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()).build(),
    )

    fun stop(context: Context) = WorkManager.getInstance(context).run { listOf(NEW, REST, AI, DAILY).forEach { cancelUniqueWork(it) } }
}

private val CoroutineWorker.repository get() = (applicationContext as SnapVaultApp).repository

class NewScreenshotsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // First, so that a screenshot taken during the work is not missed.
        Background.watch(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        val settings = repository.settings.first()
        if (!settings.firstScanDone) return Result.success()
        val added = repository.readNew(repository.scan(MOST))
        // After a long break there would be a pile of messages, so then the library alone shows them.
        if (settings.newsOn && added.size <= MOST_NOTICES) added.forEach { Notices.found(applicationContext, it, repository.today()) }
        return Result.success()
    }

    private companion object {
        const val MOST = 30
        const val MOST_NOTICES = 3
    }
}

class OlderScreenshotsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // Android ends work after ten minutes. What is read by then stays, and the next run goes on.
        while (!isStopped && repository.hasMore()) if (repository.scan(20).isEmpty() && !repository.hasMore()) break
        return Result.success()
    }
}

class OlderDetailsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        while (!isStopped && repository.readOldOnes(10)) Unit
        Result.success()
    } catch (_: VaultException) {
        if (runAttemptCount < 5) Result.retry() else Result.failure()
    }
}

/** Once a day: what is on today and tomorrow, the week on Fridays, and last month's receipts. */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = repository.settings.first()
        val shots = repository.shots.first()
        val today = repository.today()
        if (!settings.newsOn) return Result.success()

        val clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        shots.forEach { shot ->
            val date = shot.date ?: return@forEach
            News.soon(shot.kind, shot.title, date, shot.time, today, clock)?.let { Notices.soon(applicationContext, shot, it) }
        }
        if (today.dayOfWeek == DayOfWeek.FRIDAY && settings.weekShownOn != today) {
            val since = today.minusDays(7).atStartOfDay(repository.clock.zone).toInstant()
            val events = shots.filter { it.kind == ShotKind.EVENT }.mapNotNull { it.date }
            News.week(shots.count { it.takenAt >= since && it.addedAt >= since }, events, today)?.let { Notices.summary(applicationContext, "Your week in screenshots", it) }
            repository.updateSettings { it.copy(weekShownOn = today) }
        } else if (settings.monthShown != YearMonth.from(today).toString()) {
            val last = YearMonth.from(today).minusMonths(1)
            val receipts = shots.filter { it.kind == ShotKind.RECEIPT && it.date?.let(YearMonth::from) == last }
            Money.total(receipts.mapNotNull { it.details.text(Field.TOTAL) })?.let {
                Notices.summary(applicationContext, "Receipts in ${last.month.getDisplayName(TextStyle.FULL, Locale.getDefault())}: $it", "From ${receipts.size} screenshots.")
            }
            repository.updateSettings { it.copy(monthShown = YearMonth.from(today).toString()) }
        }
        return Result.success()
    }
}
