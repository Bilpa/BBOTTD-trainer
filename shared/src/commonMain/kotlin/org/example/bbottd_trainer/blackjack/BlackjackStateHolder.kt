package org.example.bbottd_trainer.blackjack

import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Everything the Blackjack screen renders: the [game] and the bet the player is choosing.
 *
 * @property betAmount the bet shown in the bet selector. While betting it is between
 *   [BlackjackGame.MIN_BET] and the chips held (or the minimum when the player has fewer chips);
 *   it is kept through a round and lowered for the next one if the chips no longer cover it.
 * @property isLoading the remembered chip count is still being read; actions are ignored until
 *   it is.
 * @property saveError why the chip count could not be saved last time, if it could not.
 */
data class BlackjackUiState(
    val game: BlackjackGame,
    val betAmount: Int,
    val isLoading: Boolean = false,
    val saveError: String? = null,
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
 * editor's state holder; it lives while the Blackjack screen is showing.
 *
 * The rules are in [BlackjackGame]; this class supplies a newly shuffled deck for each round,
 * keeps the chosen bet within what the player can afford, and remembers the chip count.
 *
 * Chip count persistence:
 * - At start the remembered count is loaded; without one, the game starts with
 *   [BlackjackGame.STARTING_CHIPS]. Only [BlackjackAction.NewGame] resets it.
 * - The count is saved whenever it changes, including when a bet is placed, since the stake
 *   leaves the chips then. A round left unfinished (by leaving the screen or closing the app)
 *   therefore forfeits its bet, so quitting cannot undo a losing hand.
 * - The round itself is not saved; the game always reopens waiting for a bet.
 *
 * @param chipStore where the chip count is remembered.
 * @param scope runs loading and saving. It should outlive the screen (the app's scope), so a
 *   save started just before leaving still finishes.
 * @param random shuffles the decks; pass a seeded [Random] for repeatable games.
 */
class BlackjackStateHolder(
    private val chipStore: BlackjackChipStore,
    private val scope: CoroutineScope,
    private val random: Random = Random.Default,
) {
    private val mutableState = MutableStateFlow(
        BlackjackUiState(game = BlackjackGame.newGame(), betAmount = DEFAULT_BET, isLoading = true),
    )

    val state: StateFlow<BlackjackUiState> = mutableState.asStateFlow()

    /** The last save started; each save waits for it, so saves finish in order. */
    private var lastSave: Job? = null

    init {
        scope.launch {
            val chips = chipStore.load() ?: BlackjackGame.STARTING_CHIPS
            mutableState.update {
                val game = BlackjackGame.resume(chips)
                it.copy(game = game, betAmount = clampBet(it.betAmount, chips), isLoading = false)
            }
        }
    }

    fun onAction(action: BlackjackAction) {
        // Until the remembered chips are loaded, a bet would be taken from the wrong count.
        if (state.value.isLoading) return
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
        // A new game always saves, so it replaces the remembered count even when that was 100.
        if (next.game.chips != game.chips || action == BlackjackAction.NewGame) saveChips(next.game.chips)
    }

    private fun saveChips(chips: Int) {
        val previous = lastSave
        lastSave = scope.launch {
            previous?.join()
            val error = chipStore.save(chips)
            mutableState.update { it.copy(saveError = error) }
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
