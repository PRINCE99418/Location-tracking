package net.tracenet.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import net.tracenet.app.worker.TraceWorkScheduler
import javax.inject.Inject

@HiltAndroidApp
class TraceNetApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        runCatching { TraceWorkScheduler.schedulePeriodicMaintenance(this) }
    }
}
