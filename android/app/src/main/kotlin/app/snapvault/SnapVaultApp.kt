package app.snapvault

import android.app.Application
import androidx.room.Room
import app.snapvault.ads.AdUnits
import app.snapvault.ads.Ads
import app.snapvault.ads.GoogleAds
import app.snapvault.data.PhonePictures
import app.snapvault.data.PhoneTextReader
import app.snapvault.data.PlayIntegrity
import app.snapvault.data.ServerServices
import app.snapvault.data.VaultDatabase
import app.snapvault.data.VaultRepository
import app.snapvault.data.deviceId
import app.snapvault.ui.AppParts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class SnapVaultApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** The debug build swaps some parts for stand-ins, so that testers can use every feature. */
    private val build by lazy { BuildParts(this, scope) }
    private val ads: Ads? by lazy {
        val units = AdUnits(BuildConfig.ADMOB_APP_ID, BuildConfig.NATIVE_AD_UNIT, BuildConfig.REWARDED_AD_UNIT)
        if (units.native.isEmpty() || units.rewarded.isEmpty()) null else GoogleAds(this, units, scope)
    }

    val store by lazy { build.store }
    val repository by lazy {
        val server = ServerServices(
            BuildConfig.SERVER_URL,
            deviceId(this),
            purchaseToken = { store.pro.value?.purchaseToken },
            integrityToken = PlayIntegrity(this, BuildConfig.CLOUD_PROJECT_NUMBER)::token,
        )
        VaultRepository(
            db = Room.databaseBuilder(this, VaultDatabase::class.java, "vault.db").build(),
            pictures = PhonePictures(this),
            reader = PhoneTextReader(this),
            services = build.services(server),
            isPro = { store.pro.value != null },
            clock = build.clock,
        )
    }

    fun parts(onTimeChanged: () -> Unit) = AppParts(
        store,
        ads,
        hasAi = build.hasAi,
        privacyUrl = BuildConfig.SERVER_URL.let { if (it.isEmpty()) "" else "$it/privacy" },
        testPanel = { build.TestPanel(repository, onTimeChanged) },
    )
}
