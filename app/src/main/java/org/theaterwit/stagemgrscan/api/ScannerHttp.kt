package org.theaterwit.stagemgrscan.api

import okhttp3.OkHttpClient
import java.time.Duration

/**
 * OkHttp clients tuned for the door. A live scan gives up quickly so the usher
 * never waits long before the offline path answers instead.
 */
object ScannerHttp {
    /** Time to open a connection before a live call counts as unreachable. */
    val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(3)

    /** Whole-call limit for live calls (pairing, status, a single scan). */
    val LIVE_CALL_TIMEOUT: Duration = Duration.ofSeconds(6)

    /**
     * Whole-call limit for background calls (door list download, batch upload):
     * nobody waits on them at the door, and their bodies can be large.
     */
    val BACKGROUND_CALL_TIMEOUT: Duration = Duration.ofSeconds(30)

    fun liveClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT)
        .callTimeout(LIVE_CALL_TIMEOUT)
        .build()

    /** [live] with the longer background call limit; shares its connection pool. */
    fun backgroundClient(live: OkHttpClient): OkHttpClient = live.newBuilder()
        .callTimeout(BACKGROUND_CALL_TIMEOUT)
        .build()
}
