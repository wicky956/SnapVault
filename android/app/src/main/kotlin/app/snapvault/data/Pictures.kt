package app.snapvault.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toFile
import androidx.core.net.toUri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How much of the photo library the person lets the app see. */
enum class Access { ALL, CHOSEN, NONE }

data class Found(val uri: String, val mediaId: Long?, val takenAt: Instant)

/** The pictures on the phone. */
interface Pictures {
    fun access(): Access

    /** Screenshots in the phone's photo library, newest first. */
    suspend fun screenshots(): List<Found>

    /** Copies a picture that was shared or picked, because the app may read it only once. Null when it can't be read. */
    suspend fun keep(source: Uri): Found?

    /** Null when the picture is gone. */
    suspend fun fingerprint(uri: String): String?
    fun deleteCopy(uri: String)
    fun deleteAllCopies()
}

class PhonePictures(private val context: Context) : Pictures {
    private val copies = File(context.filesDir, "pictures")

    override fun access(): Access = when {
        Build.VERSION.SDK_INT < 33 -> if (allowed(Manifest.permission.READ_EXTERNAL_STORAGE)) Access.ALL else Access.NONE
        allowed(Manifest.permission.READ_MEDIA_IMAGES) -> Access.ALL
        Build.VERSION.SDK_INT >= 34 && allowed(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> Access.CHOSEN
        else -> Access.NONE
    }

    private fun allowed(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    override suspend fun screenshots(): List<Found> = withContext(Dispatchers.IO) {
        val access = access()
        if (access == Access.NONE) return@withContext emptyList()
        // Of the whole library only the screenshots folder is read. With chosen pictures, the person made the choice already.
        val where = if (access == Access.ALL) {
            "(${MediaStore.Images.Media.RELATIVE_PATH} LIKE '%Screenshots%' OR ${MediaStore.Images.Media.BUCKET_DISPLAY_NAME} = 'Screenshots') AND "
        } else {
            ""
        } + "${MediaStore.Images.Media.IS_PENDING} = 0"
        val columns = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_TAKEN, MediaStore.Images.Media.DATE_ADDED)
        context.contentResolver.query(COLLECTION, columns, where, null, "${MediaStore.Images.Media.DATE_ADDED} DESC").use { rows ->
            buildList {
                while (rows?.moveToNext() == true) {
                    val id = rows.getLong(0)
                    val taken = rows.getLong(1).takeIf { it > 0 } ?: (rows.getLong(2) * 1000)
                    add(Found(ContentUris.withAppendedId(COLLECTION, id).toString(), id, Instant.ofEpochMilli(taken)))
                }
            }
        }
    }

    override suspend fun keep(source: Uri): Found? = withContext(Dispatchers.IO) {
        val copy = File(copies.apply { mkdirs() }, "${UUID.randomUUID()}.img")
        try {
            val input = context.contentResolver.openInputStream(source) ?: return@withContext null
            input.use { from -> copy.outputStream().use { from.copyTo(it) } }
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(copy.path, size)
            if (size.outWidth <= 0) throw IOException("Not a picture")
            Found(copy.toUri().toString(), null, Instant.now())
        } catch (_: IOException) {
            copy.delete()
            null
        } catch (_: SecurityException) {
            copy.delete()
            null
        }
    }

    override suspend fun fingerprint(uri: String): String? = withContext(Dispatchers.IO) {
        read(context, uri) { input ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    override fun deleteCopy(uri: String) {
        if (uri.startsWith("file:")) uri.toUri().toFile().delete()
    }

    override fun deleteAllCopies() {
        copies.deleteRecursively()
    }

    companion object {
        val COLLECTION: Uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        private fun <T> read(context: Context, uri: String, use: (InputStream) -> T): T? =
            try {
                context.contentResolver.openInputStream(uri.toUri())?.use(use)
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }

        /** The picture at about the wanted [width], or null when it was deleted from the phone. */
        suspend fun load(context: Context, uri: String, width: Int): Bitmap? = withContext(Dispatchers.IO) {
            if (uri.startsWith("content:") && width <= 512) {
                try {
                    return@withContext context.contentResolver.loadThumbnail(uri.toUri(), Size(width, width * 2), null)
                } catch (_: IOException) {
                    // Without a small copy the whole picture is read below.
                } catch (_: SecurityException) {
                    return@withContext null
                }
            }
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            read(context, uri) { BitmapFactory.decodeStream(it, null, size) }
            if (size.outWidth <= 0) return@withContext null
            val options = BitmapFactory.Options().apply {
                inSampleSize = generateSequence(1) { it * 2 }.takeWhile { size.outWidth / it >= width }.lastOrNull() ?: 1
            }
            read(context, uri) { BitmapFactory.decodeStream(it, null, options) }
        }

        /** An address that other apps may open. */
        fun shareable(context: Context, uri: String): Uri =
            if (uri.startsWith("file:")) FileProvider.getUriForFile(context, "${context.packageName}.files", uri.toUri().toFile()) else uri.toUri()
    }
}
