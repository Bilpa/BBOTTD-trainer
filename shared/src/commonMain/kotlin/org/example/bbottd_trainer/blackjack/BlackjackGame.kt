package org.example.bbottd_trainer.blackjack

/** Where a round is. The dealer plays instantly, so there is no separate dealer-turn phase. */
sealed interface RoundPhase {
    /** Waiting for the player's bet; no cards are dealt. */
    data object Betting : RoundPhase

    /**
     * The player plays their hands one at a time (see [BlackjackGame.activeHand]); the dealer's
     * second card is hidden.
     */
    data object PlayerTurn : RoundPhase

    /** Every hand is settled; each hand's result is in [PlayerHand.result]. */
    data object Finished : RoundPhase
}

enum class RoundOutcome {
    /** The player was dealt a natural Blackjack and the dealer was not. Pays 3:2. */
    PLAYER_BLACKJACK,

    /** The hand's score beat the dealer's. Pays 1:1. */
    PLAYER_WIN,

    /** The dealer went over 21. Pays 1:1. */
    DEALER_BUST,

    /** The hand went over 21; it loses whatever the dealer does. */
    PLAYER_BUST,

    /** The dealer's score beat the hand's. */
    DEALER_WIN,

    /** The dealer was dealt a natural Blackjack and the player was not. */
    DEALER_BLACKJACK,

    /** Equal scores, or both dealt a natural Blackjack. The bet is returned. */
    PUSH,
}

/**
 * How a hand ended. [payout] is what was paid back: the bet plus winnings on a win, the bet on a
 * push, and 0 on a loss.
 */
data class HandResult(val outcome: RoundOutcome, val payout: Int)

/**
 * One of the player's hands. There is one hand per round, or two after a split.
 *
 * @property bet the stake on this hand (doubled if the hand was doubled).
 * @property isComplete the player is done with this hand: stood, doubled, went bust, or it is a
 *   split ace.
 * @property result set once the hand is settled.
 */
data class PlayerHand(
    val cards: Hand,
    val bet: Int,
    val isComplete: Boolean = false,
    val result: HandResult? = null,
) {
    /** Marks the hand complete; a bust hand is settled at once, since it loses whatever the dealer does. */
    internal fun complete(): PlayerHand =
        if (cards.isBust) {
            copy(isComplete = true, result = HandResult(RoundOutcome.PLAYER_BUST, payout = 0))
        } else {
            copy(isComplete = true)
        }
}

/**
 * A game of Blackjack: the player's chips and the current round. Immutable; every action returns
 * the next state.
 *
 * Actions that are not allowed in the current state (see [canHit], [canSplit] and so on) return
 * the game unchanged, so a finished round cannot be changed by further actions.
 *
 * Bets are taken from [chips] when placed (and again when doubling or splitting); payouts are
 * added when the round is settled.
 *
 * Split rules: the first two cards may be split when they have the same value (so any two of
 * 10, J, Q and K) and the player can match the bet. Only one split per round. Each split hand is dealt a second card; split aces get
 * only that card. Doubling after a split is allowed. A two-card 21 on a split hand pays 1:1, not
 * 3:2.
 *
 * @property hands the player's hands this round: none while betting, one, or two after a split.
 * @property activeHandIndex the hand being played during [RoundPhase.PlayerTurn].
 * @property deck the cards not yet dealt this round. Each round is dealt from a new deck.
 */
data class BlackjackGame(
    val chips: Int,
    val hands: List<PlayerHand>,
    val activeHandIndex: Int,
    val dealerHand: Hand,
    val deck: Deck,
    val phase: RoundPhase,
) {
    /** The total stake on the table this round. */
    val bet: Int
        get() = hands.sumOf { it.bet }

    /** The hand the player is playing, during their turn. */
    val activeHand: PlayerHand?
        get() = if (phase == RoundPhase.PlayerTurn) hands.getOrNull(activeHandIndex) else null

    /**
     * The player cannot afford the minimum bet and no round is being played; only a new game is
     * left. This can also be the case while betting, when the game resumes with too few chips.
     */
    val isGameOver: Boolean
        get() = phase != RoundPhase.PlayerTurn && chips < MIN_BET

    /** The dealer's second card stays face down until the player's turn ends. */
    val isDealerHoleCardHidden: Boolean
        get() = phase == RoundPhase.PlayerTurn

    val canHit: Boolean
        get() = activeHand != null

    val canStand: Boolean
        get() = activeHand != null

    /** Only on a hand's first two cards, and only if the player can match its bet. */
    val canDouble: Boolean
        get() = activeHand?.let { it.cards.cards.size == 2 && chips >= it.bet } ?: false

    /**
     * Only on the first two cards of the round, a pair of the same value, once per round. Any two
     * ten-value cards (10, J, Q, K) count as a pair; otherwise the value is the rank.
     */
    val canSplit: Boolean
        get() {
            val hand = activeHand ?: return false
            val cards = hand.cards.cards
            return hands.size == 1 && cards.size == 2 && cards[0].rank.value == cards[1].rank.value &&
                chips >= hand.bet
        }

    val canStartNextRound: Boolean
        get() = phase == RoundPhase.Finished && !isGameOver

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
            hands = listOf(PlayerHand(Hand(listOf(playerFirst, playerSecond)), bet = amount)),
            activeHandIndex = 0,
            dealerHand = Hand(listOf(dealerFirst, dealerSecond)),
            deck = remaining,
            phase = RoundPhase.PlayerTurn,
        )
        val playerNatural = dealt.hands.single().cards.isBlackjack
        val dealerNatural = dealt.dealerHand.isBlackjack
        return when {
            playerNatural && dealerNatural -> dealt.settleEveryHand(RoundOutcome.PUSH)
            playerNatural -> dealt.settleEveryHand(RoundOutcome.PLAYER_BLACKJACK)
            dealerNatural -> dealt.settleEveryHand(RoundOutcome.DEALER_BLACKJACK)
            else -> dealt
        }
    }

    /** Draws a card for the active hand; going over 21 loses that hand at once. */
    fun hit(): BlackjackGame {
        val hand = activeHand ?: return this
        val (card, rest) = deck.draw()
        val drawn = hand.copy(cards = hand.cards + card)
        val next = copy(deck = rest)
        return if (drawn.cards.isBust) next.completeActiveHand(drawn) else next.replaceActiveHand(drawn)
    }

    /** Finishes the active hand as it is. */
    fun stand(): BlackjackGame {
        val hand = activeHand ?: return this
        return completeActiveHand(hand)
    }

    /** Doubles the active hand's bet and draws exactly one more card for it, which finishes it. */
    fun double(): BlackjackGame {
        if (!canDouble) return this
        val hand = activeHand ?: return this
        val (card, rest) = deck.draw()
        val doubled = hand.copy(cards = hand.cards + card, bet = hand.bet * 2)
        return copy(chips = chips - hand.bet, deck = rest).completeActiveHand(doubled)
    }

    /**
     * Splits the pair into two hands with a bet each, and deals each a second card. The first
     * hand is played first. Split aces get only that card, so both are finished at once.
     */
    fun split(): BlackjackGame {
        if (!canSplit) return this
        val hand = activeHand ?: return this
        val (first, second) = hand.cards.cards
        val (firstDraw, afterFirst) = deck.draw()
        val (secondDraw, afterSecond) = afterFirst.draw()
        val splitAces = first.rank == Rank.ACE
        val newHands = listOf(Hand(listOf(first, firstDraw)), Hand(listOf(second, secondDraw))).map {
            // Naturals are only checked at the deal, so a two-card 21 here pays like any 21.
            val splitHand = PlayerHand(it, bet = hand.bet)
            if (splitAces) splitHand.complete() else splitHand
        }
        val next = copy(chips = chips - hand.bet, hands = newHands, activeHandIndex = 0, deck = afterSecond)
        return if (splitAces) next.finishRound() else next
    }

    /** Starts the next round with the current chips. */
    fun nextRound(): BlackjackGame = if (canStartNextRound) startRound(chips) else this

    private fun replaceActiveHand(hand: PlayerHand): BlackjackGame =
        copy(hands = hands.mapIndexed { index, it -> if (index == activeHandIndex) hand else it })

    /** Marks the active hand finished and moves on to the next hand, or ends the player's turn. */
    private fun completeActiveHand(hand: PlayerHand): BlackjackGame {
        val next = replaceActiveHand(hand.complete())
        val nextIndex = next.hands.indexOfFirst { !it.isComplete }
        return if (nextIndex >= 0) next.copy(activeHandIndex = nextIndex) else next.finishRound()
    }

    /**
     * Ends the player's turn: unless every hand went bust, the dealer plays, then each open hand
     * is settled against the dealer.
     */
    private fun finishRound(): BlackjackGame {
        val dealerPlays = hands.any { it.result == null }
        val played = if (dealerPlays) playDealer() else this
        val settled = played.hands.map { if (it.result != null) it else it.copy(result = played.resultByScore(it)) }
        return played.copy(
            chips = played.chips + settled.sumOf { it.result?.payout ?: 0 },
            hands = settled,
            phase = RoundPhase.Finished,
        )
    }

    /** Settles every hand with [outcome]: used for naturals, which end the round at the deal. */
    private fun settleEveryHand(outcome: RoundOutcome): BlackjackGame {
        val settled = hands.map {
            it.copy(isComplete = true, result = HandResult(outcome, payout(outcome, it.bet)))
        }
        return copy(
            chips = chips + settled.sumOf { it.result?.payout ?: 0 },
            hands = settled,
            phase = RoundPhase.Finished,
        )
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

    private fun resultByScore(hand: PlayerHand): HandResult {
        val player = hand.cards.score
        val dealer = dealerHand.score
        val outcome = when {
            hand.cards.isBust -> RoundOutcome.PLAYER_BUST
            dealerHand.isBust -> RoundOutcome.DEALER_BUST
            player > dealer -> RoundOutcome.PLAYER_WIN
            player < dealer -> RoundOutcome.DEALER_WIN
            else -> RoundOutcome.PUSH
        }
        return HandResult(outcome, payout(outcome, hand.bet))
    }

    companion object {
        const val STARTING_CHIPS = 100
        const val MIN_BET = 5
        const val DEALER_STANDS_ON = 17

        /** A new game: [STARTING_CHIPS] chips, waiting for the first bet. */
        fun newGame(): BlackjackGame = startRound(STARTING_CHIPS)

        /** A game continued with remembered [chips], waiting for a bet. */
        fun resume(chips: Int): BlackjackGame = startRound(chips.coerceAtLeast(0))

        private fun startRound(chips: Int): BlackjackGame =
            BlackjackGame(
                chips = chips,
                hands = emptyList(),
                activeHandIndex = 0,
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
