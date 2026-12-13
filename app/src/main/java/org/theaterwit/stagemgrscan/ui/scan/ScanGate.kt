package org.theaterwit.stagemgrscan.ui.scan

/**
 * Decides whether a QR the camera reports starts a scan. The camera reports a code on every
 * frame it is in view, so: one scan at a time (nothing while a scan is in flight or its result
 * is showing), and after a result is dismissed the same code is ignored for [REPEAT_IGNORE_MS]
 * so a ticket still held up to the camera does not scan again at once.
 *
 * Immutable: each step returns the next gate. Times are a monotonic clock in milliseconds.
 */
data class ScanGate(
    val isBusy: Boolean = false,
    val lastDismissedText: String? = null,
    val dismissedAtMillis: Long = 0L,
) {
    fun accepts(text: String, nowMillis: Long): Boolean = when {
        isBusy -> false
        text == lastDismissedText && nowMillis - dismissedAtMillis < REPEAT_IGNORE_MS -> false
        else -> true
    }

    fun started(): ScanGate = copy(isBusy = true)

    fun dismissed(text: String, nowMillis: Long): ScanGate =
        ScanGate(isBusy = false, lastDismissedText = text, dismissedAtMillis = nowMillis)

    companion object {
        /** How long a just-dismissed code is ignored while it stays in view. */
        const val REPEAT_IGNORE_MS = 2_000L
    }
}
