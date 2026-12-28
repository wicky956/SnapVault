package app.snapvault.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

// Every animation here ends at once when the phone's setting "Remove animations" is on.

/** Lets the panels of a page come in one after another, but only the first time the page is seen. */
private class Entrance(private val seen: Boolean) {
    private var next = 0
    var settled = false

    /** Null when there is nothing to animate. */
    fun delay(): Int? = when {
        settled -> 0
        seen -> null
        else -> (next++).coerceAtMost(6) * 50
    }
}

private val LocalEntrance = staticCompositionLocalOf<Entrance?> { null }

@Composable
fun PageEntrance(content: @Composable () -> Unit) {
    var seen by rememberSaveable { mutableStateOf(false) }
    val entrance = remember { Entrance(seen) }
    LaunchedEffect(Unit) {
        delay(400)
        entrance.settled = true
        seen = true
    }
    CompositionLocalProvider(LocalEntrance provides entrance, content = content)
}

/** Rises into place when it first appears. */
@Composable
fun Modifier.rise(): Modifier {
    val entrance = LocalEntrance.current
    val wait = remember { entrance?.delay() }
    val shown = remember { Animatable(if (wait == null) 1f else 0f) }
    LaunchedEffect(Unit) { if (wait != null) shown.animateTo(1f, tween(360, wait, EaseOutCubic)) }
    return graphicsLayer {
        alpha = shown.value
        translationY = (1 - shown.value) * 28.dp.toPx()
    }
}

/** Gives a little under the finger. */
@Composable
fun Modifier.press(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Counts from zero up to [value], and later from the old value to the new one. */
@Composable
fun grow(value: Float, wait: Int = 150): State<Float> {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(value) { shown.animateTo(value, tween(1_000, wait, FastOutSlowInEasing)) }
    return shown.asState()
}

private class Piece(random: Random) {
    val angle = random.nextDouble(-PI * 0.95, -PI * 0.05)
    val speed = 0.45f + random.nextFloat() * 0.75f
    val spin = random.nextFloat() * 900 - 450
    val color = PartyColors[random.nextInt(PartyColors.size)]
    val long = random.nextBoolean()
}

/** One burst of confetti from the top of the panel it is in. It takes no space and covers nothing for long. */
@Composable
fun Confetti() {
    val time = remember { Animatable(0f) }
    val pieces = remember { Random(7).let { random -> List(70) { Piece(random) } } }
    var done by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!done) time.animateTo(1f, tween(2_200, 200, LinearEasing))
        done = true
    }
    if (done) return
    Canvas(Modifier.fillMaxWidth().height(0.dp)) {
        val t = time.value
        if (t == 0f) return@Canvas
        val reach = 330.dp.toPx()
        pieces.forEach { p ->
            val x = center.x + (cos(p.angle) * p.speed * reach * (1 - (1 - t) * (1 - t))).toFloat()
            val y = 60.dp.toPx() + (sin(p.angle) * p.speed * reach * t * 1.6).toFloat() + reach * 2.4f * t * t
            val size = Size(9.dp.toPx(), (if (p.long) 15 else 7).dp.toPx())
            rotate(p.spin * t, Offset(x, y)) {
                drawRect(p.color, Offset(x - size.width / 2, y - size.height / 2), size, alpha = ((1 - t) * 3).coerceAtMost(1f))
            }
        }
    }
}
