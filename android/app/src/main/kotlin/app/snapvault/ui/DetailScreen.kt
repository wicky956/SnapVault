package app.snapvault.ui

import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.snapvault.R
import app.snapvault.ads.Ads
import app.snapvault.core.Detail
import app.snapvault.core.Field
import app.snapvault.core.MainAction
import app.snapvault.core.ShotKind
import app.snapvault.core.text
import app.snapvault.data.Folder
import app.snapvault.data.Shot
import app.snapvault.work.Actions
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.launch

/** One screenshot: what the app understood, and what to do with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    shot: Shot, vault: Vault, model: VaultViewModel, hasAi: Boolean, ads: Ads?, act: Boolean,
    onReminder: () -> Unit, onUpgrade: (UpgradeReason) -> Unit, onBack: () -> Unit,
) = SubPage("Screenshot", onBack) {
    val context = LocalContext.current
    val asking by model.asking.collectAsStateWithLifecycle()
    val error by model.aiError.collectAsStateWithLifecycle()
    val words by produceState("", shot.id) { value = model.text(shot.id) }
    var full by rememberSaveable { mutableStateOf(false) }
    var edit by rememberSaveable { mutableStateOf<Field?>(null) }
    var folder by rememberSaveable { mutableStateOf(false) }
    var remove by rememberSaveable { mutableStateOf(false) }
    var showText by rememberSaveable { mutableStateOf(false) }
    val reading = shot.id in asking
    LaunchedEffect(shot.id) { model.seen(shot.id) }

    fun open(intent: Intent, app: String) {
        if (!Actions.open(context, intent)) model.message.value = "There is no $app app on this phone."
    }

    fun remind() = if (vault.isPro || shot.analysed || vault.analysesLeft > 0 || vault.reminder(shot.id) != null) onReminder() else onUpgrade(UpgradeReason.REMINDER)

    /** What is missing is asked for first. */
    fun calendar() = Actions.calendar(shot)?.let { open(it, "calendar") } ?: run { edit = Field.DATE }
    fun map() = Actions.mapQuery(shot)?.let { open(Actions.map(it), "maps") } ?: run { edit = if (Field.ADDRESS in shot.kind.fields) Field.ADDRESS else Field.PLACE }
    fun copy() {
        Actions.copy(context, Actions.words(shot, words))
        model.message.value = "Copied."
    }

    fun main() = when (shot.kind.action) {
        MainAction.MAP -> map()
        MainAction.CALENDAR -> calendar()
        MainAction.REMINDER -> remind()
        MainAction.SHOPPING -> { model.putInFolder(Folder.Role.SHOPPING, shot.id); Unit }
        MainAction.RECEIPTS -> { model.putInFolder(Folder.Role.RECEIPTS, shot.id); Unit }
        MainAction.COPY -> copy()
    }
    var acted by rememberSaveable { mutableStateOf(!act) }
    LaunchedEffect(Unit) { if (!acted) { acted = true; main() } }

    Box(Modifier.fillMaxWidth().rise(), Alignment.Center) {
        Surface({ full = true }, Modifier.fillMaxWidth().height(300.dp), shape = RoundedCornerShape(26.dp), color = shot.kind.wash) {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.padding(20.dp).height(260.dp).width(212.dp).clip(RoundedCornerShape(14.dp)).scanning(reading)) {
                    ShotImage(shot, Modifier.fillMaxSize(), width = 1080)
                }
            }
        }
        Canvas(Modifier.matchParentSize()) {
            drawCorners(Rect(Offset.Zero, size).deflate(11.dp.toPx()), 24.dp.toPx(), 5.dp.toPx(), shot.kind.bright)
        }
        IconTile(shot.kind.icon, shot.kind.bright, Modifier.align(Alignment.BottomEnd).padding(18.dp).pop(200), 52.dp)
    }

    // Tapping another type corrects the app.
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        ShotKind.entries.forEach { kind ->
            val on = kind == shot.kind
            val source = remember { MutableInteractionSource() }
            Surface(
                { model.setKind(shot.id, kind) }, Modifier.press(source).semantics { selected = on }, shape = RoundedCornerShape(14.dp),
                color = if (on) kind.bright else kind.wash, contentColor = if (on) Ink else MaterialTheme.colorScheme.onSurface, interactionSource = source,
            ) {
                Row(Modifier.padding(12.dp, 9.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Icon(painterResource(kind.icon), contentDescription = null, Modifier.size(18.dp))
                    Text(kind.label, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }

    Panel(Modifier.animateContentSize()) {
        Text(shot.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        AnimatedContent(shot.kind, transitionSpec = { fadeIn(tween(220, 60)) togetherWith fadeOut(tween(100)) }, label = "fields") { kind ->
            Column {
                kind.fields.forEachIndexed { i, field ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FieldRow(field, shot.details[field], vault.today) { edit = field }
                }
            }
        }
        if (hasAi) AiLine(shot, vault, reading, error?.takeIf { it.first == shot.id }?.second, model, ads, onUpgrade)
    }

    MainButton(shot.kind.action.label, shine = true, onClick = ::main)
    vault.reminder(shot.id)?.let { reminder ->
        val at = reminder.at.atZone(vault.zone)
        Panel(Modifier.clickable(onClickLabel = "Change", onClick = onReminder)) {
            PanelHead("Reminder ${dayName(at.toLocalDate(), vault.today)} at ${at.toLocalTime().pretty(context)}", reminder.title, Sun, R.drawable.ic_reminder)
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        if (shot.kind.action != MainAction.REMINDER) RoundAction(R.drawable.ic_reminder, "Remind", ::remind)
        if (shot.kind.action != MainAction.CALENDAR) RoundAction(R.drawable.ic_calendar, "Calendar", ::calendar)
        if (shot.kind.action != MainAction.MAP) RoundAction(R.drawable.ic_map, "Map", ::map)
        if (shot.kind.action != MainAction.COPY) RoundAction(R.drawable.ic_copy, "Copy", ::copy)
        RoundAction(R.drawable.ic_share, "Share") { open(Actions.share(context, listOf(shot), Actions.words(shot, "")), "sharing") }
        RoundAction(R.drawable.ic_folder, "Folder") { folder = true }
    }
    val folders = vault.foldersOf(shot.id)
    if (folders.isNotEmpty()) Hint("In ${folders.joinToString(" and ") { it.name }}")

    Panel(Modifier.animateContentSize()) {
        val open = showText || shot.details.isEmpty()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { PanelTitle("Text in the picture") }
            if (shot.details.isNotEmpty()) TextButton({ showText = !showText }) { Text(if (open) "Hide" else "Show") }
        }
        if (open) {
            if (words.isBlank()) Hint("I found no text here. Tap a field above to type the details yourself.") else SelectionContainer { Text(words, style = MaterialTheme.typography.bodyMedium) }
        }
    }
    TextButton({ remove = true }, Modifier.fillMaxWidth()) { Text("Remove from SnapVault", color = MaterialTheme.colorScheme.error) }

    if (full) FullPicture(shot) { full = false }
    edit?.let { field -> FieldDialog(field, shot, vault.today, { model.setField(shot.id, field, it) }) { edit = null } }
    if (folder) FolderDialog(vault.folders, { model.putInFolder(it, listOf(shot.id)) }, { model.createFolder(it, listOf(shot.id)) }) { folder = false }
    if (remove) {
        ConfirmDialog(
            "Remove this screenshot?", "Its details and its reminder are deleted. The picture stays in your photo library.", "Remove",
            onConfirm = { onBack(); model.remove(listOf(shot.id)) },
        ) { remove = false }
    }
}

@Composable
private fun FieldRow(field: Field, detail: Detail?, today: LocalDate, onEdit: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Change ${field.label.lowercase()}", onClick = onEdit).heightIn(min = 52.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Text(field.label, Modifier.width(76.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (detail == null) {
            Text("Add", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        } else {
            Text(
                when (field) {
                    Field.DATE -> LocalDate.parse(detail.value).short(today)
                    Field.TIME -> LocalTime.parse(detail.value).pretty(context)
                    else -> detail.value
                },
                Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
            )
        }
        if (detail != null && !detail.sure) {
            Row(Modifier.background(ShotKind.TASK.wash, RoundedCornerShape(10.dp)).padding(8.dp, 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_check_this), contentDescription = null, Modifier.size(16.dp))
                Text("Check this", style = MaterialTheme.typography.labelMedium)
            }
        } else {
            Icon(painterResource(R.drawable.ic_edit), contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
        }
    }
}

/** The state of the AI for this screenshot in one line. */
@Composable
private fun AiLine(shot: Shot, vault: Vault, reading: Boolean, error: String?, model: VaultViewModel, ads: Ads?, onUpgrade: (UpgradeReason) -> Unit) {
    when {
        reading -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Snip(Mood.THINK, 56.dp)
            Hint("Reading the details...")
        }
        shot.analysed -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_spark), contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Hint("Details read by AI")
        }
        vault.analysesLeft == 0 -> {
            Hint(if (vault.isPro) "You have used this month's AI analyses." else UpgradeReason.ANALYSES.text)
            BonusButton(vault, model, ads)
            if (!vault.isPro) TextButton({ onUpgrade(UpgradeReason.ANALYSES) }) { Text("See Pro") }
        }
        else -> {
            SecondButton("Read more details with AI") { model.analyse(shot.id) }
            Hint("Sends the text, not the picture. ${vault.analysesLeft} left this month.")
        }
    }
    if (error != null && !reading && vault.analysesLeft > 0) ErrorText(error)
}

/** A video ad for 5 more analyses. */
@Composable
fun BonusButton(vault: Vault, model: VaultViewModel, ads: Ads?) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    if (ads == null || activity == null || vault.isPro || !vault.canGetBonus) return
    SecondButton(if (loading) "Loading the video..." else "Watch a video for 5 more", enabled = !loading) {
        loading = true
        scope.launch {
            val earned = ads.showRewarded(activity)
            loading = false
            if (earned) model.addBonus() else model.message.value = "No video is ready right now. Try again later."
        }
    }
}

@Composable
private fun RoundAction(icon: Int, label: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.press(source).clip(RoundedCornerShape(16.dp)).clickable(source, null, onClick = onClick).padding(4.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(50.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(17.dp)), Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun FieldDialog(field: Field, shot: Shot, today: LocalDate, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    val value = shot.details.text(field)
    when (field) {
        Field.DATE -> DateDialog(value?.let(LocalDate::parse) ?: today, null, { onDone(it.toString()) }, onDismiss)
        Field.TIME -> TimeDialog(value?.let(LocalTime::parse) ?: LocalTime.of(19, 0), { onDone(it.toString()) }, onDismiss)
        else -> TextDialog(field.label, value.orEmpty(), "Save", onDone = onDone, onDismiss = onDismiss)
    }
}

@Composable
fun FolderDialog(folders: List<Folder>, onPick: (Folder) -> Unit, onNew: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(false) }
    if (name || folders.isEmpty()) {
        TextDialog("New folder", "", "Save", hint = "For example: Paris trip, Birthday ideas", onDone = onNew, onDismiss = onDismiss)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Put in a folder") },
        text = {
            Column {
                folders.forEach { folder ->
                    TextButton({ onPick(folder); onDismiss() }, Modifier.fillMaxWidth()) { Text(folder.name, Modifier.weight(1f)) }
                }
            }
        },
        confirmButton = { TextButton({ name = true }) { Text("New folder") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** The whole picture. Two fingers zoom, and so do the buttons. */
@Composable
private fun FullPicture(shot: Shot, onDismiss: () -> Unit) = Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var move by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        ShotImage(
            shot,
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, change, _ ->
                        zoom = (zoom * change).coerceIn(1f, 5f)
                        move = if (zoom == 1f) Offset.Zero else move + pan * zoom
                    }
                }
                .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = move.x; translationY = move.y },
            width = 1080, scale = ContentScale.Fit,
        )
        val colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = Color.White)
        IconButton(onDismiss, Modifier.align(Alignment.TopEnd).padding(12.dp), colors = colors) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Close") }
        Row(Modifier.align(Alignment.BottomCenter).padding(12.dp), Arrangement.spacedBy(12.dp)) {
            TextButton({ zoom = 1f; move = Offset.Zero }) { Text("Fit", color = Color.White) }
            TextButton({ zoom = (zoom * 1.5f).coerceAtMost(5f) }) { Text("Zoom in", color = Color.White) }
        }
    }
}
