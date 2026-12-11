package com.swifthive.focusshift.system

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.swifthive.focusshift.domain.repository.NotificationLogRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/** 주기적 상태 동기화(알람이 OEM 에 의해 지워졌을 때의 안전망) + 오래된 로그 정리. */
@HiltWorker
class ModeSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val modeSync: ModeSync,
    private val logRepository: NotificationLogRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        modeSync.sync()
        logRepository.deleteOlderThan(System.currentTimeMillis() - LOG_RETENTION_MILLIS)
        return Result.success()
    }

    companion object {
        private const val UNIQUE = "mode_sync"
        private const val LOG_RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000

        fun enqueuePeriodic(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ModeSyncWorker>(15, TimeUnit.MINUTES).build(),
            )
        }
    }
}
