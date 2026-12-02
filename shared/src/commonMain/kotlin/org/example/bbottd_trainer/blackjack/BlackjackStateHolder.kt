package org.example.bbottd_trainer.blackjack

import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Everything the Blackjack screen renders: the [game] and the bet the player is choosing.
 *
 * @property betAmount the bet shown in the bet selector. While betting it is between
 *   [BlackjackGame.MIN_BET] and the chips held (or the minimum when the player has fewer chips);
 *   it is kept through a round and lowered for the next one if the chips no longer cover it.
 */
data class BlackjackUiState(
    val game: BlackjackGame,
    val betAmount: Int,
)

/** Explicit user actions sent from the Blackjack screen to [BlackjackStateHolder]. */
sealed interface BlackjackAction {
    /** Raise the chosen bet by [BlackjackStateHolder.BET_STEP], up to the chips held. */
    data object IncreaseBet : BlackjackAction

    /** Lower the chosen bet by [BlackjackStateHolder.BET_STEP], down to the minimum bet. */
    data object DecreaseBet : BlackjackAction

    /** Place the chosen bet and deal from a newly shuffled deck. */
    data object PlaceBet : BlackjackAction

    data object Hit : BlackjackAction

    data object Stand : BlackjackAction

    data object Double : BlackjackAction

    /** Split a pair into two hands, each with its own bet. */
    data object Split : BlackjackAction

    /** Start another round with the current chips. */
    data object NextRound : BlackjackAction

    /** Start again with [BlackjackGame.STARTING_CHIPS] chips. */
    data object NewGame : BlackjackAction
}

/**
 * Holds the Blackjack screen's state and exposes it as a [StateFlow]. A plain class, like the
 * editor's state holder; it lives while the Blackjack screen is showing, and nothing is saved.
 *
 * The rules are in [BlackjackGame]; this class only supplies a newly shuffled deck for each round
 * and keeps the chosen bet within what the player can afford.
 *
 * @param random shuffles the decks; pass a seeded [Random] for repeatable games.
 */
class BlackjackStateHolder(private val random: Random = Random.Default) {
    private val mutableState = MutableStateFlow(
        BlackjackUiState(game = BlackjackGame.newGame(), betAmount = DEFAULT_BET),
    )

    val state: StateFlow<BlackjackUiState> = mutableState.asStateFlow()

    fun onAction(action: BlackjackAction) {
        val current = state.value
        val game = current.game
        val betting = game.phase == RoundPhase.Betting
        val next = when (action) {
            BlackjackAction.IncreaseBet ->
                if (betting) current.copy(betAmount = current.betAmount + BET_STEP) else current
            BlackjackAction.DecreaseBet ->
                if (betting) current.copy(betAmount = current.betAmount - BET_STEP) else current
            // Shuffle only for a bet that will be accepted, so a refused bet uses no randomness.
            BlackjackAction.PlaceBet ->
                if (game.canPlaceBet(current.betAmount)) {
                    current.copy(game = game.placeBet(current.betAmount, Deck.shuffled(random)))
                } else {
                    current
                }
            BlackjackAction.Hit -> current.copy(game = game.hit())
            BlackjackAction.Stand -> current.copy(game = game.stand())
            BlackjackAction.Double -> current.copy(game = game.double())
            BlackjackAction.Split -> current.copy(game = game.split())
            BlackjackAction.NextRound -> current.copy(game = game.nextRound())
            BlackjackAction.NewGame -> current.copy(game = BlackjackGame.newGame())
        }
        // Only while betting: during a round the stake is out of the chips, so clamping then would
        // shrink the remembered bet for the next round.
        mutableState.value =
            if (next.game.phase == RoundPhase.Betting) {
                next.copy(betAmount = clampBet(next.betAmount, next.game.chips))
            } else {
                next
            }
    }

    companion object {
        const val DEFAULT_BET = 10
        const val BET_STEP = 5

        /** Keeps a bet between the minimum and the chips held (the minimum if fewer are held). */
        fun clampBet(amount: Int, chips: Int): Int =
            amount.coerceIn(BlackjackGame.MIN_BET, maxOf(BlackjackGame.MIN_BET, chips))
    }
}
