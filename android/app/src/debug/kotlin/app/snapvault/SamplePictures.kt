package app.snapvault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.net.toUri
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Draws screenshots of invented apps, so that every type can be tried without collecting real ones. */
object SamplePictures {
    private const val WIDTH = 720
    private const val HEIGHT = 1440

    private class Line(val text: String, val size: Float = 34f, val color: Int = Color.BLACK, val bold: Boolean = false, val right: String? = null, val button: Int? = null, val bubble: Boolean = false)
    private class Sample(val name: String, val top: Int, val icon: String, val page: Int, val lines: List<Line>)

    private const val GREY = 0xFF5F6B66.toInt()

    private fun samples(today: LocalDate): List<Sample> {
        fun day(date: LocalDate) = date.format(DateTimeFormatter.ofPattern("EEE d MMMM", Locale.ENGLISH))
        return listOf(
            Sample("event", 0xFF6B3FD4.toInt(), "♫", Color.WHITE, listOf(
                Line("Open Air", 72f, bold = true), Line(day(today.plusDays(5)), 44f, 0xFF6B3FD4.toInt(), true), Line("7:30 PM", 40f), Line("River Park", 40f), Line("Three bands, food trucks and a sunset.", 30f, GREY),
                Line("Get tickets", 38f, Color.WHITE, true, button = 0xFF6B3FD4.toInt()),
            )),
            Sample("place", 0xFF9ED8BE.toInt(), "⚲", Color.WHITE, listOf(
                Line("Nori House", 60f, bold = true), Line("Ramen restaurant", 36f, GREY), Line("12 Mill Street, Brooklyn", 38f), Line("Open until 10 PM", 36f, 0xFF0B7A4B.toInt()),
                Line("Directions", 38f, Color.WHITE, true, button = 0xFF0B7A4B.toInt()),
            )),
            Sample("product", 0xFFF3EFE4.toInt(), "☂", Color.WHITE, listOf(
                Line("Arc floor lamp", 54f, bold = true), Line("$89.00", 58f, 0xFFB3261E.toInt(), true), Line("Sold by Halden Home", 34f, GREY), Line("In stock. Free shipping", 34f, GREY),
                Line("Add to cart", 38f, Color.WHITE, true, button = 0xFF1F1F1F.toInt()),
            )),
            Sample("flight", 0xFF0B4F8A.toInt(), "✈", 0xFFF2F8FD.toInt(), listOf(
                Line("Boarding pass", 38f, GREY), Line("AMS → LIS", 84f, 0xFF0B4F8A.toInt(), true), Line("Flight TP 671", 36f), Line(day(today.plusDays(9)), 44f, bold = true), Line("Departs 9:40 AM", 40f), Line("Gate B12", 40f), Line("Seat 14C", 40f),
            )),
            Sample("task", 0xFF2F6F5B.toInt(), "S", 0xFFE8F1EC.toInt(), listOf(
                Line("From Sam", 38f, GREY), Line("Can you send the lease by tomorrow?", 38f, bubble = true), Line("The landlord is waiting for it.", 38f, bubble = true),
            )),
            Sample("receipt", 0xFFDFE3E0.toInt(), "≡", Color.WHITE, listOf(
                Line("Greenleaf Market", 52f, bold = true), Line("Receipt", 36f, GREY), Line(today.minusDays(3).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)), 34f, GREY),
                Line("Oat milk", right = "$4.20"), Line("Tomatoes", right = "$3.60"), Line("Coffee beans", right = "$14.90"), Line("Olive oil", right = "$16.30"), Line("Subtotal", right = "$39.00"), Line("Tax", right = "$3.10"),
                Line("Total", 46f, bold = true, right = "$42.10"),
            )),
            Sample("museum", 0xFFE0567B.toInt(), "◐", Color.WHITE, listOf(
                Line("Night at the Museum", 54f, bold = true), Line(day(today.plusDays(12)), 42f, 0xFFB0305A.toInt(), true), Line("8 PM to 11 PM", 38f), Line("Venue: Harbour Gallery", 38f), Line("Tickets from $18", 34f, GREY),
            )),
            Sample("recipe", 0xFFFFE3A3.toInt(), "◎", Color.WHITE, listOf(
                Line("Lemon pasta for two", 54f, bold = true), Line("200 g spaghetti", 36f), Line("1 lemon, 40 g butter", 36f), Line("Black pepper and parmesan", 36f), Line("www.example.com/lemon-pasta", 32f, 0xFF0B4F8A.toInt()),
            )),
        )
    }

    fun make(context: Context, today: LocalDate): List<Uri> {
        val folder = File(context.cacheDir, "samples").apply { mkdirs() }
        return samples(today).map { sample ->
            File(folder, "${sample.name}.png").also { file -> file.outputStream().use { draw(sample).compress(Bitmap.CompressFormat.PNG, 100, it) } }.toUri()
        }
    }

    /** The text in each picture, for tests on a computer, where the phone's text reading does not work. */
    fun words(today: LocalDate): Map<String, String> =
        samples(today).associate { sample -> sample.name to sample.lines.joinToString("\n", "9:41\n") { listOfNotNull(it.text, it.right).joinToString(" ") } }

    private fun draw(sample: Sample): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(sample.page)
        paint.color = sample.top
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), 420f, paint)
        paint.color = if (Color.luminance(sample.top) > 0.5f) 0xFF10231B.toInt() else Color.WHITE
        paint.textSize = 26f
        canvas.drawText("9:41", 36f, 48f, paint)
        paint.textSize = 210f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(sample.icon, WIDTH / 2f, 310f, paint)
        var y = 500f
        sample.lines.forEach { line ->
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = line.size
            paint.typeface = if (line.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            if (line.button != null) {
                y += 30
                paint.color = line.button
                canvas.drawRoundRect(RectF(48f, y - 20, WIDTH - 48f, y + 76), 48f, 48f, paint)
                paint.textAlign = Paint.Align.CENTER
                paint.color = line.color
                canvas.drawText(line.text, WIDTH / 2f, y + 42, paint)
                return@forEach
            }
            if (line.bubble) {
                paint.color = Color.WHITE
                canvas.drawRoundRect(RectF(36f, y - 14, 60f + paint.measureText(line.text) + 24, y + 74), 32f, 32f, paint)
                paint.color = line.color
                canvas.drawText(line.text, 60f, y + 44, paint)
                y += 110
                return@forEach
            }
            paint.color = line.color
            canvas.drawText(line.text, 48f, y + line.size, paint)
            line.right?.let {
                paint.textAlign = Paint.Align.RIGHT
                canvas.drawText(it, WIDTH - 48f, y + line.size, paint)
            }
            y += line.size + 34
        }
        return bitmap
    }
}
