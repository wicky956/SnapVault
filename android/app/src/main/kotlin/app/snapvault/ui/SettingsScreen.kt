package app.snapvault.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.snapvault.R
import app.snapvault.ads.Ads
import app.snapvault.core.Limits
import app.snapvault.core.ShotKind
import app.snapvault.data.Access
import app.snapvault.work.Actions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(vault: Vault, model: VaultViewModel, parts: AppParts, ads: Ads?, onNotices: (Boolean) -> Unit, onAccess: () -> Unit, onUpgrade: () -> Unit) = TabPage("Settings") {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val settings = vault.settings
    var delete by rememberSaveable { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val saved = runCatching {
                val text = model.exportJson()
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }
            }
            model.message.value = if (saved.isSuccess) "Your data was saved." else "Your data couldn't be saved. Try another folder."
        }
    }

    Panel {
        PanelHead(
            if (vault.isPro) "SnapVault Pro is active" else "SnapVault Pro",
            if (vault.isPro) "See what is included or manage your plan." else "300 AI analyses a month, unlimited reminders and no ads.", Sun, R.drawable.ic_premium,
        )
        SecondButton(if (vault.isPro) "Your plan" else "See Pro", onClick = onUpgrade)
    }
    Panel {
        PanelHead(
            "Photo access",
            when (vault.access) {
                Access.ALL -> "New screenshots are sorted by themselves. Your other photos are never read."
                Access.CHOSEN -> "SnapVault sees only the pictures you chose. New screenshots need your choice again."
                Access.NONE -> "You add screenshots by hand or with Share."
            },
            ShotKind.PLACE.bright, R.drawable.ic_pictures,
        )
        if (vault.access != Access.ALL) {
            SecondButton(if (vault.access == Access.CHOSEN) "Choose more pictures" else "Give access", onClick = onAccess)
            // After two refusals Android no longer asks, and only its settings can change it.
            TextButton({ Actions.open(context, Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }) { Text("Open Android settings") }
        }
    }
    if (parts.hasAi) {
        Panel {
            PanelHead("AI details", "The text goes to our server and to OpenAI. The picture never does.", ShotKind.TASK.bright, R.drawable.ic_spark)
            Toggle("Read new screenshots with AI", settings.aiOn) { on -> model.updateSettings { it.copy(aiOn = on) } }
            val all = Limits.analyses(vault.isPro)
            Hint("${vault.analysesLeft} of $all analyses left this month")
            Bar(vault.analysesLeft.toFloat() / all, ShotKind.TASK.bright)
            BonusButton(vault, model, ads)
        }
    }
    Panel {
        PanelHead("Notifications", "Only when a new screenshot has a date, a price or a task, and shortly before an event.", ShotKind.PRODUCT.bright, R.drawable.ic_reminder)
        Toggle("Tell me what you find", settings.newsOn, onNotices)
    }
    Panel {
        PanelHead("Your data", "Texts, details and folders are kept on this phone only. There is no backup, so save a copy before you change phones.", ShotKind.FLIGHT.bright, R.drawable.ic_data)
        SecondButton("Export my data") { save.launch("snapvault-export.json") }
        TextButton({ delete = true }) { Text("Delete everything", color = MaterialTheme.colorScheme.error) }
        if (parts.privacyUrl.isNotEmpty()) {
            TextButton({ Actions.open(context, Intent(Intent.ACTION_VIEW, parts.privacyUrl.toUri())) }) { Text("Privacy policy") }
        }
        if (ads != null && activity != null && ads.hasPrivacyChoices) {
            TextButton({ ads.showPrivacyChoices(activity) }) { Text("Ad privacy choices") }
        }
    }
    parts.testPanel()

    if (delete) {
        ConfirmDialog(
            "Delete everything?", "All texts, details, folders and reminders are removed. The pictures in your photo library stay. This can't be undone.",
            "Delete", { model.deleteEverything() },
        ) { delete = false }
    }
}

@Composable
private fun Toggle(text: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Switch, onValueChange = onChange), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f))
    Switch(on, onCheckedChange = null)
}
