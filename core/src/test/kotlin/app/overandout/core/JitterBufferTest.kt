package app.overandout.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JitterBufferTest {
    private val buffer = JitterBuffer()

    private fun frame(value: Int) = byteArrayOf(value.toByte())

    private fun drain(): List<String> {
        val out = mutableListOf<String>()
        while (true) {
            when (val pop = buffer.pop()) {
                is JitterBuffer.Pop.Play -> out += pop.pcm[0].toString()
                JitterBuffer.Pop.Conceal -> out += "gap"
                JitterBuffer.Pop.Wait -> return out + "wait"
                JitterBuffer.Pop.Finished -> return out
            }
        }
    }

    @Test
    fun `reordered and duplicated frames play once and in order`() {
        listOf(1, 3, 2, 3, 5, 4).forEach { buffer.offer(it, frame(it), it * 20L) }
        buffer.markEnded(6)
        assertEquals(listOf("1", "2", "3", "4", "5"), drain())
        assertEquals(5, buffer.received)
        assertEquals(0, buffer.lost)
    }

    @Test
    fun `it waits for a few frames before starting`() {
        buffer.offer(1, frame(1), 0)
        assertTrue(buffer.pop() is JitterBuffer.Pop.Wait)
        buffer.offer(2, frame(2), 20)
        buffer.offer(3, frame(3), 40)
        assertArrayEquals(frame(1), (buffer.pop() as JitterBuffer.Pop.Play).pcm)
    }

    @Test
    fun `sequence numbers may wrap around`() {
        val start = Int.MAX_VALUE - 1
        repeat(5) { buffer.offer(start + it, frame(it), it * 20L) }
        buffer.markEnded(start + 5)
        assertEquals(listOf("0", "1", "2", "3", "4"), drain())
    }

    @Test
    fun `a gap is concealed and counted`() {
        listOf(1, 2, 3, 5, 6).forEach { buffer.offer(it, frame(it), it * 20L) }
        buffer.markEnded(7)
        assertEquals(listOf("1", "2", "3", "gap", "5", "6"), drain())
        assertEquals(1, buffer.lost)
    }

    @Test
    fun `very short transmissions still play`() {
        buffer.offer(9, frame(9), 0)
        buffer.markEnded(10)
        assertEquals(listOf("9"), drain())
    }

    @Test
    fun `a burst after a stall does not add delay`() {
        repeat(40) { buffer.offer(it, frame(it), 0) }
        buffer.markEnded(40)
        assertTrue(drain().size <= 10)
    }

    @Test
    fun `irregular arrival deepens the buffer`() {
        assertEquals(3, buffer.targetDepth)
        repeat(60) { buffer.offer(it, frame(it), it * 20L + if (it % 2 == 0) 0 else 90) }
        assertTrue(buffer.targetDepth in 4..6)
    }
}
