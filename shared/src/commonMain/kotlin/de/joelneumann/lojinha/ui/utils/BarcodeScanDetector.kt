package de.joelneumann.lojinha.ui.utils

/**
 * Distinguishes rapid USB/HID keyboard-wedge barcode scans from manual typing or pasting.
 *
 * A submission is treated as a hardware scan only when every character in the submitted text
 * arrived as a single uninterrupted burst of printable keystrokes within [maxCharIntervalMs]
 * of each other, followed by Enter within [maxSubmitDelayMs], with no paste, backspace,
 * or modifier-key shortcuts.
 */
class BarcodeScanDetector(
    private val maxCharIntervalMs: Long = DEFAULT_MAX_CHAR_INTERVAL_MS,
    private val maxSubmitDelayMs: Long = DEFAULT_MAX_SUBMIT_DELAY_MS,
    private val minScanLength: Int = DEFAULT_MIN_SCAN_LENGTH,
    private val clock: () -> Long = { currentTimeMillis() }
) {
    private var isScanCandidate: Boolean = true
    private var scannedCharCount: Int = 0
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
                scannedCharCount = 1
                lastKeyTimeMs = now
            }
            return
        }
        if (scannedCharCount == 0 || (now - lastKeyTimeMs) <= maxCharIntervalMs) {
            scannedCharCount++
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
        if (newText.length - oldText.length != 1) {
            invalidate()
        }
    }

    fun consumeScanOnSubmit(submittedText: String): Boolean {
        val now = clock()
        val trimmedLen = submittedText.trim().length
        val isScan = isScanCandidate &&
            scannedCharCount >= minScanLength &&
            scannedCharCount == trimmedLen &&
            (now - lastKeyTimeMs) <= maxSubmitDelayMs
        reset()
        return isScan
    }

    fun reset() {
        isScanCandidate = true
        scannedCharCount = 0
        lastKeyTimeMs = 0L
        lastTextLength = 0
    }

    private fun invalidate() {
        isScanCandidate = false
        scannedCharCount = 0
    }

    companion object {
        const val DEFAULT_MAX_CHAR_INTERVAL_MS = 60L
        const val DEFAULT_MAX_SUBMIT_DELAY_MS = 100L
        const val DEFAULT_MIN_SCAN_LENGTH = 3
    }
}
