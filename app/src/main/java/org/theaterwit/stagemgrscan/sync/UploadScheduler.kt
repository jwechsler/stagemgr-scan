package org.theaterwit.stagemgrscan.sync

/** Background work requests. WorkManager on the phone ([WorkManagerUploadScheduler]); a fake in tests. */
interface UploadScheduler {
    /** Upload the queue (then refresh the door list) as soon as there is a connection. */
    fun requestUpload()

    /** Refresh the door list and sweep the queue every [DoorListSync.REFRESH_INTERVAL] while paired. */
    fun startPeriodicRefresh()

    fun stopPeriodicRefresh()
}
