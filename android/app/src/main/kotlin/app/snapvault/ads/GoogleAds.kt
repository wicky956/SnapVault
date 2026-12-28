package app.snapvault.ads

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.common.RequestConfiguration
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.android.libraries.ads.mobile.sdk.nativead.MediaView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdLoader
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdLoaderCallback
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdRequest
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAd
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAdEventCallback
import com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

data class AdUnits(val appId: String, val native: String, val rewarded: String)

class GoogleAds(private val context: Context, private val units: AdUnits, private val scope: CoroutineScope) : Ads {
    private val ready = MutableStateFlow(false)
    private var started = false
    private val consent = UserMessagingPlatform.getConsentInformation(context)

    override fun prepare(activity: Activity) {
        if (started) return
        started = true
        val request = ConsentRequestParameters.Builder().setAdMobAppId(units.appId).build()
        consent.requestConsentInfoUpdate(
            activity,
            request,
            { UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { startIfAllowed() } },
            // Without a connection, an earlier choice still counts.
            { startIfAllowed() },
        )
    }

    private fun startIfAllowed() {
        if (!consent.canRequestAds()) {
            started = false
            return
        }
        val settings = RequestConfiguration.Builder().setMaxAdContentRating(RequestConfiguration.MaxAdContentRating.MAX_AD_CONTENT_RATING_T)
        scope.launch(Dispatchers.IO) {
            MobileAds.initialize(context, InitializationConfig.Builder(units.appId).setRequestConfiguration(settings.build()).build()) {
                ready.value = true
            }
        }
    }

    override val hasPrivacyChoices get() = consent.privacyOptionsRequirementStatus == PrivacyOptionsRequirementStatus.REQUIRED

    override fun showPrivacyChoices(activity: Activity) = UserMessagingPlatform.showPrivacyOptionsForm(activity) {}

    @Composable
    override fun Panel() {
        var ad by remember { mutableStateOf<NativeAd?>(null) }
        DisposableEffect(Unit) {
            var left = false
            val waiting = scope.launch {
                ready.collect { isReady ->
                    if (isReady && ad == null) load { loaded -> if (left) loaded.destroy() else ad = loaded }
                }
            }
            onDispose {
                left = true
                waiting.cancel()
                ad?.destroy()
            }
        }
        val shown = ad ?: return
        val colors = MaterialTheme.colorScheme
        key(shown) {
            AndroidView(
                { adView(it, shown, colors.onSurface.toArgb(), colors.onSurfaceVariant.toArgb(), colors.surfaceContainerLow.toArgb(), colors.primary.toArgb()) },
                Modifier.fillMaxWidth(),
            )
        }
    }

    private fun load(onLoaded: (NativeAd) -> Unit) {
        val request = NativeAdRequest.Builder(units.native, listOf(NativeAd.NativeAdType.NATIVE)).build()
        NativeAdLoader.load(request, object : NativeAdLoaderCallback {
            override fun onNativeAdLoaded(nativeAd: NativeAd) {
                scope.launch(Dispatchers.Main) { onLoaded(nativeAd) }
            }
        })
    }

    private fun adView(context: Context, ad: NativeAd, text: Int, faint: Int, background: Int, accent: Int): View {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        fun label(content: String?, size: Float, color: Int, lines: Int) = TextView(context).apply {
            this.text = content
            textSize = size
            maxLines = lines
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(color)
            visibility = if (content.isNullOrBlank()) View.GONE else View.VISIBLE
        }

        val headline = label(ad.headline, 16f, text, 2)
        val body = label(ad.body, 14f, faint, 3)
        val icon = ImageView(context).apply {
            setImageDrawable(ad.icon?.drawable)
            visibility = if (ad.icon?.drawable == null) View.GONE else View.VISIBLE
        }
        val media = MediaView(context)
        val action = Button(context).apply {
            this.text = ad.callToAction
            isAllCaps = false
            setTextColor(accent)
            setBackgroundColor(Color.TRANSPARENT)
            visibility = if (ad.callToAction.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        val title = LinearLayout(context).apply {
            addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) })
            addView(headline, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(background)
            addView(label("Ad", 12f, faint, 1))
            addView(title, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
            addView(media, LinearLayout.LayoutParams(MATCH_PARENT, dp(160)).apply { topMargin = dp(8) })
            addView(body, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
            addView(action, LinearLayout.LayoutParams(WRAP_CONTENT, dp(48)))
        }
        return NativeAdView(context).apply {
            addView(column)
            headlineView = headline
            bodyView = body
            iconView = icon
            callToActionView = action
            registerNativeAd(ad, media)
        }
    }

    override suspend fun showRewarded(activity: Activity): Boolean {
        if (!ready.value) return false
        val ad = loadRewarded() ?: return false
        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                var earned = false
                ad.adEventCallback = object : RewardedAdEventCallback {
                    override fun onAdDismissedFullScreenContent() {
                        if (continuation.isActive) continuation.resume(earned)
                    }

                    override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                        if (continuation.isActive) continuation.resume(false)
                    }
                }
                ad.show(activity) { earned = true }
            }
        }
    }

    private suspend fun loadRewarded(): RewardedAd? = suspendCancellableCoroutine { continuation ->
        RewardedAd.load(AdRequest.Builder(units.rewarded).build(), object : AdLoadCallback<RewardedAd> {
            override fun onAdLoaded(ad: RewardedAd) {
                if (continuation.isActive) continuation.resume(ad)
            }

            override fun onAdFailedToLoad(adError: LoadAdError) {
                if (continuation.isActive) continuation.resume(null)
            }
        })
    }
}
