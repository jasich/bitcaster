package dev.projectx.arcade

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.*
import org.junit.Test

class CoreGateTest {
    private val log = mutableListOf<String>()
    private fun CoreGate.close() = close({ log.add("fallback") }) { log.add("teardown") }

    @Test fun aSaveThatRanIsNotRepeated() {
        val gate = CoreGate()
        gate.requestSave()
        gate.save { log.add("save") }
        gate.close()
        assertEquals(listOf("save", "teardown"), log)
    }

    @Test fun closingFirstSavesTheLatestSnapshotOnce() {
        val gate = CoreGate()
        gate.requestSave()
        gate.close()
        gate.save { log.add("save") }
        gate.close()
        assertEquals(listOf("fallback", "teardown"), log)
        assertNull(gate.use { 1 })
    }

    @Test fun leavingWithoutASaveRequestDoesNotSave() {
        CoreGate().close()
        assertEquals(listOf("teardown"), log)
    }

    @Test fun teardownWaitsForTheCoreToBeFree() {
        val gate = CoreGate()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val reader = thread { gate.use { entered.countDown(); release.await(); log.add("read") } }
        assertTrue(entered.await(5, TimeUnit.SECONDS))
        val closer = thread { gate.close() }
        while (closer.state != Thread.State.BLOCKED) Thread.sleep(1)
        assertTrue(log.isEmpty())
        release.countDown()
        reader.join(5000)
        closer.join(5000)
        assertEquals(listOf("read", "teardown"), log)
    }
}
