package org.example.bbottd_trainer.hookers

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

// The goblin looks the same in both themes, like the water.
private val Skin = Color(0xFF7CB342)
private val SkinShade = Color(0xFF558B2F)
private val Tunic = Color(0xFF6D4C41)
private val Belt = Color(0xFF3E2723)
private val Rock = Color(0xFF78909C)
private val RodWood = Color(0xFF8D6E63)
private val FishingLine = Color(0xCCECEFF1)
private val Bobber = Color(0xFFE53935)
private val BobberTop = Color(0xFFFAFAFA)
private val EyeWhite = Color(0xFFFFEB3B)
private val Dark = Color(0xFF212121)
private val Tooth = Color(0xFFFFFDE7)

/** The drawing is laid out on a grid this many units wide; it is 1.5 times as tall. */
private const val GRID_WIDTH = 100f

/**
 * A goblin sitting on a rock, fishing, facing left toward the water. Purely decorative, with a
 * gentle idle animation: it breathes (bobs), the rod sways, and it blinks now and then.
 *
 * Give it a 2:3 (width:height) size. The rod reaches about 40% of its width past its left edge,
 * so placed right of the playfield, the line and bobber hang over the water.
 */
@Composable
internal fun FishingGoblin(modifier: Modifier = Modifier) {
    val idle = rememberInfiniteTransition(label = "goblin idle")
    val breath by idle.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath",
    )
    val sway by idle.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "rod sway",
    )
    // Eyes open (1) most of the time, with a quick blink near the end of each cycle.
    val eyeOpen by idle.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 4200
                1f at 3900
                0.1f at 4000
                1f at 4100
            },
        ),
        label = "blink",
    )

    Canvas(modifier.semantics { contentDescription = "A goblin fishing" }) {
        val unit = size.width / GRID_WIDTH
        drawGoblin(unit, breath, sway, eyeOpen)
    }
}

private fun DrawScope.drawGoblin(unit: Float, breath: Float, sway: Float, eyeOpen: Float) {
    fun at(x: Float, y: Float) = Offset(x * unit, y * unit)
    fun sized(width: Float, height: Float) = Size(width * unit, height * unit)

    // The rock stays put; everything else rises and falls with the breath.
    drawOval(Rock, topLeft = at(18f, 128f), size = sized(72f, 22f))
    translate(top = -breath * 2f * unit) {
        // Legs and body.
        drawOval(SkinShade, topLeft = at(26f, 118f), size = sized(24f, 11f))
        drawOval(SkinShade, topLeft = at(54f, 119f), size = sized(24f, 11f))
        drawRoundRect(Tunic, topLeft = at(38f, 82f), size = sized(36f, 40f), cornerRadius = CornerRadius(14f * unit))
        drawRect(Belt, topLeft = at(38f, 106f), size = sized(36f, 4f))

        // The head bobs a little more than the body.
        translate(top = -breath * unit) {
            drawHead(::at, unit, eyeOpen)
        }

        // The rod sways around the hands; the line hangs from its tip over the water.
        val hands = at(34f, 98f)
        rotate(degrees = sway * 4f, pivot = hands) {
            val tip = at(-40f, 12f)
            drawLine(RodWood, start = at(40f, 106f), end = tip, strokeWidth = 2.5f * unit, cap = StrokeCap.Round)
            val bobber = at(-40f + sway * 3f, 78f)
            drawLine(FishingLine, start = tip, end = bobber, strokeWidth = 0.7f * unit)
            drawCircle(Bobber, radius = 3.5f * unit, center = bobber)
            drawCircle(BobberTop, radius = 1.6f * unit, center = bobber - at(0f, 1.6f))
        }

        // The arm and hand go over the rod.
        drawLine(Skin, start = at(50f, 90f), end = hands, strokeWidth = 7f * unit, cap = StrokeCap.Round)
        drawCircle(Skin, radius = 4.5f * unit, center = hands)
    }
}

private fun DrawScope.drawHead(at: (Float, Float) -> Offset, unit: Float, eyeOpen: Float) {
    fun triangle(a: Offset, b: Offset, c: Offset) = Path().apply {
        moveTo(a.x, a.y)
        lineTo(b.x, b.y)
        lineTo(c.x, c.y)
        close()
    }

    // Big pointed ears, then the head over them.
    drawPath(triangle(at(42f, 56f), at(14f, 42f), at(42f, 68f)), SkinShade)
    drawPath(triangle(at(68f, 54f), at(94f, 40f), at(68f, 68f)), SkinShade)
    drawCircle(Skin, radius = 19f * unit, center = at(56f, 62f))

    // A long nose pointing toward the water.
    drawPath(triangle(at(42f, 60f), at(24f, 71f), at(44f, 70f)), SkinShade)

    // Eyes looking left; they squash shut to blink.
    for (centre in listOf(at(46f, 55f), at(60f, 55f))) {
        val radius = 5f * unit
        drawOval(
            EyeWhite,
            topLeft = Offset(centre.x - radius, centre.y - radius * eyeOpen),
            size = Size(radius * 2, radius * 2 * eyeOpen),
        )
        if (eyeOpen > 0.5f) drawCircle(Dark, radius = 2.2f * unit, center = centre - Offset(1.8f * unit, 0f))
    }

    // A crooked grin with one tooth.
    drawLine(Dark, start = at(44f, 76f), end = at(58f, 74f), strokeWidth = 1.5f * unit, cap = StrokeCap.Round)
    drawPath(triangle(at(48f, 75.4f), at(52f, 74.8f), at(50.5f, 79f)), Tooth)
}
