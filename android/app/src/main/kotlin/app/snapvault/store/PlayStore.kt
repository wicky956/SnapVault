package app.snapvault.store

import android.app.Activity
import android.content.Context
import androidx.core.content.edit
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.ProductDetails.SubscriptionOfferDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.Purchase.PurchaseState
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import java.time.Period
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Pro through Google Play. Play Console needs one subscription with the id [PRODUCT] and the base plans of [PlanKind]. */
class PlayStore(context: Context, private val scope: CoroutineScope) : Store {
    // The last known plan counts until Google Play answers, so Pro also works offline and right after the start.
    private val saved = context.getSharedPreferences("store", Context.MODE_PRIVATE)
    override val pro = MutableStateFlow(saved.getString(PLAN, null)?.let(::ProPlan))
    override val offers = MutableStateFlow<Offers>(Offers.Loading)
    override val message = MutableStateFlow<String?>(null)

    private var product: ProductDetails? = null
    private val client = BillingClient.newBuilder(context)
        .setListener(::onPurchase)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    override fun refresh() {
        if (client.isReady) {
            scope.launch { load() }
            return
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingResponseCode.OK) scope.launch { load() } else offers.value = Offers.Unavailable
            }

            override fun onBillingServiceDisconnected() = Unit // The client connects again by itself.
        })
    }

    private suspend fun load() {
        loadPurchases()
        loadOffers()
    }

    private suspend fun loadOffers() {
        val wanted = QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(ProductType.SUBS).build()
        val result = client.queryProductDetails(QueryProductDetailsParams.newBuilder().setProductList(listOf(wanted)).build())
        product = result.productDetailsList?.firstOrNull()
        val found = PlanKind.entries.mapNotNull { plan ->
            val details = bestOffer(plan) ?: return@mapNotNull null
            val phases = details.pricingPhases.pricingPhaseList
            Offer(plan, phases.last().formattedPrice, phases.firstOrNull { it.priceAmountMicros == 0L }?.let { days(it.billingPeriod) })
        }
        offers.value = if (found.isEmpty()) Offers.Unavailable else Offers.Ready(found)
    }

    /** Google Play lists a free trial only for people who can still have it. */
    private fun bestOffer(plan: PlanKind): SubscriptionOfferDetails? =
        product?.subscriptionOfferDetails.orEmpty().filter { it.basePlanId == plan.id }
            .maxByOrNull { offer -> offer.pricingPhases.pricingPhaseList.count { it.priceAmountMicros == 0L } }

    private fun days(period: String): Int = Period.parse(period).let { it.days + it.months * 30 + it.years * 365 }

    /** Returns false when Google Play could not be asked. What was known before then stays. */
    private suspend fun loadPurchases(): Boolean {
        val result = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(ProductType.SUBS).build())
        if (result.billingResult.responseCode != BillingResponseCode.OK) return false
        accept(result.purchasesList)
        return true
    }

    private suspend fun accept(purchases: List<Purchase>) {
        val active = purchases.firstOrNull { PRODUCT in it.products && it.purchaseState == PurchaseState.PURCHASED }
        pro.value = active?.let { ProPlan(it.purchaseToken) }
        saved.edit { putString(PLAN, active?.purchaseToken) }
        // Google Play refunds a purchase that the app does not confirm within a few days.
        if (active != null && !active.isAcknowledged) {
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(active.purchaseToken).build())
        }
    }

    override fun buy(activity: Activity, offer: Offer) {
        val details = product ?: return
        val token = bestOffer(offer.plan)?.offerToken ?: return
        message.value = null
        val item = ProductDetailsParams.newBuilder().setProductDetails(details).setOfferToken(token).build()
        client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(item)).build())
    }

    private fun onPurchase(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingResponseCode.OK -> scope.launch {
                val pending = purchases.orEmpty().any { it.purchaseState == PurchaseState.PENDING }
                if (pending) message.value = "Your payment is being processed. Pro starts when it is done." else accept(purchases.orEmpty())
            }
            BillingResponseCode.USER_CANCELED -> Unit
            BillingResponseCode.ITEM_ALREADY_OWNED -> restore()
            else -> message.value = "The purchase didn't go through. You were not charged. Try again."
        }
    }

    override fun restore() {
        scope.launch {
            message.value = when {
                !client.isReady || !loadPurchases() -> "Couldn't reach Google Play. Try again."
                pro.value == null -> "No active plan was found for this Google account."
                else -> "Your plan is active."
            }
        }
    }

    companion object {
        const val PRODUCT = "snapvault_pro"
        private const val PLAN = "plan"
    }
}
