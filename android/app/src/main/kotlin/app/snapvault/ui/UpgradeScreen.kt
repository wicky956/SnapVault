package app.snapvault.ui

import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.snapvault.R
import app.snapvault.core.Limits
import app.snapvault.core.ShotKind
import app.snapvault.store.Offers
import app.snapvault.store.PlanKind
import app.snapvault.store.PlayStore
import app.snapvault.store.Store

@Composable
fun UpgradeScreen(reason: UpgradeReason, store: Store, onBack: () -> Unit) = SubPage("SnapVault Pro", onBack) {
    val pro by store.pro.collectAsStateWithLifecycle()
    val offers by store.offers.collectAsStateWithLifecycle()
    val message by store.message.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { store.refresh() }

    if (pro != null) {
        Celebration {
            Snip(Mood.CHEER, 130.dp, corners = Pink)
            Text("You have Pro", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Thank you. Everything below is open.")
        }
    } else {
        Hero {
            Snip(Mood.CALM, 120.dp, corners = Sun)
            Text(reason.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
    Panel {
        Feature(R.drawable.ic_spark, ShotKind.TASK, "${Limits.PRO_ANALYSES} AI analyses a month instead of ${Limits.FREE_ANALYSES}")
        Feature(R.drawable.ic_pictures, ShotKind.PLACE, "AI details for up to ${"%,d".format(Limits.PRO_OLD_ONES)} of your old screenshots, once")
        Feature(R.drawable.ic_reminder, ShotKind.PRODUCT, "Reminders for every screenshot")
        Feature(R.drawable.ic_no_ads, ShotKind.EVENT, "No ads")
    }

    if (pro == null) {
        when (val o = offers) {
            Offers.Loading -> CircularProgressIndicator()
            Offers.Unavailable -> {
                Hint("The plans can't be loaded from Google Play right now.")
                SecondButton("Try again") { store.refresh() }
            }
            is Offers.Ready -> o.offers.forEach { offer ->
                Panel {
                    PanelTitle("${offer.plan.title}: ${offer.price}")
                    Hint(listOfNotNull(offer.trialDays?.let { "${count(it, "day")} free first." }, offer.plan.terms).joinToString(" "))
                    val buy = { if (activity != null) store.buy(activity, offer) }
                    val label = if (offer.trialDays != null) "Start free trial" else "Get ${offer.plan.title.lowercase()}"
                    // The yearly plan is the lead offer.
                    if (offer.plan == PlanKind.YEARLY) MainButton(label, onClick = buy) else SecondButton(label, onClick = buy)
                }
            }
        }
        TextButton({ store.restore() }) { Text("Restore my plan") }
    }
    message?.let { Hint(it) }
    TextButton({
        val address = "https://play.google.com/store/account/subscriptions?sku=${PlayStore.PRODUCT}&package=${context.packageName}"
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, address.toUri())) }
    }) { Text("Manage or cancel in Google Play") }
}

@Composable
private fun Feature(@DrawableRes icon: Int, kind: ShotKind, text: String) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        IconTile(icon, kind.bright, size = 34.dp)
        Text(text, Modifier.weight(1f))
    }
