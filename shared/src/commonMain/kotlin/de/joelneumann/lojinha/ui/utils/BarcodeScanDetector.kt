package de.joelneumann.lojinha.ui.utils

/**
 * Distinguishes rapid USB/HID keyboard-wedge barcode scans from manual typing or pasting.
 *
 * A submission is treated as a hardware scan only when the submitted text arrives as a single
 * uninterrupted burst of printable keystrokes: no single gap exceeds [maxCharIntervalMs], the
 * average interval across the burst does not exceed [maxAvgCharIntervalMs], and Enter follows
 * within [maxSubmitDelayMs], with no paste, backspace, or modifier-key shortcuts.
 */
class BarcodeScanDetector(
    private val maxCharIntervalMs: Long = DEFAULT_MAX_CHAR_INTERVAL_MS,
    private val maxAvgCharIntervalMs: Long = DEFAULT_MAX_AVG_CHAR_INTERVAL_MS,
    private val maxSubmitDelayMs: Long = DEFAULT_MAX_SUBMIT_DELAY_MS,
    private val minScanLength: Int = DEFAULT_MIN_SCAN_LENGTH,
    private val clock: () -> Long = { currentTimeMillis() }
) {
    private var isScanCandidate: Boolean = true
    private var scannedKeyCount: Int = 0
    private var firstKeyTimeMs: Long = 0L
    private var lastKeyTimeMs: Long = 0L
    private var lastTextLength: Int = 0

    fun recordPrintableKeyDown(hasShortcutModifier: Boolean) {
        if (hasShortcutModifier) {
            invalidate()
            return
        }
        val now = clock()
        if (!isScanCandidate) {
            if (lastTextLength == 0) {
                isScanCandidate = true
                scannedKeyCount = 1
                firstKeyTimeMs = now
                lastKeyTimeMs = now
            }
            return
        }
        if (scannedKeyCount == 0) {
            scannedKeyCount = 1
            firstKeyTimeMs = now
            lastKeyTimeMs = now
        } else if ((now - lastKeyTimeMs) <= maxCharIntervalMs) {
            scannedKeyCount++
            lastKeyTimeMs = now
        } else {
            invalidate()
        }
    }

    fun recordNonScanKeyDown() {
        invalidate()
    }

    fun recordTextChange(oldText: String, newText: String) {
        lastTextLength = newText.length
        if (newText.isEmpty()) {
            reset()
            return
        }
        val delta = newText.length - oldText.length
        if (delta <= 0 || (delta > 1 && scannedKeyCount < newText.trim().length)) {
            invalidate()
        }
    }

    fun consumeScanOnSubmit(submittedText: String): Boolean {
        val now = clock()
        val trimmedLen = submittedText.trim().length
        val totalDuration = if (scannedKeyCount > 1) lastKeyTimeMs - firstKeyTimeMs else 0L
        val maxAllowedDuration = if (scannedKeyCount > 1) (scannedKeyCount - 1) * maxAvgCharIntervalMs else 0L
        val withinAvgRate = scannedKeyCount <= 1 || totalDuration <= maxAllowedDuration
        val isScan = isScanCandidate &&
            trimmedLen >= minScanLength &&
            scannedKeyCount in trimmedLen..submittedText.length &&
            withinAvgRate &&
            (now - lastKeyTimeMs) <= maxSubmitDelayMs
        reset()
        return isScan
    }

    fun reset() {
        isScanCandidate = true
        scannedKeyCount = 0
        firstKeyTimeMs = 0L
        lastKeyTimeMs = 0L
        lastTextLength = 0
    }

    private fun invalidate() {
        isScanCandidate = false
        scannedKeyCount = 0
        firstKeyTimeMs = 0L
    }

    companion object {
        const val DEFAULT_MAX_CHAR_INTERVAL_MS = 120L
        const val DEFAULT_MAX_AVG_CHAR_INTERVAL_MS = 35L
        const val DEFAULT_MAX_SUBMIT_DELAY_MS = 150L
        const val DEFAULT_MIN_SCAN_LENGTH = 2
    }
}
