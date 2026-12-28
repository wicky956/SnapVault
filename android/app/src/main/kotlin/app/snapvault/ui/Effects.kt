package app.snapvault.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Springs up from nothing after [wait] milliseconds. */
@Composable
fun Modifier.pop(wait: Int = 0): Modifier {
    var seen by rememberSaveable { mutableStateOf(false) }
    val scale = remember { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(Unit) {
        delay(wait.toLong())
        scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
        seen = true
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value; alpha = (scale.value * 2).coerceIn(0f, 1f) }
}

/** Light runs over the button twice, to show where to go next. */
@Composable
fun Modifier.shine(on: Boolean): Modifier {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        repeat(2) {
            delay(900)
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    return drawWithContent {
        drawContent()
        if (sweep.value > 0f && sweep.value < 1f) {
            val band = 90.dp.toPx()
            val x = -band + (size.width + 2 * band) * sweep.value
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.38f), Color.Transparent), Offset(x - band / 2, 0f), Offset(x + band / 2, size.height / 2),
                ),
            )
        }
    }
}

/** Small sparks fly from the edge when [on] turns true. */
@Composable
fun Modifier.burst(on: Boolean): Modifier {
    val time = remember { Animatable(0f) }
    LaunchedEffect(on) { if (on) time.animateTo(1f, tween(700, 60, LinearEasing)) }
    return drawWithContent {
        drawContent()
        val t = time.value
        if (t <= 0f || t >= 1f) return@drawWithContent
        val out = 1 - (1 - t) * (1 - t)
        repeat(18) { i ->
            val angle = 2 * PI * i / 18
            val edge = Offset(center.x + cos(angle).toFloat() * size.width / 2, center.y + sin(angle).toFloat() * size.height / 2)
            val far = (if (i % 2 == 0) 30 else 18).dp.toPx() * out
            val spot = edge + Offset(cos(angle).toFloat() * far * 0.7f, sin(angle).toFloat() * far)
            drawCircle(PartyColors[i % PartyColors.size], (if (i % 2 == 0) 5 else 3.5f).toFloat().dp.toPx() * (1 - t * 0.6f), spot, alpha = ((1 - t) * 2).coerceAtMost(1f))
        }
    }
}

/** A check or a cross that is drawn as if by hand. */
@Composable
fun Mark(right: Boolean, color: Color, modifier: Modifier = Modifier, wait: Int = 0) {
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(360, wait, FastOutSlowInEasing)) }
    val measure = remember { PathMeasure() }
    Canvas(modifier) {
        val s = size.minDimension
        val strokes = if (right) {
            listOf(Path().apply { moveTo(s * 0.22f, s * 0.53f); lineTo(s * 0.42f, s * 0.72f); lineTo(s * 0.79f, s * 0.3f) })
        } else {
            listOf(
                Path().apply { moveTo(s * 0.28f, s * 0.28f); lineTo(s * 0.72f, s * 0.72f) },
                Path().apply { moveTo(s * 0.72f, s * 0.28f); lineTo(s * 0.28f, s * 0.72f) },
            )
        }
        strokes.forEachIndexed { i, stroke ->
            val part = (drawn.value * strokes.size - i).coerceIn(0f, 1f)
            if (part == 0f) return@forEachIndexed
            measure.setPath(stroke, false)
            val visible = Path().also { measure.getSegment(0f, measure.length * part, it) }
            drawPath(visible, color, style = Stroke(s * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** A short jump, for a number that has just changed. */
@Composable
fun Modifier.jump(): Modifier {
    val size = remember { Animatable(1.35f) }
    LaunchedEffect(Unit) { size.animateTo(1f, spring(Spring.DampingRatioMediumBouncy)) }
    return graphicsLayer { scaleX = size.value; scaleY = size.value }
}
