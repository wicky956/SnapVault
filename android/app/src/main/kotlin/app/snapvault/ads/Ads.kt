package app.snapvault.ads

import android.app.Activity
import androidx.compose.runtime.Composable

/** Ads for the free version. They appear only in the library and the search results, never on a screenshot. No text or type goes to the ad network. */
interface Ads {
    /** Asks for consent where the law needs it and gets ready. Does nothing the second time. */
    fun prepare(activity: Activity)

    /** One ad between the panels of a page. It takes no space until an ad has loaded. */
    @Composable
    fun Panel()

    /** Shows a video ad. True when the person watched enough of it to earn the reward. */
    suspend fun showRewarded(activity: Activity): Boolean

    /** True where the person may change the consent later. */
    val hasPrivacyChoices: Boolean
    fun showPrivacyChoices(activity: Activity)
}
