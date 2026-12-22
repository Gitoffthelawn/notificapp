package dev.gaferneira.notificapp

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import android.os.StrictMode.ThreadPolicy.Builder
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import dagger.hilt.android.HiltAndroidApp
import dev.gaferneira.notificapp.core.crash.CrashBuildInfo
import dev.gaferneira.notificapp.core.crash.CrashReportFormatter
import dev.gaferneira.notificapp.core.crash.CrashReportHandler
import dev.gaferneira.notificapp.core.crash.FileCrashReportStore
import dev.gaferneira.notificapp.core.data.local.DatabaseWarmer
import dev.gaferneira.notificapp.core.data.local.UnusedAlarmSoundCleaner
import dev.gaferneira.notificapp.core.notification.action.NetworkRetryDebouncer
import dev.gaferneira.notificapp.core.notification.outbound.ForwardingIndicatorMonitor
import timber.log.Timber
import java.time.Clock
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * [Application] class for MyApplication
 */
@HiltAndroidApp
class MyApplication :
    Application(),
    ImageLoaderFactory,
    Configuration.Provider {

    @Inject
    lateinit var imageLoader: dagger.Lazy<ImageLoader>

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var databaseWarmer: DatabaseWarmer

    @Inject
    lateinit var unusedAlarmSoundCleaner: UnusedAlarmSoundCleaner

    @Inject
    lateinit var crashReportStore: FileCrashReportStore

    @Inject
    lateinit var networkRetryDebouncer: NetworkRetryDebouncer

    @Inject
    lateinit var forwardingIndicatorMonitor: ForwardingIndicatorMonitor

    /**
     * On-demand WorkManager init (see the manifest's removed default `WorkManagerInitializer`),
     * wired with [HiltWorkerFactory] so `@HiltWorker` workers (webhook delivery)
     * get constructor injection.
     */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())

        installCrashReporter()
        setStrictModePolicy()
        databaseWarmer.warmUp()
        unusedAlarmSoundCleaner.clean()
        forwardingIndicatorMonitor.start()

        if (hasEnqueuedRetrySweepThisProcess.compareAndSet(false, true)) {
            networkRetryDebouncer.requestAutomaticRetry()
        }
    }

    /**
     * Records the last uncaught exception to app-private storage (never sent anywhere; the user may
     * share it from Settings), then lets the previous default handler end the process.
     */
    @Suppress("DEPRECATION")
    private fun installCrashReporter() {
        val versionCode = packageManager.getPackageInfo(packageName, 0).let {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) it.longVersionCode else it.versionCode.toLong()
        }
        val info = CrashBuildInfo(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = versionCode,
            sdkInt = android.os.Build.VERSION.SDK_INT,
            manufacturer = android.os.Build.MANUFACTURER,
            model = android.os.Build.MODEL,
        )
        Thread.setDefaultUncaughtExceptionHandler(
            CrashReportHandler(
                CrashReportFormatter(info, Clock.systemUTC()),
                crashReportStore,
                Thread.getDefaultUncaughtExceptionHandler(),
            ),
        )
    }

    override fun newImageLoader(): ImageLoader = imageLoader.get()

    /**
     * Return true if the application is debuggable.
     */
    private fun isDebuggable(): Boolean = 0 != applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE

    /**
     * Set a thread policy that detects all potential problems on the main thread, such as network
     * and disk access.
     *
     * If a problem is found, the offending call will be logged and the application will be killed.
     */
    private fun setStrictModePolicy() {
        if (isDebuggable()) {
            StrictMode.setThreadPolicy(
                Builder().detectAll().penaltyLog().build(),
            )
        }
    }

    private companion object {
        val hasEnqueuedRetrySweepThisProcess = AtomicBoolean(false)
    }
}
