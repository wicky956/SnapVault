package app.snapvault.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.snapvault.core.ShotKind
import app.snapvault.data.Shot
import app.snapvault.work.Notices
import app.snapvault.work.Reminders
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Good moments for a reminder, from the next one on. */
fun reminderIdeas(shot: Shot, now: LocalDateTime): List<Pair<String, LocalDateTime>> {
    val morning = LocalTime.of(9, 0)
    val date = shot.date
    return buildList {
        val time = shot.time
        if (date != null && time != null && shot.kind != ShotKind.TASK) add("2 hours before" to date.atTime(time).minusHours(2))
        if (date != null) {
            add("On the day" to date.atTime(morning))
            add("The day before" to date.minusDays(1).atTime(LocalTime.of(18, 0)))
        }
        add("In 1 hour" to now.plusHours(1).withSecond(0).withNano(0))
        add("This evening" to now.toLocalDate().atTime(19, 0))
        add("Tomorrow morning" to now.toLocalDate().plusDays(1).atTime(morning))
    }.filter { it.second > now.plusMinutes(1) }.distinctBy { it.second }.take(5)
}

@Composable
fun ReminderScreen(shot: Shot, vault: Vault, model: VaultViewModel, onBack: () -> Unit) = SubPage("Reminder", onBack) {
    val context = LocalContext.current
    val old = vault.reminder(shot.id)
    val now = remember { vault.now.atZone(vault.zone).toLocalDateTime() }
    val ideas = remember { reminderIdeas(shot, now) }
    var title by rememberSaveable { mutableStateOf(old?.title ?: shot.title) }
    var at by remember { mutableStateOf(old?.at?.atZone(vault.zone)?.toLocalDateTime() ?: ideas.first().second) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var refused by rememberSaveable { mutableStateOf(false) }

    fun save() {
        model.setReminder(shot.id, title.ifBlank { shot.title }, at.atZone(vault.zone).toInstant()) { Reminders.schedule(context, it) }
        model.message.value = "I'll remind you ${dayName(at.toLocalDate(), vault.today)} at ${at.toLocalTime().pretty(context)}."
        onBack()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed -> if (allowed) save() else refused = true }

    Panel {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            ShotImage(shot, Modifier.size(60.dp, 76.dp).clip(RoundedCornerShape(14.dp)))
            OutlinedTextField(title, { title = it.take(120) }, Modifier.weight(1f), label = { Text("Remind me about") }, shape = RoundedCornerShape(16.dp))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelTitle("When?")
        ideas.forEachIndexed { i, (name, time) ->
            val on = at == time
            val source = remember { MutableInteractionSource() }
            Surface(
                { at = time }, Modifier.fillMaxWidth().press(source).semantics { selected = on }, shape = RoundedCornerShape(18.dp),
                color = if (on) PartyColors[i % PartyColors.size] else MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = if (on) Ink else MaterialTheme.colorScheme.onSurface, interactionSource = source,
            ) {
                Row(Modifier.padding(16.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text("${dayName(time.toLocalDate(), vault.today)}, ${time.toLocalTime().pretty(context)}")
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) { SecondButton(at.toLocalDate().short(vault.today)) { pickDate = true } }
        Column(Modifier.weight(1f)) { SecondButton(at.toLocalTime().pretty(context)) { pickTime = true } }
    }
    val past = at <= now
    if (past) ErrorText("This time has passed. Choose a later one.")
    if (refused) ErrorText("Notifications are off, so a reminder could not reach you. Allow them for SnapVault in your phone's settings, then save again.")
    MainButton("Save reminder", enabled = !past) {
        when {
            Notices.allowed(context) -> save()
            Build.VERSION.SDK_INT >= 33 && !refused -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> refused = true
        }
    }
    if (old != null) {
        TextButton({ Reminders.cancel(context, old.id); model.deleteReminder(old); onBack() }, Modifier.fillMaxWidth()) {
            Text("Delete reminder", color = MaterialTheme.colorScheme.error)
        }
    }
    if (pickDate) DateDialog(maxOf(at.toLocalDate(), vault.today), vault.today, { d: LocalDate -> at = d.atTime(at.toLocalTime()) }) { pickDate = false }
    if (pickTime) TimeDialog(at.toLocalTime(), { at = at.toLocalDate().atTime(it) }) { pickTime = false }
}
