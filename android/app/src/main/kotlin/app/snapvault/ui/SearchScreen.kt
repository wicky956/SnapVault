package app.snapvault.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.snapvault.R
import app.snapvault.ads.Ads
import app.snapvault.core.Field
import app.snapvault.core.ShotKind
import app.snapvault.core.text
import app.snapvault.data.Shot

private const val AD_AFTER = 3

@Composable
fun SearchScreen(vault: Vault, model: VaultViewModel, ads: Ads?, onOpen: (Long) -> Unit) {
    val search by model.search.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val results = remember(vault.shots, search.found) { search.found?.let { found -> vault.shots.filter { it.id in found } } }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item("title") {
            Text("Search", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        item("field") {
            OutlinedTextField(
                search.typed, model::type, Modifier.fillMaxWidth(),
                placeholder = { Text("Any word you remember") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                trailingIcon = if (search.typed.isEmpty()) null else ({ IconButton({ model.type("") }) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Clear") } }),
                singleLine = true, shape = RoundedCornerShape(18.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            )
        }
        when {
            results == null -> item("ideas") { Ideas(vault) { model.type(it) } }
            results.isEmpty() && !search.wide -> item("none") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SnipSays("I found no screenshot with all of these words.", Mood.SORRY)
                    MainButton("Search wider", onClick = model::searchWider)
                    Hint("This also shows screenshots that have only some of the words.")
                }
            }
            results.isEmpty() -> item("nothing") { SnipSays("Still nothing. Try one word that stood in the picture, such as a name or a town.", Mood.SORRY) }
            else -> {
                item("count") { Hint(count(results.size, "screenshot") + if (search.wide) " with some of the words" else "") }
                items(results.take(AD_AFTER), { it.id }) { Result(it, vault, Modifier.animateItem(), onOpen) }
                if (ads != null) item("ad") { ads.Panel() }
                items(results.drop(AD_AFTER), { it.id }) { Result(it, vault, Modifier.animateItem(), onOpen) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ideas(vault: Vault, onPick: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    if (vault.shots.isEmpty()) {
        SnipSays("Your screenshots will be searchable here, word by word.")
        return@Column
    }
    SnipSays("A name, a price, a street: I look inside the pictures.")
    val ideas = remember(vault.shots) {
        val names = vault.shots.asSequence().filter { it.kind != ShotKind.OTHER }.mapNotNull { shot -> shot.details.text(shot.kind.title)?.let { it to shot.kind } }
            .filter { it.first.length <= 24 }.distinctBy { it.first }.take(6).toList()
        val shops = vault.shots.mapNotNull { it.details.text(Field.SHOP) }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.take(2).map { it to ShotKind.RECEIPT }
        (names + shops).distinctBy { it.first }
    }
    PanelTitle("Try one of these")
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        ideas.forEachIndexed { i, (text, kind) ->
            Surface({ onPick(text) }, Modifier.pop(i * 50), shape = RoundedCornerShape(16.dp), color = kind.wash) {
                Row(Modifier.padding(12.dp, 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    IconTile(kind.icon, kind.bright, size = 26.dp)
                    Text(text)
                }
            }
        }
    }
}

@Composable
private fun Result(shot: Shot, vault: Vault, modifier: Modifier, onOpen: (Long) -> Unit) = Surface(
    { onOpen(shot.id) }, modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    Row(Modifier.padding(10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Box {
            ShotImage(shot, Modifier.size(64.dp, 78.dp).clip(RoundedCornerShape(14.dp)))
            IconTile(shot.kind.icon, shot.kind.bright, Modifier.align(Alignment.BottomEnd).offset(6.dp, 4.dp), 28.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(shot.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Hint(shot.line(vault.today))
        }
    }
}
