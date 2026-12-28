package app.snapvault.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.snapvault.core.ShotKind
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Snip is SnapVault's helper: a little screenshot that lives between the corners of a crop tool. */
enum class Mood { CALM, CHEER, SORRY, THINK, SLEEP }

private val Paper = Color(0xFFFFD84D)
private val Fold = Color(0xFFF0B429)
private val Cheek = Color(0xFFFF7FA8)

/** The four corners of a crop tool around [box]. */
fun DrawScope.drawCorners(box: Rect, arm: Float, width: Float, color: Color, alpha: Float = 1f) {
    val path = Path().apply {
        moveTo(box.left, box.top + arm); lineTo(box.left, box.top); lineTo(box.left + arm, box.top)
        moveTo(box.right - arm, box.top); lineTo(box.right, box.top); lineTo(box.right, box.top + arm)
        moveTo(box.right, box.bottom - arm); lineTo(box.right, box.bottom); lineTo(box.right - arm, box.bottom)
        moveTo(box.left + arm, box.bottom); lineTo(box.left, box.bottom); lineTo(box.left, box.bottom - arm)
    }
    drawPath(path, color, alpha, Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * Draws Snip around [center], about 2 [r] wide. [lids] closes the eyes from 0 to 1, [lift] raises the body from
 * the ground, and [corners] opens the crop corners from 0, close around the body, to 1.
 */
fun DrawScope.drawSnip(center: Offset, r: Float, mood: Mood, lids: Float = 0f, lift: Float = 0f, corners: Float = 0f, cornerColor: Color = Color.Unspecified) {
    val c = center - Offset(0f, lift * r)
    val half = Size(r * 0.78f, r * 0.95f)
    val pen = Stroke(r * 0.13f, cap = StrokeCap.Round)

    // Legs reach for the ground, arms go up in a cheer.
    val ground = center.y + r * 1.3f
    listOf(-1, 1).forEach { side ->
        val hip = c + Offset(side * r * 0.32f, half.height * 0.95f)
        val foot = Offset(hip.x + side * r * 0.08f, minOf(ground, hip.y + r * 0.42f))
        drawLine(Ink, hip, foot, pen.width, StrokeCap.Round)
        drawLine(Ink, foot, foot + Offset(side * r * 0.16f, 0f), pen.width, StrokeCap.Round)
        val shoulder = c + Offset(side * half.width * 0.96f, r * 0.22f)
        val hand = shoulder + when (mood) {
            Mood.CHEER -> Offset(side * r * 0.36f, -r * 0.5f)
            Mood.THINK -> if (side == 1) Offset(-r * 0.22f, r * 0.3f) else Offset(side * r * 0.26f, r * 0.3f)
            else -> Offset(side * r * 0.26f, r * 0.32f)
        }
        drawLine(Ink, shoulder, hand, pen.width, StrokeCap.Round)
    }

    val body = Rect(c.x - half.width, c.y - half.height, c.x + half.width, c.y + half.height)
    val fold = r * 0.42f
    val round = r * 0.2f
    val sheet = Path().apply {
        moveTo(body.left + round, body.top)
        lineTo(body.right - fold, body.top)
        lineTo(body.right, body.top + fold)
        lineTo(body.right, body.bottom - round)
        quadraticTo(body.right, body.bottom, body.right - round, body.bottom)
        lineTo(body.left + round, body.bottom)
        quadraticTo(body.left, body.bottom, body.left, body.bottom - round)
        lineTo(body.left, body.top + round)
        quadraticTo(body.left, body.top, body.left + round, body.top)
        close()
    }
    drawPath(sheet, Paper)
    drawPath(sheet, Paper, style = Stroke(r * 0.06f, join = StrokeJoin.Round))
    drawPath(
        Path().apply {
            moveTo(body.right - fold, body.top); lineTo(body.right - fold + r * 0.05f, body.top + fold - r * 0.05f); lineTo(body.right, body.top + fold); close()
        },
        Fold, style = androidx.compose.ui.graphics.drawscope.Fill,
    )

    val look = when (mood) {
        Mood.THINK -> Offset(r * 0.06f, -r * 0.09f)
        Mood.SORRY -> Offset(0f, r * 0.05f)
        else -> Offset.Zero
    }
    val open = if (mood == Mood.SLEEP) 0f else 1 - lids
    listOf(-1, 1).forEach { side ->
        val eye = c + Offset(side * r * 0.3f, -r * 0.1f) + look
        if (mood == Mood.CHEER || open < 0.15f) {
            val up = mood == Mood.CHEER
            drawArc(Ink, if (up) 180f else 0f, 180f, false, eye - Offset(r * 0.14f, r * if (up) 0.07f else 0.17f), Size(r * 0.28f, r * 0.24f), style = Stroke(r * 0.1f, cap = StrokeCap.Round))
        } else {
            drawOval(Ink, eye - Offset(r * 0.12f, r * 0.17f * open), Size(r * 0.24f, r * 0.34f * open))
            drawCircle(Color.White, r * 0.05f * open, eye + Offset(r * 0.04f, -r * 0.07f))
        }
        if (mood == Mood.SORRY) {
            drawLine(Ink, eye + Offset(-side * r * 0.12f, -r * 0.33f), eye + Offset(side * r * 0.14f, -r * 0.24f), r * 0.08f, StrokeCap.Round)
        } else {
            drawCircle(Cheek, r * 0.11f, c + Offset(side * r * 0.54f, r * 0.2f), alpha = 0.7f)
        }
    }
    val mouth = c + Offset(look.x, r * 0.28f)
    val thin = Stroke(r * 0.08f, cap = StrokeCap.Round)
    when (mood) {
        Mood.CHEER -> drawArc(Ink, 0f, 180f, true, mouth - Offset(r * 0.22f, r * 0.2f), Size(r * 0.44f, r * 0.44f))
        Mood.CALM -> drawArc(Ink, 20f, 140f, false, mouth - Offset(r * 0.18f, r * 0.2f), Size(r * 0.36f, r * 0.3f), style = thin)
        Mood.SORRY -> drawArc(Ink, 200f, 140f, false, mouth - Offset(r * 0.14f, 0f), Size(r * 0.28f, r * 0.24f), style = thin)
        Mood.THINK -> drawCircle(Ink, r * 0.07f, mouth)
        Mood.SLEEP -> drawOval(Ink, mouth - Offset(r * 0.07f, r * 0.07f), Size(r * 0.14f, r * 0.18f))
    }

    if (cornerColor != Color.Unspecified) drawCorners(body.inflate(r * (0.26f + corners * 0.3f)), r * 0.36f, r * 0.13f, cornerColor)
}

/** Closes the eyes for a moment every few seconds. Between two blinks nothing is drawn, which saves battery. */
@Composable
fun blink(): State<Float> {
    val lids = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        withInfiniteAnimationFrameNanos { } // Automated tests stop endless animations here.
        while (true) {
            delay(2_800)
            lids.animateTo(0f, keyframes { durationMillis = 240; 1f at 100; 1f at 130 })
        }
    }
    return lids.asState()
}

/** Snip as a picture. The words next to it carry the meaning, so it has no description of its own. */
@Composable
fun Snip(mood: Mood, size: Dp, modifier: Modifier = Modifier, corners: Color = Color.Unspecified) {
    val lids by blink()
    val move = remember(mood) { Animatable(0f) }
    val snap = remember { Animatable(1f) }
    LaunchedEffect(Unit) { snap.animateTo(0f, tween(420, 250, FastOutSlowInEasing)) }
    LaunchedEffect(mood) {
        when (mood) {
            Mood.CHEER -> repeat(4) { move.animateTo(0f, keyframes { durationMillis = 460; 1f at 210 using FastOutSlowInEasing }) }
            Mood.SORRY -> move.animateTo(0f, keyframes { durationMillis = 700; 1f at 120; -1f at 300; 0.6f at 460 })
            else -> Unit
        }
    }
    val slow = if (mood == Mood.THINK || mood == Mood.SLEEP) {
        rememberInfiniteTransition(label = "slow").animateFloat(0f, 1f, infiniteRepeatable(tween(1_300), RepeatMode.Reverse), label = "slow")
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension * 0.3f
        val lift = if (mood == Mood.CHEER) move.value * 0.5f else 0f
        drawOval(Color.Black.copy(alpha = 0.14f), center + Offset(-r * (0.75f - lift * 0.5f), r * 1.2f), Size(r * (1.5f - lift), r * 0.24f))
        val tilt = if (mood == Mood.SORRY) Offset(move.value * r * 0.14f, 0f) else Offset(0f, slow.value * r * 0.07f)
        drawSnip(center + tilt, r, mood, lids, lift, snap.value, corners)
    }
}

/** Snip says one line. */
@Composable
fun SnipSays(text: String, mood: Mood = Mood.CALM) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Snip(mood, 84.dp)
    Surface(shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp), color = ShotKind.TASK.wash) {
        Text(text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Screenshots tumble in from the left, Snip frames them, and they land on the pile of their type. */
@Composable
fun SortingScene(modifier: Modifier = Modifier) {
    val time by rememberInfiniteTransition(label = "sorting").animateFloat(0.62f, 6.62f, infiniteRepeatable(tween(13_200, easing = LinearEasing)), label = "sorting")
    val lids by blink()
    val paper = Color.White
    Canvas(modifier.fillMaxWidth().height(230.dp)) {
        val kinds = SortedKinds
        val floor = size.height - 26.dp.toPx()
        val middle = Offset(size.width / 2, size.height * 0.36f)
        val gap = size.width / kinds.size
        fun pile(i: Int) = Offset(gap * (i + 0.5f), floor)
        val turn = time.toInt() % kinds.size
        val t = time % 1f

        kinds.forEachIndexed { i, kind ->
            val spot = pile(i)
            val wide = 34.dp.toPx()
            drawRoundRect(kind.bright, spot - Offset(wide / 2, 0f), Size(wide, 9.dp.toPx()), CornerRadius(5.dp.toPx()))
            // A pile that has just got a new sheet gives a little under it.
            val sheets = 1 + (i * 2) % 3 + if (i < turn) 1 else 0
            repeat(sheets) { n -> drawSheet(spot - Offset(0f, 12.dp.toPx() + n * 7.dp.toPx()), 24.dp.toPx(), (n * 37 + i * 23) % 11 - 5f, kind.bright, paper, flat = true) }
        }

        val kind = kinds[turn]
        val goal = pile(turn) - Offset(0f, 34.dp.toPx())
        val sheet = when {
            t < 0.35f -> { // It flies in
                val p = ease(t / 0.35f)
                val at = Offset(-30.dp.toPx() + (middle.x + 30.dp.toPx()) * p, middle.y - sin(p * PI.toFloat()) * 26.dp.toPx())
                Triple(at, (1 - p) * -50f, 54.dp.toPx())
            }
            t < 0.6f -> Triple(middle, 0f, 54.dp.toPx())
            else -> { // and drops on its pile.
                val p = ease((t - 0.6f) / 0.4f)
                val at = Offset(middle.x + (goal.x - middle.x) * p, middle.y + (goal.y - middle.y) * p * p)
                Triple(at, p * 24f * if (goal.x < middle.x) -1 else 1, (54 - 30 * p).dp.toPx())
            }
        }
        drawSheet(sheet.first, sheet.third, sheet.second, if (t < 0.42f) Color(0xFFB9C4BD) else kind.bright, paper)
        if (t in 0.3f..0.66f) {
            val close = ease(((t - 0.3f) / 0.12f).coerceIn(0f, 1f))
            val leave = ((t - 0.58f) / 0.08f).coerceIn(0f, 1f)
            val box = Rect(middle, 27.dp.toPx() * 1.25f).inflate((1 - close) * 26.dp.toPx() + 6.dp.toPx())
            drawCorners(box, 13.dp.toPx(), 4.dp.toPx(), Paper, (1 - leave) * close)
        }
        val happy = t in 0.45f..0.8f
        val hop = if (happy) sin((t - 0.45f) / 0.35f * PI.toFloat() * 2).coerceAtLeast(0f) * 0.35f else 0f
        drawSnip(Offset(middle.x + 92.dp.toPx(), middle.y + 14.dp.toPx()), 26.dp.toPx(), if (happy) Mood.CHEER else Mood.CALM, lids, hop)
    }
}

private fun ease(p: Float) = 1 - (1 - p) * (1 - p)

private fun DrawScope.drawSheet(at: Offset, width: Float, angle: Float, color: Color, paper: Color, flat: Boolean = false) {
    val size = Size(width, if (flat) width * 0.32f else width * 1.35f)
    val corner = at - Offset(size.width / 2, size.height / 2)
    rotate(angle, at) {
        drawRoundRect(paper, corner, size, CornerRadius(width * 0.14f))
        drawRoundRect(color, corner, size, CornerRadius(width * 0.14f), style = Stroke(width * 0.06f))
        if (!flat) {
            drawRoundRect(color, corner + Offset(width * 0.14f, width * 0.16f), Size(width * 0.72f, width * 0.46f), CornerRadius(width * 0.08f))
            repeat(2) { i ->
                val y = corner.y + width * (0.84f + i * 0.22f)
                drawLine(color, Offset(corner.x + width * 0.18f, y), Offset(corner.x + width * (if (i == 0) 0.82f else 0.56f), y), width * 0.08f, StrokeCap.Round, alpha = 0.6f)
            }
        }
    }
}
