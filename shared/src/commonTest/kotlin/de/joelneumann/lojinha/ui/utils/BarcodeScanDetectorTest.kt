package de.joelneumann.lojinha.ui.utils

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BarcodeScanDetectorTest {

    private fun simulateRapidScan(
        detector: BarcodeScanDetector,
        advanceClock: (Long) -> Unit,
        barcode: String,
        intervalMs: Long = 15L,
        submitDelayMs: Long = 15L
    ): Boolean {
        var text = ""
        barcode.forEachIndexed { index, ch ->
            if (index > 0) advanceClock(intervalMs)
            detector.recordPrintableKeyDown(hasShortcutModifier = false)
            val prev = text
            text += ch
            detector.recordTextChange(prev, text)
        }
        advanceClock(submitDelayMs)
        return detector.consumeScanOnSubmit(text)
    }

    @Test
    fun rapidKeystrokesFollowedByEnterAreDetectedAsScan() {
        var now = 1000L
        val detector = BarcodeScanDetector(clock = { now })

        val isScan = simulateRapidScan(
            detector = detector,
            advanceClock = { now += it },
            barcode = "BAR-100"
        )

        assertTrue(isScan)
    }

    @Test
    fun slowManualTypingIsNotDetectedAsScan() {
        var now = 1000L
        val detector = BarcodeScanDetector(clock = { now })

        val isScan = simulateRapidScan(
            detector = detector,
            advanceClock = { now += it },
            barcode = "BAR-100",
            intervalMs = 95L
        )

        assertFalse(isScan)
    }

    @Test
    fun pastedBarcodeIsNotDetectedAsScan() {
        var now = 1000L
        val detector = BarcodeScanDetector(clock = { now })

        detector.recordPrintableKeyDown(hasShortcutModifier = true)
        detector.recordTextChange("", "BAR-100")
        now += 10L
        assertFalse(detector.consumeScanOnSubmit("BAR-100"))
    }

    @Test
    fun backspaceThenTypingIsNotDetectedAsScan() {
        var now = 1000L
        val detector = BarcodeScanDetector(clock = { now })

        detector.recordPrintableKeyDown(false)
        detector.recordTextChange("", "B")
        now += 10L
        detector.recordNonScanKeyDown()
        detector.recordTextChange("B", "A")
        assertFalse(detector.consumeScanOnSubmit("A"))
    }

    @Test
    fun clearingFieldAllowsSubsequentScanToSucceed() {
        var now = 1000L
        val detector = BarcodeScanDetector(clock = { now })

        // User types manually, then clears the field
        detector.recordPrintableKeyDown(false)
        detector.recordTextChange("", "B")
        now += 200L
        detector.recordPrintableKeyDown(false)
        detector.recordTextChange("B", "BA")
        detector.recordTextChange("BA", "")

        now += 500L
        val isScan = simulateRapidScan(
            detector = detector,
            advanceClock = { now += it },
            barcode = "1234"
        )

        assertTrue(isScan)
    }

    @Test
    fun scanAfterPreExistingTextIsNotDetectedAsScan() {
        var now = 1000L
        val detector = BarcodeScanDetector(clock = { now })

        // User types 'x' slowly
        detector.recordPrintableKeyDown(false)
        detector.recordTextChange("", "x")
        now += 150L

        // Then scans "1234" without clearing 'x'
        var text = "x"
        for (ch in "1234") {
            now += 10L
            detector.recordPrintableKeyDown(false)
            val prev = text
            text += ch
            detector.recordTextChange(prev, text)
        }
        now += 10L
        assertFalse(detector.consumeScanOnSubmit(text))
    }

    @Test
    fun tooShortInputIsNotDetectedAsScan() {
        var now = 1000L
        val detector = BarcodeScanDetector(clock = { now })

        val isScan = simulateRapidScan(
            detector = detector,
            advanceClock = { now += it },
            barcode = "12"
        )

        assertFalse(isScan)
    }
}
