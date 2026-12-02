package org.example.bbottd_trainer.blackjack

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.example.bbottd_trainer.blackjack.Rank.ACE
import org.example.bbottd_trainer.blackjack.Rank.EIGHT
import org.example.bbottd_trainer.blackjack.Rank.KING
import org.example.bbottd_trainer.blackjack.Rank.NINE
import org.example.bbottd_trainer.blackjack.Rank.SEVEN
import org.example.bbottd_trainer.blackjack.Rank.SIX
import org.example.bbottd_trainer.blackjack.Rank.TEN

class BlackjackStateHolderTest {

    private fun holder(seed: Int = 1) = BlackjackStateHolder(Random(seed))

    private val BlackjackStateHolder.current: BlackjackUiState get() = state.value

    private fun BlackjackStateHolder.send(vararg actions: BlackjackAction) = actions.forEach(::onAction)

    @Test
    fun startsWithANewGameAndTheDefaultBet() {
        val holder = holder()

        assertEquals(BlackjackGame.newGame(), holder.current.game)
        assertEquals(10, holder.current.betAmount)
    }

    @Test
    fun theBetChangesInStepsWithinTheMinimumAndTheChipsHeld() {
        val holder = holder()

        holder.send(BlackjackAction.DecreaseBet, BlackjackAction.DecreaseBet)
        assertEquals(5, holder.current.betAmount, "not below the minimum")

        repeat(30) { holder.send(BlackjackAction.IncreaseBet) }
        assertEquals(100, holder.current.betAmount, "not above the chips held")
    }

    @Test
    fun placingABetDealsFromAFreshlyShuffledDeck() {
        val holder = holder(seed = 3)

        holder.send(BlackjackAction.PlaceBet)

        val expected = BlackjackGame.newGame().placeBet(10, Deck.shuffled(Random(3)))
        assertEquals(expected, holder.current.game)
        assertEquals(48, holder.current.game.deck.size)
    }

    @Test
    fun theSameSeedPlaysTheSameGame() {
        val first = holder(seed = 9)
        val second = holder(seed = 9)
        val actions = arrayOf(
            BlackjackAction.PlaceBet,
            BlackjackAction.Stand,
            BlackjackAction.NextRound,
            BlackjackAction.PlaceBet,
            BlackjackAction.Hit,
        )

        first.send(*actions)
        second.send(*actions)

        assertEquals(first.current, second.current)
    }

    @Test
    fun aRoundCanBePlayedToTheEndAndTheNextOneStarted() {
        val holder = holder(seed = 5)

        holder.send(BlackjackAction.PlaceBet)
        // Stand ends the round unless the deal already did (a natural).
        holder.send(BlackjackAction.Stand)
        assertIs<RoundPhase.Finished>(holder.current.game.phase)

        val chips = holder.current.game.chips
        holder.send(BlackjackAction.NextRound)

        assertEquals(RoundPhase.Betting, holder.current.game.phase)
        assertEquals(chips, holder.current.game.chips)
    }

    /**
     * A holder whose first round, with a bet of [bet] and the player standing at once, ends in
     * [outcome]. The deck comes from the seed, so the first matching seed is searched for; the
     * search is deterministic.
     */
    private fun holderWhoseFirstRoundEnds(outcome: RoundOutcome, bet: Int): BlackjackStateHolder {
        for (seed in 0 until 1000) {
            val holder = holder(seed)
            holder.send(*Array((bet - BlackjackStateHolder.DEFAULT_BET) / BlackjackStateHolder.BET_STEP) {
                BlackjackAction.IncreaseBet
            })
            holder.send(BlackjackAction.PlaceBet, BlackjackAction.Stand)
            val phase = holder.current.game.phase
            if (phase is RoundPhase.Finished && phase.outcome == outcome) return holder
        }
        error("No seed below 1000 ends the first round in $outcome.")
    }

    @Test
    fun theChosenBetIsKeptThroughTheRound() {
        // Betting everything leaves 0 chips during the round; the chosen bet must not shrink.
        val holder = holderWhoseFirstRoundEnds(RoundOutcome.PLAYER_WIN, bet = 100)

        assertEquals(100, holder.current.betAmount)
    }

    @Test
    fun theNextRoundLowersTheBetToTheChipsHeld() {
        // 100 chips, bet 60 and lose: 40 chips left.
        val holder = holderWhoseFirstRoundEnds(RoundOutcome.DEALER_WIN, bet = 60)
        assertEquals(60, holder.current.betAmount)

        holder.send(BlackjackAction.NextRound)

        assertEquals(40, holder.current.game.chips)
        assertEquals(40, holder.current.betAmount)
    }

    @Test
    fun theBetCannotBeChangedOutsideBetting() {
        val holder = holderWhoseFirstRoundEnds(RoundOutcome.PLAYER_WIN, bet = 10)

        holder.send(BlackjackAction.IncreaseBet, BlackjackAction.DecreaseBet, BlackjackAction.DecreaseBet)

        assertEquals(10, holder.current.betAmount)
    }

    @Test
    fun newGameResetsTheChips() {
        val holder = holder()
        holder.send(BlackjackAction.PlaceBet, BlackjackAction.Stand)

        holder.send(BlackjackAction.NewGame)

        assertEquals(BlackjackGame.newGame(), holder.current.game)
    }

    @Test
    fun clampBetKeepsTheBetAffordable() {
        assertEquals(5, BlackjackStateHolder.clampBet(1, 100))
        assertEquals(40, BlackjackStateHolder.clampBet(50, 40))
        assertEquals(5, BlackjackStateHolder.clampBet(10, 3), "the minimum when fewer chips are held")
    }

    // --- Status text -----------------------------------------------------------------------

    @Test
    fun statusTextDescribesEachOutcome() {
        fun finished(player: List<Rank>, dealer: List<Rank>, then: List<Rank> = emptyList()) =
            dealtGame(player, dealer, then).let { if (it.phase == RoundPhase.PlayerTurn) it.stand() else it }

        assertEquals("Blackjack! You win 15 chips.", statusText(finished(listOf(ACE, KING), listOf(TEN, SIX))))
        assertEquals("You win 10 chips.", statusText(finished(listOf(TEN, NINE), listOf(TEN, SEVEN))))
        assertEquals(
            "Dealer busts. You win 10 chips.",
            statusText(finished(listOf(TEN, NINE), listOf(TEN, SIX), then = listOf(KING))),
        )
        assertEquals("Dealer wins. You lose 10 chips.", statusText(finished(listOf(TEN, SEVEN), listOf(TEN, EIGHT))))
        assertEquals(
            "Dealer has Blackjack. You lose 10 chips.",
            statusText(finished(listOf(TEN, NINE), listOf(ACE, KING))),
        )
        assertEquals(
            "Push. Your bet of 10 chips is returned.",
            statusText(finished(listOf(TEN, EIGHT), listOf(TEN, EIGHT))),
        )
        assertEquals(
            "Bust! You lose 10 chips.",
            statusText(dealtGame(listOf(TEN, SIX), listOf(TEN, SEVEN), then = listOf(KING)).hit()),
        )
    }

    @Test
    fun statusTextGuidesThePlayer() {
        assertEquals("Place your bet.", statusText(BlackjackGame.newGame()))
        assertEquals(
            "Your turn: hit, stand or double.",
            statusText(dealtGame(listOf(TEN, SIX), listOf(TEN, SEVEN))),
        )
        assertEquals(
            "Your turn: hit or stand.",
            statusText(dealtGame(listOf(TEN, SIX), listOf(TEN, SEVEN), chips = 15)),
        )
    }

    @Test
    fun statusTextSaysWhenTheGameIsOver() {
        val game = dealtGame(listOf(TEN, SEVEN), listOf(TEN, EIGHT), bet = 10, chips = 10).stand()

        assertEquals("Dealer wins. You lose 10 chips. You are out of chips.", statusText(game))
    }

    @Test
    fun theDealersHiddenCardIsLeftOutOfTheShownScore() {
        val playing = dealtGame(listOf(TEN, SIX), listOf(NINE, ACE))

        assertEquals(9, visibleDealerScore(playing))
        assertEquals(20, visibleDealerScore(playing.stand()))
    }
}
