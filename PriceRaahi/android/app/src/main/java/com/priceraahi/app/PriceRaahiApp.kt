package com.priceraahi.app

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.priceraahi.app.data.Settings
import com.priceraahi.app.data.TrackingRepository
import com.priceraahi.app.data.db.AppDatabase
import com.priceraahi.app.notify.Notifier
import java.util.concurrent.TimeUnit

/** Manual dependency container: small app, no reflection or code generation needed for DI. */
class AppContainer(context: Context) {
    val settings = Settings(context)
    val notifier = Notifier(context)
    val database = AppDatabase.create(context)
    val repository = TrackingRepository(database.dao(), settings, notifier)
}

class PriceRaahiApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifier.createChannels()
        PriceRefreshWorker.schedule(this)
    }
}

val Context.container: AppContainer get() = (applicationContext as PriceRaahiApp).container

/**
 * Every 3 hours on an unmetered-or-any network: asks the server for the latest verified price of
 * products whose store has an authorised API, records changes and raises alerts. Respects Doze and
 * battery optimisation because WorkManager schedules it.
 */
class PriceRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = runCatching { applicationContext.container.repository.refreshAll() }
        .fold({ Result.success() }, { if (runAttemptCount < 3) Result.retry() else Result.failure() })

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<PriceRefreshWorker>(3, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("price_refresh", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
