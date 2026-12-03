package org.example.bbottd_trainer.hookers

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val EPSILON = 1e-9

private val config = HookersConfig()

/**
 * A round being played with the zone at [zoneTop] and the fish at [fishTop], keeping its
 * [velocity] (still by default) far longer than any test runs, so no randomness is used.
 */
private fun playing(
    zoneTop: Double,
    fishTop: Double,
    velocity: Double = 0.0,
    progress: Double = 0.0,
    timeLeft: Double = config.roundTime,
    gameConfig: HookersConfig = config,
): HookersGame =
    HookersGame.ready(gameConfig).copy(
        phase = HookersPhase.PLAYING,
        zoneTop = zoneTop,
        fish = Fish(top = fishTop, velocity = velocity, timeToCourseChange = 1_000.0),
        progress = progress,
        timeLeft = timeLeft,
    )

/** Whether [velocity] is a normal or a burst swimming speed under the default [config]. */
private fun isSwimmingSpeed(velocity: Double): Boolean {
    val speed = abs(velocity)
    val bursts = config.fishSpeeds.start * config.fishBurstSpeedMultiplier..
        config.fishSpeeds.endInclusive * config.fishBurstSpeedMultiplier
    return speed in config.fishSpeeds || speed in bursts
}

/** Runs [frames] updates of [dt] seconds each. */
private fun HookersGame.run(frames: Int, dt: Double, holdingUp: Boolean = false, random: Random = Random(0)): HookersGame {
    var game = this
    repeat(frames) { game = game.update(dt, holdingUp, random) }
    return game
}

class HookersGameTest {

    // --- Starting --------------------------------------------------------------------------

    @Test
    fun aNewRoundWaitsToBeStarted() {
        val game = HookersGame.ready()

        assertEquals(HookersPhase.READY, game.phase)
        assertEquals(0.0, game.progress)
        assertEquals(30.0, game.timeLeft)
    }

    @Test
    fun aRoundIsNotPlayedBeforeItStarts() {
        val ready = HookersGame.ready()

        assertSame(ready, ready.update(0.1, holdingUp = true, random = Random(1)))
    }

    @Test
    fun startingPlacesTheFishAndTheZoneInsideThePlayfield() {
        repeat(50) { seed ->
            val game = HookersGame.ready().start(Random(seed))

            assertEquals(HookersPhase.PLAYING, game.phase)
            assertTrue(game.fish.top in 0.0..game.fishMaxTop, "fish at ${game.fish.top}")
            assertEquals(game.zoneMaxTop, game.zoneTop, absoluteTolerance = EPSILON, message = "zone starts at the bottom")
            assertEquals(0.0, game.progress)
            assertEquals(config.roundTime, game.timeLeft)
            assertTrue(isSwimmingSpeed(game.fish.velocity), "speed ${game.fish.velocity}")
            assertTrue(
                game.fish.timeToCourseChange in config.fishCourseTimes ||
                    game.fish.timeToCourseChange in config.fishBurstTimes,
            )
        }
    }

    @Test
    fun theStartingSpeedsAreTheDpValuesForA400DpPlayfield() {
        assertEquals(180.0 / 400, config.zoneUpSpeed, absoluteTolerance = EPSILON)
        assertEquals(110.0 / 400, config.zoneDownSpeed, absoluteTolerance = EPSILON)
        assertEquals(125.0 / 400, config.fishSpeeds.start, absoluteTolerance = EPSILON)
        assertEquals(175.0 / 400, config.fishSpeeds.endInclusive, absoluteTolerance = EPSILON)
    }

    // --- The fish --------------------------------------------------------------------------

    @Test
    fun theFishStaysInsideThePlayfield() {
        // A long round, so the fish swims for a while without being caught or escaping.
        val long = config.copy(roundTime = 1_000.0, catchTime = 1_000.0)
        var game = HookersGame.ready(long).start(Random(3))
        val random = Random(4)
        repeat(20_000) {
            game = game.update(1.0 / 60, holdingUp = false, random = random)
            assertTrue(game.fish.top in 0.0..game.fishMaxTop, "fish at ${game.fish.top} after $it frames")
        }
    }

    @Test
    fun theFishMovesOverTime() {
        val game = HookersGame.ready().start(Random(5))

        val later = game.run(frames = 10, dt = 0.05)

        assertNotEquals(game.fish.top, later.fish.top)
    }

    @Test
    fun theFishMovesSmoothlyByItsVelocity() {
        val game = playing(zoneTop = 0.75, fishTop = 0.4, velocity = 0.2)

        val next = game.update(0.05, holdingUp = false, random = Random(0))

        assertEquals(0.41, next.fish.top, absoluteTolerance = EPSILON)
    }

    @Test
    fun theFishKeepsItsCourseUntilTheCourseTimeIsUp() {
        // No fleeing, so only the course time can change the course.
        val game = HookersGame.ready(config.copy(fishFleeChance = 0.0)).start(Random(6))
        val courseTime = game.fish.timeToCourseChange

        // Short of the course change: the speed is the same (the direction may flip at an edge).
        val before = game.run(frames = ((courseTime - 0.05) / 0.01).toInt(), dt = 0.01)
        assertEquals(abs(game.fish.velocity), abs(before.fish.velocity), absoluteTolerance = EPSILON)
    }

    @Test
    fun theFishChangesCourseWhenTheCourseTimeIsUp() {
        val fixedCourse = config.copy(fishCourseTimes = 0.5..0.5, fishPauseChance = 0.0, fishBurstChance = 0.0)
        val game = playing(zoneTop = 0.75, fishTop = 0.4, velocity = 0.2, gameConfig = fixedCourse)
            .copy(fish = Fish(top = 0.4, velocity = 0.2, timeToCourseChange = 0.5))

        val changed = game.run(frames = 6, dt = 0.1, random = Random(7))

        // A new course was picked: a new course time, and a speed from the configured range.
        assertTrue(changed.fish.timeToCourseChange > 0.0)
        assertTrue(abs(changed.fish.velocity) in fixedCourse.fishSpeeds)
    }

    @Test
    fun aCourseChangeCanMakeTheFishStopForAWhile() {
        val alwaysPauses = config.copy(fishPauseChance = 1.0)
        val game = playing(zoneTop = 0.75, fishTop = 0.4, gameConfig = alwaysPauses)
            .copy(fish = Fish(top = 0.4, velocity = 0.2, timeToCourseChange = 0.05))

        val paused = game.update(0.1, holdingUp = false, random = Random(9))

        assertEquals(0.0, paused.fish.velocity)
        assertTrue(paused.fish.timeToCourseChange in alwaysPauses.fishPauseTimes)
        val still = paused.update(0.1, holdingUp = false, random = Random(9))
        assertEquals(paused.fish.top, still.fish.top, "a stopped fish stays where it is")
    }

    @Test
    fun theFishStopsAndChangesCourseOftenOverARound() {
        val long = config.copy(roundTime = 1_000.0, catchTime = 1_000.0)
        val random = Random(10)
        var game = HookersGame.ready(long).start(random)
        var pauses = 0
        var courseChanges = 0
        repeat(30 * 60) {
            val next = game.update(1.0 / 60, holdingUp = false, random = random)
            if (next.fish.timeToCourseChange > game.fish.timeToCourseChange) {
                courseChanges++
                if (next.fish.velocity == 0.0) pauses++
            }
            game = next
        }
        // Over 30 s: a course change every 0.2–1.0 s, about a quarter of them pauses.
        assertTrue(courseChanges in 30..150, "$courseChanges course changes")
        assertTrue(pauses in 3..courseChanges / 2, "$pauses pauses")
    }

    @Test
    fun someCoursesAreShortFastBursts() {
        val alwaysBursts = config.copy(fishBurstChance = 1.0, fishPauseChance = 0.0)
        val game = playing(zoneTop = 0.75, fishTop = 0.3, gameConfig = alwaysBursts)
            .copy(fish = Fish(top = 0.3, velocity = 0.2, timeToCourseChange = 0.05))

        val bursting = game.update(0.1, holdingUp = false, random = Random(12))

        val multiplier = alwaysBursts.fishBurstSpeedMultiplier
        val burstSpeeds = alwaysBursts.fishSpeeds.start * multiplier..alwaysBursts.fishSpeeds.endInclusive * multiplier
        assertTrue(abs(bursting.fish.velocity) in burstSpeeds, "speed ${bursting.fish.velocity}")
        assertTrue(bursting.fish.timeToCourseChange in alwaysBursts.fishBurstTimes)
    }

    @Test
    fun aFishInTheZoneFleesAwayFromItsCentreWhenItChangesCourse() {
        val alwaysFlees = config.copy(fishFleeChance = 1.0)
        // Zone 0.40-0.65 (centre 0.525).
        val above = playing(zoneTop = 0.4, fishTop = 0.42, gameConfig = alwaysFlees)
            .copy(fish = Fish(top = 0.42, velocity = 0.0, timeToCourseChange = 0.01))
        val below = above.copy(fish = Fish(top = 0.6, velocity = 0.0, timeToCourseChange = 0.01))

        repeat(20) { seed ->
            // The direction is checked right after the course change; the zone barely moves.
            assertTrue(above.update(0.02, holdingUp = true, random = Random(seed)).fish.velocity < 0, "flees up")
            assertTrue(below.update(0.02, holdingUp = true, random = Random(seed)).fish.velocity > 0, "flees down")
        }
    }

    @Test
    fun theFishDartsAwayWhenTheZoneReachesIt() {
        val alwaysFlees = config.copy(fishFleeChance = 1.0)
        // The fish is still, just above the rising zone, with no course change due.
        val game = playing(zoneTop = 0.5, fishTop = 0.405, gameConfig = alwaysFlees)

        val reached = game.update(0.05, holdingUp = true, random = Random(13))

        assertTrue(reached.isFishInZone)
        assertTrue(reached.fish.velocity < 0, "swims up, away from the zone")
    }

    @Test
    fun aFishAtTheEdgeFleesTheOnlyWayOut() {
        val alwaysFlees = config.copy(fishFleeChance = 1.0)
        // At the very top, above the zone's centre: up is blocked, so it goes down.
        val game = playing(zoneTop = 0.0, fishTop = 0.0, gameConfig = alwaysFlees)
            .copy(fish = Fish(top = 0.0, velocity = 0.0, timeToCourseChange = 0.01))

        val next = game.update(0.02, holdingUp = true, random = Random(14))

        assertTrue(next.fish.velocity > 0)
    }

    @Test
    fun theFishNeverPausesInsideTheZone() {
        val wouldPause = config.copy(fishPauseChance = 1.0, fishFleeChance = 0.0)
        val game = playing(zoneTop = 0.4, fishTop = 0.5, gameConfig = wouldPause)
            .copy(fish = Fish(top = 0.5, velocity = 0.0, timeToCourseChange = 0.01))

        repeat(20) { seed ->
            assertNotEquals(0.0, game.update(0.02, holdingUp = true, random = Random(seed)).fish.velocity)
        }
    }

    @Test
    fun theFishTurnsBackAtTheEdges() {
        val atTop = playing(zoneTop = 0.75, fishTop = 0.01, velocity = -0.2)
        val bounced = atTop.update(0.1, holdingUp = false, random = Random(0))
        assertTrue(bounced.fish.velocity > 0, "swims down after reaching the top")
        assertTrue(bounced.fish.top >= 0.0)

        val atBottom = playing(zoneTop = 0.0, fishTop = config.let { 1 - it.fishHeight } - 0.01, velocity = 0.2)
        val bouncedDown = atBottom.update(0.1, holdingUp = false, random = Random(0))
        assertTrue(bouncedDown.fish.velocity < 0, "swims up after reaching the bottom")
        assertTrue(bouncedDown.fish.top <= bouncedDown.fishMaxTop)
    }

    // --- The catch zone --------------------------------------------------------------------

    @Test
    fun holdingMovesTheZoneUp() {
        val game = playing(zoneTop = 0.5, fishTop = 0.0)

        val next = game.update(0.1, holdingUp = true, random = Random(0))

        assertEquals(0.5 - config.zoneUpSpeed * 0.1, next.zoneTop, absoluteTolerance = EPSILON)
    }

    @Test
    fun releasingMovesTheZoneDown() {
        val game = playing(zoneTop = 0.3, fishTop = 0.0)

        val next = game.update(0.1, holdingUp = false, random = Random(0))

        assertEquals(0.3 + config.zoneDownSpeed * 0.1, next.zoneTop, absoluteTolerance = EPSILON)
    }

    @Test
    fun releasingSwitchesToDownwardMovementAtOnce() {
        val rising = playing(zoneTop = 0.5, fishTop = 0.0).update(0.1, holdingUp = true, random = Random(0))

        val next = rising.update(0.1, holdingUp = false, random = Random(0))

        assertTrue(next.zoneTop > rising.zoneTop)
    }

    @Test
    fun theZoneStaysInsideThePlayfield() {
        val top = playing(zoneTop = 0.05, fishTop = 0.9).run(frames = 20, dt = 0.1, holdingUp = true)
        assertEquals(0.0, top.zoneTop)

        val bottom = playing(zoneTop = 0.7, fishTop = 0.0).run(frames = 20, dt = 0.1, holdingUp = false)
        assertEquals(bottom.zoneMaxTop, bottom.zoneTop, absoluteTolerance = EPSILON)
    }

    // --- Catching --------------------------------------------------------------------------

    @Test
    fun overlapIsDetectedFromTheFishAndZoneSizes() {
        // Zone 0.50–0.75; fish 0.08 tall.
        assertTrue(playing(zoneTop = 0.5, fishTop = 0.6).isFishInZone, "inside")
        assertTrue(playing(zoneTop = 0.5, fishTop = 0.45).isFishInZone, "overlapping the top edge")
        assertTrue(playing(zoneTop = 0.5, fishTop = 0.74).isFishInZone, "overlapping the bottom edge")
        assertFalse(playing(zoneTop = 0.5, fishTop = 0.41).isFishInZone, "just above")
        assertFalse(playing(zoneTop = 0.5, fishTop = 0.76).isFishInZone, "just below")
    }

    @Test
    fun overlapFillsTheProgress() {
        // Holding keeps the zone over the still fish near the top.
        val game = playing(zoneTop = 0.0, fishTop = 0.05)

        val next = game.run(frames = 5, dt = 0.1, holdingUp = true)

        assertEquals(0.5, next.progress, absoluteTolerance = EPSILON)
    }

    @Test
    fun withoutOverlapTheProgressDrainsAtTheSameRate() {
        val game = playing(zoneTop = 0.75, fishTop = 0.0, progress = 1.0)

        val next = game.run(frames = 4, dt = 0.1)

        assertEquals(0.6, next.progress, absoluteTolerance = EPSILON)
    }

    @Test
    fun progressNeverGoesBelowZero() {
        val game = playing(zoneTop = 0.75, fishTop = 0.0, progress = 0.1)

        val next = game.run(frames = 10, dt = 0.1)

        assertEquals(0.0, next.progress)
    }

    @Test
    fun theFishIsCaughtWhenTheProgressIsFull() {
        val game = playing(zoneTop = 0.0, fishTop = 0.05)

        val almost = game.run(frames = 19, dt = 0.1, holdingUp = true)
        assertEquals(HookersPhase.PLAYING, almost.phase)

        val caught = almost.update(0.1, holdingUp = true, random = Random(0))
        assertEquals(HookersPhase.CAUGHT, caught.phase)
        assertEquals(1.0, caught.progressFraction)
    }

    @Test
    fun theFishEscapesWhenTheTimeRunsOut() {
        val game = playing(zoneTop = 0.75, fishTop = 0.0, timeLeft = 0.25)

        val next = game.run(frames = 3, dt = 0.1)

        assertEquals(HookersPhase.ESCAPED, next.phase)
        assertEquals(0.0, next.timeLeft)
    }

    @Test
    fun aCatchInTheLastFrameBeatsTheTimeRunningOut() {
        val game = playing(zoneTop = 0.0, fishTop = 0.05, progress = 1.95, timeLeft = 0.05)

        val next = game.update(0.1, holdingUp = true, random = Random(0))

        assertEquals(HookersPhase.CAUGHT, next.phase)
    }

    @Test
    fun aFinishedRoundIsNotChangedByUpdates() {
        val caught = playing(zoneTop = 0.0, fishTop = 0.05, progress = 1.95).update(0.1, true, Random(0))
        val escaped = playing(zoneTop = 0.75, fishTop = 0.0, timeLeft = 0.05).update(0.1, false, Random(0))

        assertSame(caught, caught.update(0.1, holdingUp = true, random = Random(1)))
        assertSame(escaped, escaped.update(0.1, holdingUp = false, random = Random(1)))
    }

    // --- Timing ----------------------------------------------------------------------------

    @Test
    fun longFramesAreShortenedSoNothingJumps() {
        val game = playing(zoneTop = 0.5, fishTop = 0.4, velocity = 0.2)

        val next = game.update(5.0, holdingUp = true, random = Random(0))

        assertEquals(0.5 - config.zoneUpSpeed * config.maxFrameTime, next.zoneTop, absoluteTolerance = EPSILON)
        assertEquals(0.4 + 0.2 * config.maxFrameTime, next.fish.top, absoluteTolerance = EPSILON)
        assertEquals(config.roundTime - config.maxFrameTime, next.timeLeft, absoluteTolerance = EPSILON)
    }

    @Test
    fun movementDependsOnTimeNotOnTheNumberOfFrames() {
        // No fleeing, so the fish does not react on a different frame when the zone reaches it.
        val game = playing(zoneTop = 0.5, fishTop = 0.2, velocity = 0.1, gameConfig = config.copy(fishFleeChance = 0.0))

        val at30fps = game.run(frames = 15, dt = 1.0 / 30, holdingUp = true)
        val at120fps = game.run(frames = 60, dt = 1.0 / 120, holdingUp = true)

        assertEquals(at30fps.zoneTop, at120fps.zoneTop, absoluteTolerance = 1e-9)
        assertEquals(at30fps.fish.top, at120fps.fish.top, absoluteTolerance = 1e-9)
        assertEquals(at30fps.timeLeft, at120fps.timeLeft, absoluteTolerance = 1e-9)
    }

    @Test
    fun zeroOrNegativeFrameTimesChangeNothing() {
        val game = playing(zoneTop = 0.5, fishTop = 0.4, velocity = 0.2)

        assertSame(game, game.update(0.0, holdingUp = true, random = Random(0)))
        assertSame(game, game.update(-1.0, holdingUp = true, random = Random(0)))
    }

    // --- Replaying and determinism ---------------------------------------------------------

    @Test
    fun startingAgainResetsTheRound() {
        val caught = playing(zoneTop = 0.0, fishTop = 0.05, progress = 1.95).update(0.1, true, Random(0))

        val again = caught.start(Random(8))

        assertEquals(HookersPhase.PLAYING, again.phase)
        assertEquals(0.0, again.progress)
        assertEquals(config.roundTime, again.timeLeft)
        assertEquals(again.zoneMaxTop, again.zoneTop, absoluteTolerance = EPSILON)
    }

    @Test
    fun theSameSeedPlaysTheSameRound() {
        fun play(seed: Int): HookersGame {
            val random = Random(seed)
            var game = HookersGame.ready().start(random)
            repeat(300) { game = game.update(1.0 / 60, holdingUp = it % 50 < 20, random = random) }
            return game
        }

        assertEquals(play(11), play(11))
        assertNotEquals(play(11), play(12))
    }
}
