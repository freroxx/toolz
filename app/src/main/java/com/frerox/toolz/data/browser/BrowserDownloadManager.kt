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
import android.os.Environment
import android.webkit.CookieManager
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
    val mimeType: String?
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
    ) {
        // DownloadManager cannot fetch blob:/data: URLs (Chromium fires the
        // listener for them); only real http(s) downloads are enqueueable.
        val scheme = Uri.parse(url).scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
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

        val id = downloadManager.enqueue(request)
        ownIds += id
        refreshDownloads()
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
                val localUri = it.getString(localUriCol)
                val path = localUri?.let { u -> runCatching { Uri.parse(u).path }.getOrNull() }
                val isOurs = id in ownIds ||
                    (path != null && path.contains("/Download/Toolz/"))
                if (!isOurs) continue
                if (!seen.add(id)) continue
                val total = it.getLong(totalCol)
                val downloaded = it.getLong(bytesCol)
                val status = it.getInt(statusCol)
                val filePath = path ?: continue
                items += DownloadItem(
                    id = id,
                    fileName = it.getString(titleCol)?.takeIf { n -> n.isNotBlank() }
                        ?: File(filePath).name,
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
        _downloads.value = items.sortedByDescending { it.id }
        // Prune remembered ids the system no longer reports (deleted rows).
        synchronized(ownIds) { ownIds.retainAll(seen) }
        val anyRunning = items.any {
            it.status == DownloadManager.STATUS_RUNNING || it.status == DownloadManager.STATUS_PENDING
        }
        if (anyRunning && pollJob?.isActive != true) {
            pollJob = scope.launch {
                while (true) {
                    delay(1_000)
                    refreshInternal()
                    val stillRunning = _downloads.value.any {
                        it.status == DownloadManager.STATUS_RUNNING || it.status == DownloadManager.STATUS_PENDING
                    }
                    if (!stillRunning) break
                }
            }
        }
    }

    fun deleteDownload(item: DownloadItem) {
        // Remove from DownloadManager first: on scoped storage this is the
        // reliable delete path, File.delete() may silently fail.
        runCatching { downloadManager.remove(item.id) }
        ownIds -= item.id
        runCatching {
            val file = File(item.filePath)
            if (file.exists()) file.delete()
        }
        refreshDownloads()
    }
}
