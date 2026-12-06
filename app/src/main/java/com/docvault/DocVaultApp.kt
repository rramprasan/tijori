package com.docvault

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.docvault.core.files.VaultImageLoaderFactory
import com.docvault.core.files.VaultMaintenance
import com.docvault.core.notifications.NotificationHelper
import com.docvault.feature.documents.work.TextIndexScheduler
import com.docvault.feature.reminders.work.ReminderWorkScheduler
import com.docvault.feature.security.data.AppLockManager
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Application entry point. Hilt's dependency graph is rooted here.
 *
 * - Provides Coil's singleton ImageLoader, which knows how to load attachment thumbnails.
 * - Provides WorkManager's configuration with Hilt's worker factory (the default initializer
 *   is removed in the manifest, so WorkManager initializes on demand from here).
 * - Creates the notification channel and makes sure the daily reminder check is enqueued.
 * - Starts the app lock (section 6) and background vault housekeeping (encrypting files from
 *   before section 6, removing old share copies).
 * - Starts reading the text of files that haven't been read yet, for search (section 12).
 */
@HiltAndroidApp
class DocVaultApp : Application(), SingletonImageLoader.Factory, Configuration.Provider {

    @Inject
    lateinit var imageLoaderFactory: VaultImageLoaderFactory

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var reminderWorkScheduler: ReminderWorkScheduler

    @Inject
    lateinit var appLockManager: AppLockManager

    @Inject
    lateinit var vaultMaintenance: VaultMaintenance

    @Inject
    lateinit var textIndexScheduler: TextIndexScheduler

    /** Lives as long as the process. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        notificationHelper.createChannels()
        appScope.launch { reminderWorkScheduler.ensureScheduled() }
        appLockManager.start()
        vaultMaintenance.start(appScope)
        // Section 12: reads the text of files not read yet (after the update: every existing file, once).
        textIndexScheduler.enqueue()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = imageLoaderFactory.create(context)
}
