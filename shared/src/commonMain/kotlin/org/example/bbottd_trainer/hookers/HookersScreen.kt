package org.example.bbottd_trainer.hookers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private val ContentMaxWidth = 720.dp
private val PlayfieldWidth = 140.dp
private val PlayfieldHeight = 480.dp
private val PlayfieldShape = RoundedCornerShape(12.dp)
private val HoldButtonHeight = 120.dp
private val HoldButtonShape = RoundedCornerShape(16.dp)
private val GoblinWidth = 130.dp
private val GoblinMinScreenWidth = 500.dp

// The water, the zone and the fish look the same in both themes.
private val WaterTop = Color(0xFF4FC3F7)
private val WaterBottom = Color(0xFF01579B)
private val ZoneFill = Color(0x40FFFFFF)
private val ZoneEdge = Color(0xCCFFFFFF)
private val ZoneEdgeOnFish = Color(0xFF76FF03)
private val FishBody = Color(0xFFFF8F00)
private val FishEye = Color(0xFF212121)

/**
 * The Hookers screen: the water with the fish and the catch zone, the catch progress, the time
 * left, and a large "hold to move up" control. [onBack] returns to the editor.
 *
 * Renders [state] and reports input through [onAction]; the rules are in [HookersGame]. While a
 * round is played, a frame loop sends [HookersAction.Frame] with the real time between frames.
 * Space and the Up arrow work like the hold control. Whatever is held is released when the
 * pointer is cancelled, the window loses focus, or the screen is left, so the zone never keeps
 * rising on its own.
 */
@Composable
fun HookersScreen(
    state: HookersUiState,
    onAction: (HookersAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val game = state.game
    val currentOnAction by rememberUpdatedState(onAction)
    val playing = game.phase == HookersPhase.PLAYING

    GameLoop(playing = playing, onFrame = { currentOnAction(HookersAction.Frame(it)) })
    ReleaseWhenFocusIsLost(onRelease = { currentOnAction(HookersAction.ReleaseUp) })

    val focusRequester = remember { FocusRequester() }
    // The Start and Play again buttons leave the screen when pressed, taking the focus with them;
    // taking it back here keeps the keys working.
    LaunchedEffect(game.phase) { focusRequester.requestFocus() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                // Only while playing, so Space still presses a focused button otherwise.
                if (!playing || (event.key != Key.Spacebar && event.key != Key.DirectionUp)) {
                    return@onPreviewKeyEvent false
                }
                when (event.type) {
                    KeyEventType.KeyDown -> currentOnAction(HookersAction.PressUp)
                    KeyEventType.KeyUp -> currentOnAction(HookersAction.ReleaseUp)
                }
                true
            }
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(game, onAction, onBack)
            Text(
                text = instructionText(game),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // At most the playfield's height, less on a short window.
            BoxWithConstraints(modifier = Modifier.weight(1f, fill = false).height(PlayfieldHeight)) {
                // The goblin only shows when there is room for it and the round info.
                val showGoblin = maxWidth >= GoblinMinScreenWidth
                Row(modifier = Modifier.fillMaxSize()) {
                    Playfield(game, Modifier.width(PlayfieldWidth).fillMaxHeight())
                    // Drawn after the playfield, so its rod and line hang over the water.
                    if (showGoblin) {
                        FishingGoblin(Modifier.padding(top = 8.dp).width(GoblinWidth).height(GoblinWidth * 1.5f))
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RoundInfo(game)
                        Spacer(Modifier.weight(1f))
                        HoldButton(
                            enabled = playing,
                            held = state.holdingUp,
                            onPress = { currentOnAction(HookersAction.PressUp) },
                            onRelease = { currentOnAction(HookersAction.ReleaseUp) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(game: HookersGame, onAction: (HookersAction) -> Unit, onBack: () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack) { Text("Back to editor") }
            when (game.phase) {
                HookersPhase.READY -> Button(onClick = { onAction(HookersAction.Start) }) { Text("Start") }
                HookersPhase.PLAYING -> {}
                HookersPhase.CAUGHT, HookersPhase.ESCAPED ->
                    Button(onClick = { onAction(HookersAction.Start) }) { Text("Play again") }
            }
        }
        Text("Hookers", style = MaterialTheme.typography.headlineSmall)
    }
}

/** The status line, the catch progress and the time left. */
@Composable
private fun RoundInfo(game: HookersGame) {
    Text(
        text = statusText(game),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Text(progressText(game), style = MaterialTheme.typography.bodyLarge)
    LinearProgressIndicator(
        progress = { game.progressFraction.toFloat() },
        modifier = Modifier.fillMaxWidth().height(10.dp),
    )
    Text(timeLeftText(game), style = MaterialTheme.typography.bodyLarge)
}

/**
 * The water with the catch zone and the fish. Positions are fractions of the playfield height, so
 * they are scaled to this box's height here.
 */
@Composable
private fun Playfield(game: HookersGame, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier = modifier
            .clip(PlayfieldShape)
            .background(Brush.verticalGradient(listOf(WaterTop, WaterBottom)))
            .clearAndSetSemantics {
                contentDescription =
                    if (game.isFishInZone) "The fish is inside the catch zone" else "The fish is outside the catch zone"
            },
    ) {
        val height = maxHeight
        Box(
            modifier = Modifier
                .offset(y = height * game.zoneTop.toFloat())
                .fillMaxWidth()
                .height(height * game.config.zoneHeight.toFloat())
                .padding(horizontal = 4.dp)
                .background(ZoneFill, PlayfieldShape)
                .border(3.dp, if (game.isFishInZone) ZoneEdgeOnFish else ZoneEdge, PlayfieldShape),
        )
        FishShape(
            Modifier
                .offset(y = height * game.fish.top.toFloat())
                .fillMaxWidth()
                .height(height * game.config.fishHeight.toFloat()),
        )
    }
}

/** A simple side-on fish: a body, a tail and an eye, centred in its box. */
@Composable
private fun FishShape(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val bodyHeight = size.height * 0.8f
        val bodyWidth = bodyHeight * 1.8f
        val centre = Offset(size.width / 2, size.height / 2)
        val bodyLeft = centre.x - bodyWidth / 2
        drawOval(
            color = FishBody,
            topLeft = Offset(bodyLeft, centre.y - bodyHeight / 2),
            size = Size(bodyWidth, bodyHeight),
        )
        val tail = Path().apply {
            moveTo(bodyLeft + bodyWidth * 0.1f, centre.y)
            lineTo(bodyLeft - bodyHeight * 0.6f, centre.y - bodyHeight / 2)
            lineTo(bodyLeft - bodyHeight * 0.6f, centre.y + bodyHeight / 2)
            close()
        }
        drawPath(tail, FishBody)
        drawCircle(
            color = FishEye,
            radius = bodyHeight * 0.1f,
            center = Offset(bodyLeft + bodyWidth * 0.75f, centre.y - bodyHeight * 0.12f),
        )
    }
}

/**
 * The large "hold to move up" control, for mouse and touch. Pressing it holds the control; letting
 * go, or the pointer being cancelled, releases it.
 */
@Composable
private fun HoldButton(enabled: Boolean, held: Boolean, onPress: () -> Unit, onRelease: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background = when {
        !enabled -> colors.surfaceVariant
        held -> colors.primary
        else -> colors.primaryContainer
    }
    val content = when {
        !enabled -> colors.onSurfaceVariant
        held -> colors.onPrimary
        else -> colors.onPrimaryContainer
    }
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnRelease by rememberUpdatedState(onRelease)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(HoldButtonHeight)
            .clip(HoldButtonShape)
            .background(background)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown()
                    currentOnPress()
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        // Also when the gesture is cancelled or the control leaves the screen.
                        currentOnRelease()
                    }
                }
            }
            .semantics { contentDescription = "Hold to move the zone up" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Hold to move up",
            color = content,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * While [playing], calls [onFrame] once per drawn frame with the seconds since the previous one.
 * The game shortens long frames itself, so a paused or hidden window does not make things jump.
 */
@Composable
private fun GameLoop(playing: Boolean, onFrame: (Double) -> Unit) {
    val currentOnFrame by rememberUpdatedState(onFrame)
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                currentOnFrame((now - last) / 1_000_000_000.0)
                last = now
            }
        }
    }
}

/**
 * Calls [onRelease] when the window loses focus (a key up or pointer up would then be missed) and
 * when the screen is left.
 */
@Composable
private fun ReleaseWhenFocusIsLost(onRelease: () -> Unit) {
    val currentOnRelease by rememberUpdatedState(onRelease)
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(windowInfo) {
        snapshotFlow { windowInfo.isWindowFocused }.collect { focused ->
            if (!focused) currentOnRelease()
        }
    }
    DisposableEffect(Unit) {
        onDispose { currentOnRelease() }
    }
}
