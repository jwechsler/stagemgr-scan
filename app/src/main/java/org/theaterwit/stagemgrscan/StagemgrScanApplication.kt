package org.theaterwit.stagemgrscan

import android.app.Application

/**
 * Android creates this once, before any screen or background worker, because the manifest
 * names it. It owns the [AppContainer].
 */
class StagemgrScanApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this).also { it.start() }
    }
}
