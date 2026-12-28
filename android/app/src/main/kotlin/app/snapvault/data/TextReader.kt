package app.snapvault.data

import android.content.Context
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Reads the text in a picture. */
fun interface TextReader {
    /** Null when the picture can't be opened. A picture without words gives an empty text. */
    suspend fun read(uri: String): String?
}

/** Reads on the phone itself, without a connection. */
class PhoneTextReader(private val context: Context) : TextReader {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override suspend fun read(uri: String): String? {
        // Wide enough for small print, and small enough to stay fast on long pictures.
        val picture = PhonePictures.load(context, uri, WIDTH) ?: return null
        return try {
            suspendCancellableCoroutine { done ->
                recognizer.process(InputImage.fromBitmap(picture, 0))
                    .addOnSuccessListener { result ->
                        // From top to bottom. Words next to each other stay on one line, as in a list of prices.
                        done.resume(inReadingOrder(result.textBlocks.flatMap { it.lines }.mapNotNull { line -> line.boundingBox?.let { Line(line.text, it.left, it.top, it.bottom) } }))
                    }
                    .addOnFailureListener { done.resumeWithException(it) }
            }
        } catch (_: MlKitException) {
            null
        }
    }

    internal data class Line(val text: String, val left: Int, val top: Int, val bottom: Int)

    internal companion object {
        const val WIDTH = 1080

        fun inReadingOrder(lines: List<Line>): String {
            val rows = mutableListOf<MutableList<Line>>()
            lines.sortedBy { it.top + it.bottom }.forEach { line ->
                val middle = (line.top + line.bottom) / 2
                val row = rows.lastOrNull()?.takeIf { row -> row.all { middle in it.top..it.bottom } }
                if (row != null) row += line else rows += mutableListOf(line)
            }
            return rows.joinToString("\n") { row -> row.sortedBy { it.left }.joinToString(" ") { it.text.trim() } }
        }
    }
}
