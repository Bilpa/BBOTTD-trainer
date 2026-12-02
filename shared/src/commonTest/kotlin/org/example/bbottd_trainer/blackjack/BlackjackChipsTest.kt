package org.example.bbottd_trainer.blackjack

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import org.example.bbottd_trainer.data.InMemoryTextStore
import org.example.bbottd_trainer.data.SetupLibrary
import org.example.bbottd_trainer.data.StorageException
import org.example.bbottd_trainer.data.StorageResult
import org.example.bbottd_trainer.data.StoredSetupRepository
import org.example.bbottd_trainer.data.TextStore
import org.example.bbottd_trainer.data.runSuspend

class BlackjackChipsTest {

    private val store = InMemoryTextStore()
    private val chips = StoredBlackjackChips(store)

    // --- The store -------------------------------------------------------------------------

    @Test
    fun nothingIsRememberedAtFirst() = runSuspend {
        assertNull(chips.load())
    }

    @Test
    fun aSavedCountIsRemembered() = runSuspend {
        assertNull(chips.save(135))

        assertEquals(135, StoredBlackjackChips(store).load())
    }

    @Test
    fun zeroIsAValidCount() = runSuspend {
        chips.save(0)

        assertEquals(0, chips.load())
    }

    @Test
    fun unreadableOrNegativeValuesAreNotRemembered() = runSuspend {
        store.write(StoredBlackjackChips.CHIPS_KEY, "lots")
        assertNull(chips.load())

        store.write(StoredBlackjackChips.CHIPS_KEY, "-5")
        assertNull(chips.load())
    }

    @Test
    fun storageFailuresAreReportedNotThrown() = runSuspend {
        val broken = object : TextStore by InMemoryTextStore() {
            override suspend fun read(key: String): String = throw StorageException("Disk error")
            override suspend fun write(key: String, text: String) = throw StorageException("Disk error")
        }
        val failing = StoredBlackjackChips(broken)

        assertNull(failing.load())
        assertEquals("Disk error", failing.save(10))
    }

    @Test
    fun theChipCountDoesNotAppearInTheSetupLibrary() = runSuspend {
        chips.save(50)

        val library = (StoredSetupRepository(store).list() as StorageResult.Success).value
        assertEquals(SetupLibrary(emptyList(), emptyList()), library)
    }

    // --- The state holder ------------------------------------------------------------------

    private fun remembered(): Int? {
        var value: Int? = null
        runSuspend { value = chips.load() }
        return value
    }

    @Test
    fun withoutARememberedCountTheGameStartsWith100() {
        val holder = testBlackjackHolder(chips)

        assertFalse(holder.current.isLoading)
        assertEquals(100, holder.current.game.chips)
    }

    @Test
    fun theRememberedCountIsUsedAtStart() {
        runSuspend { chips.save(240) }

        val holder = testBlackjackHolder(chips)

        assertEquals(240, holder.current.game.chips)
        assertEquals(RoundPhase.Betting, holder.current.game.phase)
    }

    @Test
    fun placingABetSavesTheChipsWithoutTheStake() {
        val holder = testBlackjackHolder(chips)

        holder.send(BlackjackAction.PlaceBet)

        // The stake is out of the chips; a natural would already have paid out, and is saved too.
        assertEquals(holder.current.game.chips, remembered())
    }

    @Test
    fun theCountAfterARoundIsSaved() {
        val holder = testBlackjackHolder(chips)

        holder.send(BlackjackAction.PlaceBet, BlackjackAction.Stand)

        assertEquals(RoundPhase.Finished, holder.current.game.phase)
        assertEquals(holder.current.game.chips, remembered())
    }

    @Test
    fun leavingARoundUnfinishedForfeitsTheBet() {
        val first = testBlackjackHolder(chips)
        first.send(BlackjackAction.PlaceBet)
        assertEquals(RoundPhase.PlayerTurn, first.current.game.phase, "seed 1 deals no natural")

        // The screen is left and opened again: a new holder with the same store.
        val reopened = testBlackjackHolder(chips)

        assertEquals(90, reopened.current.game.chips)
        assertEquals(RoundPhase.Betting, reopened.current.game.phase)
    }

    @Test
    fun aNewGameResetsTheRememberedCountTo100() {
        runSuspend { chips.save(40) }
        val holder = testBlackjackHolder(chips)

        holder.send(BlackjackAction.NewGame)

        assertEquals(100, holder.current.game.chips)
        assertEquals(100, remembered())
    }

    @Test
    fun theBetIsLoweredToARememberedLowCount() {
        runSuspend { chips.save(7) }

        val holder = testBlackjackHolder(chips)

        assertEquals(7, holder.current.betAmount, "the default bet of 10 is more than the 7 chips held")
    }

    @Test
    fun tooFewRememberedChipsMeanTheGameIsOver() {
        runSuspend { chips.save(3) }

        val holder = testBlackjackHolder(chips)
        holder.send(BlackjackAction.PlaceBet)

        val game = holder.current.game
        assertTrue(game.isGameOver)
        assertEquals(RoundPhase.Betting, game.phase, "the bet is refused")
        assertEquals("You are out of chips. Start a new game.", statusText(game))
    }

    @Test
    fun actionsAreIgnoredUntilTheCountIsLoaded() {
        val gate = CompletableDeferred<Unit>()
        val slow = object : BlackjackChipStore {
            override suspend fun load(): Int? {
                gate.await()
                return 50
            }

            override suspend fun save(chips: Int): String? = null
        }
        val holder = testBlackjackHolder(slow)
        assertTrue(holder.current.isLoading)

        holder.send(BlackjackAction.PlaceBet)
        assertEquals(RoundPhase.Betting, holder.current.game.phase, "no bet while loading")

        gate.complete(Unit)
        assertFalse(holder.current.isLoading)
        assertEquals(50, holder.current.game.chips)
    }

    @Test
    fun aFailedSaveIsShownAndClearedByTheNextSuccessfulOne() {
        var failing = true
        val flaky = object : BlackjackChipStore {
            override suspend fun load(): Int? = null

            override suspend fun save(chips: Int): String? = if (failing) "Disk full" else null
        }
        val holder = testBlackjackHolder(flaky)

        holder.send(BlackjackAction.PlaceBet)
        assertEquals("Disk full", holder.current.saveError)

        failing = false
        holder.send(BlackjackAction.NewGame)
        assertNull(holder.current.saveError)
    }

    @Test
    fun savesFinishInTheOrderTheyWereMade() {
        val firstSaveGate = CompletableDeferred<Unit>()
        val saved = mutableListOf<Int>()
        val ordered = object : BlackjackChipStore {
            override suspend fun load(): Int? = 100

            override suspend fun save(chips: Int): String? {
                if (saved.isEmpty() && !firstSaveGate.isCompleted) firstSaveGate.await()
                saved += chips
                return null
            }
        }
        val holder = testBlackjackHolder(ordered)

        holder.send(BlackjackAction.PlaceBet) // saves 90 (or a natural's payout); held at the gate
        holder.send(BlackjackAction.NewGame) // saves 100; must wait for the first save
        assertTrue(saved.isEmpty())

        firstSaveGate.complete(Unit)

        assertEquals(2, saved.size)
        assertEquals(100, saved.last())
        assertNotNull(saved.first())
    }
}
