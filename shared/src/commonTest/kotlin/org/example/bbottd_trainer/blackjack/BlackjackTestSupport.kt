package org.example.bbottd_trainer.blackjack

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
