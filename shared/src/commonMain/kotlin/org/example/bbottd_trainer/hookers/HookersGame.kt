package org.example.bbottd_trainer.hookers

import kotlin.random.Random

/**
 * Tuning values for Hookers, all in one place so they can be adjusted after playtesting.
 *
 * Positions and sizes are fractions of the playfield height (0.0 is the top, 1.0 the bottom), and
 * speeds are fractions of the playfield height per second, so the game plays at the same pace on
 * any screen. The starting speeds were given in dp/s for a 400 dp playfield; each is divided by
 * [REFERENCE_PLAYFIELD_DP] here. Times are in seconds.
 *
 * @property fishSpeeds the range a fish's speed is picked from each time it changes course.
 * @property fishCourseTimes how long a fish keeps its course before picking a new one.
 * @property fishPauseChance the chance that a course change makes the fish stop instead of
 *   swimming on. A round never starts with a pause.
 * @property fishPauseTimes how long a stopped fish stays still before picking a new course.
 *   The fish never pauses while it overlaps the catch zone.
 * @property fishBurstChance the chance that a new swimming course is a short burst of speed.
 * @property fishBurstSpeedMultiplier how much faster than its picked speed a bursting fish swims.
 * @property fishBurstTimes how long a burst lasts before the fish picks a new course.
 * @property fishFleeChance the chance, when the zone reaches the fish and at each course change
 *   while they overlap, that the fish swims away from the zone's centre instead of picking a
 *   random direction.
 * @property zoneUpSpeed how fast the catch zone rises while the player holds the control.
 * @property zoneDownSpeed how fast the catch zone sinks while the control is released.
 * @property catchTime how much overlap fills the catch progress; reaching it catches the fish.
 * @property roundTime how long the player has before the fish escapes.
 * @property zoneHeight the catch zone's height.
 * @property fishHeight the fish's height, used for catch detection.
 * @property maxFrameTime longer frames are shortened to this, so a pause (or a hidden browser
 *   tab) does not make the fish and the zone jump across the playfield.
 */
data class HookersConfig(
    val fishSpeeds: ClosedFloatingPointRange<Double> = 125.0 / REFERENCE_PLAYFIELD_DP..175.0 / REFERENCE_PLAYFIELD_DP,
    val fishCourseTimes: ClosedFloatingPointRange<Double> = 0.3..1.0,
    val fishPauseChance: Double = 0.25,
    val fishPauseTimes: ClosedFloatingPointRange<Double> = 0.2..0.6,
    val fishBurstChance: Double = 0.2,
    val fishBurstSpeedMultiplier: Double = 2.8,
    val fishBurstTimes: ClosedFloatingPointRange<Double> = 0.2..0.5,
    val fishFleeChance: Double = 0.6,
    val zoneUpSpeed: Double = 180.0 / REFERENCE_PLAYFIELD_DP,
    val zoneDownSpeed: Double = 110.0 / REFERENCE_PLAYFIELD_DP,
    val catchTime: Double = 2.0,
    val roundTime: Double = 30.0,
    val zoneHeight: Double = 0.25,
    val fishHeight: Double = 0.08,
    val maxFrameTime: Double = 0.1,
) {
    companion object {
        /** The playfield height the dp/s starting speeds were given for. */
        const val REFERENCE_PLAYFIELD_DP = 400.0
    }
}

enum class HookersPhase {
    /** Waiting for the player to start. */
    READY,

    /** The fish and the zone move, and the player controls the zone. */
    PLAYING,

    /** The fish was caught; the round is over. */
    CAUGHT,

    /** The round time ran out before the fish was caught; the round is over. */
    ESCAPED,
}

/**
 * The fish: where its top edge is, which way and how fast it swims, and how long it keeps doing
 * so.
 *
 * @property velocity fraction of the playfield per second; negative swims up, positive down.
 * @property timeToCourseChange seconds until the fish picks a new speed and direction.
 */
data class Fish(
    val top: Double,
    val velocity: Double,
    val timeToCourseChange: Double,
)

/**
 * A round of Hookers. Immutable: [start] and [update] return the next state, and a round that is
 * not [HookersPhase.PLAYING] is never changed by [update].
 *
 * Randomness (the fish's start and its course changes) comes from the [Random] passed in, so a
 * seeded [Random] makes a round repeatable.
 *
 * @property zoneTop the catch zone's top edge.
 * @property progress seconds of catch progress, from 0 up to [HookersConfig.catchTime].
 * @property timeLeft seconds until the fish escapes.
 */
data class HookersGame(
    val config: HookersConfig,
    val phase: HookersPhase,
    val fish: Fish,
    val zoneTop: Double,
    val progress: Double,
    val timeLeft: Double,
) {
    /** The lowest the fish's top edge can be while it stays inside the playfield. */
    val fishMaxTop: Double
        get() = 1.0 - config.fishHeight

    /** The lowest the zone's top edge can be while it stays inside the playfield. */
    val zoneMaxTop: Double
        get() = 1.0 - config.zoneHeight

    /** Whether the fish and the catch zone overlap vertically. */
    val isFishInZone: Boolean
        get() = overlaps(fish.top, zoneTop)

    private fun overlaps(fishTop: Double, zoneTop: Double): Boolean =
        fishTop < zoneTop + config.zoneHeight && fishTop + config.fishHeight > zoneTop

    /** Catch progress from 0.0 to 1.0, for a progress bar. */
    val progressFraction: Double
        get() = (progress / config.catchTime).coerceIn(0.0, 1.0)

    val isOver: Boolean
        get() = phase == HookersPhase.CAUGHT || phase == HookersPhase.ESCAPED

    /**
     * Starts a fresh round: the zone at the bottom, the fish somewhere in the playfield on a new
     * course, no progress and the full round time. Works from any phase, so it is also
     * "Play again".
     */
    fun start(random: Random): HookersGame =
        copy(
            phase = HookersPhase.PLAYING,
            fish = swimmingCourse(
                Fish(top = random.nextDouble(0.0, fishMaxTop), velocity = 0.0, timeToCourseChange = 0.0),
                random,
            ),
            zoneTop = zoneMaxTop,
            progress = 0.0,
            timeLeft = config.roundTime,
        )

    /**
     * Advances the round by [elapsedSeconds] with the control held ([holdingUp]) or not: moves
     * the zone and the fish, updates the catch progress and the time, and ends the round when the
     * fish is caught or escapes. Frames longer than [HookersConfig.maxFrameTime] are shortened to
     * it. Does nothing unless the round is being played.
     */
    fun update(elapsedSeconds: Double, holdingUp: Boolean, random: Random): HookersGame {
        if (phase != HookersPhase.PLAYING) return this
        val dt = elapsedSeconds.takeIf { it > 0.0 }?.coerceAtMost(config.maxFrameTime) ?: return this

        val zoneSpeed = if (holdingUp) -config.zoneUpSpeed else config.zoneDownSpeed
        val movedZoneTop = (zoneTop + zoneSpeed * dt).coerceIn(0.0, zoneMaxTop)
        val moved = copy(
            zoneTop = movedZoneTop,
            fish = swim(fish, dt, movedZoneTop, random),
        )
        // Progress fills while the fish is in the zone and drains, at the same rate, while not.
        val progressChange = if (moved.isFishInZone) dt else -dt
        val next = moved.copy(
            progress = (progress + progressChange).coerceIn(0.0, config.catchTime),
            timeLeft = (timeLeft - dt).coerceAtLeast(0.0),
        )
        return when {
            next.progress >= config.catchTime -> next.copy(phase = HookersPhase.CAUGHT)
            next.timeLeft <= 0.0 -> next.copy(phase = HookersPhase.ESCAPED)
            else -> next
        }
    }

    /**
     * Moves the fish; it turns back at the playfield's edges and changes course when due. When the
     * zone (now at [movedZoneTop]) reaches it, the fish may react at once and flee.
     */
    private fun swim(fish: Fish, dt: Double, movedZoneTop: Double, random: Random): Fish {
        var top = fish.top + fish.velocity * dt
        var velocity = fish.velocity
        if (top < 0.0) {
            top = -top
            velocity = -velocity
        } else if (top > fishMaxTop) {
            top = 2 * fishMaxTop - top
            velocity = -velocity
        }
        val swum = fish.copy(
            top = top.coerceIn(0.0, fishMaxTop),
            velocity = velocity,
            timeToCourseChange = fish.timeToCourseChange - dt,
        )
        val inZone = overlaps(swum.top, movedZoneTop)
        val zoneJustReachedIt = inZone && !overlaps(fish.top, zoneTop)
        return when {
            swum.timeToCourseChange <= 0.0 -> newCourse(swum, inZone, movedZoneTop, random)
            zoneJustReachedIt && random.nextDouble() < config.fishFleeChance ->
                swimmingCourse(swum, random, fleeDirection(swum, movedZoneTop))
            else -> swum
        }
    }

    /**
     * The fish's next course. Inside the zone it may flee (by [HookersConfig.fishFleeChance]) and
     * never pauses; outside it may pause (by [HookersConfig.fishPauseChance]). Otherwise it swims
     * a new random course.
     */
    private fun newCourse(fish: Fish, inZone: Boolean, zoneTop: Double, random: Random): Fish =
        when {
            inZone && random.nextDouble() < config.fishFleeChance ->
                swimmingCourse(fish, random, fleeDirection(fish, zoneTop))
            !inZone && random.nextDouble() < config.fishPauseChance ->
                fish.copy(velocity = 0.0, timeToCourseChange = random.within(config.fishPauseTimes))
            else -> swimmingCourse(fish, random)
        }

    /**
     * Away from the zone's centre: up (-1) if the fish is above it, down (+1) if below. At the
     * playfield's edge the only way out is the other way.
     */
    private fun fleeDirection(fish: Fish, zoneTop: Double): Double {
        val fishCentre = fish.top + config.fishHeight / 2
        val zoneCentre = zoneTop + config.zoneHeight / 2
        val away = if (fishCentre < zoneCentre) -1.0 else 1.0
        return when {
            away < 0 && fish.top <= 0.0 -> 1.0
            away > 0 && fish.top >= fishMaxTop -> -1.0
            else -> away
        }
    }

    /**
     * A new random speed for the fish, in [direction] or a random one, kept for a random time.
     * Some courses (by [HookersConfig.fishBurstChance]) are short, faster bursts.
     */
    private fun swimmingCourse(fish: Fish, random: Random, direction: Double? = null): Fish {
        val speed = random.within(config.fishSpeeds)
        val heading = direction ?: if (random.nextBoolean()) 1.0 else -1.0
        val bursting = random.nextDouble() < config.fishBurstChance
        return if (bursting) {
            fish.copy(
                velocity = speed * config.fishBurstSpeedMultiplier * heading,
                timeToCourseChange = random.within(config.fishBurstTimes),
            )
        } else {
            fish.copy(velocity = speed * heading, timeToCourseChange = random.within(config.fishCourseTimes))
        }
    }

    private fun Random.within(range: ClosedFloatingPointRange<Double>): Double =
        // nextDouble needs a non-empty range; a fixed value (start == end) is allowed here.
        if (range.start >= range.endInclusive) range.start else nextDouble(range.start, range.endInclusive)

    companion object {
        /** A round waiting to be started: the zone at the bottom and the fish in the middle. */
        fun ready(config: HookersConfig = HookersConfig()): HookersGame =
            HookersGame(
                config = config,
                phase = HookersPhase.READY,
                fish = Fish(top = (1.0 - config.fishHeight) / 2, velocity = 0.0, timeToCourseChange = 0.0),
                zoneTop = 1.0 - config.zoneHeight,
                progress = 0.0,
                timeLeft = config.roundTime,
            )
    }
}
