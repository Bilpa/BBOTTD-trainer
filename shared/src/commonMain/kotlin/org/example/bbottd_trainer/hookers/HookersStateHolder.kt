package org.example.bbottd_trainer.hookers

import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Everything the Hookers screen renders.
 *
 * @property holdingUp whether the "move up" control is held (by pointer, touch or keyboard).
 */
data class HookersUiState(
    val game: HookersGame,
    val holdingUp: Boolean = false,
)

/** Explicit actions sent from the Hookers screen to [HookersStateHolder]. */
sealed interface HookersAction {
    /** Start a round, or start again after one ended ("Play again"). */
    data object Start : HookersAction

    /** The "move up" control was pressed (pointer down, touch down, or key down). */
    data object PressUp : HookersAction

    /**
     * The "move up" control was let go: pointer or key up, a cancelled pointer, lost window
     * focus, or leaving the screen. Releasing when nothing is held does nothing.
     */
    data object ReleaseUp : HookersAction

    /** A frame was drawn [elapsedSeconds] after the previous one; the round moves on by that much. */
    data class Frame(val elapsedSeconds: Double) : HookersAction
}

/**
 * Holds the Hookers screen's state and exposes it as a [StateFlow]. A plain class, like the other
 * state holders; it lives while the Hookers screen is showing, and nothing is saved.
 *
 * The rules (movement, catching, timing) are in [HookersGame]. The screen's frame loop sends a
 * [HookersAction.Frame] per frame while a round is being played; this class passes it on with
 * the held input.
 *
 * @param random moves the fish; pass a seeded [Random] for repeatable rounds.
 */
class HookersStateHolder(
    config: HookersConfig = HookersConfig(),
    private val random: Random = Random.Default,
) {
    private val mutableState = MutableStateFlow(HookersUiState(game = HookersGame.ready(config)))

    val state: StateFlow<HookersUiState> = mutableState.asStateFlow()

    fun onAction(action: HookersAction) {
        val current = state.value
        mutableState.value = when (action) {
            // A fresh round also clears any input held over from the last one.
            HookersAction.Start -> HookersUiState(game = current.game.start(random), holdingUp = false)
            HookersAction.PressUp ->
                if (current.game.phase == HookersPhase.PLAYING) current.copy(holdingUp = true) else current
            HookersAction.ReleaseUp -> current.copy(holdingUp = false)
            is HookersAction.Frame -> {
                val game = current.game.update(action.elapsedSeconds, current.holdingUp, random)
                // Once the round is over, nothing is held any more.
                current.copy(game = game, holdingUp = current.holdingUp && !game.isOver)
            }
        }
    }
}
