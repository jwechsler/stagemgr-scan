package org.theaterwit.ticketscan.store

import java.time.LocalDate
import java.time.ZoneId

/**
 * The privacy rule agreed with the owner: patron names stay on the phone only for the day.
 * Anything dated before today goes, at app start and after each door list sync.
 *
 * Scans still waiting for upload are kept until the server has them: deleting them would
 * lose admissions the server never heard about. They are purged at the first run after upload.
 */
class DataRetention(
    private val doorLists: DoorListRepository,
    private val scans: ScanRepository,
    private val zone: ZoneId,
) {
    suspend fun purgeOld(today: LocalDate) {
        doorLists.purgeOld(today)
        scans.purgeBefore(today.atStartOfDay(zone).toInstant())
    }
}
