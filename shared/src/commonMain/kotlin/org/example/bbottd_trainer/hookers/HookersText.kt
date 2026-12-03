package org.example.bbottd_trainer.hookers

import kotlin.math.ceil

/** The short status line under the title: what to do now, or how the round ended. */
fun statusText(game: HookersGame): String =
    when (game.phase) {
        HookersPhase.READY -> "Press Start when you are ready."
        HookersPhase.PLAYING ->
            if (game.isFishInZone) "Keep the fish inside the zone!" else "Get the fish back into the zone!"
        HookersPhase.CAUGHT -> "You caught the fish!"
        HookersPhase.ESCAPED -> "The fish got away."
    }

/** The instruction shown on the screen. */
fun instructionText(game: HookersGame): String =
    "Hold the button (or Space or the Up arrow) to move the zone up; let go and it sinks. " +
        "Keep the fish inside the zone for ${formatSeconds(game.config.catchTime)} seconds " +
        "before the ${formatSeconds(game.config.roundTime)} seconds run out."

/** The time left in whole seconds, rounded up, so it shows 1 until the very end. */
fun timeLeftText(game: HookersGame): String = "Time left: ${ceil(game.timeLeft).toInt()} s"

/** Catch progress as a whole percentage. */
fun progressText(game: HookersGame): String = "Catch: ${(game.progressFraction * 100).toInt()} %"

private fun formatSeconds(seconds: Double): String =
    if (seconds == seconds.toLong().toDouble()) seconds.toLong().toString() else seconds.toString()
