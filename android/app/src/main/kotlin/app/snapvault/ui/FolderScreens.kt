package app.snapvault.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.snapvault.R
import app.snapvault.core.Field
import app.snapvault.core.Money
import app.snapvault.core.ShotKind
import app.snapvault.core.text
import app.snapvault.data.Folder
import app.snapvault.data.Shot

@Composable
fun FoldersScreen(vault: Vault, model: VaultViewModel, onOpen: (Long) -> Unit) {
    var new by rememberSaveable { mutableStateOf(false) }
    PageEntrance {
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            wide("title") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Folders", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    IconButton({ new = true }) { Icon(painterResource(R.drawable.ic_add), contentDescription = "New folder") }
                }
            }
            if (vault.folders.isEmpty()) {
                wide("empty") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        SnipSays("Keep things that belong together in a folder: a trip, a gift list, a new flat. One screenshot can be in several.")
                        MainButton("Make a folder") { new = true }
                    }
                }
            }
            items(vault.folders, { it.id }) { folder -> FolderCard(folder, vault.shotsIn(folder), Modifier.animateItem()) { onOpen(folder.id) } }
        }
    }
    if (new) TextDialog("New folder", "", "Save", hint = "For example: Paris trip, Birthday ideas", onDone = { model.createFolder(it) }) { new = false }
}

private fun Folder.color(shots: List<Shot>) = when (role) {
    Folder.Role.SHOPPING -> ShotKind.PRODUCT
    Folder.Role.RECEIPTS -> ShotKind.RECEIPT
    null -> shots.groupingBy { it.kind }.eachCount().maxByOrNull { it.value }?.key ?: SortedKinds[(id % SortedKinds.size).toInt()]
}

/** A folder with its newest pictures fanned out. */
@Composable
private fun FolderCard(folder: Folder, shots: List<Shot>, modifier: Modifier, onOpen: () -> Unit) {
    val kind = folder.color(shots)
    val source = remember { MutableInteractionSource() }
    Surface(onOpen, modifier.rise().press(source), shape = RoundedCornerShape(24.dp), color = kind.wash, interactionSource = source) {
        Column(Modifier.padding(14.dp), Arrangement.spacedBy(4.dp)) {
            Box(Modifier.fillMaxWidth().height(104.dp), Alignment.Center) {
                if (shots.isEmpty()) IconTile(R.drawable.ic_folder, kind.bright, size = 60.dp)
                val fan = shots.take(3)
                fan.indices.reversed().forEach { i ->
                    val side = i - (fan.size - 1) / 2f
                    ShotImage(
                        fan[i],
                        Modifier.offset((side * 30).dp, (kotlin.math.abs(side) * 7).dp).rotate(side * 9).size(62.dp, 84.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
            }
            Text(folder.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Hint(count(shots.size, "screenshot"))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(folder: Folder, vault: Vault, model: VaultViewModel, onOpen: (Long) -> Unit, onLibrary: () -> Unit, onBack: () -> Unit) {
    val shots = vault.shotsIn(folder)
    var menu by remember { mutableStateOf(false) }
    var rename by rememberSaveable { mutableStateOf(false) }
    var merge by rememberSaveable { mutableStateOf(false) }
    var delete by rememberSaveable { mutableStateOf(false) }
    var chosen by rememberSaveable { mutableStateOf<List<Long>?>(null) }
    androidx.activity.compose.BackHandler(chosen != null) { chosen = null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back") } },
                actions = {
                    IconButton({ menu = true }) { Icon(painterResource(R.drawable.ic_more), contentDescription = "More") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text("Rename") }, { menu = false; rename = true })
                        if (shots.isNotEmpty()) DropdownMenuItem({ Text("Take screenshots out") }, { menu = false; chosen = emptyList() })
                        if (vault.folders.size > 1) DropdownMenuItem({ Text("Merge into another folder") }, { menu = false; merge = true })
                        DropdownMenuItem({ Text("Delete folder") }, { menu = false; delete = true })
                    }
                },
            )
        },
    ) { padding ->
        PageEntrance {
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp), Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp, 8.dp, 20.dp, 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val total = Money.total(shots.mapNotNull { it.details.text(Field.TOTAL) ?: it.details.text(Field.PRICE) })
                if (folder.role != null && total != null) {
                    wide("total") {
                        Hero {
                            Text(if (folder.role == Folder.Role.RECEIPTS) "You spent" else "All together", style = MaterialTheme.typography.bodyLarge)
                            Text(total, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (shots.isEmpty()) {
                    wide("empty") {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            SnipSays("This folder is empty. Open a screenshot and tap Folder, or select several in your library.")
                            SecondButton("Go to my library", onClick = onLibrary)
                        }
                    }
                }
                chosen?.let { picked ->
                    wide("take") {
                        MainButton(if (picked.isEmpty()) "Tap the ones to take out" else "Take ${picked.size} out", enabled = picked.isNotEmpty()) {
                            model.takeFromFolder(folder, picked)
                            chosen = null
                        }
                    }
                }
                items(shots, { it.id }) { shot ->
                    ShotCard(
                        shot, vault, Modifier.animateItem(), chosen?.contains(shot.id),
                        onClick = { chosen?.let { chosen = if (shot.id in it) it - shot.id else it + shot.id } ?: onOpen(shot.id) },
                        onLongClick = { chosen = (chosen.orEmpty() + shot.id).distinct() },
                    )
                }
            }
        }
    }

    if (rename) TextDialog("Rename folder", folder.name, "Save", onDone = { model.renameFolder(folder, it) }) { rename = false }
    if (merge) {
        AlertDialog(
            onDismissRequest = { merge = false },
            title = { Text("Move everything into") },
            text = {
                Column {
                    vault.folders.filter { it.id != folder.id }.forEach { other ->
                        TextButton({ merge = false; onBack(); model.mergeFolders(folder, other) }, Modifier.fillMaxWidth()) { Text(other.name, Modifier.weight(1f)) }
                    }
                }
            },
            confirmButton = { TextButton({ merge = false }) { Text("Cancel") } },
        )
    }
    if (delete) {
        ConfirmDialog("Delete this folder?", "The screenshots stay in your library.", "Delete", onConfirm = { onBack(); model.deleteFolder(folder) }) { delete = false }
    }
}
