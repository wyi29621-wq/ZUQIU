// FootballPredictorApplication.kt
package com.yourcompany.myapplication

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.yourcompany.myapplication.work.DataSyncWorker
import com.yourcompany.myapplication.di.AppModule
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class FootballPredictorApplication : Application() {

    @Inject
    lateinit var workManager: WorkManager

    override fun onCreate() {
        super.onCreate()

        // 初始化日志
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        // 初始化数据库和预测模型
        AppModule.initialize(this)

        // 启动定期数据同步
        startDataSyncWorker()
    }

    private fun startDataSyncWorker() {
        val syncWorkRequest = PeriodicWorkRequestBuilder<DataSyncWorker>(
            4, TimeUnit.HOURS  // 每4小时同步一次
        )
            .setInitialDelay(1, TimeUnit.HOURS)  // 1小时后开始
            .build()

        workManager.enqueueUniquePeriodicWork(
            "data_sync_worker",
            ExistingPeriodicWorkPolicy.KEEP,
            syncWorkRequest
        )
    }
}