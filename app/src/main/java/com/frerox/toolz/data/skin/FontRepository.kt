/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.skin

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.frerox.toolz.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Thrown when the user attempts to download a font without an active internet connection. */
class NoInternetFontException(val fontName: String) :
    IllegalStateException("No internet connection to download $fontName.")

/**
 * Manages built-in bundled fonts, on-demand downloaded catalog fonts
 * (SHA-256 verified against commit-pinned google/fonts URLs), and
 * user-imported custom .ttf/.otf fonts.
 */
@Singleton
class FontRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val customFontManager: CustomFontManager,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    private val cacheDir: File by lazy {
        File(context.filesDir, "fonts").apply { if (!exists()) mkdirs() }
    }

    private val familyCache = ConcurrentHashMap<String, FontFamily>()

    private val _downloadedIds = MutableStateFlow(scanDownloadedIds())
    val downloadedIds: StateFlow<Set<String>> = _downloadedIds.asStateFlow()

    private val _downloadingId = MutableStateFlow<String?>(null)
    val downloadingId: StateFlow<String?> = _downloadingId.asStateFlow()

    private val _downloadError = MutableStateFlow<Pair<String, String>?>(null)
    val downloadError: StateFlow<Pair<String, String>?> = _downloadError.asStateFlow()

    val activeFontId: Flow<String> = settingsRepository.appFontId

    val customFonts: Flow<List<CustomFontMeta>> = settingsRepository.customFontsJson.map { raw ->
        decodeCustomFonts(raw)
    }

    private fun decodeCustomFonts(raw: String?): List<CustomFontMeta> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(CustomFontMeta.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    private suspend fun persistCustomFonts(list: List<CustomFontMeta>) {
        val raw = runCatching {
            json.encodeToString(ListSerializer(CustomFontMeta.serializer()), list)
        }.getOrDefault("")
        settingsRepository.setCustomFontsJson(raw)
    }

    private fun scanDownloadedIds(): Set<String> {
        val result = mutableSetOf<String>()
        for (spec in FontCatalog.BUILT_IN) {
            if (!spec.bundled && cachedFileFor(spec.id).let { it.exists() && it.length() > 0L }) {
                result += spec.id
            }
        }
        return result
    }

    private fun cachedFileFor(id: String): File = File(cacheDir, "$id.ttf")

    fun isAvailableOffline(id: String): Boolean {
        val spec = FontCatalog.find(id)
        if (spec.id == FontCatalog.DEFAULT_ID || spec.bundled) return true
        return _downloadedIds.value.contains(spec.id) || cachedFileFor(spec.id).let { it.exists() && it.length() > 0L }
    }

    /** Returns true when the device reports a connected network capable of reaching the internet. */
    fun hasInternetConnection(): Boolean = try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    } catch (_: Exception) {
        false
    }

    fun clearDownloadError() {
        _downloadError.value = null
    }

    /**
     * Resolves a font ID (built-in or "custom:<id>") to a Compose [FontFamily].
     * Always fails open to [FontFamily.Default] if missing or unreadable.
     */
    fun resolveFontFamily(fontId: String, customList: List<CustomFontMeta> = emptyList()): FontFamily {
        val clean = fontId.trim()
        if (clean.isEmpty() || clean == FontCatalog.DEFAULT_ID) return FontFamily.Default

        familyCache[clean]?.let { return it }

        val resolved: FontFamily? = if (FontCatalog.isCustomId(clean)) {
            val meta = customList.firstOrNull { it.id == clean }
            if (meta != null && customFontManager.exists(meta.fileName)) {
                CustomFontManager.buildFontFamily(customFontManager.file(meta.fileName), meta.isVariable)
            } else null
        } else {
            val spec = FontCatalog.find(clean)
            when {
                spec.id == FontCatalog.DEFAULT_ID -> FontFamily.Default
                spec.bundled && spec.resId != 0 -> buildBundledFamily(spec)
                else -> {
                    val f = cachedFileFor(spec.id)
                    if (f.exists() && f.length() > 0L) {
                        CustomFontManager.buildFontFamily(f, spec.variable, spec.minWeight, spec.maxWeight)
                    } else null
                }
            }
        }

        return if (resolved != null && resolved !== FontFamily.Default) {
            familyCache[clean] = resolved
            resolved
        } else {
            FontFamily.Default
        }
    }

    @OptIn(ExperimentalTextApi::class)
    private fun buildBundledFamily(spec: FontSpec): FontFamily? {
        return try {
            if (spec.variable) {
                val weights = listOf(
                    FontWeight.Light to 300,
                    FontWeight.Normal to 400,
                    FontWeight.Medium to 500,
                    FontWeight.SemiBold to 600,
                    FontWeight.Bold to 700,
                    FontWeight.ExtraBold to 800,
                    FontWeight.Black to 900,
                )
                FontFamily(
                    weights.map { (fw, target) ->
                        Font(
                            resId = spec.resId,
                            weight = fw,
                            style = FontStyle.Normal,
                            variationSettings = FontVariation.Settings(
                                FontVariation.weight(target.coerceIn(spec.minWeight, spec.maxWeight)),
                            ),
                        )
                    },
                )
            } else {
                FontFamily(Font(resId = spec.resId, weight = FontWeight.Normal))
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Human-readable name for Settings cards, Share my look preview, and Skin rows. */
    fun displayNameFor(fontId: String?, customList: List<CustomFontMeta> = emptyList()): String {
        val clean = fontId?.trim().orEmpty()
        if (clean.isEmpty() || clean == FontCatalog.DEFAULT_ID) return FontCatalog.find(FontCatalog.DEFAULT_ID).name
        if (FontCatalog.isCustomId(clean)) {
            return customList.firstOrNull { it.id == clean }?.displayName ?: "Custom Font"
        }
        return FontCatalog.find(clean).name
    }

    suspend fun selectFont(fontId: String): Result<Unit> {
        val clean = fontId.trim()
        if (clean == FontCatalog.DEFAULT_ID || FontCatalog.isCustomId(clean)) {
            settingsRepository.setAppFontId(clean)
            return Result.success(Unit)
        }
        val spec = FontCatalog.find(clean)
        if (spec.bundled || isAvailableOffline(spec.id)) {
            settingsRepository.setAppFontId(spec.id)
            return Result.success(Unit)
        }
        val dl = downloadFont(spec)
        if (dl.isSuccess) {
            settingsRepository.setAppFontId(spec.id)
        }
        return dl
    }

    suspend fun downloadFont(spec: FontSpec): Result<Unit> = withContext(Dispatchers.IO) {
        val url = spec.downloadUrl ?: return@withContext Result.success(Unit)
        if (!hasInternetConnection()) {
            return@withContext Result.failure(NoInternetFontException(spec.name))
        }
        val expectedHash = spec.sha256?.lowercase()
        _downloadingId.value = spec.id
        _downloadError.value = null
        val tmp = File(cacheDir, "${spec.id}.ttf.tmp")
        val dest = cachedFileFor(spec.id)
        try {
            val req = Request.Builder().url(url).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val msg = "Download failed (HTTP ${resp.code}). Try again when online."
                    _downloadError.value = spec.id to msg
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val body = resp.body ?: run {
                    val msg = "Empty font response. Try again later."
                    _downloadError.value = spec.id to msg
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val digest = MessageDigest.getInstance("SHA-256")
                FileOutputStream(tmp).use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            digest.update(buf, 0, n)
                            out.write(buf, 0, n)
                        }
                    }
                    out.flush()
                }
                if (expectedHash != null) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (actual != expectedHash) {
                        tmp.delete()
                        val msg = "Font checksum mismatch. Download aborted for safety."
                        _downloadError.value = spec.id to msg
                        return@withContext Result.failure(IllegalStateException(msg))
                    }
                }
            }
            val moved = runCatching { tmp.renameTo(dest) }.getOrDefault(false)
            if (!moved) {
                tmp.inputStream().use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
                tmp.delete()
            }
            familyCache.remove(spec.id)
            _downloadedIds.value = scanDownloadedIds()
            Result.success(Unit)
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            if (e is UnknownHostException || e is ConnectException ||
                e is NoRouteToHostException || e is SocketTimeoutException
            ) {
                return@withContext Result.failure(NoInternetFontException(spec.name))
            }
            val msg = "Could not download ${spec.name}. Check your connection and retry."
            _downloadError.value = spec.id to msg
            Result.failure(IllegalStateException(msg, e))
        } finally {
            if (_downloadingId.value == spec.id) _downloadingId.value = null
        }
    }

    suspend fun importCustomFont(uri: Uri, fallbackName: String? = null): Result<CustomFontMeta> {
        val res = customFontManager.importFromUri(uri, fallbackName)
        res.onSuccess { meta ->
            val current = decodeCustomFonts(settingsRepository.customFontsJson.first())
            val next = (listOf(meta) + current).distinctBy { it.id }.take(20)
            persistCustomFonts(next)
            familyCache.remove(meta.id)
            settingsRepository.setAppFontId(meta.id)
        }
        return res
    }

    suspend fun deleteCustomFont(id: String) {
        val current = decodeCustomFonts(settingsRepository.customFontsJson.first())
        val target = current.firstOrNull { it.id == id } ?: return
        customFontManager.delete(target.fileName)
        familyCache.remove(id)
        val remaining = current.filterNot { it.id == id }
        persistCustomFonts(remaining)
        if (settingsRepository.appFontId.first() == id) {
            settingsRepository.setAppFontId(FontCatalog.DEFAULT_ID)
        }
    }
}

/** Collects the active font preference and custom metadata, returning the resolved [FontFamily]. */
@Composable
fun rememberAppFontFamily(fontRepository: FontRepository): FontFamily {
    val activeId by fontRepository.activeFontId.collectAsState(initial = FontCatalog.DEFAULT_ID)
    val customList by fontRepository.customFonts.collectAsState(initial = emptyList())
    val downloadedIds by fontRepository.downloadedIds.collectAsState()
    return remember(activeId, customList, downloadedIds) {
        fontRepository.resolveFontFamily(activeId, customList)
    }
}
