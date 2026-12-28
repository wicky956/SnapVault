package app.snapvault.data

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import android.util.Base64
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.tasks.Task
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.StandardIntegrityManager.PrepareIntegrityTokenRequest
import com.google.android.play.core.integrity.StandardIntegrityManager.StandardIntegrityTokenRequest
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

object Digests {
    fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    fun requestHash(body: ByteArray): String =
        Base64.encodeToString(sha256(body), Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
}

/**
 * An ID that stays the same when the app is installed again, so that reinstalling does not
 * reset the monthly limit. Android gives every app a different value, and only a hash of it is sent.
 */
@SuppressLint("HardwareIds")
fun deviceId(context: Context): String {
    val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
    return Digests.sha256("snapvault:$id".toByteArray()).joinToString("") { "%02x".format(it) }
}

/** Asks Google Play for proof that this is the real app on a genuine phone. */
class PlayIntegrity(private val context: Context, private val cloudProjectNumber: Long) {

    suspend fun token(requestHash: String): String? {
        if (cloudProjectNumber == 0L) return null
        return try {
            val provider = IntegrityManagerFactory.createStandard(context)
                .prepareIntegrityToken(PrepareIntegrityTokenRequest.builder().setCloudProjectNumber(cloudProjectNumber).build())
                .await()
            provider.request(StandardIntegrityTokenRequest.builder().setRequestHash(requestHash).build()).await().token()
        } catch (e: ApiException) {
            throw VaultException("Google Play couldn't check the app. Update Google Play, check your connection and try again.", e)
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
}
