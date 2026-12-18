package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.CachedSubassembliesSnapshot
import com.example.data.DataStoreFilterPreferences
import com.example.data.FilterPreferences
import com.example.data.SubassemblyRepository
import com.example.data.remote.QueretaroTimeProvider
import com.example.data.remote.RemoteQueretaroTimeProvider
import com.example.data.remote.SystemQueretaroTimeProvider
import com.example.domain.PrototypeParser
import java.util.concurrent.TimeUnit

class StatusSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val filterPreferences: FilterPreferences = DataStoreFilterPreferences(applicationContext)
        val repository = SubassemblyRepository()
        val timeProvider: QueretaroTimeProvider = RemoteQueretaroTimeProvider()
        return syncAndNotify(applicationContext, repository, filterPreferences, timeProvider)
    }

    companion object {
        internal suspend fun syncAndNotify(
            context: Context,
            repository: SubassemblyRepository,
            filterPreferences: FilterPreferences,
            timeProvider: QueretaroTimeProvider,
        ): Result {
            val previousItems = runCatching {
                filterPreferences.loadCachedSubassemblies()?.items
            }.getOrNull().orEmpty()

            val result = repository.getSubassemblies()
            val rawItems = result.getOrElse {
                return Result.retry()
            }

            val now = runCatching { timeProvider.getCurrentTime() }.getOrNull()
                ?: SystemQueretaroTimeProvider().getCurrentTime()
            val stampedItems = PrototypeParser.applyStatusTimestamps(
                newItems = rawItems,
                previousItems = previousItems,
                queretaroEntryStamp = now.entryStamp,
            )
            val changes = PrototypeParser.detectStatusChanges(previousItems, stampedItems)

            runCatching {
                filterPreferences.saveCachedSubassemblies(
                    CachedSubassembliesSnapshot(
                        items = stampedItems,
                        lastUpdatedTime = now.headerStamp,
                    ),
                )
            }

            if (changes.isNotEmpty()) {
                StatusNotificationHelper.showStatusChangesNotification(context, changes)
            }

            return Result.success()
        }
    }
}

object StatusWorkScheduler {
    private const val UNIQUE_WORK_NAME = "status_prototipos_periodic_sync"

    fun schedulePeriodicSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<StatusSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
