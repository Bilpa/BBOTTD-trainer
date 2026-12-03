package org.example.bbottd_trainer.hookers

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HookersStateHolderTest {

    private fun holder(seed: Int = 1) = HookersStateHolder(random = Random(seed))

    private val HookersStateHolder.current: HookersUiState get() = state.value

    private fun HookersStateHolder.send(vararg actions: HookersAction) = actions.forEach(::onAction)

    @Test
    fun startsReadyWithNothingHeld() {
        val holder = holder()

        assertEquals(HookersPhase.READY, holder.current.game.phase)
        assertFalse(holder.current.holdingUp)
    }

    @Test
    fun theControlCannotBeHeldBeforeTheRoundStarts() {
        val holder = holder()

        holder.send(HookersAction.PressUp)

        assertFalse(holder.current.holdingUp)
    }

    @Test
    fun holdingMovesTheZoneUpAndReleasingLetsItSink() {
        val holder = holder()
        holder.send(HookersAction.Start)
        val start = holder.current.game.zoneTop

        holder.send(HookersAction.PressUp, HookersAction.Frame(0.1))
        val raised = holder.current.game.zoneTop
        assertTrue(raised < start)

        holder.send(HookersAction.ReleaseUp, HookersAction.Frame(0.1))
        assertTrue(holder.current.game.zoneTop > raised)
    }

    @Test
    fun repeatedKeyDownsKeepTheControlHeld() {
        val holder = holder()
        holder.send(HookersAction.Start, HookersAction.PressUp, HookersAction.PressUp, HookersAction.PressUp)

        assertTrue(holder.current.holdingUp)
        holder.send(HookersAction.ReleaseUp)
        assertFalse(holder.current.holdingUp)
    }

    @Test
    fun releasingWhenNothingIsHeldDoesNothing() {
        val holder = holder()
        holder.send(HookersAction.Start)
        val before = holder.current

        holder.send(HookersAction.ReleaseUp)

        assertEquals(before, holder.current)
    }

    @Test
    fun startingAgainClearsTheHeldControl() {
        val holder = holder()
        holder.send(HookersAction.Start, HookersAction.PressUp)

        holder.send(HookersAction.Start)

        assertFalse(holder.current.holdingUp)
        assertEquals(HookersPhase.PLAYING, holder.current.game.phase)
    }

    @Test
    fun whenTheRoundEndsNothingIsHeld() {
        // A short round that runs out quickly.
        val holder = HookersStateHolder(HookersConfig(roundTime = 0.2), Random(1))
        holder.send(HookersAction.Start, HookersAction.PressUp)

        repeat(5) { holder.send(HookersAction.Frame(0.1)) }

        assertTrue(holder.current.game.isOver)
        assertFalse(holder.current.holdingUp)
    }

    @Test
    fun framesBeforeTheStartChangeNothing() {
        val holder = holder()
        val before = holder.current

        holder.send(HookersAction.Frame(0.1))

        assertEquals(before, holder.current)
    }

    // --- Text ------------------------------------------------------------------------------

    @Test
    fun theStatusLineFollowsTheRound() {
        val ready = HookersGame.ready()
        assertEquals("Press Start when you are ready.", statusText(ready))

        val inZone = ready.copy(phase = HookersPhase.PLAYING, zoneTop = 0.5, fish = ready.fish.copy(top = 0.6))
        assertEquals("Keep the fish inside the zone!", statusText(inZone))
        assertEquals("Get the fish back into the zone!", statusText(inZone.copy(zoneTop = 0.0)))

        assertEquals("You caught the fish!", statusText(ready.copy(phase = HookersPhase.CAUGHT)))
        assertEquals("The fish got away.", statusText(ready.copy(phase = HookersPhase.ESCAPED)))
    }

    @Test
    fun theInstructionUsesTheConfiguredTimes() {
        assertEquals(
            "Hold the button (or Space or the Up arrow) to move the zone up; let go and it sinks. " +
                "Keep the fish inside the zone for 2 seconds before the 30 seconds run out.",
            instructionText(HookersGame.ready()),
        )
    }

    @Test
    fun timeAndProgressAreShownInWholeNumbers() {
        val game = HookersGame.ready().copy(timeLeft = 12.3, progress = 0.5)

        assertEquals("Time left: 13 s", timeLeftText(game))
        assertEquals("Catch: 25 %", progressText(game))
        assertEquals("Time left: 0 s", timeLeftText(game.copy(timeLeft = 0.0)))
    }
}
