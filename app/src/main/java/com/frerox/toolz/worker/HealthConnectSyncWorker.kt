package com.frerox.toolz.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.frerox.toolz.data.steps.HealthConnectStepSyncer
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Daily completed-days steps sync to Health Connect. No-op (success) when the
 * user never enabled sync, Health Connect is unavailable, or permission was
 * revoked — the next scheduled run re-checks from the watermark.
 */
@HiltWorker
class HealthConnectSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncer: HealthConnectStepSyncer
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            syncer.syncCompletedDays()
            Result.success()
        } catch (e: Exception) {
            android.util.Log.e("HealthConnectSync", "Sync failed", e)
            Result.success()
        }
    }
}
