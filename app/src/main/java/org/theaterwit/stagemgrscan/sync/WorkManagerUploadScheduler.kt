package org.theaterwit.stagemgrscan.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration

/**
 * [UploadScheduler] on WorkManager. Both requests run [UploadWorker] once the phone has
 * a connection.
 *
 * An upload request already waiting is kept, not replaced: the worker uploads until the
 * queue is empty, so one pending run covers every scan queued before it starts. A scan
 * queued in the moment a run finishes is picked up by the periodic run.
 */
class WorkManagerUploadScheduler(private val workManager: WorkManager) : UploadScheduler {
    override fun requestUpload() {
        val request = OneTimeWorkRequestBuilder<UploadWorker>()
            .setConstraints(CONNECTED)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF)
            .build()
        workManager.enqueueUniqueWork(UPLOAD_WORK, ExistingWorkPolicy.KEEP, request)
    }

    override fun startPeriodicRefresh() {
        val request = PeriodicWorkRequestBuilder<UploadWorker>(DoorListSync.REFRESH_INTERVAL)
            .setConstraints(CONNECTED)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF)
            .build()
        workManager.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    override fun stopPeriodicRefresh() {
        workManager.cancelUniqueWork(PERIODIC_WORK)
    }

    private companion object {
        const val UPLOAD_WORK = "stagemgrscan-upload"
        const val PERIODIC_WORK = "stagemgrscan-door-list-refresh"

        /** First wait after a failed run; doubles each time (WorkManager caps it at 5 hours). */
        val INITIAL_BACKOFF: Duration = Duration.ofSeconds(30)

        val CONNECTED: Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    }
}
