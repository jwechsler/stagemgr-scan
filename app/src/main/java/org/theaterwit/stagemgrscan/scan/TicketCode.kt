package org.theaterwit.stagemgrscan.scan

import java.security.MessageDigest

/**
 * A ticket token read from a scanned QR code: the ticket page URL (`…/t/<token>`)
 * or the bare 32-character token. Same rule as the server's `DigitalTicket.token_from`.
 * Holds a usable ticket code, so toString hides it.
 */
class TicketCode private constructor(val token: String) {
    /** Lowercase hex SHA-256 of [token]; matches the door list's `token_digest`. */
    val digest: String by lazy { sha256Hex(token) }

    override fun equals(other: Any?): Boolean = other is TicketCode && other.token == token

    override fun hashCode(): Int = token.hashCode()

    override fun toString(): String = "TicketCode(<hidden>)"

    companion object {
        private const val TOKEN_PATTERN = "[A-Za-z0-9_-]{32}"
        private val BARE_TOKEN = Regex("^$TOKEN_PATTERN$")
        private val URL_TOKEN = Regex("/t/($TOKEN_PATTERN)/?$")
        private const val DIGEST_ALGORITHM = "SHA-256"

        /** The ticket code in [scannedText], or null when it is not one. */
        fun parse(scannedText: String): TicketCode? {
            val text = scannedText.trim()
            if (BARE_TOKEN.matches(text)) return TicketCode(text)
            val match = URL_TOKEN.find(text) ?: return null
            return TicketCode(match.groupValues[1])
        }

        internal fun sha256Hex(text: String): String =
            MessageDigest.getInstance(DIGEST_ALGORITHM)
                .digest(text.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}
