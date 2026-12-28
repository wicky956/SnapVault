package app.snapvault.store

import android.app.Activity
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow

/** Pretend payments for test builds. Nothing is charged. The prices are those of the design document. */
class TestStore(private val saved: SharedPreferences) : Store {
    override val pro = MutableStateFlow(saved.getString(KEY, null)?.let(::ProPlan))
    override val offers = MutableStateFlow<Offers>(
        Offers.Ready(
            listOf(
                Offer(PlanKind.YEARLY, "$29.99", trialDays = 7),
                Offer(PlanKind.MONTHLY, "$4.99", trialDays = 7),
            ),
        ),
    )
    override val message = MutableStateFlow<String?>(null)

    override fun refresh() = Unit

    override fun buy(activity: Activity, offer: Offer) {
        setPro(true)
        message.value = "Test purchase. Nothing was charged."
    }

    override fun restore() {
        message.value = if (pro.value == null) "No active plan was found." else "Your plan is active."
    }

    fun setPro(on: Boolean) {
        // The server accepts tokens that start with "test-" while it allows test builds.
        pro.value = if (on) ProPlan("test-plan") else null
        saved.edit { putString(KEY, pro.value?.purchaseToken) }
    }

    private companion object {
        const val KEY = "pro"
    }
}
