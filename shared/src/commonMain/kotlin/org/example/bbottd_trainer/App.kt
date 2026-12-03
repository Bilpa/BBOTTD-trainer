package org.example.bbottd_trainer

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.example.bbottd_trainer.blackjack.BlackjackScreen
import org.example.bbottd_trainer.blackjack.BlackjackStateHolder
import org.example.bbottd_trainer.blackjack.StoredBlackjackChips
import org.example.bbottd_trainer.data.SetupFiles
import org.example.bbottd_trainer.hookers.HookersScreen
import org.example.bbottd_trainer.hookers.HookersStateHolder
import org.example.bbottd_trainer.data.StoredEditorPreferences
import org.example.bbottd_trainer.data.StoredSetupRepository
import org.example.bbottd_trainer.data.TextStore
import org.example.bbottd_trainer.presentation.BoardStateHolder
import org.example.bbottd_trainer.ui.BoardScreen

/** The screens of the app. The editor is the home screen; minigames are opened from its toolbar. */
enum class AppScreen {
    EDITOR,
    BLACKJACK,
    HOOKERS,
}

/**
 * Shared root composable used by the Android, desktop and web entry points.
 *
 * Each entry point creates the [stateHolder] (see [rememberBoardStateHolder]) with its platform's
 * storage, so it can also send app-level actions such as a close request. [store] is that same
 * platform storage; minigames keep their remembered values (such as the Blackjack chip count) in
 * it.
 *
 * The theme is the user's remembered choice, or the system's light/dark setting if there is none.
 *
 * The current screen is plain UI state here; there is no navigation library. The editor's state
 * holder outlives every screen, so the editor is unchanged after a minigame. A minigame's state
 * holder lives only while its screen shows, so leaving it ends the round.
 */
@Composable
fun App(stateHolder: BoardStateHolder, store: TextStore) {
    val state by stateHolder.state.collectAsState()
    val darkTheme = state.darkTheme ?: isSystemInDarkTheme()
    var screen by remember { mutableStateOf(AppScreen.EDITOR) }
    // Outlives the minigame screens, so a save started just before leaving one still finishes.
    val appScope = rememberCoroutineScope()

    // The "Save changes?" prompt belongs to the editor screen. A close request during a minigame
    // can raise it, so go back to the editor where it can be answered.
    val promptShowing = state.unsavedChangesPrompt != null
    LaunchedEffect(promptShowing) {
        if (promptShowing) screen = AppScreen.EDITOR
    }

    MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()) {
        Surface(modifier = Modifier.fillMaxSize()) {
            val contentModifier = Modifier.safeContentPadding()
            when (screen) {
                AppScreen.EDITOR -> BoardScreen(
                    state = state,
                    darkTheme = darkTheme,
                    onAction = stateHolder::onAction,
                    onOpenScreen = { screen = it },
                    modifier = contentModifier,
                )
                AppScreen.BLACKJACK -> {
                    val blackjack = remember { BlackjackStateHolder(StoredBlackjackChips(store), appScope) }
                    val blackjackState by blackjack.state.collectAsState()
                    BlackjackScreen(
                        state = blackjackState,
                        onAction = blackjack::onAction,
                        onBack = { screen = AppScreen.EDITOR },
                        modifier = contentModifier,
                    )
                }
                AppScreen.HOOKERS -> {
                    val hookers = remember { HookersStateHolder() }
                    val hookersState by hookers.state.collectAsState()
                    HookersScreen(
                        state = hookersState,
                        onAction = hookers::onAction,
                        onBack = { screen = AppScreen.EDITOR },
                        modifier = contentModifier,
                    )
                }
            }
        }
    }
}

/**
 * Creates the editor's state holder once per composition, keeping saved setups and app settings
 * in [store] and exporting and importing setup files through [files]. It starts by reopening the
 * setup opened last.
 *
 * @param dugoutsVisibleByDefault whether the dugouts start visible. Android passes `false` because
 *   of limited screen space; the user can open them with the "Show dugouts" button.
 */
@Composable
fun rememberBoardStateHolder(
    store: TextStore,
    files: SetupFiles,
    dugoutsVisibleByDefault: Boolean = true,
): BoardStateHolder {
    val scope = rememberCoroutineScope()
    return remember(store) {
        BoardStateHolder(
            repository = StoredSetupRepository(store),
            preferences = StoredEditorPreferences(store),
            files = files,
            scope = scope,
            dugoutsVisible = dugoutsVisibleByDefault,
        )
    }
}
