/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.worker

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.frerox.toolz.data.battery.BatteryRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

@HiltWorker
class BatterySampleWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val batteryRepository: BatteryRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): ListenableWorker.Result =
        runCatching {
            batteryRepository.recordSample(force = true)
        }.fold(
            onSuccess = { ListenableWorker.Result.success() },
            onFailure = { e ->
                if (e is CancellationException) throw e
                Log.w(TAG, "Battery sample recording failed", e)
                ListenableWorker.Result.failure()
            },
        )

    private companion object {
        const val TAG = "BatterySampleWorker"
    }
}
