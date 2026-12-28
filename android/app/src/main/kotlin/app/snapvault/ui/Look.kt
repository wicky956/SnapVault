package app.snapvault.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.snapvault.R
import app.snapvault.core.Field
import app.snapvault.core.ShotKind
import app.snapvault.core.text
import app.snapvault.data.PhonePictures
import app.snapvault.data.Shot
import java.time.LocalDate

val Ink = Color(0xFF10231B)
val Sun = Color(0xFFFFD84D)
val Pink = Color(0xFFFFC4DA)

// Each type has one color and one icon, the same on every screen.

val ShotKind.icon: Int
    @DrawableRes get() = when (this) {
        ShotKind.PLACE -> R.drawable.ic_place
        ShotKind.PRODUCT -> R.drawable.ic_product
        ShotKind.EVENT -> R.drawable.ic_event
        ShotKind.FLIGHT -> R.drawable.ic_flight
        ShotKind.TASK -> R.drawable.ic_task
        ShotKind.RECEIPT -> R.drawable.ic_receipt
        ShotKind.OTHER -> R.drawable.ic_other
    }

val ShotKind.bright: Color
    get() = when (this) {
        ShotKind.PLACE -> Color(0xFF4CD39B)
        ShotKind.PRODUCT -> Color(0xFFFF9CC2)
        ShotKind.EVENT -> Color(0xFFB79CFF)
        ShotKind.FLIGHT -> Color(0xFF6CC4FF)
        ShotKind.TASK -> Color(0xFFFFCB45)
        ShotKind.RECEIPT -> Color(0xFFFF9D66)
        ShotKind.OTHER -> Color(0xFFB9C4BD)
    }

/** A light wash for backgrounds. */
val ShotKind.wash @Composable get() = bright.copy(alpha = if (isSystemInDarkTheme()) 0.16f else 0.24f)

val SortedKinds = ShotKind.entries - ShotKind.OTHER
val PartyColors = SortedKinds.map { it.bright }

@Composable
fun IconTile(@DrawableRes icon: Int, color: Color, modifier: Modifier = Modifier, size: Dp = 44.dp, tint: Color = Ink) =
    Box(modifier.size(size).background(color, RoundedCornerShape(size * 0.32f)), Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(size * 0.58f), tint = tint)
    }

/** The top of a panel: icon, title and one line under it. */
@Composable
fun PanelHead(title: String, hint: String?, color: Color, @DrawableRes icon: Int) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        IconTile(icon, color)
        Column(Modifier.weight(1f)) {
            PanelTitle(title)
            if (hint != null) Hint(hint)
        }
    }

val heroColor @Composable get() = MaterialTheme.colorScheme.run { if (isSystemInDarkTheme()) primaryContainer else primary }
val onHero @Composable get() = MaterialTheme.colorScheme.run { if (isSystemInDarkTheme()) onPrimaryContainer else onPrimary }

/** The one strong block of color at the top of a page. */
@Composable
fun Hero(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Surface(
    modifier.fillMaxWidth().rise(),
    shape = RoundedCornerShape(28.dp),
    color = heroColor,
    contentColor = onHero,
) {
    Column(Modifier.padding(20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally, content)
}

/** A hero with confetti that flies out over the rest of the page. */
@Composable
fun Celebration(content: @Composable ColumnScope.() -> Unit) = Box(Modifier.zIndex(1f)) {
    Hero(content = content)
    Confetti()
}

/** A thick bar that fills up. */
@Composable
fun Bar(progress: Float, color: Color, modifier: Modifier = Modifier) {
    val shown by grow(progress.coerceIn(0f, 1f))
    val rest = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth().height(10.dp).clip(CircleShape)) {
        drawRect(rest)
        if (shown > 0) drawRoundRect(color, size = Size(maxOf(size.width * shown, size.height), size.height), cornerRadius = CornerRadius(size.height))
    }
}

/** A light goes over the picture while the text is being read. */
@Composable
fun Modifier.scanning(on: Boolean): Modifier {
    if (!on) return this
    val at by rememberInfiniteTransition(label = "scan").animateFloat(0.05f, 0.95f, infiniteRepeatable(tween(1_100, easing = LinearEasing), RepeatMode.Reverse), label = "scan")
    return drawWithContent {
        drawContent()
        val y = size.height * at
        val glow = 34.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Sun.copy(alpha = 0.55f), Color.Transparent), y - glow, y + glow), Offset(0f, y - glow), Size(size.width, 2 * glow))
        drawLine(Sun, Offset(0f, y), Offset(size.width, y), 3.dp.toPx())
    }
}

/** Crop corners inside the edge of a picture. */
fun Modifier.framed(color: Color): Modifier = drawWithContent {
    drawContent()
    drawCorners(Rect(Offset.Zero, size).deflate(10.dp.toPx()), 20.dp.toPx(), 4.dp.toPx(), color)
}

/** The last pictures shown, so that scrolling back does not read them again. */
private val shownPictures = object : LruCache<String, Bitmap>(48 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
}

/** The screenshot itself. When it was deleted from the phone, the color and icon of its type take its place. */
@Composable
fun ShotImage(shot: Shot, modifier: Modifier = Modifier, width: Int = 400, scale: ContentScale = ContentScale.Crop) {
    val context = LocalContext.current
    val key = "${shot.uri}@$width"
    var picture by remember(key) { mutableStateOf(shownPictures[key]) }
    LaunchedEffect(key) {
        if (picture == null) picture = PhonePictures.load(context, shot.uri, width)?.also { shownPictures.put(key, it) }
    }
    Box(modifier.background(shot.kind.wash), Alignment.Center) {
        val loaded = picture
        if (loaded == null) {
            Icon(painterResource(shot.kind.icon), contentDescription = null, Modifier.size(40.dp), tint = shot.kind.bright)
        } else {
            Image(loaded.asImageBitmap(), contentDescription = "Screenshot: ${shot.title}", Modifier.fillMaxSize(), Alignment.TopCenter, scale)
        }
    }
}

/** The most useful detail in a few words: "Event, Sat 14 June" or "Product, $89". */
@Composable
fun Shot.line(today: LocalDate): String {
    val more = when (kind) {
        ShotKind.EVENT, ShotKind.FLIGHT, ShotKind.TASK -> date?.let { dayName(it, today) }
        ShotKind.PRODUCT -> details.text(Field.PRICE)
        ShotKind.RECEIPT -> details.text(Field.TOTAL)
        ShotKind.PLACE -> details.text(Field.ADDRESS)
        ShotKind.OTHER -> null
    }
    return listOfNotNull(kind.label, more).joinToString(", ")
}

fun dayName(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "today"
    today.plusDays(1) -> "tomorrow"
    else -> date.short(today)
}

/** A number in a round badge that jumps when it changes. */
@Composable
fun CountBadge(count: Int, color: Color, modifier: Modifier = Modifier) {
    key(count) {
        Box(modifier.jump().background(color, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), Alignment.Center) {
            Text("$count", color = Ink, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    }
}
