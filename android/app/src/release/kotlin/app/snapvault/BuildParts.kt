package app.snapvault

import android.content.Context
import androidx.compose.runtime.Composable
import app.snapvault.data.AiServices
import app.snapvault.data.ServerServices
import app.snapvault.data.VaultRepository
import app.snapvault.store.PlayStore
import app.snapvault.store.Store
import java.time.Clock
import kotlinx.coroutines.CoroutineScope

/** The real parts: our server, Google Play payments and the phone's clock. */
class BuildParts(context: Context, scope: CoroutineScope) {
    val clock: Clock = Clock.systemDefaultZone()
    val store: Store = PlayStore(context, scope)
    val hasAi = BuildConfig.SERVER_URL.isNotEmpty()

    fun services(server: ServerServices): AiServices = server

    @Composable
    @Suppress("UNUSED_PARAMETER") // The debug build uses them.
    fun TestPanel(repository: VaultRepository, onTimeChanged: () -> Unit) = Unit
}
