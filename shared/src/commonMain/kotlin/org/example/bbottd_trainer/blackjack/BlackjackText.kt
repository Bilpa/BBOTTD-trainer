package org.example.bbottd_trainer.blackjack

import kotlin.math.absoluteValue

/** The status line on the table: what to do now, or how the round ended. */
fun statusText(game: BlackjackGame): String =
    when (game.phase) {
        RoundPhase.Betting ->
            if (game.isGameOver) "You are out of chips. Start a new game." else "Place your bet."
        RoundPhase.PlayerTurn -> turnText(game)
        RoundPhase.Finished -> {
            val result = game.hands.singleOrNull()?.let(::singleHandResultText) ?: splitResultText(game)
            if (game.isGameOver) "$result You are out of chips. Start a new game." else result
        }
    }

/** For example "Your turn: hit, stand or double." or, after a split, "Hand 1 of 2: hit or stand." */
private fun turnText(game: BlackjackGame): String {
    val options = buildList {
        add("hit")
        add("stand")
        if (game.canDouble) add("double")
        if (game.canSplit) add("split")
    }
    val choices = options.dropLast(1).joinToString(", ") + " or " + options.last()
    val who = if (game.hands.size > 1) "Hand ${game.activeHandIndex + 1} of ${game.hands.size}" else "Your turn"
    return "$who: $choices."
}

private fun singleHandResultText(hand: PlayerHand): String {
    val result = hand.result ?: return ""
    val won = result.payout - hand.bet
    val lost = hand.bet
    return when (result.outcome) {
        RoundOutcome.PLAYER_BLACKJACK -> "Blackjack! You win $won chips."
        RoundOutcome.PLAYER_WIN -> "You win $won chips."
        RoundOutcome.DEALER_BUST -> "Dealer busts. You win $won chips."
        RoundOutcome.PLAYER_BUST -> "Bust! You lose $lost chips."
        RoundOutcome.DEALER_WIN -> "Dealer wins. You lose $lost chips."
        RoundOutcome.DEALER_BLACKJACK -> "Dealer has Blackjack. You lose $lost chips."
        RoundOutcome.PUSH -> "Push. Your bet of $lost chips is returned."
    }
}

/** After a split the hands show their own results, so the status line sums them up. */
private fun splitResultText(game: BlackjackGame): String {
    val net = game.hands.sumOf { (it.result?.payout ?: 0) - it.bet }
    return when {
        net > 0 -> "Round over. You win $net chips in total."
        net < 0 -> "Round over. You lose ${net.absoluteValue} chips in total."
        else -> "Round over. You break even."
    }
}

/** A short result shown under a settled hand, such as "Win +10" or "Bust −10". */
fun handResultLabel(hand: PlayerHand): String? {
    val result = hand.result ?: return null
    val net = result.payout - hand.bet
    val amount = when {
        net > 0 -> "+$net"
        net < 0 -> "−${net.absoluteValue}"
        else -> "±0"
    }
    val label = when (result.outcome) {
        RoundOutcome.PLAYER_BLACKJACK -> "Blackjack!"
        RoundOutcome.PLAYER_WIN -> "Win"
        RoundOutcome.DEALER_BUST -> "Dealer busts"
        RoundOutcome.PLAYER_BUST -> "Bust"
        RoundOutcome.DEALER_WIN -> "Lose"
        RoundOutcome.DEALER_BLACKJACK -> "Dealer Blackjack"
        RoundOutcome.PUSH -> "Push"
    }
    return "$label $amount"
}

/**
 * The dealer's score as shown: only the face-up card counts while the second card is hidden,
 * so the hidden card is not given away.
 */
fun visibleDealerScore(game: BlackjackGame): Int =
    if (game.isDealerHoleCardHidden) Hand(game.dealerHand.cards.take(1)).score else game.dealerHand.score
