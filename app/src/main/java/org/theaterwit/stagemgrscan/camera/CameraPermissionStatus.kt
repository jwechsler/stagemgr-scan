package org.theaterwit.stagemgrscan.camera

/** Where the camera permission stands, and so what the screen shows instead of the preview. */
enum class CameraPermissionStatus {
    GRANTED,

    /** Not granted yet and Android will still show its question: explain, then ask. */
    CAN_ASK,

    /** Refused for good ("Don't allow" twice, or "Don't ask again"): only Settings can grant it now. */
    BLOCKED;

    companion object {
        /**
         * @param hasAsked this screen already showed Android's question once.
         * @param shouldShowRationale Android's own hint: true after one refusal, false once blocked
         *   (and also false before the first question, which [hasAsked] tells apart).
         */
        fun from(isGranted: Boolean, hasAsked: Boolean, shouldShowRationale: Boolean): CameraPermissionStatus = when {
            isGranted -> GRANTED
            !hasAsked || shouldShowRationale -> CAN_ASK
            else -> BLOCKED
        }
    }
}
