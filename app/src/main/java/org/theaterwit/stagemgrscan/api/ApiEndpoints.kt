package org.theaterwit.stagemgrscan.api

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Endpoint paths under the API base URL from the pairing QR
 * (e.g. `https://host/tickets/api/scanner/v1`, mount path included).
 */
object ApiEndpoints {
    const val PAIRING = "pairing"
    const val STATUS = "status"
    const val SCANS = "scans"
    const val SCANS_BATCH = "scans/batch"
    const val DOOR_LIST = "door_list"

    /**
     * [base] joined with [path], keeping the base's mount path and never doubling a
     * slash, whether or not [base] ends in `/`.
     *
     * @throws IllegalArgumentException when [base] is not an http(s) URL.
     */
    fun resolve(base: String, path: String): HttpUrl {
        val trimmed = base.trim().trimEnd('/')
        val baseUrl = trimmed.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Scanner API base URL is not an http(s) URL")
        val builder = baseUrl.newBuilder()
        // A base of just "https://host" parses with one empty segment; addPathSegments
        // replaces a trailing empty segment rather than appending after it.
        builder.addPathSegments(path.trim('/'))
        return builder.build()
    }
}
