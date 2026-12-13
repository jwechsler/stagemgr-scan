package org.theaterwit.stagemgrscan.store

import java.time.LocalDate
import java.time.ZoneId

/**
 * The privacy rule agreed with the owner: patron names stay on the phone only for the day.
 * Anything dated before today goes, at app start and after each door list sync.
 *
 * A door list carrying a pretend time (development servers' frozen clock) is for the pretend
 * day, not the phone's, so its date says nothing about its age: it is kept until the next sync
 * replaces it or unpairing deletes it.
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

    companion object {
        /**
         * Whether a stored door list must go. [listDate] is null when the stored date was
         * unreadable: it cannot be shown to be today's, so it goes too.
         */
        fun isDoorListStale(listDate: LocalDate?, hasPretendTime: Boolean, today: LocalDate): Boolean {
            if (hasPretendTime) return false
            return listDate == null || listDate.isBefore(today)
        }
    }
}
