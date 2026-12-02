package org.example.bbottd_trainer.blackjack

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.example.bbottd_trainer.blackjack.Rank.ACE
import org.example.bbottd_trainer.blackjack.Rank.EIGHT
import org.example.bbottd_trainer.blackjack.Rank.FIVE
import org.example.bbottd_trainer.blackjack.Rank.FOUR
import org.example.bbottd_trainer.blackjack.Rank.JACK
import org.example.bbottd_trainer.blackjack.Rank.KING
import org.example.bbottd_trainer.blackjack.Rank.NINE
import org.example.bbottd_trainer.blackjack.Rank.QUEEN
import org.example.bbottd_trainer.blackjack.Rank.SEVEN
import org.example.bbottd_trainer.blackjack.Rank.SIX
import org.example.bbottd_trainer.blackjack.Rank.TEN
import org.example.bbottd_trainer.blackjack.Rank.THREE
import org.example.bbottd_trainer.blackjack.Rank.TWO

class BlackjackGameTest {

    // --- New game and betting --------------------------------------------------------------

    @Test
    fun aNewGameStartsWith100ChipsWaitingForABet() {
        val game = BlackjackGame.newGame()

        assertEquals(100, game.chips)
        assertEquals(0, game.bet)
        assertEquals(RoundPhase.Betting, game.phase)
        assertTrue(game.playerHand.cards.isEmpty())
        assertTrue(game.dealerHand.cards.isEmpty())
    }

    @Test
    fun betsBelowTheMinimumOrAboveTheChipsHeldAreRefused() {
        val game = BlackjackGame.newGame()
        val deck = Deck.shuffled(Random(1))

        assertSame(game, game.placeBet(4, deck))
        assertSame(game, game.placeBet(101, deck))
        assertTrue(game.canPlaceBet(5))
        assertTrue(game.canPlaceBet(100))
    }

    @Test
    fun theInitialDealGivesTwoDifferentCardsToEachSideFromTheDeck() {
        val deck = Deck.shuffled(Random(7))

        val game = BlackjackGame.newGame().placeBet(10, deck)

        assertEquals(2, game.playerHand.cards.size)
        assertEquals(2, game.dealerHand.cards.size)
        // Dealt alternately, player first.
        assertEquals(listOf(deck.cards[0], deck.cards[2]), game.playerHand.cards)
        assertEquals(listOf(deck.cards[1], deck.cards[3]), game.dealerHand.cards)
        val inPlay = game.playerHand.cards + game.dealerHand.cards + game.deck.cards
        assertEquals(52, inPlay.size)
        assertEquals(52, inPlay.toSet().size, "no card is dealt twice")
    }

    @Test
    fun placingABetTakesItFromTheChipsAndStartsThePlayersTurn() {
        val game = dealtGame(player = listOf(TEN, SIX), dealer = listOf(NINE, SEVEN), bet = 10)

        assertEquals(RoundPhase.PlayerTurn, game.phase)
        assertEquals(10, game.bet)
        assertEquals(90, game.chips)
    }

    @Test
    fun theDealersSecondCardIsHiddenOnlyDuringThePlayersTurn() {
        val playing = dealtGame(player = listOf(TEN, SIX), dealer = listOf(NINE, EIGHT))
        assertTrue(playing.isDealerHoleCardHidden)

        assertFalse(playing.stand().isDealerHoleCardHidden)
        assertFalse(BlackjackGame.newGame().isDealerHoleCardHidden)
    }

    @Test
    fun aBetCannotBePlacedDuringARound() {
        val game = dealtGame(player = listOf(TEN, SIX), dealer = listOf(NINE, SEVEN))

        assertSame(game, game.placeBet(10, Deck.shuffled(Random(1))))
    }

    // --- Player actions --------------------------------------------------------------------

    @Test
    fun hitDrawsOneCardForThePlayer() {
        val game = dealtGame(player = listOf(TEN, TWO), dealer = listOf(NINE, SEVEN), then = listOf(FIVE))

        val next = game.hit()

        assertEquals(listOf(TEN, TWO, FIVE), next.playerHand.cards.map { it.rank })
        assertEquals(17, next.playerHand.score)
        assertEquals(RoundPhase.PlayerTurn, next.phase)
        assertEquals(2, next.dealerHand.cards.size)
    }

    @Test
    fun goingOver21EndsTheRoundAtOnceAndLosesTheBet() {
        val game = dealtGame(player = listOf(TEN, SIX), dealer = listOf(NINE, TWO), then = listOf(KING))

        val next = game.hit()

        assertEquals(RoundPhase.Finished(RoundOutcome.PLAYER_BUST, payout = 0), next.phase)
        assertEquals(90, next.chips)
        // The dealer does not play after a player bust, even below 17.
        assertEquals(2, next.dealerHand.cards.size)
    }

    @Test
    fun standLetsTheDealerPlayAndSettlesTheRound() {
        val game = dealtGame(player = listOf(TEN, NINE), dealer = listOf(TEN, SEVEN))

        val next = game.stand()

        assertEquals(RoundPhase.Finished(RoundOutcome.PLAYER_WIN, payout = 20), next.phase)
        assertEquals(110, next.chips)
    }

    @Test
    fun doubleDoublesTheBetDrawsOneCardAndEndsTheTurn() {
        val game = dealtGame(player = listOf(FIVE, SIX), dealer = listOf(TEN, SEVEN), then = listOf(TEN))

        val next = game.double()

        assertEquals(20, next.bet)
        assertEquals(listOf(FIVE, SIX, TEN), next.playerHand.cards.map { it.rank })
        assertEquals(RoundPhase.Finished(RoundOutcome.PLAYER_WIN, payout = 40), next.phase)
        assertEquals(120, next.chips)
    }

    @Test
    fun doublingIntoABustLosesTheDoubledBet() {
        val game = dealtGame(player = listOf(TEN, SIX), dealer = listOf(TEN, SEVEN), then = listOf(KING))

        val next = game.double()

        assertEquals(RoundPhase.Finished(RoundOutcome.PLAYER_BUST, payout = 0), next.phase)
        assertEquals(80, next.chips)
    }

    @Test
    fun doubleIsOnlyAllowedOnTheFirstTwoCards() {
        val game = dealtGame(player = listOf(TWO, THREE), dealer = listOf(TEN, SEVEN), then = listOf(FOUR))
        val afterHit = game.hit()

        assertTrue(game.canDouble)
        assertFalse(afterHit.canDouble)
        assertSame(afterHit, afterHit.double())
    }

    @Test
    fun doubleIsRefusedWhenThePlayerCannotMatchTheBet() {
        // 15 chips, bet 10: 5 left, not enough to match.
        val game = dealtGame(player = listOf(FIVE, SIX), dealer = listOf(TEN, SEVEN), bet = 10, chips = 15)

        assertFalse(game.canDouble)
        assertSame(game, game.double())
    }

    @Test
    fun doubleIsAllowedWithExactlyEnoughChips() {
        // 20 chips, bet 10: exactly 10 left to match. 5 + 6 + 2 = 13 loses to the dealer's 17.
        val game = dealtGame(
            player = listOf(FIVE, SIX),
            dealer = listOf(TEN, SEVEN),
            then = listOf(TWO),
            bet = 10,
            chips = 20,
        )

        val next = game.double()

        assertTrue(game.canDouble)
        assertEquals(20, next.bet)
        assertEquals(0, next.chips)
    }

    // --- Dealer ----------------------------------------------------------------------------

    @Test
    fun theDealerHitsBelow17() {
        val game = dealtGame(player = listOf(TEN, NINE), dealer = listOf(TEN, SIX), then = listOf(TWO))

        val next = game.stand()

        assertEquals(listOf(TEN, SIX, TWO), next.dealerHand.cards.map { it.rank })
        assertEquals(18, next.dealerHand.score)
    }

    @Test
    fun theDealerKeepsHittingUntilReaching17() {
        val game = dealtGame(
            player = listOf(TEN, NINE),
            dealer = listOf(TWO, THREE),
            then = listOf(TWO, FOUR, SIX),
        )

        val next = game.stand()

        assertEquals(17, next.dealerHand.score)
        assertEquals(5, next.dealerHand.cards.size)
    }

    @Test
    fun theDealerStandsOn17() {
        // The stacked deck has no more cards: a draw would fail the test.
        val next = dealtGame(player = listOf(TEN, NINE), dealer = listOf(TEN, SEVEN)).stand()

        assertEquals(2, next.dealerHand.cards.size)
    }

    @Test
    fun theDealerStandsOnASoft17() {
        val next = dealtGame(player = listOf(TEN, NINE), dealer = listOf(ACE, SIX)).stand()

        assertEquals(2, next.dealerHand.cards.size)
        assertEquals(RoundOutcome.PLAYER_WIN, (next.phase as RoundPhase.Finished).outcome)
    }

    @Test
    fun theDealerCountsAcesLikeThePlayer() {
        // Ace + 5 = soft 16, so the dealer hits; a ten makes it 16 (ace as 1), so they hit again.
        val game = dealtGame(
            player = listOf(TEN, SEVEN),
            dealer = listOf(ACE, FIVE),
            then = listOf(TEN, TWO),
        )

        val next = game.stand()

        assertEquals(18, next.dealerHand.score)
        assertEquals(RoundOutcome.DEALER_WIN, (next.phase as RoundPhase.Finished).outcome)
    }

    // --- Results ---------------------------------------------------------------------------

    @Test
    fun aDealerBustWinsForThePlayer() {
        val game = dealtGame(player = listOf(TEN, TWO), dealer = listOf(TEN, SIX), then = listOf(KING))

        val next = game.stand()

        assertEquals(RoundPhase.Finished(RoundOutcome.DEALER_BUST, payout = 20), next.phase)
        assertEquals(110, next.chips)
    }

    @Test
    fun aLowerScoreThanTheDealerLoses() {
        val next = dealtGame(player = listOf(TEN, SEVEN), dealer = listOf(TEN, EIGHT)).stand()

        assertEquals(RoundPhase.Finished(RoundOutcome.DEALER_WIN, payout = 0), next.phase)
        assertEquals(90, next.chips)
    }

    @Test
    fun equalScoresAreAPushThatReturnsTheBet() {
        val next = dealtGame(player = listOf(TEN, EIGHT), dealer = listOf(JACK, EIGHT)).stand()

        assertEquals(RoundPhase.Finished(RoundOutcome.PUSH, payout = 10), next.phase)
        assertEquals(100, next.chips)
    }

    @Test
    fun aPlayerNaturalIsSettledAtOnceAndPaysThreeToTwo() {
        val game = dealtGame(player = listOf(ACE, KING), dealer = listOf(TEN, SIX), bet = 10)

        assertEquals(RoundPhase.Finished(RoundOutcome.PLAYER_BLACKJACK, payout = 25), game.phase)
        assertEquals(115, game.chips)
        assertFalse(game.isDealerHoleCardHidden, "the dealer's card is revealed")
        assertEquals(2, game.dealerHand.cards.size, "the dealer does not draw")
    }

    @Test
    fun threeToTwoWinningsAreRoundedDownToWholeChips() {
        val game = dealtGame(player = listOf(ACE, KING), dealer = listOf(TEN, SIX), bet = 5)

        // 5 back plus 7.5 rounded down.
        assertEquals(RoundPhase.Finished(RoundOutcome.PLAYER_BLACKJACK, payout = 12), game.phase)
        assertEquals(107, game.chips)
    }

    @Test
    fun aDealerNaturalIsSettledAtOnceAndLoses() {
        val game = dealtGame(player = listOf(TEN, NINE), dealer = listOf(ACE, QUEEN))

        assertEquals(RoundPhase.Finished(RoundOutcome.DEALER_BLACKJACK, payout = 0), game.phase)
        assertEquals(90, game.chips)
        assertFalse(game.canHit)
    }

    @Test
    fun twoNaturalsAreAPush() {
        val game = dealtGame(player = listOf(ACE, KING), dealer = listOf(QUEEN, ACE))

        assertEquals(RoundPhase.Finished(RoundOutcome.PUSH, payout = 10), game.phase)
        assertEquals(100, game.chips)
    }

    @Test
    fun aNaturalBeatsADrawn21() {
        // The player's natural is settled before the dealer could draw to 21.
        val game = dealtGame(player = listOf(KING, ACE), dealer = listOf(TEN, SIX), then = listOf(FIVE))

        assertEquals(RoundOutcome.PLAYER_BLACKJACK, (game.phase as RoundPhase.Finished).outcome)
    }

    @Test
    fun aDrawn21AgainstADealer21IsAPush() {
        val game = dealtGame(
            player = listOf(TEN, SIX),
            dealer = listOf(TEN, SIX),
            then = listOf(FIVE, FIVE),
        )

        val next = game.hit().stand()

        assertEquals(RoundPhase.Finished(RoundOutcome.PUSH, payout = 10), next.phase)
    }

    // --- Completed rounds and new rounds ---------------------------------------------------

    @Test
    fun aCompletedRoundCannotBeChangedByFurtherActions() {
        val finished = dealtGame(player = listOf(TEN, NINE), dealer = listOf(TEN, SEVEN)).stand()

        assertSame(finished, finished.hit())
        assertSame(finished, finished.stand())
        assertSame(finished, finished.double())
        assertSame(finished, finished.placeBet(10, Deck.shuffled(Random(1))))
        assertFalse(finished.canHit)
        assertFalse(finished.canStand)
        assertFalse(finished.canDouble)
    }

    @Test
    fun theNextRoundKeepsTheChipsAndClearsTheRound() {
        val finished = dealtGame(player = listOf(TEN, NINE), dealer = listOf(TEN, SEVEN)).stand()

        val next = finished.nextRound()

        assertEquals(110, next.chips)
        assertEquals(0, next.bet)
        assertEquals(RoundPhase.Betting, next.phase)
        assertTrue(next.playerHand.cards.isEmpty())
        assertTrue(next.dealerHand.cards.isEmpty())
        assertTrue(next.deck.cards.isEmpty())
    }

    @Test
    fun theNextRoundCanOnlyStartOnceARoundIsFinished() {
        val playing = dealtGame(player = listOf(TEN, SIX), dealer = listOf(NINE, SEVEN))

        assertSame(playing, playing.nextRound())
        val betting = BlackjackGame.newGame()
        assertSame(betting, betting.nextRound())
    }

    @Test
    fun runningBelowTheMinimumBetEndsTheGame() {
        val finished = dealtGame(player = listOf(TEN, SEVEN), dealer = listOf(TEN, EIGHT), bet = 10, chips = 14)
            .stand()

        assertEquals(4, finished.chips)
        assertTrue(finished.isGameOver)
        assertFalse(finished.canStartNextRound)
        assertSame(finished, finished.nextRound())
    }

    @Test
    fun keepingTheMinimumBetIsNotGameOver() {
        val finished = dealtGame(player = listOf(TEN, SEVEN), dealer = listOf(TEN, EIGHT), bet = 10, chips = 15)
            .stand()

        assertEquals(5, finished.chips)
        assertFalse(finished.isGameOver)
        assertTrue(finished.canStartNextRound)
    }

    @Test
    fun payoutsFollowTheOutcome() {
        assertEquals(25, BlackjackGame.payout(RoundOutcome.PLAYER_BLACKJACK, 10))
        assertEquals(20, BlackjackGame.payout(RoundOutcome.PLAYER_WIN, 10))
        assertEquals(20, BlackjackGame.payout(RoundOutcome.DEALER_BUST, 10))
        assertEquals(10, BlackjackGame.payout(RoundOutcome.PUSH, 10))
        assertEquals(0, BlackjackGame.payout(RoundOutcome.PLAYER_BUST, 10))
        assertEquals(0, BlackjackGame.payout(RoundOutcome.DEALER_WIN, 10))
        assertEquals(0, BlackjackGame.payout(RoundOutcome.DEALER_BLACKJACK, 10))
    }
}
