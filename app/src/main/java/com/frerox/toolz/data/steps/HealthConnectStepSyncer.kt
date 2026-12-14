package com.frerox.toolz.data.steps

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.frerox.toolz.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One-way, write-only Health Connect steps sync.
 *
 * Invariants that keep it exact:
 * - Only fully completed days are ever written (today is still accumulating,
 *   so writing it would need corrections that Health Connect cannot do).
 * - A per-day watermark advances only after that day succeeds, and every day
 *   is reconciled against the Health Connect aggregate before inserting, so a
 *   retry after a crash mid-loop inserts only the missing difference. Records
 *   are additive in Health Connect; a positive difference record for the same
 *   day window sums to the right total.
 * - Days where other apps already recorded more steps are left untouched.
 */
@Singleton
class HealthConnectStepSyncer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val stepRepository: StepRepository
) {

    sealed interface SyncResult {
        data object Disabled : SyncResult
        data object Unavailable : SyncResult
        data object PermissionMissing : SyncResult
        data object UpToDate : SyncResult
        data class Synced(val daysProcessed: Int) : SyncResult
    }

    fun isAvailable(): Boolean = try {
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    } catch (_: Exception) {
        false
    }

    suspend fun syncCompletedDays(): SyncResult {
        if (!settingsRepository.healthConnectSyncEnabled.first()) return SyncResult.Disabled
        if (!isAvailable()) return SyncResult.Unavailable

        val client = try {
            HealthConnectClient.getOrCreate(context)
        } catch (e: Exception) {
            Log.w(TAG, "Health Connect client unavailable: ${e.message}")
            return SyncResult.Unavailable
        }

        val granted = try {
            client.permissionController.getGrantedPermissions()
        } catch (e: Exception) {
            Log.w(TAG, "Health Connect permission check failed: ${e.message}")
            return SyncResult.PermissionMissing
        }
        val writePerm = HealthPermission.getWritePermission(StepsRecord::class)
        val readPerm = HealthPermission.getReadPermission(StepsRecord::class)
        if (writePerm !in granted || readPerm !in granted) return SyncResult.PermissionMissing

        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val watermark = settingsRepository.healthConnectLastSyncedDay.first()
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        // First enable backfills at most 30 completed days; later runs resume
        // from the watermark, one day at a time.
        var day = watermark?.plusDays(1) ?: today.minusDays(BACKFILL_DAYS.toLong())
        if (day.isAfter(yesterday)) return SyncResult.UpToDate

        val entries = stepRepository.stepsInRangeAscOneShot(day.toString(), yesterday.toString())
            .associate { it.date to it.steps }
        val zone = ZoneId.systemDefault()
        var processed = 0

        while (!day.isAfter(yesterday)) {
            val total = entries[day.toString()] ?: 0
            if (total > 0) {
                val start: Instant = day.atStartOfDay(zone).toInstant()
                val end: Instant = day.plusDays(1).atStartOfDay(zone).toInstant()
                val existing = aggregateDayTotal(client, start, end)
                val diff = total.toLong() - existing
                if (diff > 0) {
                    val startOffset: ZoneOffset = zone.rules.getOffset(start)
                    val endOffset: ZoneOffset = zone.rules.getOffset(end.minusMillis(1))
                    client.insertRecords(
                        listOf(
                            StepsRecord(
                                count = diff,
                                startTime = start,
                                endTime = end,
                                startZoneOffset = startOffset,
                                endZoneOffset = endOffset,
                                metadata = Metadata.autoRecorded(
                                    device = Device(type = Device.TYPE_PHONE)
                                )
                            )
                        )
                    )
                }
            }
            settingsRepository.setHealthConnectLastSyncedDay(day.toString())
            processed++
            day = day.plusDays(1)
        }
        return SyncResult.Synced(processed)
    }

    /**
     * An empty day range aggregates to 0 without throwing, so any exception
     * here is a real failure (permission lost, service error). It must abort
     * the day rather than fall back to 0, or a retry could insert a duplicate.
     */
    private suspend fun aggregateDayTotal(
        client: HealthConnectClient,
        start: Instant,
        end: Instant
    ): Long {
        val response = client.aggregate(
            AggregateRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, end)
            )
        )
        return response[StepsRecord.COUNT_TOTAL] ?: 0L
    }

    companion object {
        private const val TAG = "HealthConnectSync"
        private const val BACKFILL_DAYS = 30
    }
}
