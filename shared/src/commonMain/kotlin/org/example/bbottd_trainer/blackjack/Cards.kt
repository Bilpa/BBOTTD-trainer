package org.example.bbottd_trainer.blackjack

import kotlin.random.Random

enum class Suit(val displayName: String, val symbol: String, val isRed: Boolean) {
    CLUBS("clubs", "♣", isRed = false),
    DIAMONDS("diamonds", "♦", isRed = true),
    HEARTS("hearts", "♥", isRed = true),
    SPADES("spades", "♠", isRed = false),
}

/**
 * A card rank. [value] is what the card counts for; an ace counts 11 here, and [Hand.score] counts
 * it as 1 instead when 11 would bust the hand.
 */
enum class Rank(val value: Int, val label: String, val displayName: String) {
    TWO(2, "2", "2"),
    THREE(3, "3", "3"),
    FOUR(4, "4", "4"),
    FIVE(5, "5", "5"),
    SIX(6, "6", "6"),
    SEVEN(7, "7", "7"),
    EIGHT(8, "8", "8"),
    NINE(9, "9", "9"),
    TEN(10, "10", "10"),
    JACK(10, "J", "Jack"),
    QUEEN(10, "Q", "Queen"),
    KING(10, "K", "King"),
    ACE(11, "A", "Ace"),
}

data class Card(val rank: Rank, val suit: Suit) {
    /** For example "Ace of spades" or "10 of hearts". */
    val displayName: String
        get() = "${rank.displayName} of ${suit.displayName}"
}

/**
 * The cards not yet dealt in a round, top card first.
 *
 * A round starts with a full 52-card deck and uses far fewer cards, so a real round never runs
 * out; tests may use short, stacked decks.
 */
data class Deck(val cards: List<Card>) {
    val size: Int
        get() = cards.size

    /** The top card and the deck without it. */
    fun draw(): Pair<Card, Deck> {
        check(cards.isNotEmpty()) { "The deck is empty." }
        return cards.first() to Deck(cards.drop(1))
    }

    companion object {
        /** The 52 cards of a standard deck, one of each rank in each suit. */
        val standardCards: List<Card> = Suit.entries.flatMap { suit -> Rank.entries.map { Card(it, suit) } }

        /** A full deck shuffled with [random]; pass a seeded [Random] for repeatable decks. */
        fun shuffled(random: Random): Deck = Deck(standardCards.shuffled(random))

        val EMPTY = Deck(emptyList())
    }
}

/** The cards a player or the dealer holds. */
data class Hand(val cards: List<Card>) {
    /**
     * The best total of the hand: each ace counts 11 unless that would make the hand exceed 21,
     * in which case it counts 1. Ace + Ace + 9 is therefore 21.
     */
    val score: Int
        get() {
            var total = cards.sumOf { it.rank.value }
            var acesCountedAsEleven = cards.count { it.rank == Rank.ACE }
            while (total > BLACKJACK && acesCountedAsEleven > 0) {
                total -= 10
                acesCountedAsEleven--
            }
            return total
        }

    val isBust: Boolean
        get() = score > BLACKJACK

    /** A natural Blackjack: exactly two cards totalling 21. */
    val isBlackjack: Boolean
        get() = cards.size == 2 && score == BLACKJACK

    operator fun plus(card: Card): Hand = Hand(cards + card)

    companion object {
        const val BLACKJACK = 21

        val EMPTY = Hand(emptyList())
    }
}
