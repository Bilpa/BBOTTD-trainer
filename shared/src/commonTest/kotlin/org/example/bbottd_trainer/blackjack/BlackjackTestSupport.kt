package org.example.bbottd_trainer.blackjack

import kotlin.random.Random
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

// Helpers shared by the Blackjack tests.

/** A card of [rank]; the suit does not matter to the rules, so it defaults to spades. */
fun card(rank: Rank, suit: Suit = Suit.SPADES) = Card(rank, suit)

fun hand(vararg ranks: Rank) = Hand(ranks.map { card(it) })

/**
 * A stacked deck that deals [player] and [dealer] their two cards (alternating, player first),
 * followed by [then] in order for hits, doubles and the dealer's draws. Drawing past the end
 * fails, so a test must list every card the round uses.
 */
fun stackedDeck(player: List<Rank>, dealer: List<Rank>, then: List<Rank> = emptyList()): Deck {
    require(player.size == 2 && dealer.size == 2) { "Each side is dealt exactly two cards." }
    val order = listOf(player[0], dealer[0], player[1], dealer[1]) + then
    return Deck(order.map { card(it) })
}

/** The cards of the only hand (no cards while betting). For rounds without a split. */
val BlackjackGame.playerHand: Hand
    get() = when (hands.size) {
        0 -> Hand.EMPTY
        1 -> hands[0].cards
        else -> error("The round has ${hands.size} hands; use hands[i].")
    }

/** The outcome of the only hand, once settled. For rounds without a split. */
val BlackjackGame.outcome: RoundOutcome?
    get() = hands.single().result?.outcome

/** Asserts that a round without a split is finished with [outcome] and [payout]. */
fun assertSettled(game: BlackjackGame, outcome: RoundOutcome, payout: Int) {
    assertEquals(RoundPhase.Finished, game.phase)
    assertEquals(HandResult(outcome, payout), game.hands.single().result)
}

/** A game whose round has just been dealt from a stacked deck (see [stackedDeck]). */
fun dealtGame(
    player: List<Rank>,
    dealer: List<Rank>,
    then: List<Rank> = emptyList(),
    bet: Int = 10,
    chips: Int = BlackjackGame.STARTING_CHIPS,
): BlackjackGame =
    BlackjackGame.newGame()
        .copy(chips = chips)
        .placeBet(bet, stackedDeck(player, dealer, then))

/**
 * A Blackjack state holder whose loading and saving finish before each call returns: the
 * in-memory store never suspends, and the unconfined dispatcher runs launched coroutines at once.
 */
fun testBlackjackHolder(
    chipStore: BlackjackChipStore = UnsavedBlackjackChips,
    seed: Int = 1,
): BlackjackStateHolder =
    BlackjackStateHolder(chipStore, CoroutineScope(Dispatchers.Unconfined), Random(seed))

fun BlackjackStateHolder.send(vararg actions: BlackjackAction) = actions.forEach(::onAction)

val BlackjackStateHolder.current: BlackjackUiState get() = state.value
