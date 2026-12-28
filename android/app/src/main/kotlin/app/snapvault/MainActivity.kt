package app.snapvault

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.snapvault.ui.SnapVaultUi
import app.snapvault.ui.VaultViewModel

class MainActivity : ComponentActivity() {
    private val app get() = application as SnapVaultApp
    private val model: VaultViewModel by viewModels {
        viewModelFactory { initializer { VaultViewModel(app.repository, app.store) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val parts = app.parts(onTimeChanged = model::refresh)
        setContent { SnapVaultUi(model, parts) }
        if (savedInstanceState == null) receive(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
    }

    /** Opens the screenshot of a notification, or takes in pictures that another app shares. */
    private fun receive(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { model.addPictures(listOf(it)) }
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { model.addPictures(it) }
            else -> if (intent.hasExtra(SHOT)) model.open(intent.getLongExtra(SHOT, 0), act = intent.getBooleanExtra(ACT, false))
        }
    }

    companion object {
        const val SHOT = "shot"
        const val ACT = "act"
    }
}
