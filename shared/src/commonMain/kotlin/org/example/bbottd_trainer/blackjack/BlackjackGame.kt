package org.example.bbottd_trainer.blackjack

/** Where a round is. The dealer plays instantly, so there is no separate dealer-turn phase. */
sealed interface RoundPhase {
    /** Waiting for the player's bet; no cards are dealt. */
    data object Betting : RoundPhase

    /** The player may hit, stand or double; the dealer's second card is hidden. */
    data object PlayerTurn : RoundPhase

    /**
     * The round is settled. [payout] is what was paid back to the player: the bet plus winnings
     * on a win, the bet on a push, and 0 on a loss.
     */
    data class Finished(val outcome: RoundOutcome, val payout: Int) : RoundPhase
}

enum class RoundOutcome {
    /** The player was dealt a natural Blackjack and the dealer was not. Pays 3:2. */
    PLAYER_BLACKJACK,

    /** The player's score beat the dealer's. Pays 1:1. */
    PLAYER_WIN,

    /** The dealer went over 21. Pays 1:1. */
    DEALER_BUST,

    /** The player went over 21; the dealer does not play. */
    PLAYER_BUST,

    /** The dealer's score beat the player's. */
    DEALER_WIN,

    /** The dealer was dealt a natural Blackjack and the player was not. */
    DEALER_BLACKJACK,

    /** Equal scores, or both dealt a natural Blackjack. The bet is returned. */
    PUSH,
}

/**
 * A game of Blackjack: the player's chips and the current round. Immutable; every action returns
 * the next state.
 *
 * Actions that are not allowed in the current state (see [canHit], [canPlaceBet] and so on) return
 * the game unchanged, so a finished round cannot be changed by further actions.
 *
 * The bet is taken from [chips] when it is placed (and again when doubling); the payout is added
 * when the round is settled.
 *
 * @property bet the stake in the current round; 0 while betting.
 * @property deck the cards not yet dealt this round. Each round is dealt from a new deck.
 */
data class BlackjackGame(
    val chips: Int,
    val bet: Int,
    val playerHand: Hand,
    val dealerHand: Hand,
    val deck: Deck,
    val phase: RoundPhase,
) {
    /** The round is over and the player cannot afford the minimum bet; only a new game is left. */
    val isGameOver: Boolean
        get() = phase is RoundPhase.Finished && chips < MIN_BET

    /** The dealer's second card stays face down until the player's turn ends. */
    val isDealerHoleCardHidden: Boolean
        get() = phase == RoundPhase.PlayerTurn

    val canHit: Boolean
        get() = phase == RoundPhase.PlayerTurn

    val canStand: Boolean
        get() = phase == RoundPhase.PlayerTurn

    /** Only on the first two cards, and only if the player can match the bet. */
    val canDouble: Boolean
        get() = phase == RoundPhase.PlayerTurn && playerHand.cards.size == 2 && chips >= bet

    val canStartNextRound: Boolean
        get() = phase is RoundPhase.Finished && !isGameOver

    fun canPlaceBet(amount: Int): Boolean = phase == RoundPhase.Betting && amount in MIN_BET..chips

    /**
     * Places a bet of [amount] and deals from [deck]: two cards each, alternating, the player
     * first. If either side has a natural Blackjack, the round is settled at once.
     */
    fun placeBet(amount: Int, deck: Deck): BlackjackGame {
        if (!canPlaceBet(amount)) return this
        var remaining = deck
        fun draw(): Card = remaining.draw().let { (card, rest) -> remaining = rest; card }

        val playerFirst = draw()
        val dealerFirst = draw()
        val playerSecond = draw()
        val dealerSecond = draw()
        val dealt = copy(
            chips = chips - amount,
            bet = amount,
            playerHand = Hand(listOf(playerFirst, playerSecond)),
            dealerHand = Hand(listOf(dealerFirst, dealerSecond)),
            deck = remaining,
            phase = RoundPhase.PlayerTurn,
        )
        val playerNatural = dealt.playerHand.isBlackjack
        val dealerNatural = dealt.dealerHand.isBlackjack
        return when {
            playerNatural && dealerNatural -> dealt.settle(RoundOutcome.PUSH)
            playerNatural -> dealt.settle(RoundOutcome.PLAYER_BLACKJACK)
            dealerNatural -> dealt.settle(RoundOutcome.DEALER_BLACKJACK)
            else -> dealt
        }
    }

    /** Draws a card for the player; going over 21 loses the round at once. */
    fun hit(): BlackjackGame {
        if (!canHit) return this
        val next = drawForPlayer()
        return if (next.playerHand.isBust) next.settle(RoundOutcome.PLAYER_BUST) else next
    }

    /** Ends the player's turn: the dealer plays and the round is settled. */
    fun stand(): BlackjackGame {
        if (!canStand) return this
        return playDealer().settleByScore()
    }

    /** Doubles the bet and draws exactly one more card; then the dealer plays, unless the player busts. */
    fun double(): BlackjackGame {
        if (!canDouble) return this
        val next = copy(chips = chips - bet, bet = bet * 2).drawForPlayer()
        return if (next.playerHand.isBust) next.settle(RoundOutcome.PLAYER_BUST) else next.playDealer().settleByScore()
    }

    /** Starts the next round with the current chips. */
    fun nextRound(): BlackjackGame = if (canStartNextRound) startRound(chips) else this

    private fun drawForPlayer(): BlackjackGame {
        val (card, rest) = deck.draw()
        return copy(playerHand = playerHand + card, deck = rest)
    }

    /** The dealer hits below 17 and stands on 17 or more (a soft 17 included). */
    private fun playDealer(): BlackjackGame {
        var game = this
        while (game.dealerHand.score < DEALER_STANDS_ON) {
            val (card, rest) = game.deck.draw()
            game = game.copy(dealerHand = game.dealerHand + card, deck = rest)
        }
        return game
    }

    private fun settleByScore(): BlackjackGame {
        val player = playerHand.score
        val dealer = dealerHand.score
        val outcome = when {
            dealerHand.isBust -> RoundOutcome.DEALER_BUST
            player > dealer -> RoundOutcome.PLAYER_WIN
            player < dealer -> RoundOutcome.DEALER_WIN
            else -> RoundOutcome.PUSH
        }
        return settle(outcome)
    }

    private fun settle(outcome: RoundOutcome): BlackjackGame {
        val payout = payout(outcome, bet)
        return copy(chips = chips + payout, phase = RoundPhase.Finished(outcome, payout))
    }

    companion object {
        const val STARTING_CHIPS = 100
        const val MIN_BET = 5
        const val DEALER_STANDS_ON = 17

        /** A new game: [STARTING_CHIPS] chips, waiting for the first bet. */
        fun newGame(): BlackjackGame = startRound(STARTING_CHIPS)

        private fun startRound(chips: Int): BlackjackGame =
            BlackjackGame(
                chips = chips,
                bet = 0,
                playerHand = Hand.EMPTY,
                dealerHand = Hand.EMPTY,
                deck = Deck.EMPTY,
                phase = RoundPhase.Betting,
            )

        /**
         * What is paid back for [outcome] on a [bet]: the bet plus 1:1 winnings for a win, plus
         * 3:2 winnings (rounded down to whole chips) for a natural Blackjack, the bet alone for a
         * push, and nothing for a loss.
         */
        fun payout(outcome: RoundOutcome, bet: Int): Int =
            when (outcome) {
                RoundOutcome.PLAYER_BLACKJACK -> bet + bet * 3 / 2
                RoundOutcome.PLAYER_WIN, RoundOutcome.DEALER_BUST -> bet * 2
                RoundOutcome.PUSH -> bet
                RoundOutcome.PLAYER_BUST, RoundOutcome.DEALER_WIN, RoundOutcome.DEALER_BLACKJACK -> 0
            }
    }
}
