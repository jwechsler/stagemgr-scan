package org.theaterwit.stagemgrscan.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.theaterwit.stagemgrscan.StagemgrScanApplication

/**
 * WorkManager's entry point for background upload and door list refresh. WorkManager runs
 * it when the phone has a connection, even if the app has been closed, and retries it with
 * growing waits. All decisions are in [BackgroundSync].
 */
class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as StagemgrScanApplication).container
        return when (container.backgroundSync.run()) {
            BackgroundSyncOutcome.DONE -> Result.success()
            BackgroundSyncOutcome.RETRY -> Result.retry()
            BackgroundSyncOutcome.STOP -> Result.failure()
        }
    }
}
