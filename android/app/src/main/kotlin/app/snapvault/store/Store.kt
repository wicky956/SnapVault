package app.snapvault.store

import android.app.Activity
import kotlinx.coroutines.flow.StateFlow

/** The two ways to buy Pro. The ids are the base plan ids in Play Console. */
enum class PlanKind(val id: String, val title: String, val terms: String) {
    YEARLY("yearly", "Yearly", "Renews every year until you cancel."),
    MONTHLY("monthly", "Monthly", "Renews every month until you cancel."),
}

data class Offer(val plan: PlanKind, val price: String, val trialDays: Int? = null)

sealed interface Offers {
    data object Loading : Offers
    data object Unavailable : Offers
    data class Ready(val offers: List<Offer>) : Offers
}

/** Proof of an active Pro plan, which the server checks with Google Play. */
data class ProPlan(val purchaseToken: String)

interface Store {
    /** Null while the person has no active plan. */
    val pro: StateFlow<ProPlan?>
    val offers: StateFlow<Offers>

    /** What the last purchase or restore led to, for the person to read. */
    val message: StateFlow<String?>

    /** Loads the prices and the person's purchases again. */
    fun refresh()
    fun buy(activity: Activity, offer: Offer)
    fun restore()
}
