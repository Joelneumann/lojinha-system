package de.joelneumann.lojinha.data.scale

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JSerialCommScaleServiceTest {

    @Test
    fun trackerLogsConnectionAndDisconnectTransitionsWithoutSpam() {
        val tracker = ScaleConnectionLogTracker()

        assertTrue(tracker.onConnected(), "Initial connection must log INFO")
        assertFalse(tracker.onConnected(), "Subsequent polls while connected must not re-log INFO")

        assertTrue(tracker.shouldLogDisconnectWarn(), "First disconnect error must log WARN")
        assertFalse(tracker.shouldLogDisconnectWarn(), "Repeated reconnect failures must not spam WARN")
        tracker.onDisconnected()
        assertFalse(tracker.shouldLogDisconnectWarn(), "Still in same disconnect episode until reconnected")

        assertTrue(tracker.onConnected(), "Reconnecting after disconnect must log INFO again")
        assertTrue(tracker.shouldLogDisconnectWarn(), "Next disconnect episode after recovery must log WARN again")
    }

    @Test
    fun writeEnqWithRetryRecoversFromSingleTransientWriteTimeout() = runTest {
        var attempts = 0
        val ok = writeEnqWithRetry(
            retryDelayMs = 1L,
            isPortOpen = { true },
            writeAttempt = {
                attempts++
                if (attempts == 1) 0 else 1
            }
        )

        assertTrue(ok)
        assertEquals(2, attempts)
    }

    @Test
    fun writeEnqWithRetryStopsImmediatelyWhenPortClosed() = runTest {
        var attempts = 0
        val ok = writeEnqWithRetry(
            retryDelayMs = 1L,
            isPortOpen = { false },
            writeAttempt = {
                attempts++
                0
            }
        )

        assertFalse(ok)
        assertEquals(1, attempts)
    }
}
