package app.snapvault

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import app.snapvault.data.AiServices
import app.snapvault.data.ServerServices
import app.snapvault.data.VaultRepository
import app.snapvault.store.TestStore
import app.snapvault.ui.Hint
import app.snapvault.ui.Panel
import app.snapvault.ui.PanelTitle
import app.snapvault.ui.SecondButton
import app.snapvault.ui.count
import app.snapvault.work.DailyWorker
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Parts for test builds. Payments are pretend, the date can move forward, and without a server
 * address simple rules on the phone stand in for the AI.
 */
class BuildParts(context: Context, @Suppress("UNUSED_PARAMETER") scope: CoroutineScope) {
    private val saved = context.getSharedPreferences("test-tools", Context.MODE_PRIVATE)

    val clock: Clock = object : Clock() {
        override fun instant(): Instant = Instant.now().plus(Duration.ofDays(saved.getLong("days", 0)))
        override fun getZone(): ZoneId = ZoneId.systemDefault()
        override fun withZone(zone: ZoneId): Clock = Clock.offset(system(zone), Duration.ofDays(saved.getLong("days", 0)))
    }
    val store = TestStore(saved)
    val hasAi = true

    fun services(server: ServerServices): AiServices = if (BuildConfig.SERVER_URL.isEmpty()) PretendAi() else server

    @Composable
    fun TestPanel(repository: VaultRepository, onTimeChanged: () -> Unit) = Panel {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val pro by store.pro.collectAsStateWithLifecycle()
        var days by remember { mutableIntStateOf(saved.getLong("days", 0).toInt()) }
        var busy by remember { mutableStateOf(false) }
        PanelTitle("Test tools")
        Hint(if (BuildConfig.SERVER_URL.isEmpty()) "No server is connected, so the AI details come from simple rules on the phone." else "Connected to ${BuildConfig.SERVER_URL}")
        SecondButton(if (busy) "Adding..." else "Add 8 sample screenshots", enabled = !busy) {
            busy = true
            scope.launch {
                repository.addPictures(SamplePictures.make(context, repository.today()))
                busy = false
            }
        }
        SecondButton(if (pro == null) "Turn Pro on" else "Turn Pro off") { store.setPro(pro == null) }
        SecondButton("Go to the next day") {
            days++
            saved.edit { putLong("days", days.toLong()) }
            onTimeChanged()
        }
        if (days > 0) Hint("The app is ${count(days, "day")} ahead.")
        SecondButton("Show today's notifications") {
            scope.launch {
                repository.updateSettings { it.copy(weekShownOn = null, monthShown = "") }
                WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<DailyWorker>().build())
            }
        }
        SecondButton("Reset monthly limits") {
            scope.launch { repository.updateSettings { it.copy(month = "", analysesUsed = 0, bonusDay = null, upgradeShownOn = null, firstOffered = false) } }
        }
    }
}
