package app.snapvault.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.snapvault.core.ShotKind
import app.snapvault.data.Access
import app.snapvault.data.ScanState

/** The first minute: the counts grow, and a result can be opened before everything is read. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FirstScanScreen(vault: Vault, scan: ScanState, onOpen: (Long) -> Unit, onDone: () -> Unit, onPick: () -> Unit) = Column(
    Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
    Arrangement.spacedBy(16.dp),
) {
    // Something with a date or a price shows best what the app can do.
    val best = vault.shots.filter { it.kind != ShotKind.OTHER }.maxByOrNull { shot -> shot.details.size + if (shot.date?.let { it >= vault.today } == true) 3 else 0 }
    val nothing = !scan.running && vault.shots.isEmpty()

    if (nothing) {
        Hero {
            Snip(Mood.CALM, 150.dp, corners = Pink)
            Text("No screenshots yet", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(if (vault.access == Access.NONE) "You can add them by hand." else "Take one, and I sort it right away.", textAlign = TextAlign.Center)
        }
        HowToPanel()
        MainButton("Pick screenshots", onClick = onPick)
        SecondButton("Go to my library", onClick = onDone)
        return@Column
    }

    val content: @Composable ColumnScope.() -> Unit = {
        if (scan.running) SortingScene() else Snip(Mood.CHEER, 150.dp, corners = Pink)
        Text("${vault.shots.size}", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
        Text(
            if (scan.running) "screenshots sorted, ${scan.left} to go" else "screenshots sorted",
            style = MaterialTheme.typography.titleMedium,
        )
    }
    if (scan.running) Hero(content = content) else Celebration(content)

    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
        ShotKind.entries.forEach { kind ->
            val count = vault.counts[kind] ?: return@forEach
            Surface(Modifier.pop(), RoundedCornerShape(18.dp), kind.wash) {
                Row(Modifier.padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    IconTile(kind.icon, kind.bright, size = 32.dp)
                    Text(kind.plural, fontWeight = FontWeight.SemiBold)
                    CountBadge(count, kind.bright)
                }
            }
        }
    }

    AnimatedVisibility(best != null, enter = fadeIn() + expandVertically() + scaleIn(spring(Spring.DampingRatioMediumBouncy), 0.9f)) {
        if (best != null) {
            Panel {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Box {
                        ShotImage(best, Modifier.size(76.dp, 96.dp).clip(RoundedCornerShape(16.dp)))
                        IconTile(best.kind.icon, best.kind.bright, Modifier.align(Alignment.BottomEnd).offset(6.dp, 6.dp), 30.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Hint("Look what I found")
                        Text(best.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Hint(best.line(vault.today))
                    }
                }
                MainButton("Open it", shine = !scan.running) { onOpen(best.id) }
            }
        }
    }
    TextButton(onDone, Modifier.fillMaxWidth()) { Text("Go to my library") }
}

@Composable
fun HowToPanel() = Panel {
    PanelTitle("How to take a screenshot")
    Hint("Press the power button and volume down at the same time. On many phones, swiping down with three fingers works too.")
    Hint("You can also share any picture to SnapVault: tap Share in another app and choose SnapVault.")
}
