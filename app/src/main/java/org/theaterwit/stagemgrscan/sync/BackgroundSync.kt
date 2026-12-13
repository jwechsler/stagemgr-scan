package org.theaterwit.stagemgrscan.sync

import org.theaterwit.stagemgrscan.pairing.PairingStore

/** What the background worker should tell WorkManager. */
enum class BackgroundSyncOutcome {
    /** Finished (or nothing to do). */
    DONE,

    /** A temporary failure: try again with backoff. */
    RETRY,

    /** The phone is no longer paired: do not retry. */
    STOP,
}

/** One background run: upload the queue, then refresh the door list. The worker's logic, minus Android. */
class BackgroundSync(
    private val pairing: PairingStore,
    private val uploader: QueueUploader,
    private val doorListSync: DoorListSync,
) {
    suspend fun run(): BackgroundSyncOutcome {
        if (pairing.current() == null) return BackgroundSyncOutcome.DONE
        val upload = uploader.upload()
        when {
            upload.failure == UploadFailure.UNAUTHORIZED -> return BackgroundSyncOutcome.STOP
            // No point waiting on a door list download from a server that just did not answer.
            upload.failure?.isRetryable == true -> return BackgroundSyncOutcome.RETRY
        }
        return when (val sync = doorListSync.sync()) {
            is DoorListSyncResult.Synced -> BackgroundSyncOutcome.DONE
            DoorListSyncResult.Unauthorized -> BackgroundSyncOutcome.STOP
            DoorListSyncResult.Unreachable -> BackgroundSyncOutcome.RETRY
            is DoorListSyncResult.Failed -> if (sync.isRetryable) BackgroundSyncOutcome.RETRY else BackgroundSyncOutcome.DONE
        }
    }
}
