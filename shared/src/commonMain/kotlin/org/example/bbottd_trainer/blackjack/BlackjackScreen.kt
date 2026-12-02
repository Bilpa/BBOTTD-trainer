package org.example.bbottd_trainer.blackjack

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CardWidth = 64.dp
private val CardHeight = 92.dp
private val CardShape = RoundedCornerShape(6.dp)
private val TableMaxWidth = 720.dp

// Cards look like real cards (white, with red and black suits) in both themes.
private val CardFaceColor = Color(0xFFFAFAFA)
private val CardEdge = Color(0xFF9E9E9E)
private val RedSuit = Color(0xFFC62828)
private val BlackSuit = Color(0xFF212121)

// The table looks the same in both themes: green felt, a wooden rail, light text.
private val TableShape = RoundedCornerShape(28.dp)
private val TableRailWidth = 8.dp
private val TableRail = Color(0xFF5D4037)
private val FeltCentre = Color(0xFF2E7D4F)
private val FeltEdge = Color(0xFF1B5E37)
private val FeltText = Color(0xFFF1F8E9)
private val FeltPrint = Color(0xFFE6C76A)
private val ActiveHandShape = RoundedCornerShape(10.dp)

/**
 * The Blackjack screen: the dealer's and the player's hands, the chips, a status line, and the
 * controls for the current phase. [onBack] returns to the editor.
 *
 * Renders [state] and reports buttons through [onAction]; the rules are in [BlackjackGame].
 */
@Composable
fun BlackjackScreen(
    state: BlackjackUiState,
    onAction: (BlackjackAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val game = state.game
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = TableMaxWidth).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Header(state, onAction, onBack)
            state.saveError?.let { error ->
                Text(
                    text = "The chip count could not be saved: $error",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Table {
                HandArea(
                    title = "Dealer",
                    score = if (game.dealerHand.cards.isEmpty()) null else visibleDealerScore(game),
                    cards = game.dealerHand.cards,
                    hiddenIndex = if (game.isDealerHoleCardHidden) 1 else null,
                )
                Text(
                    text = "BLACKJACK PAYS 3 TO 2",
                    color = FeltPrint,
                    style = MaterialTheme.typography.labelLarge,
                    letterSpacing = 2.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
                )
                PlayerHands(game)
                Text(
                    text = statusText(game),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Controls(state, onAction)
        }
    }
}

/**
 * The table: green felt inside a wooden rail, the same in both themes. Text on it defaults to a
 * light colour. The buttons stay off the felt, so they keep the theme's colours and contrast.
 */
@Composable
private fun Table(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TableShape)
            .background(Brush.radialGradient(listOf(FeltCentre, FeltEdge)))
            .border(TableRailWidth, TableRail, TableShape)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides FeltText) { content() }
    }
}

/**
 * The top bar: Back to editor and New game, the title, and the chips. New game is always
 * available; it is the filled, prominent button once the player is out of chips, since it is then
 * the only way on.
 */
@Composable
private fun Header(state: BlackjackUiState, onAction: (BlackjackAction) -> Unit, onBack: () -> Unit) {
    val game = state.game
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack) { Text("Back to editor") }
            val startNewGame = { onAction(BlackjackAction.NewGame) }
            if (game.isGameOver) {
                Button(onClick = startNewGame) { Text("New game") }
            } else {
                OutlinedButton(onClick = startNewGame) { Text("New game") }
            }
        }
        Text("Blackjack", style = MaterialTheme.typography.headlineSmall)
        Column {
            Text(
                text = if (state.isLoading) "Chips: …" else "Chips: ${game.chips}",
                style = MaterialTheme.typography.titleMedium,
            )
            if (game.bet > 0) {
                Text(
                    "Bet: ${game.bet}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The player's side of the table: one hand labelled "You", or after a split two hands side by
 * side, each with its bet and, once settled, its result. The hand being played is outlined.
 */
@Composable
private fun PlayerHands(game: BlackjackGame) {
    val hands = game.hands
    if (hands.size <= 1) {
        val hand = hands.firstOrNull()
        HandArea(title = "You", score = hand?.cards?.score, cards = hand?.cards?.cards.orEmpty())
        return
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        hands.forEachIndexed { index, hand ->
            val active = game.activeHand != null && index == game.activeHandIndex
            HandArea(
                title = "Hand ${index + 1}",
                score = hand.cards.score,
                cards = hand.cards.cards,
                note = listOfNotNull("Bet ${hand.bet}", handResultLabel(hand)).joinToString(" · "),
                modifier = Modifier
                    .border(2.dp, if (active) FeltPrint else Color.Transparent, ActiveHandShape)
                    .padding(10.dp),
            )
        }
    }
}

/**
 * One hand on the table: its name, its score (as far as it is visible), an optional [note] such
 * as the bet and result, and its cards. The card at [hiddenIndex], if any, is shown face down.
 */
@Composable
private fun HandArea(
    title: String,
    score: Int?,
    cards: List<Card>,
    hiddenIndex: Int? = null,
    note: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (score == null) title else "$title: $score",
            style = MaterialTheme.typography.titleMedium,
        )
        if (note != null) {
            Text(text = note, color = FeltPrint, style = MaterialTheme.typography.bodyMedium)
        }
        FlowRow(
            // Keeps the layout steady while there are no cards (during betting).
            modifier = Modifier.heightIn(min = CardHeight),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cards.forEachIndexed { index, card ->
                if (index == hiddenIndex) CardBack() else CardFace(card)
            }
        }
    }
}

@Composable
private fun CardFace(card: Card) {
    val suitColor = if (card.suit.isRed) RedSuit else BlackSuit
    Box(
        modifier = Modifier
            .size(CardWidth, CardHeight)
            .clip(CardShape)
            .background(CardFaceColor)
            .border(1.dp, CardEdge, CardShape)
            .clearAndSetSemantics { contentDescription = card.displayName },
    ) {
        Text(
            text = "${card.rank.label}\n${card.suit.symbol}",
            color = suitColor,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 4.dp),
        )
        Text(
            text = card.suit.symbol,
            color = suitColor,
            fontSize = 30.sp,
            modifier = Modifier.align(Alignment.Center).padding(top = 14.dp),
        )
    }
}

@Composable
private fun CardBack() {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(CardWidth, CardHeight)
            .clip(CardShape)
            .background(CardFaceColor)
            .border(1.dp, CardEdge, CardShape)
            .padding(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(primary)
            .clearAndSetSemantics { contentDescription = "Hidden card" },
    )
}

/** The buttons for the current phase; Hit, Stand, Double and Split exist only during the player's turn. */
@Composable
private fun Controls(state: BlackjackUiState, onAction: (BlackjackAction) -> Unit) {
    val game = state.game
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        when (game.phase) {
            RoundPhase.Betting -> BetSelector(state, onAction)
            RoundPhase.PlayerTurn -> {
                Button(onClick = { onAction(BlackjackAction.Hit) }) { Text("Hit") }
                Button(onClick = { onAction(BlackjackAction.Stand) }) { Text("Stand") }
                OutlinedButton(
                    onClick = { onAction(BlackjackAction.Double) },
                    enabled = game.canDouble,
                ) { Text("Double") }
                OutlinedButton(
                    onClick = { onAction(BlackjackAction.Split) },
                    enabled = game.canSplit,
                ) { Text("Split") }
            }
            // New game is in the header; when the game is over it is the only way on.
            RoundPhase.Finished -> if (game.canStartNextRound) {
                Button(onClick = { onAction(BlackjackAction.NextRound) }) { Text("Next round") }
            }
        }
    }
}

@Composable
private fun BetSelector(state: BlackjackUiState, onAction: (BlackjackAction) -> Unit) {
    val game = state.game
    val bet = state.betAmount
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = { onAction(BlackjackAction.DecreaseBet) },
            enabled = bet > BlackjackGame.MIN_BET,
        ) { Text("−${BlackjackStateHolder.BET_STEP}") }
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = "Bet: $bet",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 88.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        OutlinedButton(
            onClick = { onAction(BlackjackAction.IncreaseBet) },
            enabled = bet + BlackjackStateHolder.BET_STEP <= game.chips,
        ) { Text("+${BlackjackStateHolder.BET_STEP}") }
    }
    Button(
        onClick = { onAction(BlackjackAction.PlaceBet) },
        enabled = !state.isLoading && game.canPlaceBet(bet),
    ) { Text("Place bet") }
}
