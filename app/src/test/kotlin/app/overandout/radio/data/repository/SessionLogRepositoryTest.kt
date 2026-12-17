package app.overandout.radio.data.repository

import app.overandout.radio.data.repository.SessionLogRepository.Direction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SessionLogRepositoryTest {
    private lateinit var repo: SessionLogRepository

    @Before
    fun setUp() {
        repo = SessionLogRepository()
    }

    // ── Initial state ───────────────────────────────────────────────────────

    @Test
    fun `log starts empty`() =
        runTest {
            assertTrue(repo.log.first().isEmpty())
        }

    // ── logTx ───────────────────────────────────────────────────────────────

    @Test
    fun `logTx appends a TX entry`() =
        runTest {
            repo.logTx(channel = 3, durationMs = 1500L)
            val log = repo.log.first()
            assertEquals(1, log.size)
            assertEquals(Direction.TX, log[0].direction)
            assertEquals(3, log[0].channel)
            assertEquals(1500L, log[0].durationMs)
        }

    @Test
    fun `logTx sets srcId to empty string`() =
        runTest {
            repo.logTx(channel = 1, durationMs = 100L)
            assertEquals("", repo.log.first()[0].srcId)
        }

    // ── logRx ───────────────────────────────────────────────────────────────

    @Test
    fun `logRx appends an RX entry`() =
        runTest {
            repo.logRx(channel = 5, srcId = "ALPHA001")
            val log = repo.log.first()
            assertEquals(1, log.size)
            assertEquals(Direction.RX, log[0].direction)
            assertEquals(5, log[0].channel)
            assertEquals("ALPHA001", log[0].srcId)
        }

    @Test
    fun `logRx sets durationMs to zero`() =
        runTest {
            repo.logRx(channel = 1, srcId = "X")
            assertEquals(0L, repo.log.first()[0].durationMs)
        }

    // ── logAlert ────────────────────────────────────────────────────────────

    @Test
    fun `logAlert appends an ALERT entry`() =
        runTest {
            repo.logAlert(channel = 7)
            val log = repo.log.first()
            assertEquals(1, log.size)
            assertEquals(Direction.ALERT, log[0].direction)
            assertEquals(7, log[0].channel)
        }

    // ── Ordering ────────────────────────────────────────────────────────────

    @Test
    fun `entries are ordered oldest-first`() =
        runTest {
            repo.logTx(channel = 1, durationMs = 100)
            repo.logRx(channel = 2, srcId = "B")
            repo.logAlert(channel = 3)
            val log = repo.log.first()
            assertEquals(Direction.TX, log[0].direction)
            assertEquals(Direction.RX, log[1].direction)
            assertEquals(Direction.ALERT, log[2].direction)
        }

    // ── 200-entry cap ───────────────────────────────────────────────────────

    @Test
    fun `log does not exceed 200 entries`() =
        runTest {
            repeat(250) { repo.logTx(channel = 1, durationMs = it.toLong()) }
            assertEquals(200, repo.log.first().size)
        }

    @Test
    fun `when capped, oldest entries are evicted`() =
        runTest {
            // Fill to exactly 201; entry 0 should be evicted.
            repeat(201) { i -> repo.logTx(channel = 1, durationMs = i.toLong()) }
            val log = repo.log.first()
            assertEquals(200, log.size)
            // Oldest surviving entry should have durationMs = 1 (index 1 in original)
            assertEquals(1L, log[0].durationMs)
        }

    // ── clear ───────────────────────────────────────────────────────────────

    @Test
    fun `clear empties the log`() =
        runTest {
            repo.logTx(channel = 1, durationMs = 100)
            repo.logRx(channel = 2, srcId = "A")
            repo.clear()
            assertTrue(repo.log.first().isEmpty())
        }

    @Test
    fun `can add entries after clear`() =
        runTest {
            repo.logTx(channel = 1, durationMs = 100)
            repo.clear()
            repo.logRx(channel = 3, srcId = "Z")
            val log = repo.log.first()
            assertEquals(1, log.size)
            assertEquals(Direction.RX, log[0].direction)
        }

    // ── StateFlow emits on update ────────────────────────────────────────────

    @Test
    fun `multiple events are reflected in log value`() =
        runTest {
            repo.logTx(channel = 1, durationMs = 1)
            repo.logTx(channel = 2, durationMs = 2)
            repo.logRx(channel = 3, srcId = "P")
            assertEquals(3, repo.log.first().size)
        }
}
