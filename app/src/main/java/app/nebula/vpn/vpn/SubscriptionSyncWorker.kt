package app.nebula.vpn.vpn

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.nebula.vpn.data.repository.SubscriptionRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Battery-friendly background periodic subscription updater using WorkManager.
 * Only runs when network is connected and battery is not low.
 */
class SubscriptionSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SyncEntryPoint {
        fun subscriptionRepository(): SubscriptionRepository
    }

    override suspend fun doWork(): Result {
        return try {
            val ep = EntryPointAccessors.fromApplication(applicationContext, SyncEntryPoint::class.java)
            val subRepo = ep.subscriptionRepository()
            val subs = subRepo.allSubscriptions.first().filter { it.url.isNotBlank() }
            for (sub in subs) {
                subRepo.refreshSubscription(sub.id)
            }
            Result.success()
        } catch (e: Exception) {
            android.util.Log.w("SubscriptionSyncWorker", "Periodic sync deferred: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "nebula_subscription_periodic_sync"

        fun schedule(context: Context, intervalHours: Int) {
            val wm = WorkManager.getInstance(context)
            if (intervalHours <= 0) {
                wm.cancelUniqueWork(UNIQUE_WORK_NAME)
                return
            }
            val safeHours = intervalHours.coerceAtLeast(1).toLong()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<SubscriptionSyncWorker>(safeHours, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
