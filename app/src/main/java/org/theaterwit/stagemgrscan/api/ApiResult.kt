package org.theaterwit.stagemgrscan.api

import java.io.IOException

/**
 * What a scanner API call came to. Messages here are the server's usher-readable text;
 * none of these ever carries a device, pairing or ticket token.
 */
sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>

    /** 401, or no stored pairing: show "not paired / revoked" and stop scanning. */
    data class Unauthorized(val message: String?) : ApiResult<Nothing>

    /** 429: wait a moment and try again. */
    data class RateLimited(val message: String?) : ApiResult<Nothing>

    /** Any other 4xx/5xx, with the error envelope's fields when it parsed. */
    data class ServerRejected(val status: Int, val error: String?, val message: String?) : ApiResult<Nothing>

    /** No answer (no connection, DNS, timeout): the caller takes the offline path. */
    data class Unreachable(val cause: IOException) : ApiResult<Nothing> {
        // An IOException message can quote a host; keep log lines to the failure kind.
        override fun toString(): String = "Unreachable(${cause::class.java.simpleName})"
    }

    /**
     * A 2xx whose body did not match the expected shape. [detail] names the expected
     * type only: a parser's message can quote the body, which may hold a device token.
     */
    data class Malformed(val detail: String) : ApiResult<Nothing>
}
