package app.snapvault.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.snapvault.R
import app.snapvault.ads.Ads
import app.snapvault.core.ShotKind
import app.snapvault.data.Folder
import app.snapvault.data.ScanState
import app.snapvault.data.Shot
import java.time.format.TextStyle
import androidx.compose.ui.platform.LocalLocale

/** What the library can ask for. */
class LibraryActions(
    val open: (Long) -> Unit,
    val pick: () -> Unit,
    val share: (List<Shot>) -> Unit,
    val readAll: () -> Unit,
    val allowNotices: () -> Unit,
    val noNotices: () -> Unit,
)

private const val AD_AFTER = 6

@Composable
fun LibraryScreen(vault: Vault, scan: ScanState, moreWaiting: Boolean, askNotices: Boolean, model: VaultViewModel, ads: Ads?, actions: LibraryActions) {
    var filter by rememberSaveable { mutableStateOf<ShotKind?>(null) }
    var chosen by rememberSaveable { mutableStateOf<List<Long>?>(null) }
    BackHandler(chosen != null) { chosen = null }
    val shown = remember(vault.shots, filter) { if (filter == null) vault.shots else vault.shots.filter { it.kind == filter } }

    Box(Modifier.fillMaxSize()) {
        PageEntrance {
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp),
                Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = PaddingValues(20.dp, 20.dp, 20.dp, if (chosen == null) 20.dp else 110.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                wide("title") {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                        Text(
                            "Your screenshots", Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                        )
                        if (vault.shots.isNotEmpty()) TextButton({ chosen = if (chosen == null) emptyList() else null }) { Text(if (chosen == null) "Select" else "Done") }
                        IconButton(actions.pick) { Icon(painterResource(R.drawable.ic_add), contentDescription = "Add screenshots") }
                    }
                }
                wide("hero") { TopHero(vault, scan) }
                if (vault.shots.isEmpty() && !scan.running) {
                    wide("empty") {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            HowToPanel()
                            MainButton("Pick screenshots", onClick = actions.pick)
                        }
                    }
                }
                if (askNotices && vault.shots.isNotEmpty()) {
                    wide("notices") {
                        Panel {
                            PanelHead("Shall I tell you what I find?", "Only when a new screenshot has a date, a price or a task. Quietly, without a sound.", ShotKind.PRODUCT.bright, R.drawable.ic_reminder)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(actions.allowNotices) { Text("Yes, tell me") }
                                TextButton(actions.noNotices) { Text("No, thanks") }
                            }
                        }
                    }
                }
                if (moreWaiting && !scan.running) {
                    wide("more") {
                        Panel {
                            Hint("Your older screenshots are read while the phone charges.")
                            TextButton(actions.readAll) { Text("Read them now") }
                        }
                    }
                }
                if (vault.comingUp.isNotEmpty()) wide("soon") { ComingUp(vault, actions.open) }
                if (vault.shots.isNotEmpty()) wide("types") { Shelf(vault, filter) { filter = if (filter == it) null else it } }
                val card: @Composable LazyGridItemScope.(Shot) -> Unit = { shot ->
                    ShotCard(
                        shot, vault, Modifier.animateItem(), chosen?.contains(shot.id),
                        onClick = { chosen?.let { chosen = if (shot.id in it) it - shot.id else it + shot.id } ?: actions.open(shot.id) },
                        onLongClick = { chosen = (chosen.orEmpty() + shot.id).distinct() },
                    )
                }
                items(shown.take(AD_AFTER), { it.id }, contentType = { "shot" }, itemContent = card)
                if (ads != null && shown.size >= AD_AFTER) wide("ad") { ads.Panel() }
                items(shown.drop(AD_AFTER), { it.id }, contentType = { "shot" }, itemContent = card)
            }
        }
        AnimatedVisibility(chosen != null, Modifier.align(Alignment.BottomCenter)) {
            SelectionBar(
                chosen.orEmpty().mapNotNull(vault::shot), vault.folders,
                onFolder = { model.putInFolder(it, chosen.orEmpty()); chosen = null },
                onNewFolder = { model.createFolder(it, chosen.orEmpty()); chosen = null },
                onShare = { actions.share(it); chosen = null },
                onRemove = { model.remove(chosen.orEmpty()); chosen = null },
            )
        }
    }
}

fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) =
    item(key, span = { GridItemSpan(maxLineSpan) }, contentType = key) { content() }

@Composable
private fun TopHero(vault: Vault, scan: ScanState) = Hero {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            val (big, small) = when {
                scan.running -> "Sorting ${count(scan.left + scan.read, "screenshot")}" to "${scan.read} done"
                vault.shots.isEmpty() -> "Take a screenshot" to "and it appears here"
                vault.new > 0 -> "${vault.new} new ${if (vault.new == 1) "one" else "ones"}" to "already sorted for you"
                else -> "All sorted" to "${count(vault.shots.size, "screenshot")} in ${count(vault.counts.size, "type")}"
            }
            Text(big, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(small, style = MaterialTheme.typography.bodyLarge)
        }
        Snip(if (scan.running) Mood.THINK else if (vault.new > 0) Mood.CHEER else Mood.CALM, 104.dp, corners = Pink)
    }
    if (scan.running) Bar(scan.read.toFloat() / (scan.read + scan.left).coerceAtLeast(1), Sun)
}

/** Events, flights and tasks of the next days, like tickets on a string. */
@Composable
private fun ComingUp(vault: Vault, onOpen: (Long) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    PanelTitle("Coming up")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(vault.comingUp, { it.id }) { shot ->
            val source = remember { MutableInteractionSource() }
            Surface({ onOpen(shot.id) }, Modifier.width(210.dp).press(source), shape = RoundedCornerShape(20.dp), color = shot.kind.bright, contentColor = Ink, interactionSource = source) {
                Row(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    val date = shot.date!!
                    Column(Modifier.background(Color.White, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(date.month.getDisplayName(TextStyle.SHORT, LocalLocale.current.platformLocale), style = MaterialTheme.typography.labelMedium)
                        Text("${date.dayOfMonth}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(shot.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(dayName(date, vault.today).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** The types as colored boxes on a shelf. Tapping one shows only its screenshots. */
@Composable
private fun Shelf(vault: Vault, filter: ShotKind?, onPick: (ShotKind) -> Unit) = LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    items(ShotKind.entries.filter { it in vault.counts }, { it.name }) { kind ->
        val on = filter == kind
        val source = remember { MutableInteractionSource() }
        val color by animateColorAsState(if (on) kind.bright else kind.wash, label = "box")
        Surface(
            { onPick(kind) }, Modifier.press(source).semantics { selected = on }, shape = RoundedCornerShape(18.dp), color = color,
            contentColor = if (on) Ink else MaterialTheme.colorScheme.onSurface, interactionSource = source,
        ) {
            Row(Modifier.padding(8.dp, 8.dp, 12.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                IconTile(kind.icon, if (on) Color.White else kind.bright, size = 34.dp)
                Text(kind.plural, fontWeight = FontWeight.SemiBold)
                Text("${vault.counts[kind]}", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** [chosen] is null while nothing is being selected. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShotCard(shot: Shot, vault: Vault, modifier: Modifier = Modifier, chosen: Boolean? = null, onClick: () -> Unit, onLongClick: () -> Unit = {}) {
    val source = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(if (chosen == true) 0.93f else 1f, label = "chosen")
    val edge by animateDpAsState(if (chosen == true) 4.dp else 0.dp, label = "edge")
    Column(
        modifier.rise().press(source)
            .combinedClickable(source, indication = null, onLongClickLabel = "Select", onLongClick = onLongClick, onClickLabel = if (chosen == null) "Open" else "Select", onClick = onClick)
            .semantics { if (chosen != null) selected = chosen },
        Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
            ShotImage(
                shot,
                Modifier.fillMaxWidth().aspectRatio(1.05f).clip(RoundedCornerShape(20.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    .then(if (edge > 0.dp) Modifier.border(edge, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp)) else Modifier),
            )
            IconTile(shot.kind.icon, shot.kind.bright, Modifier.align(Alignment.TopStart).offset((-3).dp, (-3).dp).border(3.dp, MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp)), 38.dp)
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp), Arrangement.spacedBy(6.dp)) {
                if (vault.reminder(shot.id) != null) IconTile(R.drawable.ic_reminder, Sun, size = 28.dp)
                if (chosen == true) {
                    Box(Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary, CircleShape), Alignment.Center) { Mark(right = true, MaterialTheme.colorScheme.onPrimary, Modifier.size(22.dp)) }
                } else if (!shot.seen) {
                    Text("New", Modifier.pop(300).background(Pink, CircleShape).padding(horizontal = 9.dp, vertical = 3.dp), color = Ink, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(Modifier.padding(top = 6.dp, start = 2.dp)) {
            Text(shot.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(shot.line(vault.today), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SelectionBar(
    shots: List<Shot>, folders: List<Folder>, onFolder: (Folder) -> Unit, onNewFolder: (String) -> Unit, onShare: (List<Shot>) -> Unit, onRemove: () -> Unit,
) {
    var folder by rememberSaveable { mutableStateOf(false) }
    var remove by rememberSaveable { mutableStateOf(false) }
    Surface(
        Modifier.fillMaxWidth().padding(16.dp), RoundedCornerShape(26.dp), heroColor, onHero, shadowElevation = 8.dp,
    ) {
        Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (shots.isEmpty()) "Tap screenshots to select" else "${shots.size} selected", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            IconButton({ folder = true }, enabled = shots.isNotEmpty()) { Icon(painterResource(R.drawable.ic_folder), contentDescription = "Put in a folder") }
            IconButton({ onShare(shots) }, enabled = shots.isNotEmpty()) { Icon(painterResource(R.drawable.ic_share), contentDescription = "Share") }
            IconButton({ remove = true }, enabled = shots.isNotEmpty()) { Icon(painterResource(R.drawable.ic_delete), contentDescription = "Remove") }
        }
    }
    if (folder) FolderDialog(folders, onFolder, onNewFolder) { folder = false }
    if (remove) {
        ConfirmDialog(
            "Remove ${count(shots.size, "screenshot")}?", "They leave SnapVault with their details and reminders. The pictures stay in your photo library.",
            "Remove", onRemove,
        ) { remove = false }
    }
}
