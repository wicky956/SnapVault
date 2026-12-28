package app.snapvault.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.snapvault.R
import app.snapvault.core.ShotKind

/** Asks for the photo library. Android's own question offers all pictures, some of them, or none. */
@Composable
fun rememberAccessRequest(onDone: () -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone() }
    val permissions = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    return { launcher.launch(permissions) }
}

/** Says what the app does before it asks for anything. */
@Composable
fun WelcomeScreen(hasAi: Boolean, onDone: (aiOn: Boolean) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var aiOn by rememberSaveable { mutableStateOf(hasAi) }
    val ask = rememberAccessRequest { onDone(aiOn) }
    BackHandler(step > 0) { step-- }

    AnimatedContent(
        step,
        transitionSpec = { (fadeIn(tween(240, 60)) + slideInHorizontally(tween(320)) { if (targetState > initialState) it / 4 else -it / 4 }) togetherWith fadeOut(tween(120)) },
        label = "step",
    ) { shown ->
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            Arrangement.spacedBy(16.dp),
        ) {
            if (shown == 0) {
                Hero {
                    SortingScene()
                    Title("Find any screenshot in seconds")
                    Text("SnapVault sorts your screenshots and turns them into plans, reminders and places.", textAlign = TextAlign.Center)
                }
                Panel {
                    Benefit(R.drawable.ic_search, ShotKind.FLIGHT, "Search the words inside every screenshot")
                    Benefit(R.drawable.ic_calendar, ShotKind.EVENT, "One tap puts a concert in your calendar or a café on the map")
                    Benefit(R.drawable.ic_lock, ShotKind.PLACE, "The text is read on your phone. Your pictures never leave it")
                }
                MainButton("Get started", shine = true) { step = 1 }
            } else {
                SnipSays("Two quick questions, and I start sorting.")
                if (hasAi) {
                    Panel(Modifier.toggleable(aiOn, role = Role.Switch) { aiOn = it }) {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { PanelHead("AI details", null, ShotKind.TASK.bright, R.drawable.ic_spark) }
                            Switch(aiOn, onCheckedChange = null)
                        }
                        Hint(
                            "Reads names, dates and prices more precisely. For this, the text of useful new screenshots goes to our server and to OpenAI. " +
                                "The picture never does, and card numbers, passwords and one-time codes are taken out first. You can turn it off at any time.",
                        )
                    }
                }
                Panel {
                    PanelHead("Your screenshots", null, ShotKind.PLACE.bright, R.drawable.ic_pictures)
                    Hint("Android asks next. With \"Allow all\", new screenshots are sorted by themselves. SnapVault reads only the screenshots folder, never your other photos.")
                    Hint("You can also choose some pictures, or skip this and share screenshots to SnapVault one by one.")
                }
                MainButton("Choose what SnapVault may see", onClick = ask)
                TextButton({ onDone(aiOn) }, Modifier.fillMaxWidth()) { Text("Skip for now") }
            }
        }
    }
}

@Composable
private fun Title(text: String) = Text(
    text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
)

@Composable
private fun Benefit(icon: Int, kind: ShotKind, text: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    IconTile(icon, kind.bright)
    Text(text, Modifier.weight(1f))
}
