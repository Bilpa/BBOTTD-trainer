package org.example.bbottd_trainer.blackjack

/** The status line under the table: what to do now, or how the round ended. */
fun statusText(game: BlackjackGame): String =
    when (val phase = game.phase) {
        RoundPhase.Betting -> "Place your bet."
        RoundPhase.PlayerTurn ->
            if (game.canDouble) "Your turn: hit, stand or double." else "Your turn: hit or stand."
        is RoundPhase.Finished -> {
            val won = phase.payout - game.bet
            val lost = game.bet
            val result = when (phase.outcome) {
                RoundOutcome.PLAYER_BLACKJACK -> "Blackjack! You win $won chips."
                RoundOutcome.PLAYER_WIN -> "You win $won chips."
                RoundOutcome.DEALER_BUST -> "Dealer busts. You win $won chips."
                RoundOutcome.PLAYER_BUST -> "Bust! You lose $lost chips."
                RoundOutcome.DEALER_WIN -> "Dealer wins. You lose $lost chips."
                RoundOutcome.DEALER_BLACKJACK -> "Dealer has Blackjack. You lose $lost chips."
                RoundOutcome.PUSH -> "Push. Your bet of $lost chips is returned."
            }
            if (game.isGameOver) "$result You are out of chips." else result
        }
    }

/**
 * The dealer's score as shown: only the face-up card counts while the second card is hidden,
 * so the hidden card is not given away.
 */
fun visibleDealerScore(game: BlackjackGame): Int =
    if (game.isDealerHoleCardHidden) Hand(game.dealerHand.cards.take(1)).score else game.dealerHand.score
