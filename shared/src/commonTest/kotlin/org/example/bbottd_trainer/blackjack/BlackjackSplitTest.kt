package org.example.bbottd_trainer.blackjack

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.example.bbottd_trainer.blackjack.Rank.ACE
import org.example.bbottd_trainer.blackjack.Rank.EIGHT
import org.example.bbottd_trainer.blackjack.Rank.FIVE
import org.example.bbottd_trainer.blackjack.Rank.JACK
import org.example.bbottd_trainer.blackjack.Rank.KING
import org.example.bbottd_trainer.blackjack.Rank.NINE
import org.example.bbottd_trainer.blackjack.Rank.QUEEN
import org.example.bbottd_trainer.blackjack.Rank.SEVEN
import org.example.bbottd_trainer.blackjack.Rank.SIX
import org.example.bbottd_trainer.blackjack.Rank.TEN
import org.example.bbottd_trainer.blackjack.Rank.THREE
import org.example.bbottd_trainer.blackjack.Rank.TWO

// Stacked decks deal: player, dealer, player, dealer; then on a split the first hand's second
// card, the second hand's second card; then hits and doubles in play order; then the dealer.

class BlackjackSplitTest {

    private fun ranks(hand: PlayerHand) = hand.cards.cards.map { it.rank }

    // --- When a split is allowed ----------------------------------------------------------

    @Test
    fun aPairOfTheSameRankCanBeSplit() {
        assertTrue(dealtGame(player = listOf(EIGHT, EIGHT), dealer = listOf(TEN, SEVEN)).canSplit)
    }

    @Test
    fun anyTwoTenValueCardsCanBeSplit() {
        assertTrue(dealtGame(player = listOf(KING, QUEEN), dealer = listOf(TEN, SEVEN)).canSplit)
        assertTrue(dealtGame(player = listOf(TEN, JACK), dealer = listOf(TEN, SEVEN)).canSplit)
        assertTrue(dealtGame(player = listOf(JACK, KING), dealer = listOf(TEN, SEVEN)).canSplit)
    }

    @Test
    fun splittingTwoTenValueCardsKeepsEachCardInItsOwnHand() {
        val game = dealtGame(
            player = listOf(KING, QUEEN),
            dealer = listOf(TEN, SEVEN),
            then = listOf(NINE, EIGHT),
        ).split()

        assertEquals(listOf(KING, NINE), ranks(game.hands[0]))
        assertEquals(listOf(QUEEN, EIGHT), ranks(game.hands[1]))
    }

    @Test
    fun cardsOfDifferentValueCannotBeSplit() {
        val game = dealtGame(player = listOf(TEN, NINE), dealer = listOf(TEN, SEVEN))

        assertFalse(game.canSplit)
        assertSame(game, game.split())
        assertFalse(dealtGame(player = listOf(ACE, TEN), dealer = listOf(TEN, SEVEN)).canSplit)
    }

    @Test
    fun splittingNeedsChipsToMatchTheBet() {
        val game = dealtGame(player = listOf(EIGHT, EIGHT), dealer = listOf(TEN, SEVEN), bet = 10, chips = 15)

        assertFalse(game.canSplit)
        assertSame(game, game.split())
    }

    @Test
    fun aHandCannotBeSplitAfterAHit() {
        val game = dealtGame(player = listOf(TWO, TWO), dealer = listOf(TEN, SEVEN), then = listOf(THREE))
            .hit()

        assertFalse(game.canSplit)
    }

    @Test
    fun onlyOneSplitPerRound() {
        // The first split hand is dealt another eight: a pair again, but it cannot be split.
        val game = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, SEVEN),
            then = listOf(EIGHT, TWO),
        ).split()

        assertEquals(listOf(EIGHT, EIGHT), ranks(game.hands[0]))
        assertFalse(game.canSplit)
        assertSame(game, game.split())
    }

    // --- Splitting -------------------------------------------------------------------------

    @Test
    fun splittingMakesTwoHandsEachWithItsOwnBetAndASecondCard() {
        val game = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, SEVEN),
            then = listOf(THREE, NINE),
            bet = 10,
        ).split()

        assertEquals(2, game.hands.size)
        assertEquals(listOf(EIGHT, THREE), ranks(game.hands[0]))
        assertEquals(listOf(EIGHT, NINE), ranks(game.hands[1]))
        assertEquals(listOf(10, 10), game.hands.map { it.bet })
        assertEquals(80, game.chips, "a second bet is taken")
        assertEquals(20, game.bet)
        assertEquals(RoundPhase.PlayerTurn, game.phase)
        assertEquals(0, game.activeHandIndex, "the first hand is played first")
    }

    @Test
    fun standingOnTheFirstHandMovesToTheSecond() {
        val game = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, SEVEN),
            then = listOf(TEN, THREE),
        ).split()

        val next = game.stand()

        assertEquals(RoundPhase.PlayerTurn, next.phase)
        assertEquals(1, next.activeHandIndex)
        assertTrue(next.isDealerHoleCardHidden)
        assertEquals(2, next.dealerHand.cards.size)
    }

    @Test
    fun hitsGoToTheActiveHand() {
        val game = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, SEVEN),
            then = listOf(TEN, TWO, NINE),
        ).split().stand()

        val next = game.hit()

        assertEquals(listOf(EIGHT, TEN), ranks(next.hands[0]))
        assertEquals(listOf(EIGHT, TWO, NINE), ranks(next.hands[1]))
    }

    @Test
    fun theDealerPlaysOnceAndEachHandIsSettledSeparately() {
        // Dealer 18. Hand 1: 8 + 10 = 18, a push. Hand 2: 8 + 3 = 11 stands and loses.
        val game = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, EIGHT),
            then = listOf(TEN, THREE),
        ).split()

        val next = game.stand().stand()

        assertEquals(RoundPhase.Finished, next.phase)
        assertEquals(HandResult(RoundOutcome.PUSH, payout = 10), next.hands[0].result)
        assertEquals(HandResult(RoundOutcome.DEALER_WIN, payout = 0), next.hands[1].result)
        assertEquals(90, next.chips)
    }

    @Test
    fun bothHandsCanWin() {
        val game = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, SEVEN),
            then = listOf(TEN, TWO, NINE),
        ).split()

        val next = game.stand().hit().stand()

        assertEquals(listOf(RoundOutcome.PLAYER_WIN, RoundOutcome.PLAYER_WIN), next.hands.map { it.result?.outcome })
        assertEquals(120, next.chips)
    }

    @Test
    fun aBustHandLosesAtOnceAndPlayMovesToTheNextHand() {
        val game = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, SEVEN),
            then = listOf(FIVE, TEN, KING),
        ).split()

        val afterBust = game.hit()

        assertEquals(HandResult(RoundOutcome.PLAYER_BUST, payout = 0), afterBust.hands[0].result)
        assertEquals(1, afterBust.activeHandIndex)
        assertEquals(RoundPhase.PlayerTurn, afterBust.phase)

        val finished = afterBust.stand()
        assertEquals(HandResult(RoundOutcome.PLAYER_WIN, payout = 20), finished.hands[1].result)
        assertEquals(100, finished.chips)
    }

    @Test
    fun whenEveryHandBustsTheDealerDoesNotPlay() {
        val game = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, SIX),
            then = listOf(SIX, SIX, TEN, TEN),
        ).split()

        val next = game.hit().hit()

        assertEquals(RoundPhase.Finished, next.phase)
        assertEquals(2, next.dealerHand.cards.size)
        assertTrue(next.hands.all { it.result?.outcome == RoundOutcome.PLAYER_BUST })
        assertEquals(80, next.chips)
        assertFalse(next.isDealerHoleCardHidden)
    }

    @Test
    fun splitAcesGetOneCardEachAndEndTheTurn() {
        val game = dealtGame(
            player = listOf(ACE, ACE),
            dealer = listOf(TEN, SEVEN),
            then = listOf(KING, NINE),
        ).split()

        assertEquals(RoundPhase.Finished, game.phase)
        assertEquals(listOf(ACE, KING), ranks(game.hands[0]))
        assertEquals(listOf(ACE, NINE), ranks(game.hands[1]))
    }

    @Test
    fun aTwoCard21AfterASplitPaysEvenMoneyNotThreeToTwo() {
        val game = dealtGame(
            player = listOf(ACE, ACE),
            dealer = listOf(TEN, SEVEN),
            then = listOf(KING, NINE),
        ).split()

        assertEquals(HandResult(RoundOutcome.PLAYER_WIN, payout = 20), game.hands[0].result)
        assertEquals(HandResult(RoundOutcome.PLAYER_WIN, payout = 20), game.hands[1].result)
        assertEquals(120, game.chips)
    }

    @Test
    fun aSplitHandCanBeDoubled() {
        val game = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, SEVEN),
            then = listOf(THREE, TEN, TEN),
        ).split()
        assertTrue(game.canDouble)

        val afterDouble = game.double()

        assertEquals(listOf(EIGHT, THREE, TEN), ranks(afterDouble.hands[0]))
        assertEquals(20, afterDouble.hands[0].bet)
        assertEquals(70, afterDouble.chips)
        assertEquals(1, afterDouble.activeHandIndex, "doubling finishes the hand")

        val finished = afterDouble.stand()
        assertEquals(HandResult(RoundOutcome.PLAYER_WIN, payout = 40), finished.hands[0].result)
        assertEquals(HandResult(RoundOutcome.PLAYER_WIN, payout = 20), finished.hands[1].result)
        assertEquals(130, finished.chips)
    }

    @Test
    fun aFinishedSplitRoundCannotBeChanged() {
        val finished = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, SEVEN),
            then = listOf(TEN, TEN),
        ).split().stand().stand()

        assertSame(finished, finished.hit())
        assertSame(finished, finished.stand())
        assertSame(finished, finished.double())
        assertSame(finished, finished.split())
        assertNull(finished.activeHand)
    }

    @Test
    fun theNextRoundStartsWithNoHands() {
        val finished = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, SEVEN),
            then = listOf(TEN, TEN),
        ).split().stand().stand()

        val next = finished.nextRound()

        assertTrue(next.hands.isEmpty())
        assertEquals(0, next.bet)
        assertEquals(finished.chips, next.chips)
    }

    // --- Text ------------------------------------------------------------------------------

    @Test
    fun theTurnTextOffersSplitForAPair() {
        val game = dealtGame(player = listOf(EIGHT, EIGHT), dealer = listOf(TEN, SEVEN))

        assertEquals("Your turn: hit, stand, double or split.", statusText(game))
    }

    @Test
    fun theTurnTextNamesTheHandAfterASplit() {
        val game = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, SEVEN),
            then = listOf(TEN, THREE),
        ).split()

        assertEquals("Hand 1 of 2: hit, stand or double.", statusText(game))
        assertEquals("Hand 2 of 2: hit, stand or double.", statusText(game.stand()))
    }

    @Test
    fun afterASplitTheStatusTextSumsUpTheRound() {
        fun play(dealer: List<Rank>, then: List<Rank>) =
            dealtGame(player = listOf(EIGHT, EIGHT), dealer = dealer, then = then).split().stand().stand()

        assertEquals(
            "Round over. You win 20 chips in total.",
            statusText(play(dealer = listOf(TEN, SEVEN), then = listOf(TEN, TEN))),
        )
        assertEquals(
            "Round over. You lose 10 chips in total.",
            statusText(play(dealer = listOf(TEN, EIGHT), then = listOf(TEN, THREE))),
        )
        assertEquals(
            "Round over. You break even.",
            statusText(play(dealer = listOf(TEN, EIGHT), then = listOf(TEN, TEN))),
        )
    }

    @Test
    fun eachSettledHandHasAShortResultLabel() {
        val finished = dealtGame(
            player = listOf(EIGHT, EIGHT),
            dealer = listOf(TEN, EIGHT),
            then = listOf(KING, THREE),
        ).split().stand().stand()

        assertEquals("Push ±0", handResultLabel(finished.hands[0]))
        assertEquals("Lose −10", handResultLabel(finished.hands[1]))
        assertNull(handResultLabel(dealtGame(listOf(EIGHT, EIGHT), listOf(TEN, SEVEN)).hands[0]))
    }
}
