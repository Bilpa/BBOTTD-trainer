package org.example.bbottd_trainer.blackjack

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.example.bbottd_trainer.blackjack.Rank.ACE
import org.example.bbottd_trainer.blackjack.Rank.FIVE
import org.example.bbottd_trainer.blackjack.Rank.JACK
import org.example.bbottd_trainer.blackjack.Rank.KING
import org.example.bbottd_trainer.blackjack.Rank.NINE
import org.example.bbottd_trainer.blackjack.Rank.QUEEN
import org.example.bbottd_trainer.blackjack.Rank.SEVEN
import org.example.bbottd_trainer.blackjack.Rank.SIX
import org.example.bbottd_trainer.blackjack.Rank.TEN
import org.example.bbottd_trainer.blackjack.Rank.TWO

class CardsTest {

    @Test
    fun numberCardsAreWorthTheirFaceValue() {
        assertEquals(2, hand(TWO).score)
        assertEquals(7, hand(SEVEN).score)
        assertEquals(10, hand(TEN).score)
    }

    @Test
    fun faceCardsAreWorthTen() {
        assertEquals(10, hand(JACK).score)
        assertEquals(10, hand(QUEEN).score)
        assertEquals(10, hand(KING).score)
    }

    @Test
    fun aceIsWorthElevenWhenThatDoesNotBust() {
        assertEquals(11, hand(ACE).score)
        assertEquals(17, hand(ACE, SIX).score)
    }

    @Test
    fun aceIsWorthOneWhenElevenWouldBust() {
        assertEquals(12, hand(ACE, SIX, FIVE).score)
        assertEquals(21, hand(KING, QUEEN, ACE).score)
    }

    @Test
    fun multipleAcesCountOnlyAsManyElevensAsFit() {
        assertEquals(12, hand(ACE, ACE).score)
        assertEquals(21, hand(ACE, ACE, NINE).score)
        assertEquals(14, hand(ACE, ACE, ACE, ACE, TEN).score)
    }

    @Test
    fun aHandOver21IsBust() {
        assertFalse(hand(KING, QUEEN).isBust)
        assertFalse(hand(KING, QUEEN, ACE).isBust)
        assertTrue(hand(KING, QUEEN, TWO).isBust)
    }

    @Test
    fun onlyATwoCard21IsANaturalBlackjack() {
        assertTrue(hand(ACE, KING).isBlackjack)
        assertTrue(hand(TEN, ACE).isBlackjack)
        assertFalse(hand(SEVEN, SEVEN, SEVEN).isBlackjack, "three cards totalling 21")
        assertFalse(hand(KING, QUEEN).isBlackjack)
    }

    @Test
    fun aStandardDeckHas52DifferentCards() {
        assertEquals(52, Deck.standardCards.size)
        assertEquals(52, Deck.standardCards.toSet().size)
        assertEquals(13, Deck.standardCards.count { it.suit == Suit.HEARTS })
        assertEquals(4, Deck.standardCards.count { it.rank == ACE })
    }

    @Test
    fun shufflingIsRepeatableWithTheSameSeedAndKeepsEveryCard() {
        val first = Deck.shuffled(Random(42))
        val second = Deck.shuffled(Random(42))

        assertEquals(first, second)
        assertEquals(Deck.standardCards.toSet(), first.cards.toSet())
        assertNotEquals(Deck.standardCards, first.cards, "the order changes")
    }

    @Test
    fun drawingTakesTheTopCard() {
        val deck = Deck(listOf(card(ACE), card(TWO)))

        val (drawn, rest) = deck.draw()

        assertEquals(card(ACE), drawn)
        assertEquals(Deck(listOf(card(TWO))), rest)
    }

    @Test
    fun drawingFromAnEmptyDeckFails() {
        assertFailsWith<IllegalStateException> { Deck.EMPTY.draw() }
    }

    @Test
    fun cardsHaveReadableNames() {
        assertEquals("Ace of spades", Card(ACE, Suit.SPADES).displayName)
        assertEquals("10 of hearts", Card(TEN, Suit.HEARTS).displayName)
    }
}
