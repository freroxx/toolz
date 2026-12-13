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

package com.frerox.toolz.data.browser

import android.app.Application
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.Cursor
import android.net.Uri
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class DownloadItem(
    val id: Long,
    val fileName: String,
    val filePath: String,
    val progress: Float,
    val status: Int, // DownloadManager.STATUS_*
    val totalSize: Long,
    val mimeType: String?,
    /** content:// URI for opening/sharing without FileProvider path mapping. */
    val contentUri: String? = null
)

@Singleton
class BrowserDownloadManager @Inject constructor(
    private val application: Application
) {
    private val downloadManager =
        application.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    /** IDs enqueued by this process; used to tell our downloads from other apps'. */
    private val ownIds = mutableSetOf<Long>()

    /** Blob/data saves handled in-app (not via DownloadManager). Negative ids. */
    private val manualItems = mutableListOf<DownloadItem>()
    private var manualSeq = -1L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    private val completionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
                refreshDownloads()
            }
        }
    }

    init {
        ContextCompat.registerReceiver(
            application,
            completionReceiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        refreshDownloads()
    }

    fun startDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        isPrivate: Boolean = false,
    ): Boolean {
        // DownloadManager cannot fetch blob:/data: URLs (the screen bridge
        // saves those in-app). Only real http(s) downloads are enqueueable.
        val scheme = Uri.parse(url).scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return false
        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .replace('/', '_').replace('\\', '_').ifBlank { "download" }
        val request = DownloadManager.Request(Uri.parse(url))
            .setMimeType(mimeType)
            .setTitle(fileName)
            .setDescription("Downloading file...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        if (isPrivate) {
            // Private-tab downloads must not land in public Downloads/Toolz.
            val dir = File(application.cacheDir, "downloads-private").apply { mkdirs() }
            request.setDestinationUri(Uri.fromFile(File(dir, fileName)))
        } else {
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Toolz/$fileName")
        }
        request
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)

        if (!userAgent.isNullOrBlank()) {
            request.addRequestHeader("User-Agent", userAgent)
        }
        // Many CDNs reject downloads without the session cookie the page holds.
        val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        if (!cookie.isNullOrBlank()) {
            request.addRequestHeader("Cookie", cookie)
        }

        val id = runCatching { downloadManager.enqueue(request) }.getOrElse {
            android.util.Log.e("BrowserDownloads", "Enqueue failed for $url", it)
            return false
        }
        synchronized(ownIds) { ownIds += id }
        refreshDownloads()
        return true
    }

    /**
     * Saves a blob:/data: download already fetched to a data URL by page JS.
     * Writes via MediaStore (public Downloads/Toolz) on API 29+ for normal
     * tabs, or app cache for private tabs and pre-29 devices.
     */
    fun saveDataUrl(dataUrl: String, suggestedName: String?, mimeHint: String?, isPrivate: Boolean): Boolean {
        return try {
            val comma = dataUrl.indexOf(',')
            if (comma < 0) return false
            val meta = dataUrl.substring(0, comma)
            val payload = dataUrl.substring(comma + 1)
            val bytes = if (meta.contains(";base64", ignoreCase = true)) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                java.net.URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
            }
            val mime = mimeHint?.takeIf { it.isNotBlank() }
                ?: meta.substringAfter("data:").substringBefore(";").takeIf { it.isNotBlank() }
                ?: "application/octet-stream"
            val baseName = suggestedName?.replace('/', '_')?.replace('\\', '_')?.trim()
                ?.takeIf { it.isNotBlank() } ?: "download"
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.let { ".$it" } ?: ""
            val fileName = if (baseName.contains('.')) baseName else baseName + ext

            var manualContentUri: String? = null
            val filePath: String = if (!isPrivate && Build.VERSION.SDK_INT >= 29) {
                val resolver = application.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Toolz")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
                manualContentUri = uri.toString()
                val written = resolver.openOutputStream(uri)?.use { out -> out.write(bytes); true } ?: false
                if (!written) return false
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                var path: String? = null
                resolver.query(uri, arrayOf(MediaStore.Downloads.DATA), null, null, null)?.use { c ->
                    if (c.moveToFirst()) path = c.getString(0)
                }
                path ?: File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "Toolz/$fileName",
                ).absolutePath
            } else {
                val dir = File(application.cacheDir, if (isPrivate) "downloads-private" else "downloads")
                    .apply { mkdirs() }
                val file = File(dir, fileName)
                file.writeBytes(bytes)
                file.absolutePath
            }

            val item = DownloadItem(
                id = synchronized(manualItems) { manualSeq-- },
                contentUri = manualContentUri,
                fileName = fileName,
                filePath = filePath,
                progress = 1f,
                status = DownloadManager.STATUS_SUCCESSFUL,
                totalSize = bytes.size.toLong(),
                mimeType = mime,
            )
            synchronized(manualItems) { manualItems += item }
            refreshDownloads()
            true
        } catch (e: Exception) {
            android.util.Log.e("BrowserDownloads", "saveDataUrl failed", e)
            false
        }
    }

    /**
     * Queues a refresh on IO (the query plus per-row work must never run on
     * the calling thread) and keeps polling every second while anything is
     * running, so progress actually moves instead of freezing until the
     * completion broadcast.
     */
    fun refreshDownloads() {
        scope.launch { refreshInternal() }
    }

    private fun refreshInternal() {
        val items = mutableListOf<DownloadItem>()
        val seen = mutableSetOf<Long>()
        val queriedIds = mutableSetOf<Long>()
        val query = DownloadManager.Query()
        // After process death ownIds is empty and we fall back to an
        // unfiltered scan narrowed by the Downloads/Toolz path check below.
        synchronized(ownIds) {
            if (ownIds.isNotEmpty()) query.setFilterById(*ownIds.toLongArray())
        }
        val cursor: Cursor? = runCatching { downloadManager.query(query) }.getOrNull()
        cursor?.use {
            fun col(name: String): Int = it.getColumnIndexOrThrow(name)
            val idCol = col(DownloadManager.COLUMN_ID)
            val titleCol = col(DownloadManager.COLUMN_TITLE)
            val localUriCol = col(DownloadManager.COLUMN_LOCAL_URI)
            val statusCol = col(DownloadManager.COLUMN_STATUS)
            val bytesCol = col(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalCol = col(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val uriCol = col(DownloadManager.COLUMN_URI)
            while (it.moveToNext()) {
                val id = it.getLong(idCol)
                queriedIds += id
                val localUri = it.getString(localUriCol)
                val path = localUri?.let { u -> runCatching { Uri.parse(u).path }.getOrNull() }
                val title = it.getString(titleCol)?.takeIf { n -> n.isNotBlank() }
                val isOurs = synchronized(ownIds) { id in ownIds } ||
                    (path != null && (path.contains("/Download/Toolz/") || path.contains("downloads-private")))
                if (!isOurs) continue
                if (!seen.add(id)) continue
                val total = it.getLong(totalCol)
                val downloaded = it.getLong(bytesCol)
                val status = it.getInt(statusCol)
                // Pending rows may have no local URI yet: keep them with the
                // expected destination path instead of dropping (and then
                // pruning) the row.
                val filePath = path ?: File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "Toolz/${title ?: "download"}",
                ).absolutePath
                items += DownloadItem(
                    id = id,
                    fileName = title ?: File(filePath).name,
                    filePath = filePath,
                    progress = when {
                        status == DownloadManager.STATUS_SUCCESSFUL -> 1f
                        total > 0 -> (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        else -> 0f
                    },
                    status = status,
                    totalSize = total.coerceAtLeast(0L),
                    // DownloadManager exposes no MIME column; derive from the
                    // saved file name, falling back to the source URL guess.
                    contentUri = runCatching { downloadManager.getUriForDownloadedFile(id)?.toString() }.getOrNull(),
                    mimeType = android.webkit.MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(File(filePath).extension)
                        ?: it.getString(uriCol)?.let { u ->
                            runCatching { URLUtil.guessFileName(u, null, null) }.getOrNull()
                        }?.let { name ->
                            android.webkit.MimeTypeMap.getSingleton()
                                .getMimeTypeFromExtension(name.substringAfterLast('.', ""))
                        }
                )
            }
        }
        val merged = (items + synchronized(manualItems) { manualItems.toList() })
            .distinctBy { it.filePath }
        _downloads.value = merged.sortedByDescending {
            runCatching { File(it.filePath).lastModified() }.getOrDefault(0L)
        }
        // Prune remembered ids the system no longer reports (deleted rows).
        // Rows skipped for any other reason must keep their id, or the row
        // can never be recovered by later refreshes.
        synchronized(ownIds) { ownIds.retainAll(queriedIds) }
        val anyRunning = items.any {
            it.status == DownloadManager.STATUS_RUNNING || it.status == DownloadManager.STATUS_PENDING
        }
        val awaitingRows = items.isEmpty() && synchronized(ownIds) { ownIds.isNotEmpty() }
        if ((anyRunning || awaitingRows) && pollJob?.isActive != true) {
            pollJob = scope.launch {
                // Poll ~1s while a download is live (cap ~30 min so a download
                // stuck in RUNNING cannot poll forever; the completion
                // broadcast still refreshes afterwards).
                var attempts = 0
                while (attempts < 1800) {
                    delay(1_000)
                    attempts++
                    refreshInternal()
                    val stillRunning = _downloads.value.any {
                        it.status == DownloadManager.STATUS_RUNNING || it.status == DownloadManager.STATUS_PENDING
                    }
                    val stillAwaiting = _downloads.value.isEmpty() &&
                        synchronized(ownIds) { ownIds.isNotEmpty() }
                    if (!stillRunning && !stillAwaiting) break
                }
            }
        }
    }

    fun deleteDownload(item: DownloadItem) {
        if (item.id < 0) {
            synchronized(manualItems) { manualItems.removeAll { it.id == item.id } }
            runCatching {
                application.contentResolver.delete(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    "${MediaStore.MediaColumns.DATA}=?",
                    arrayOf(item.filePath),
                )
            }
            runCatching { File(item.filePath).delete() }
            refreshDownloads()
            return
        }
        // Remove from DownloadManager first: on scoped storage this is the
        // reliable delete path, File.delete() may silently fail.
        runCatching { downloadManager.remove(item.id) }
        synchronized(ownIds) { ownIds -= item.id }
        runCatching {
            val file = File(item.filePath)
            if (file.exists()) file.delete()
        }
        refreshDownloads()
    }
}
