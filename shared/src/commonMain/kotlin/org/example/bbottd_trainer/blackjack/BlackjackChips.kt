package org.example.bbottd_trainer.blackjack

import kotlinx.coroutines.CancellationException
import org.example.bbottd_trainer.data.TextStore

/**
 * Where the player's chip count is remembered between games and app runs. Only a new game puts
 * it back to [BlackjackGame.STARTING_CHIPS].
 */
interface BlackjackChipStore {
    /** The remembered chip count, or `null` if there is none or it cannot be read. Never throws. */
    suspend fun load(): Int?

    /** Remembers [chips]. Returns `null` when saved, otherwise why it could not be. Never throws. */
    suspend fun save(chips: Int): String?
}

/**
 * [BlackjackChipStore] kept in the app's [TextStore], next to the saved setups and settings. Its
 * key does not start with `setup-`, so it never appears in the setup library.
 */
class StoredBlackjackChips(private val store: TextStore) : BlackjackChipStore {
    override suspend fun load(): Int? =
        try {
            store.read(CHIPS_KEY)?.trim()?.toIntOrNull()?.takeIf { it >= 0 }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    override suspend fun save(chips: Int): String? =
        try {
            store.write(CHIPS_KEY, chips.toString())
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.message ?: e::class.simpleName ?: "Unknown error"
        }

    companion object {
        const val CHIPS_KEY = "blackjack-chips"
    }
}

/** Remembers nothing: every game starts with [BlackjackGame.STARTING_CHIPS]. For previews and tests. */
object UnsavedBlackjackChips : BlackjackChipStore {
    override suspend fun load(): Int? = null

    override suspend fun save(chips: Int): String? = null
}
