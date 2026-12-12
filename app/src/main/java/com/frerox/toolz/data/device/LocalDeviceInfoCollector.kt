/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.data.device

import android.app.ActivityManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import com.frerox.toolz.data.battery.BatteryRepository
import com.frerox.toolz.data.battery.BatterySnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.net.Inet4Address
import javax.inject.Inject
import javax.inject.Singleton

enum class CameraFacing { FRONT, BACK, EXTERNAL, OTHER }

data class CameraLensInfo(
    val facing: CameraFacing,
    val megapixels: Float,
    val focalLengthsMm: List<Float>,
    val apertures: List<Float>,
)

data class SensorInfo(val name: String, val type: Int, val vendor: String)

data class LocalDeviceInfo(
    val brand: String,
    val model: String,
    val device: String,
    val hardware: String,
    val soc: String,
    val androidVersion: String,
    val apiLevel: Int,
    val securityPatch: String,
    val kernelVersion: String,
    val buildId: String,
    val cpuCores: Int,
    val cpuFreqMhz: Int?,
    val cpuArch: String,
    val totalRamBytes: Long,
    val availRamBytes: Long,
    val totalStorageBytes: Long,
    val availStorageBytes: Long,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val screenDensityDpi: Int,
    val screenSizeInches: Double,
    val refreshRateHz: Int,
    val glEsVersion: String,
    val cameras: List<CameraLensInfo>,
    val sensors: List<SensorInfo>,
    val wifiIp: String?,
    val isRooted: Boolean,
    val battery: BatterySnapshot?,
)

@Singleton
class LocalDeviceInfoCollector @Inject constructor(
    @ApplicationContext private val context: Context,
    private val batteryRepository: BatteryRepository,
) {

    suspend fun collect(): LocalDeviceInfo = withContext(Dispatchers.IO) {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()

        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            dm.getDisplay(Display.DEFAULT_DISPLAY)
        } else {
            @Suppress("DEPRECATION")
            wm.defaultDisplay
        }

        @Suppress("DEPRECATION")
        display?.getRealMetrics(metrics)

        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)

        val internalStorage = StatFs(Environment.getDataDirectory().path)
        val totalInternal = internalStorage.blockCountLong * internalStorage.blockSizeLong
        val availableInternal = internalStorage.availableBlocksLong * internalStorage.blockSizeLong

        val battery = try {
            batteryRepository.snapshotNow()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            batteryRepository.state.value
        }

        LocalDeviceInfo(
            brand = Build.BRAND.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            device = Build.DEVICE,
            hardware = Build.HARDWARE,
            soc = getImprovedSocName(),
            androidVersion = "Android ${Build.VERSION.RELEASE}",
            apiLevel = Build.VERSION.SDK_INT,
            securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Build.VERSION.SECURITY_PATCH
            } else {
                "N/A"
            },
            kernelVersion = System.getProperty("os.version") ?: "Unknown",
            buildId = Build.ID,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            cpuFreqMhz = getCpuMaxFreqMhz(),
            cpuArch = System.getProperty("os.arch") ?: "Unknown",
            totalRamBytes = memoryInfo.totalMem,
            availRamBytes = memoryInfo.availMem,
            totalStorageBytes = totalInternal,
            availStorageBytes = availableInternal,
            screenWidthPx = metrics.widthPixels,
            screenHeightPx = metrics.heightPixels,
            screenDensityDpi = metrics.densityDpi,
            screenSizeInches = calculateScreenSize(metrics),
            refreshRateHz = display?.mode?.refreshRate?.toInt() ?: 0,
            glEsVersion = activityManager.deviceConfigurationInfo?.glEsVersion ?: "",
            cameras = getCameraInfo(context),
            sensors = getSensorInfo(context),
            wifiIp = getWifiIpAddress(context),
            isRooted = checkRootMethod(),
            battery = battery,
        )
    }

    private fun getImprovedSocName(): String {
        try {
            val cpuInfo = File("/proc/cpuinfo").readLines()
            val hardware = cpuInfo.find { it.startsWith("Hardware", true) }
                ?.split(":")?.getOrNull(1)?.trim()
            if (!hardware.isNullOrBlank() && !hardware.contains("unknown", true)) {
                return hardware
            }
            val modelName = cpuInfo.find {
                it.startsWith("Model Name", true) || it.startsWith("Processor", true)
            }?.split(":")?.getOrNull(1)?.trim()
            if (!modelName.isNullOrBlank() && !modelName.contains("unknown", true)) {
                return modelName
            }
        } catch (e: Exception) {
        }

        return try {
            val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manufacturer = Build.SOC_MANUFACTURER
                val model = Build.SOC_MODEL
                if (!manufacturer.isNullOrBlank() && !model.isNullOrBlank()) {
                    "$manufacturer $model"
                } else model ?: Build.BOARD
            } else {
                Build.BOARD
            }
            if (soc.isBlank() || soc.contains("unknown", true)) Build.HARDWARE else soc
        } catch (e: Exception) {
            Build.HARDWARE
        }
    }

    private fun getCpuMaxFreqMhz(): Int? {
        return try {
            RandomAccessFile(
                "/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq",
                "r",
            ).use { reader ->
                val mhz = (reader.readLine().toLong() / 1000).toInt()
                mhz.takeIf { it > 0 }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun calculateScreenSize(metrics: DisplayMetrics): Double {
        if (metrics.xdpi <= 0f || metrics.ydpi <= 0f) return 0.0
        val x = (metrics.widthPixels.toDouble() / metrics.xdpi).let { it * it }
        val y = (metrics.heightPixels.toDouble() / metrics.ydpi).let { it * it }
        return Math.sqrt(x + y)
    }

    private fun getCameraInfo(context: Context): List<CameraLensInfo> {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return try {
            cameraManager.cameraIdList.mapNotNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val lensFacing = chars.get(CameraCharacteristics.LENS_FACING)
                val facing = when (lensFacing) {
                    CameraCharacteristics.LENS_FACING_FRONT -> CameraFacing.FRONT
                    CameraCharacteristics.LENS_FACING_BACK -> CameraFacing.BACK
                    CameraCharacteristics.LENS_FACING_EXTERNAL -> CameraFacing.EXTERNAL
                    else -> CameraFacing.OTHER
                }
                val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                if (sensorSize != null) {
                    val megapixels = (sensorSize.width * sensorSize.height) / 1000000.0f
                    CameraLensInfo(
                        facing = facing,
                        megapixels = megapixels,
                        focalLengthsMm = chars.get(
                            CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS,
                        )?.toList() ?: emptyList(),
                        apertures = chars.get(
                            CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES,
                        )?.toList() ?: emptyList(),
                    )
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun getSensorInfo(context: Context): List<SensorInfo> {
        return try {
            (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
                .getSensorList(Sensor.TYPE_ALL)
                .map { SensorInfo(it.name, it.type, it.vendor ?: "") }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun getWifiIpAddress(context: Context): String? {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val linkProperties = cm.getLinkProperties(cm.activeNetwork)
            val addresses = linkProperties?.linkAddresses.orEmpty()
            val chosen = addresses.firstOrNull {
                it.address.isSiteLocalAddress && it.address is Inet4Address
            } ?: addresses.firstOrNull { it.address.isSiteLocalAddress }
            chosen?.address?.hostAddress
        } catch (e: Exception) {
            null
        }
    }

    private fun checkRootMethod(): Boolean {
        val paths = arrayOf(
            "/system/app/Superuser.apk", "/sbin/su", "/system/bin/su", "/system/xbin/su",
            "/data/local/xbin/su", "/data/local/bin/su", "/system/sd/xbin/su",
            "/system/bin/failsafe/su", "/data/local/su", "/su/bin/su",
        )
        for (path in paths) {
            if (File(path).exists()) return true
        }
        return false
    }
}

object DeviceModelQuery {

    fun bestQuery(brand: String, model: String, device: String): String {
        val manufacturer = brand.trim()
        val modelTrimmed = model.trim()
        val brandTrimmed = brand.trim()
        val deviceTrimmed = device.trim()

        val displayBrand = brandTrimmed.replaceFirstChar { it.uppercaseChar() }
            .ifBlank { manufacturer.replaceFirstChar { it.uppercaseChar() } }

        val looksLikeCode = isModelCode(modelTrimmed)

        val query = when {
            modelTrimmed.contains(manufacturer, ignoreCase = true) ||
                modelTrimmed.contains(brandTrimmed, ignoreCase = true) -> modelTrimmed

            !looksLikeCode && modelTrimmed.length > 6 -> "$displayBrand $modelTrimmed".trim()

            looksLikeCode && (manufacturer.equals("samsung", ignoreCase = true) ||
                brandTrimmed.equals("samsung", ignoreCase = true)) -> {
                val stripped = modelTrimmed
                    .uppercase()
                    .removePrefix("SM-")
                    .removePrefix("GT-")
                    .removePrefix("SCH-")
                    .removePrefix("SGH-")
                val baseModel = stripped.replace(Regex("[A-Z]$"), "")
                "Samsung Galaxy $baseModel".trim()
            }

            else -> "$displayBrand $modelTrimmed".trim()
        }

        return query
            .ifBlank { "$displayBrand $deviceTrimmed".trim() }
            .ifBlank { "Unknown" }
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    private fun isModelCode(model: String): Boolean {
        if (model.length < 3) return true

        val knownPrefixes = listOf(
            "SM-", "GT-", "SCH-", "SGH-", "SPH-", "SCV", "SC-", "SCG",
            "XT", "LG-", "HTC", "ZTE", "CPH", "CPB", "RMX", "RMP",
            "IN20", "M2", "NX", "BV", "V20",
        )
        if (knownPrefixes.any { model.uppercase().startsWith(it) }) return true

        val hasDigit = model.any { it.isDigit() }
        val hasLetter = model.any { it.isLetter() }
        if (model.length <= 7 && hasDigit && hasLetter) return true

        if (model.all { it.isDigit() || it == '-' || it == '_' }) return true

        if (!model.contains(' ') && model == model.uppercase() && model.length <= 10) return true

        return false
    }
}
