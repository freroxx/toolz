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

package com.frerox.toolz.data.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.room.Room
import com.frerox.toolz.BuildConfig
import com.frerox.toolz.data.AppDatabase
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import com.frerox.toolz.data.whisper.WhisperDatabase
import com.frerox.toolz.data.ai.AiChat
import com.frerox.toolz.data.ai.AiMessage
import com.frerox.toolz.data.ai.AiSettingsManager
import com.frerox.toolz.data.catalog.CatalogSearchEntry
import com.frerox.toolz.data.calendar.EventEntry
import com.frerox.toolz.data.clipboard.BlobRef
import com.frerox.toolz.data.clipboard.ClipAiState
import com.frerox.toolz.data.clipboard.ClipSensitivityReason
import com.frerox.toolz.data.clipboard.ClipboardAttachment
import com.frerox.toolz.data.clipboard.ClipboardBlobStore
import com.frerox.toolz.data.clipboard.ClipboardEntry
import com.frerox.toolz.data.clipboard.ClipboardHashAttachment
import com.frerox.toolz.data.clipboard.ClipboardHashing
import com.frerox.toolz.data.clipboard.ClipboardType
import com.frerox.toolz.data.crypto.CryptoHistoryEntry
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.data.dashboard.DashboardBackupPayload
import com.frerox.toolz.data.dashboard.GridItemType
import com.frerox.toolz.data.focus.AppLimit
import com.frerox.toolz.data.focus.CaffeinateApp
import com.frerox.toolz.data.math.MathHistory
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.data.music.Playlist
import com.frerox.toolz.data.music.effectiveMusicFingerprint
import com.frerox.toolz.data.music.mergeExactUriUserData
import com.frerox.toolz.data.music.mergeUserData
import com.frerox.toolz.data.music.musicFingerprint
import com.frerox.toolz.data.notepad.Note
import com.frerox.toolz.data.notepad.NoteAttachment
import com.frerox.toolz.data.notifications.NotificationEntry
import com.frerox.toolz.data.password.PasswordEntity
import com.frerox.toolz.data.pdf.PdfMetadata
import com.frerox.toolz.data.search.BookmarkEntry
import com.frerox.toolz.data.search.QuickLinkEntry
import com.frerox.toolz.data.search.SearchHistoryEntry
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.data.steps.StepEntry
import com.frerox.toolz.data.todo.TaskEntry
import com.frerox.toolz.util.security.KeyManager
import com.frerox.toolz.util.secure.AppBinding
import com.frerox.toolz.util.secure.SecureContainer
import com.squareup.moshi.JsonAdapter
import com.frerox.toolz.R
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import dagger.hilt.android.qualifiers.ApplicationContext
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val aiSettingsManager: AiSettingsManager,
    private val moshi: Moshi,
    // Clipboard v2: decrypts blobs for export and re-encrypts them on restore.
    private val clipboardBlobStore: ClipboardBlobStore,
    // Restore honors the user's configured per-item quota.
    private val settingsRepository: SettingsRepository,
    // T-P0-03 (additive): TASKS restore must reschedule (alarms don't survive export).
    private val taskScheduler: com.frerox.toolz.util.TaskAlarmScheduler,
    // Whisper history transfer: plaintext this device already opened, written
    // inside the password-protected container and re-sealed on restore.
    private val whisperHistoryArchive: com.frerox.toolz.data.whisper.WhisperHistoryArchive,
    // Needed so a cross-device restore can rekey this database to the
    // backup's passphrase instead of stranding it under the old key.
    private val whisperDatabase: com.frerox.toolz.data.whisper.WhisperDatabase,
) {
    private val manifestAdapter = moshi.adapter(ToolzBackupManifest::class.java)
    private val clipboardV2Adapter = moshi.adapter(ClipboardBackupV2::class.java)
    private val stringMapAdapter = moshi.adapter<Map<String, String>>(
        Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
    )

    private val _progress = MutableStateFlow<String?>(null)
    val progress: StateFlow<String?> = _progress.asStateFlow()

    private val _progressFraction = MutableStateFlow(0f)
    val progressFraction: StateFlow<Float> = _progressFraction.asStateFlow()

    private fun setProgress(label: String?, fraction: Float) {
        _progress.value = label
        _progressFraction.value = fraction.coerceIn(0f, 1f)
    }

    private inline fun <reified T> listAdapter(): JsonAdapter<List<T>> =
        moshi.adapter(Types.newParameterizedType(List::class.java, T::class.java))

    suspend fun exportReusableBackup(
        reason: String = "manual",
        items: Set<BackupItem> = BackupItem.entries.toSet(),
        protection: BackupProtection = BackupProtection.None,
    ): BackupExportResult = withContext(Dispatchers.IO) {
        // Validate before writing anything: history carries readable message
        // text, and a 6-digit PIN has only 1,000,000 guesses offline. Failing
        // here also avoids leaving a half-written plaintext staging zip behind.
        if (items.contains(BackupItem.WHISPER_HISTORY) &&
            (protection !is BackupProtection.Secret ||
                protection.mode != SecureContainer.SecretMode.PASSWORD)
        ) {
            throw BackupHistoryRequiresPasswordException()
        }
        // Vault passwords, their history and AI provider keys are credentials:
        // they may only leave the device inside the encrypted container.
        // (Scheduled backups already exclude these items entirely.)
        if ((items.contains(BackupItem.PASSWORDS) || items.contains(BackupItem.AI_KEYS)) &&
            protection !is BackupProtection.Secret
        ) {
            throw IllegalStateException(
                "Password Vault and AI keys require PIN/password-protected backup"
            )
        }
        setProgress(context.getString(R.string.st_Backup_Progress_Preparing), 0.06f)
        checkpointDatabase()

        val stagingDir = File(context.cacheDir, "toolz_backup_staging").apply { mkdirs() }
        val fileName = "toolz_backup_${System.currentTimeMillis()}.tzbk"
        val tempZip = File(stagingDir, "$fileName.partial").apply {
            if (exists()) delete()
        }
        val entryHashes = linkedMapOf<String, String>()

        ZipOutputStream(FileOutputStream(tempZip)).use { zip ->
            // Security: only bundle the SQLCipher passphrase when the backup
            // actually contains database content. It is plaintext inside the
            // zip, so including it unconditionally exfiltrates the vault key
            // even for settings-only backups.
            val needsPassphrase = items.any {
                it == BackupItem.NOTES || it == BackupItem.TASKS || it == BackupItem.AI_HISTORY ||
                    it == BackupItem.PASSWORDS || it == BackupItem.SEARCH_HISTORY ||
                    it == BackupItem.NOTIFICATIONS || it == BackupItem.CALENDAR ||
                    it == BackupItem.CLIPBOARD || it == BackupItem.STEPS ||
                    it == BackupItem.MATH_HISTORY || it == BackupItem.PDF_METADATA ||
                    it == BackupItem.CATALOG_DATA || it == BackupItem.DASHBOARD_CUSTOMIZATION ||
                    it == BackupItem.MUSIC || it == BackupItem.OTHERS
            }
            if (needsPassphrase) {
                addTextEntry(
                    zip = zip,
                    path = "security/sqlcipher_passphrase.txt",
                    text = KeyManager.getOrCreateMasterKeyString(context),
                    entryHashes = entryHashes
                )
            }

            // 2. AI Settings
            if (items.contains(BackupItem.AI_KEYS)) {
                addTextEntry(
                    zip = zip,
                    path = "ai_settings/portable.json",
                    text = stringMapAdapter.toJson(aiSettingsManager.exportPortableSettings()),
                    entryHashes = entryHashes
                )
            }

            // 3. Database Items (Selective)
            setProgress(context.getString(R.string.st_Backup_Progress_Preparing), 0.16f)
            exportDatabaseItems(zip, items, entryHashes)

            // 4. Whisper Data (Multi-Account Selective)
            if (items.contains(BackupItem.WHISPER_ACCESS)) {
                setProgress("Whisper Access Files", 0.58f)
                val toolzDownloads = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Toolz")
                if (toolzDownloads.exists() && toolzDownloads.isDirectory) {
                    toolzDownloads.listFiles { file ->
                        file.isFile && (file.name.endsWith(".enc", ignoreCase = true) || file.name.endsWith(".aubup", ignoreCase = true))
                    }?.forEach { accessFile ->
                        addFileEntry(zip, accessFile, "whisper/access_files/${accessFile.name}", entryHashes)
                    }
                }
            }

            if (items.contains(BackupItem.WHISPER_STATE)) {
                setProgress("Whisper Local State", 0.66f)
                val prefsDir = File(context.dataDir, "shared_prefs")
                // V3-FIX (H-11): exclude Keystore-encrypted / device-local prefs whose
                // Keystore keys do not travel with the backup. Include all portable
                // whisper_*.xml files so every saved account's mutes, hidden chats,
                // deleted messages, outbox, and Daily Ups preferences are preserved.
                val excludedWhisperPrefs = setOf(
                    "whisper_key_trust.xml",
                    "whisper_key_trust_enc.xml",
                    "whisper_accounts.xml",
                    "whisper_crypto_state.xml",
                    "whisper_self_leg_crypto.xml",
                    "whisper_device.xml",
                    "whisper_prekeys.xml",
                    "whisper_notif_ids.xml",
                    "whisper_notified_msg_ids.xml",
                )
                prefsDir.listFiles { file ->
                    file.isFile &&
                        file.name.startsWith("whisper_") &&
                        file.name.endsWith(".xml") &&
                        file.name !in excludedWhisperPrefs &&
                        !file.name.endsWith("_enc.xml")
                }?.forEach { file ->
                    addFileEntry(zip, file, "whisper/prefs/${file.name}", entryHashes)
                }
            }

            // 4b. Whisper message history (cross-device plaintext transfer for ALL accounts).
            // Only inside a password-protected container: the archive carries
            // readable message text, so an unprotected zip must never hold it.
            if (items.contains(BackupItem.WHISPER_HISTORY)) {
                setProgress(context.getString(R.string.st_Backup_Progress_WhisperHistory), 0.74f)
                val ownerIds = whisperHistoryArchive.exportableOwnerIds()
                val activeOwner = ownerIds.firstOrNull()
                if (activeOwner != null) {
                    val historyFile = File(stagingDir, "$fileName.history.jsonl").apply {
                        if (exists()) delete()
                    }
                    val count = FileOutputStream(historyFile).use { output ->
                        whisperHistoryArchive.exportAccountTo(activeOwner, output)
                    }
                    if (count > 0) {
                        addFileEntry(zip, historyFile, com.frerox.toolz.data.whisper.WhisperHistoryArchive.ENTRY_PATH, entryHashes)
                    }
                    historyFile.delete()
                }
                ownerIds.forEach { ownerId ->
                    val perAccountFile = File(stagingDir, "$fileName.$ownerId.history.jsonl").apply {
                        if (exists()) delete()
                    }
                    val count = FileOutputStream(perAccountFile).use { output ->
                        whisperHistoryArchive.exportAccountTo(ownerId, output)
                    }
                    if (count > 0) {
                        addFileEntry(
                            zip,
                            perAccountFile,
                            "${com.frerox.toolz.data.whisper.WhisperHistoryArchive.MULTI_ENTRY_PREFIX}$ownerId.jsonl",
                            entryHashes,
                        )
                    }
                    perAccountFile.delete()
                }
            }

            // 5. Files & Settings (Selective)
            if (items.contains(BackupItem.SETTINGS)) {
                setProgress("Settings & Preferences", 0.82f)
                addDirectory(
                    zip = zip,
                    source = File(context.filesDir, "datastore"),
                    archivePrefix = "datastore",
                    entryHashes = entryHashes
                )
                addDirectory(
                    zip = zip,
                    source = File(context.dataDir, "shared_prefs"),
                    archivePrefix = "shared_prefs",
                    entryHashes = entryHashes,
                    excludedNames = ENCRYPTED_PREF_FILES
                )
            }

            if (items.contains(BackupItem.OTHERS)) {
                addDirectory(
                    zip = zip,
                    source = context.filesDir,
                    archivePrefix = "files",
                    entryHashes = entryHashes,
                    excludedTopLevelNames = setOf("datastore")
                )
                addDirectory(zip, context.noBackupFilesDir, "no_backup", entryHashes)
                context.getExternalFilesDir(null)?.let {
                    addDirectory(zip, it, "external_files/primary", entryHashes)
                }
            }

            val manifest = ToolzBackupManifest(
                payloadFormatVersion = PAYLOAD_FORMAT_VERSION,
                appPackageName = context.packageName,
                appVersionCode = BuildConfig.VERSION_CODE.toLong(),
                appVersionName = BuildConfig.VERSION_NAME,
                createdAtMillis = System.currentTimeMillis(),
                androidSdk = Build.VERSION.SDK_INT,
                databaseName = DATABASE_NAME,
                databaseSchemaVersion = AppDatabase::class.java.getAnnotation(androidx.room.Database::class.java)?.version ?: -1,
                entryHashes = entryHashes,
                includedItems = items,
                notes = buildList {
                    add("reason=$reason")
                    add("Selective backup enabled.")
                    add("EncryptedSharedPreferences are exported as portable decrypted sections when needed.")
                    if (protection is BackupProtection.Secret) {
                        add("This archive is protected with AES-256-GCM. The password is not recoverable by Toolz.")
                    } else {
                        add("WARNING: this archive contains plaintext secrets (passwords + SQLCipher passphrase when database items are included). Store it securely.")
                    }
                    if (items.contains(BackupItem.WHISPER_HISTORY)) {
                        add("Whisper message history is included inside this archive and re-encrypted on restore.")
                    }
                }
            )
            addTextEntry(zip, "manifest.json", manifestAdapter.toJson(manifest), entryHashes = null)
        }

        verifyZip(tempZip)

        // Password protection wraps the already-verified zip as a streaming
        // AES-GCM container. Nothing plaintext leaves the staging directory.
        val encrypted = protection is BackupProtection.Secret
        val payloadFile = if (protection is BackupProtection.Secret) {
            val assessment = SecureContainer.assessSecret(protection.value, protection.mode)
            require(assessment.valid) { "Choose a valid backup password." }
            setProgress(context.getString(R.string.st_Backup_Progress_Encrypting), 0.90f)
            val encryptedFile = File(stagingDir, "$fileName.enc.partial").apply {
                if (exists()) delete()
            }
            FileInputStream(tempZip).use { input ->
                FileOutputStream(encryptedFile).use { output ->
                    SecureContainer.sealStream(
                        input = input,
                        output = output,
                        secret = protection.value,
                        binding = AppBinding.of(context),
                    )
                }
            }
            tempZip.delete()
            encryptedFile
        } else {
            tempZip
        }

        val payloadHash = sha256(payloadFile)
        val destination = publishToDocuments(payloadFile, fileName)
        payloadFile.delete()

        val pfd = context.contentResolver.openFileDescriptor(destination, "r")
        val size = pfd?.use { it.statSize } ?: 0L

        BackupExportResult(
            uri = destination,
            fileName = fileName,
            sha256 = payloadHash,
            byteCount = size,
            entryCount = entryHashes.size,
            encrypted = encrypted,
        )
    }

    private suspend fun exportDatabaseItems(
        zip: ZipOutputStream,
        items: Set<BackupItem>,
        entryHashes: MutableMap<String, String>
    ) {
        if (items.contains(BackupItem.NOTES)) {
            _progress.value = context.getString(R.string.st_Backup_Progress_Notes)
            addTextEntry(zip, "data/notes.json", listAdapter<Note>().toJson(database.noteDao().getAllNotesSync()), entryHashes)
            // V2 attachments ride along; files themselves stay on device (URIs re-validated on open).
            try {
                val allAtt = mutableListOf<NoteAttachment>()
                database.noteDao().getAllNotesSync().take(2000).forEach { n ->
                    try { allAtt += database.noteAttachmentDao().listForNote(n.id) } catch (_: Exception) { }
                }
                addTextEntry(zip, "data/note_attachments.json", listAdapter<NoteAttachment>().toJson(allAtt), entryHashes)
            } catch (_: Exception) { }
        }
        if (items.contains(BackupItem.TASKS)) {
            _progress.value = context.getString(R.string.st_Backup_Progress_Tasks)
            addTextEntry(zip, "data/tasks.json", listAdapter<TaskEntry>().toJson(database.taskDao().getAllTasksSync()), entryHashes)
        }
        if (items.contains(BackupItem.AI_HISTORY)) {
            _progress.value = context.getString(R.string.st_Backup_Progress_AiHistory)
            addTextEntry(zip, "data/ai_chats.json", listAdapter<AiChat>().toJson(database.aiDao().getAllChatsSync()), entryHashes)
            addTextEntry(zip, "data/ai_messages.json", listAdapter<AiMessage>().toJson(database.aiDao().getAllMessagesSync()), entryHashes)
        }
        if (items.contains(BackupItem.PASSWORDS)) {
            _progress.value = context.getString(R.string.st_Backup_Progress_Passwords)
            // Password history is stripped: old secrets must not multiply
            // their exposure window by travelling into every backup.
            val exportable = database.passwordDao().getAllPasswordsSync()
                .map { it.copy(passwordHistory = emptyList()) }
            addTextEntry(zip, "data/passwords.json", listAdapter<PasswordEntity>().toJson(exportable), entryHashes)
        }
        if (items.contains(BackupItem.SEARCH_HISTORY)) {
            _progress.value = context.getString(R.string.st_Backup_Progress_SearchHistory)
            addTextEntry(zip, "data/search_history.json", listAdapter<SearchHistoryEntry>().toJson(database.searchDao().getAllHistorySync()), entryHashes)
            addTextEntry(zip, "data/bookmarks.json", listAdapter<BookmarkEntry>().toJson(database.searchDao().getAllBookmarksSync()), entryHashes)
            addTextEntry(zip, "data/quick_links.json", listAdapter<QuickLinkEntry>().toJson(database.searchDao().getAllQuickLinksSync()), entryHashes)
        }
        if (items.contains(BackupItem.NOTIFICATIONS)) {
            _progress.value = context.getString(R.string.st_Backup_Progress_Notifications)
            addTextEntry(zip, "data/notifications.json", listAdapter<NotificationEntry>().toJson(database.notificationDao().getAllNotificationsSync()), entryHashes)
        }
        if (items.contains(BackupItem.CALENDAR)) {
            _progress.value = context.getString(R.string.st_Backup_Progress_Calendar)
            addTextEntry(zip, "data/events.json", listAdapter<EventEntry>().toJson(database.eventDao().getAllEventsSync()), entryHashes)
        }
        if (items.contains(BackupItem.CLIPBOARD)) {
            _progress.value = context.getString(R.string.st_Backup_Progress_Clipboard)
            exportClipboardV2(zip, entryHashes)
        }
        if (items.contains(BackupItem.STEPS)) {
            _progress.value = context.getString(R.string.st_Backup_Progress_Steps)
            addTextEntry(zip, "data/steps.json", listAdapter<StepEntry>().toJson(database.stepDao().getAllStepsSync()), entryHashes)
        }
        if (items.contains(BackupItem.MATH_HISTORY)) {
            _progress.value = context.getString(R.string.st_Backup_Progress_Math)
            addTextEntry(zip, "data/math_history.json", listAdapter<MathHistory>().toJson(database.mathHistoryDao().getAllHistorySync()), entryHashes)
        }
        if (items.contains(BackupItem.WEB_TO_APP)) {
            runCatching {
                val webApps = database.webAppProjectDao().getAllSync()
                addTextEntry(zip, "data/web_app_projects.json", listAdapter<WebAppProjectEntity>().toJson(webApps), entryHashes)
                val webToAppDir = File(context.filesDir, "webtoapp")
                if (webToAppDir.exists() && !items.contains(BackupItem.OTHERS)) {
                    listOf("bundles", "icons").forEach { sub ->
                        val dir = File(webToAppDir, sub)
                        if (dir.exists()) addDirectory(zip, dir, "files/webtoapp/$sub", entryHashes)
                    }
                    val debugKs = File(webToAppDir, "keystores/debug.p12")
                    if (debugKs.isFile) {
                        addFileEntry(zip, debugKs, "files/webtoapp/keystores/debug.p12", entryHashes)
                    }
                }
            }
        }
        if (items.contains(BackupItem.PDF_METADATA)) {
            _progress.value = context.getString(R.string.st_Backup_Progress_Pdf)
            addTextEntry(zip, "data/pdf_metadata.json", listAdapter<PdfMetadata>().toJson(database.pdfMetadataDao().getAllMetadataSync()), entryHashes)
        }
        if (items.contains(BackupItem.DASHBOARD_CUSTOMIZATION)) {
            runCatching {
                val dao = database.dashboardDao()
                val payload = com.frerox.toolz.data.dashboard.DashboardBackupPayload(
                    version = 2,
                    homes = dao.getHomesOnce(),
                    sections = dao.getSectionsOnce(),
                    gridItems = dao.getAllGridItemsOnce(),
                    customActions = dao.getCustomActionsOnce(),
                    usageEvents = dao.getRecentUsageEventsOnce(2000),
                    recommendationFeedback = dao.getRecommendationFeedbackOnce(),
                    recentToolEntries = settingsRepository.getRecentToolsRawOnce().toList(),
                    recentToolsRows = settingsRepository.recentToolsRows.first(),
                )
                val jsonStr = kotlinx.serialization.json.Json.encodeToString(
                    com.frerox.toolz.data.dashboard.DashboardBackupPayload.serializer(),
                    payload,
                )
                addTextEntry(zip, "data/dashboard_customization.json", jsonStr, entryHashes)
            }
        }
        if (items.contains(BackupItem.CATALOG_DATA)) {
            setProgress("Music Catalog Data", 0.48f)
            addTextEntry(zip, "data/catalog_search.json", listAdapter<CatalogSearchEntry>().toJson(database.catalogSearchDao().getAllSearchesSync()), entryHashes)
        }
        // E2: music rides OTHERS for legacy archives; MUSIC is its own item.
        // Export when either is selected so old "Misc" expectations still hold.
        if (items.contains(BackupItem.MUSIC) || items.contains(BackupItem.OTHERS)) {
            setProgress("Music Library", 0.52f)
            addTextEntry(zip, "data/music_tracks.json", listAdapter<MusicTrack>().toJson(database.musicDao().getAllTracksSync()), entryHashes)
            addTextEntry(zip, "data/playlists.json", listAdapter<Playlist>().toJson(database.musicDao().getAllPlaylistsSync()), entryHashes)
        }
        if (items.contains(BackupItem.OTHERS)) {
            setProgress(context.getString(R.string.st_Backup_Progress_Others), 0.52f)
            addTextEntry(zip, "data/app_limits.json", listAdapter<AppLimit>().toJson(database.appLimitDao().getAllLimitsSync()), entryHashes)
            addTextEntry(zip, "data/caffeinate.json", listAdapter<CaffeinateApp>().toJson(database.caffeinateDao().getAllAppsSync()), entryHashes)
            addTextEntry(zip, "data/crypto_history.json", listAdapter<CryptoHistoryEntry>().toJson(database.cryptoDao().getAllHistorySync()), entryHashes)
        }
        setProgress(context.getString(R.string.st_Backup_Progress_Finalizing), 0.56f)
    }

    /**
     * Clipboard v2: every clip (active + trash) plus every attachment. Blob
     * bytes are decrypted into the archive so the backup is portable across
     * devices; restore re-encrypts them under the destination device's key.
     */
    private suspend fun exportClipboardV2(
        zip: ZipOutputStream,
        entryHashes: MutableMap<String, String>,
    ) {
        val clips = database.clipboardDao().getAllEntriesSync()
        val attachmentsByClip = database.clipboardDao().getAllAttachmentsSync()
            .groupBy { it.clipId }
        // Blobs are content-addressed, so several clips can point at the same
        // bytes. ZipOutputStream rejects duplicate entry names: write each blob
        // once and let all referencing attachments share the same path.
        val writtenBlobPaths = mutableSetOf<String>()
        var exportedAttachments = 0

        val backupClips = clips.map { entry ->
            val attachments = attachmentsByClip[entry.id].orEmpty().map { attachment ->
                val bytes = try {
                    clipboardBlobStore.readBytes(attachment.blobId)
                } catch (_: Exception) {
                    null
                }
                val path = if (bytes != null && bytes.isNotEmpty()) {
                    val blobPath = "$CLIPBOARD_BLOB_PREFIX${attachment.blobId}.bin"
                    if (writtenBlobPaths.add(blobPath)) {
                        addBytesEntry(zip, blobPath, bytes, entryHashes)
                    }
                    exportedAttachments++
                    blobPath
                } else {
                    null
                }
                ClipboardBackupAttachmentV2(
                    blobId = attachment.blobId,
                    blobPath = path,
                    fileName = attachment.fileName,
                    mimeType = attachment.mimeType,
                    sizeBytes = attachment.sizeBytes,
                    position = attachment.position,
                    width = attachment.width,
                    height = attachment.height,
                )
            }
            ClipboardBackupClipV2(
                content = entry.content,
                timestamp = entry.timestamp,
                type = entry.type,
                isPinned = entry.isPinned,
                previewUrl = entry.previewUrl,
                sourceApp = entry.sourceApp,
                summary = entry.summary,
                isAiProcessed = entry.isAiProcessed,
                contentHash = entry.contentHash,
                source = entry.source,
                contentHashSha256 = entry.contentHashSha256,
                htmlContent = entry.htmlContent,
                mimeType = entry.mimeType,
                sizeBytes = entry.sizeBytes,
                attachmentCount = entry.attachmentCount,
                isSensitive = entry.isSensitive,
                sensitivityReason = entry.sensitivityReason,
                isLocked = entry.isLocked,
                passwordVaultMatch = entry.passwordVaultMatch,
                metadataJson = entry.metadataJson,
                deletedAt = entry.deletedAt,
                expiresAt = entry.expiresAt,
                aiState = entry.aiState,
                aiError = entry.aiError,
                attachments = attachments,
            )
        }

        val payload = ClipboardBackupV2(
            version = 2,
            encryption = "none",
            exportedAtMillis = System.currentTimeMillis(),
            clips = backupClips,
        )
        addTextEntry(zip, "data/clipboard_v2.json", clipboardV2Adapter.toJson(payload), entryHashes)
        android.util.Log.i(
            "LocalBackupManager",
            "Clipboard backup: ${backupClips.size} clips, $exportedAttachments attachments",
        )
    }

    suspend fun importReusableBackup(
        uri: Uri,
        itemsToRestore: Set<BackupItem> = BackupItem.entries.toSet(),
        secret: String? = null,
    ): BackupImportResult = withContext(Dispatchers.IO) {
        setProgress(context.getString(R.string.st_Backup_Progress_Opening), 0.10f)
        val stagingFile = File(context.cacheDir, "toolz_restore_${System.currentTimeMillis()}.tzbk")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(stagingFile).use { output -> input.copyTo(output) }
        } ?: throw IllegalArgumentException("Unable to open backup: $uri")

        // Detect the encrypted outer container before touching the zip. A plain
        // legacy archive starts with "PK"; an encrypted one starts with the
        // SecureContainer magic.
        val encrypted = runCatching {
            java.io.BufferedInputStream(FileInputStream(stagingFile)).use {
                SecureContainer.isBinaryContainer(it)
            }
        }.getOrDefault(false)

        val zipFileToRead = if (encrypted) {
            if (secret.isNullOrBlank()) {
                stagingFile.delete()
                throw BackupPasswordRequiredException()
            }
            val decrypted = File(context.cacheDir, "toolz_restore_plain_${System.currentTimeMillis()}.tzbk")
            try {
                FileInputStream(stagingFile).use { input ->
                    FileOutputStream(decrypted).use { output ->
                        SecureContainer.openStream(
                            input = input,
                            output = output,
                            secret = secret,
                            binding = AppBinding.of(context),
                        )
                    }
                }
            } catch (e: SecureContainer.WrongSecretException) {
                decrypted.delete()
                stagingFile.delete()
                throw BackupWrongPasswordException()
            } catch (e: SecureContainer.MalformedContainerException) {
                decrypted.delete()
                stagingFile.delete()
                throw IllegalArgumentException("This backup file is corrupted.")
            }
            stagingFile.delete()
            decrypted
        } else {
            stagingFile
        }

        try {
            return@withContext restoreFromZip(zipFileToRead, itemsToRestore, encrypted)
        } finally {
            zipFileToRead.delete()
        }
    }

    /**
     * Returns true when [uri] points at an encrypted Toolz backup. The UI uses
     * this to ask for the password before starting a restore.
     */
    suspend fun isEncryptedBackup(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { raw ->
                java.io.BufferedInputStream(raw).use { SecureContainer.isBinaryContainer(it) }
            } ?: false
        }.getOrDefault(false)
    }

    private suspend fun restoreFromZip(
        stagingFile: File,
        itemsToRestore: Set<BackupItem>,
        wasEncrypted: Boolean,
    ): BackupImportResult {
        val manifest = readAndVerifyManifest(stagingFile)
        require(manifest.appPackageName == context.packageName) {
            "Backup package ${manifest.appPackageName} does not match ${context.packageName}"
        }
        require(manifest.payloadFormatVersion <= PAYLOAD_FORMAT_VERSION) {
            "Unsupported future backup format ${manifest.payloadFormatVersion}"
        }

        var restoredEntries = 0
        // Set when Whisper history was sealed for replay after sign-in.
        var historyImportDeferred = false
        // Set when history belonged to another account or was unreadable.
        var historyImportSkipped = false
        // CAL-P3: count of future calendar alarms re-scheduled after restore.
        var rescheduledCalendarAlarms = 0
        // T-P0-03: count of future task alarms re-scheduled after restore.
        var rescheduledTaskAlarms = 0

        ZipFile(stagingFile).use { zipFile ->
            // Passphrase entry is optional now (settings-only backups skip it).
            zipFile.getEntry("security/sqlcipher_passphrase.txt")?.let { entry ->
                val passphrase = zipFile.getInputStream(entry).bufferedReader().use { it.readText() }.trim()
                val current = KeyManager.getOrCreateMasterKeyString(context)
                if (passphrase != current) {
                    // Cross-device restore: the live databases are encrypted
                    // under the current key. Rekey them to the backup's
                    // passphrase BEFORE overwriting the stored key, or the
                    // next launch would fail to open them and rebuild empty.
                    // Validate the hex shape first: the literal is embedded in
                    // a PRAGMA, so an unvalidated backup string must never
                    // reach execSQL. Atomicity: the old key is parked in
                    // the previous slot and the backup key in the pending
                    // slot FIRST; on any failure below we rekey both
                    // databases back to the old key, verify on fresh
                    // connections, and only then restore current-from-
                    // previous and clear both slots before rethrowing, so a
                    // half-rekeyed restore cannot strand a database under a
                    // key the next launch does not hold. Runs on
                    // Dispatchers.IO (caller context).
                    require(
                        passphrase.length == 64 &&
                            passphrase.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
                    ) { "Backup SQLCipher passphrase must be 64 hex chars" }
                    KeyManager.storePreviousPassphrase(context, current)
                    // Pending slot BEFORE the first rekey: if the process
                    // dies mid-rekey, the next launch probes the files with
                    // this key and promotes it if they open (DatabaseModule),
                    // instead of quarantining a half-rekeyed vault.
                    KeyManager.storePendingPassphrase(context, passphrase)
                    try {
                        checkpointDatabase()
                        database.openHelper.writableDatabase
                            .execSQL("PRAGMA rekey = '$passphrase'")
                        whisperDatabase.openHelper.writableDatabase
                            .execSQL("PRAGMA rekey = '$passphrase'")
                        // Verify on FRESH connections (throwaway Room
                        // instances) that both databases open under the
                        // backup key before committing it as current — the
                        // live connections above trivially stay open after
                        // their own rekey, so they prove nothing.
                        verifyOpensWithPassphrase(AppDatabase::class.java, DATABASE_NAME, passphrase)
                        verifyOpensWithPassphrase(WhisperDatabase::class.java, WhisperDatabase.DB_NAME, passphrase)
                        KeyManager.storePassphrase(context, passphrase)
                    } catch (e: Exception) {
                        android.util.Log.e(
                            "LocalBackupManager",
                            "Backup rekey failed; attempting rollback to previous passphrase",
                            e,
                        )
                        // Rollback = rekey both back to the old key AND
                        // prove it on fresh connections. Both slots are
                        // cleared only after that proof; if the rollback
                        // itself fails they stay in place for manual
                        // recovery (previous = old key, pending = backup
                        // key) and the next launch's providers can probe
                        // either key.
                        val rollbackVerified = try {
                            // Rekeying a database already on the old key
                            // to that same key is a no-op, so attempt both.
                            database.openHelper.writableDatabase
                                .execSQL("PRAGMA rekey = '$current'")
                            whisperDatabase.openHelper.writableDatabase
                                .execSQL("PRAGMA rekey = '$current'")
                            verifyOpensWithPassphrase(AppDatabase::class.java, DATABASE_NAME, current)
                            verifyOpensWithPassphrase(WhisperDatabase::class.java, WhisperDatabase.DB_NAME, current)
                            true
                        } catch (rollbackError: Exception) {
                            android.util.Log.e(
                                "LocalBackupManager",
                                "Rollback rekey/verify failed; keeping previous+pending passphrase slots for manual recovery",
                                rollbackError,
                            )
                            false
                        }
                        if (rollbackVerified) {
                            runCatching { KeyManager.restoreCurrentFromPrevious(context) }
                                .onFailure {
                                    android.util.Log.e("LocalBackupManager", "Rollback of stored passphrase failed", it)
                                }
                            runCatching { KeyManager.clearPreviousPassphrase(context) }
                                .onFailure {
                                    android.util.Log.w("LocalBackupManager", "Previous passphrase slot was not cleared after verified rollback", it)
                                }
                            runCatching { KeyManager.clearPendingPassphrase(context) }
                                .onFailure {
                                    android.util.Log.w("LocalBackupManager", "Pending passphrase slot was not cleared after verified rollback", it)
                                }
                        }
                        throw e
                    }
                    // Committed (storePassphrase succeeded): clear both
                    // slots. Guarded — a clear failure here is logged, not
                    // fatal; a stale pending equal to current is inert.
                    runCatching { KeyManager.clearPendingPassphrase(context) }
                        .onFailure {
                            android.util.Log.w(
                                "LocalBackupManager",
                                "Rekey committed but pending passphrase slot was not cleared",
                                it,
                            )
                        }
                    runCatching { KeyManager.clearPreviousPassphrase(context) }
                        .onFailure {
                            android.util.Log.w(
                                "LocalBackupManager",
                                "Rekey committed but previous passphrase slot was not cleared",
                                it,
                            )
                        }
                } else {
                    KeyManager.storePassphrase(context, passphrase)
                }
            }

            // E2: music tracks restore FIRST (entry order is not guaranteed) so
            // playlists can remap backed-up URIs onto live rows. The loop's
            // music_tracks branch then only accounts the entry as restored.
            val musicUriRemap = mutableMapOf<String, String>()
            var musicPreRestored = false
            if (itemsToRestore.contains(BackupItem.MUSIC) || itemsToRestore.contains(BackupItem.OTHERS)) {
                zipFile.getEntry("data/music_tracks.json")?.let { musicEntry ->
                    val musicJson = zipFile.getInputStream(musicEntry).bufferedReader().use { it.readText() }
                    restoreMusicTracksFromJson(musicJson, musicUriRemap)
                    musicPreRestored = true
                }
            }

            val allEntries = zipFile.entries().asSequence().toList()
            val totalEntries = allEntries.size.coerceAtLeast(1)
            allEntries.forEachIndexed { idx, entry ->
                if (entry.isDirectory || entry.name == "manifest.json" || entry.name == "security/sqlcipher_passphrase.txt") {
                    return@forEachIndexed
                }
                val pct = 0.25f + (0.65f * (idx + 1).toFloat() / totalEntries.toFloat())
                setProgress(context.getString(R.string.st_Backup_Progress_Restoring, entry.name.substringAfterLast('/')), pct)
                
                when {
                    entry.name == "ai_settings/portable.json" && itemsToRestore.contains(BackupItem.AI_KEYS) -> {
                        val json = zipFile.getInputStream(entry).bufferedReader().use { it.readText() }
                        aiSettingsManager.importPortableSettings(stringMapAdapter.fromJson(json).orEmpty())
                        restoredEntries++
                    }
                    // Clipboard v2 blobs are consumed by data/clipboard_v2.json.
                    // Never parse them as JSON or restore them as loose files.
                    entry.name.startsWith("data/clipboard_blobs/") -> Unit
                    entry.name.startsWith("data/") -> {
                        if (restoreDatabaseItem(zipFile, entry, itemsToRestore, musicUriRemap, musicPreRestored)) {
                            restoredEntries++
                            // CAL-P3: CALENDAR restore must reschedule (alarms don't survive export).
                            if (entry.name == "data/events.json") {
                                rescheduledCalendarAlarms = rescheduleCalendarAlarmsAfterRestore()
                            }
                            // T-P0-03: TASKS restore must reschedule too.
                            if (entry.name == "data/tasks.json") {
                                rescheduledTaskAlarms = rescheduleTaskAlarmsAfterRestore()
                            }
                        }
                    }
                    entry.name.startsWith("datastore/") && itemsToRestore.contains(BackupItem.SETTINGS) -> {
                        restoreEntry(zipFile, entry.name, File(context.filesDir, "datastore"), "datastore")
                        restoredEntries++
                    }
                    entry.name.startsWith("shared_prefs/") && itemsToRestore.contains(BackupItem.SETTINGS) -> {
                        restoreEntry(zipFile, entry.name, File(context.dataDir, "shared_prefs"), "shared_prefs")
                        restoredEntries++
                    }
                    entry.name.startsWith("whisper/access_files/") && itemsToRestore.contains(BackupItem.WHISPER_ACCESS) -> {
                        val toolzDownloads = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Toolz").apply { mkdirs() }
                        restoreEntry(zipFile, entry.name, toolzDownloads, "whisper/access_files")
                        restoredEntries++
                    }
                    entry.name.startsWith("whisper/prefs/") && itemsToRestore.contains(BackupItem.WHISPER_STATE) -> {
                        restoreEntry(zipFile, entry.name, File(context.dataDir, "shared_prefs"), "whisper/prefs")
                        restoredEntries++
                    }
                    (entry.name == com.frerox.toolz.data.whisper.WhisperHistoryArchive.ENTRY_PATH ||
                        entry.name.startsWith(com.frerox.toolz.data.whisper.WhisperHistoryArchive.MULTI_ENTRY_PREFIX)) &&
                        itemsToRestore.contains(BackupItem.WHISPER_HISTORY) -> {
                        val imported = zipFile.getInputStream(entry).use { input ->
                            whisperHistoryArchive.importFrom(input)
                        }
                        // -1 means the archive was sealed for replay after sign-in
                        // (the normal device-switch order), not a failure. -2
                        // means it belongs to another account and was refused.
                        if (imported == com.frerox.toolz.data.whisper.WhisperHistoryArchive.IMPORT_DEFERRED) {
                            historyImportDeferred = true
                        }
                        if (imported == com.frerox.toolz.data.whisper.WhisperHistoryArchive.IMPORT_OWNER_MISMATCH ||
                            imported == com.frerox.toolz.data.whisper.WhisperHistoryArchive.IMPORT_MALFORMED
                        ) {
                            historyImportSkipped = true
                        }
                        if (imported > 0) restoredEntries++
                    }
                    entry.name.startsWith("files/") && itemsToRestore.contains(BackupItem.OTHERS) -> {
                        restoreEntry(zipFile, entry.name, context.filesDir, "files")
                        restoredEntries++
                    }
                    entry.name.startsWith("no_backup/") && itemsToRestore.contains(BackupItem.OTHERS) -> {
                        restoreEntry(zipFile, entry.name, context.noBackupFilesDir, "no_backup")
                        restoredEntries++
                    }
                    entry.name.startsWith("external_files/primary/") && itemsToRestore.contains(BackupItem.OTHERS) -> {
                        context.getExternalFilesDir(null)?.let { target ->
                            restoreEntry(zipFile, entry.name, target, "external_files/primary")
                            restoredEntries++
                        }
                    }
                }
            }
        }

        stagingFile.delete()
        return BackupImportResult(
            manifest = manifest,
            restoredEntries = restoredEntries,
            rescheduledCalendarAlarms = rescheduledCalendarAlarms,
            rescheduledTaskAlarms = rescheduledTaskAlarms,
            wasEncrypted = wasEncrypted,
            historyImportDeferred = historyImportDeferred,
            historyImportSkipped = historyImportSkipped,
        )
    }

    /**
     * CAL-P3: after a CALENDAR restore, future reminders must be re-scheduled
     * (exact alarms are not part of the backup payload).
     * Runs on IO (caller is already `withContext(Dispatchers.IO)`).
     * Instantiates [CalendarAlarmScheduler] directly to avoid changing this
     * shared file's @Inject constructor signature (other agents own it too).
     *
     * @return number of future events re-scheduled (shown to the user).
     */
    private suspend fun rescheduleCalendarAlarmsAfterRestore(): Int {
        return try {
            val scheduler = com.frerox.toolz.util.CalendarAlarmScheduler(context)
            val now = System.currentTimeMillis()
            val upcoming = database.eventDao().getUpcomingSync(now)
            var count = 0
            upcoming.filter { it.timestamp > now && it.remindersEnabled && !it.isCompleted }
                .forEach {
                    try {
                        scheduler.scheduleEventReminders(it)
                        count++
                    } catch (e: Exception) {
                        android.util.Log.w("LocalBackupManager", "Reschedule failed for event ${it.id}", e)
                    }
                }
            android.util.Log.i("LocalBackupManager", "Restore rescheduled $count future event alarms")
            count
        } catch (e: Exception) {
            android.util.Log.e("LocalBackupManager", "Calendar reschedule after restore failed", e)
            0
        }
    }

    /**
     * T-P0-03: after a TASKS restore, future reminders must be re-scheduled
     * (exact alarms are not part of the backup payload). Mirrors the CAL-P3
     * calendar path above; honors the reminders toggle, never schedules past.
     *
     * @return number of future tasks re-scheduled (shown to the user).
     */
    private suspend fun rescheduleTaskAlarmsAfterRestore(): Int {
        return try {
            val count = taskScheduler.rescheduleAllFuture()
            android.util.Log.i("LocalBackupManager", "Restore rescheduled $count future task alarms")
            count
        } catch (e: Exception) {
            android.util.Log.e("LocalBackupManager", "Task reschedule after restore failed", e)
            0
        }
    }

    private suspend fun restoreDatabaseItem(
        zipFile: ZipFile,
        entry: ZipEntry,
        itemsToRestore: Set<BackupItem>,
        musicUriRemap: Map<String, String> = emptyMap(),
        musicPreRestored: Boolean = false
    ): Boolean {
        val json = zipFile.getInputStream(entry).bufferedReader().use { it.readText() }
        _progress.value = context.getString(R.string.st_Backup_Progress_Restoring, entry.name.substringAfterLast("/").substringBefore("."))
        return when (entry.name) {
            "data/notes.json" -> if (itemsToRestore.contains(BackupItem.NOTES)) {
                // Dedup on (title, content-hash, createdAt); force-insert so
                // restore never clobbers live rows or collides on id.
                val incoming = listAdapter<Note>().fromJson(json).orEmpty()
                val existingKeys = try {
                    database.noteDao().getAllNotesSync()
                        .map { Triple(it.title.trim(), it.content.hashCode(), it.createdAt) }.toSet()
                } catch (_: Exception) { emptySet() }
                val fresh = incoming
                    .filterNot { Triple(it.title.trim(), it.content.hashCode(), it.createdAt) in existingKeys }
                    .map { it.copy(id = 0) }
                if (fresh.isNotEmpty()) database.noteDao().insertNotes(fresh)
                true
            } else false
            "data/note_attachments.json" -> if (itemsToRestore.contains(BackupItem.NOTES)) {
                // Re-attach only to notes whose legacy slot or title still exists;
                // dangling rows (fresh IDs) are skipped instead of FK-violating.
                try {
                    val incoming = listAdapter<NoteAttachment>().fromJson(json).orEmpty().take(5000)
                    if (incoming.isNotEmpty()) {
                        val liveIds = try {
                            database.noteDao().getAllNotesSync().map { it.id }.toSet()
                        } catch (_: Exception) { emptySet() }
                        val valid = incoming.filter { it.noteId in liveIds && it.uri.isNotBlank() }
                        valid.chunked(200).forEach { chunk ->
                            try { database.noteAttachmentDao().insertAll(chunk) } catch (_: Exception) { }
                        }
                    }
                } catch (_: Exception) { }
                true
            } else false
            "data/tasks.json" -> if (itemsToRestore.contains(BackupItem.TASKS)) {
                // D-P1-04: REPLACE-by-id clobbers newer rows + auto-inc collision.
                // Dedup on (title, createdAt), force-insert (id=0) the rest so
                // restore never overwrites or collides with live tasks.
                val incoming = listAdapter<TaskEntry>().fromJson(json).orEmpty()
                val existingKeys = database.taskDao().getAllTasksSync()
                    .map { it.title.trim().lowercase() to it.createdAt }.toSet()
                val fresh = incoming
                    .filterNot { it.title.trim().lowercase() to it.createdAt in existingKeys }
                    .map { it.copy(id = 0) }
                if (fresh.isNotEmpty()) database.taskDao().insertTasks(fresh)
                true
            } else false
            "data/ai_chats.json" -> if (itemsToRestore.contains(BackupItem.AI_HISTORY)) {
                database.aiDao().insertChats(listAdapter<AiChat>().fromJson(json).orEmpty())
                true
            } else false
            "data/ai_messages.json" -> if (itemsToRestore.contains(BackupItem.AI_HISTORY)) {
                database.aiDao().insertMessages(listAdapter<AiMessage>().fromJson(json).orEmpty())
                true
            } else false
            "data/web_app_projects.json" -> if (itemsToRestore.contains(BackupItem.WEB_TO_APP)) {
                val incoming = listAdapter<WebAppProjectEntity>().fromJson(json).orEmpty()
                val basePath = File(context.filesDir, "webtoapp").absolutePath
                incoming.forEach { proj ->
                    val rebasedIcon = proj.iconPath.takeIf { it.isNotBlank() }?.let {
                        it.replaceFirst(Regex("^.*/files/webtoapp"), basePath)
                    }.orEmpty()
                    val rebasedBundle = proj.localBundlePath.takeIf { it.isNotBlank() }?.let {
                        it.replaceFirst(Regex("^.*/files/webtoapp"), basePath)
                    }.orEmpty()
                    database.webAppProjectDao().upsert(
                        proj.copy(
                            iconPath = rebasedIcon,
                            localBundlePath = rebasedBundle,
                            lastBuiltApkPath = "",
                        )
                    )
                }
                true
            } else false
            "data/passwords.json" -> if (itemsToRestore.contains(BackupItem.PASSWORDS)) {
                // Dedup on (name, username, url) and force-insert so restore
                // never overwrites live rows or collides on id.
                val incoming = listAdapter<PasswordEntity>().fromJson(json).orEmpty()
                val existingKeys = database.passwordDao().getAllPasswordsSync()
                    .map {
                        Triple(
                            it.name.trim().lowercase(),
                            it.username.trim().lowercase(),
                            it.url?.trim()?.lowercase()
                        )
                    }.toSet()
                val fresh = incoming
                    .filterNot {
                        Triple(
                            it.name.trim().lowercase(),
                            it.username.trim().lowercase(),
                            it.url?.trim()?.lowercase()
                        ) in existingKeys
                    }
                    .map { it.copy(id = 0) }
                if (fresh.isNotEmpty()) database.passwordDao().insertPasswordsTx(fresh)
                true
            } else false
            "data/search_history.json" -> if (itemsToRestore.contains(BackupItem.SEARCH_HISTORY)) {
                database.searchDao().insertHistories(listAdapter<SearchHistoryEntry>().fromJson(json).orEmpty())
                true
            } else false
            "data/bookmarks.json" -> if (itemsToRestore.contains(BackupItem.SEARCH_HISTORY)) {
                database.searchDao().insertBookmarks(listAdapter<BookmarkEntry>().fromJson(json).orEmpty())
                true
            } else false
            "data/quick_links.json" -> if (itemsToRestore.contains(BackupItem.SEARCH_HISTORY)) {
                database.searchDao().insertQuickLinks(listAdapter<QuickLinkEntry>().fromJson(json).orEmpty())
                true
            } else false
            "data/notifications.json" -> if (itemsToRestore.contains(BackupItem.NOTIFICATIONS)) {
                database.notificationDao().insertNotifications(listAdapter<NotificationEntry>().fromJson(json).orEmpty())
                true
            } else false
            "data/events.json" -> if (itemsToRestore.contains(BackupItem.CALENDAR)) {
                database.eventDao().insertEvents(listAdapter<EventEntry>().fromJson(json).orEmpty())
                true
            } else false
            "data/clipboard_v2.json" -> if (itemsToRestore.contains(BackupItem.CLIPBOARD)) {
                restoreClipboardV2(zipFile, json)
                true
            } else false
            "data/clipboard.json" -> if (itemsToRestore.contains(BackupItem.CLIPBOARD)) {
                restoreLegacyClipboard(json)
                true
            } else false
            "data/steps.json" -> if (itemsToRestore.contains(BackupItem.STEPS)) {
                database.stepDao().insertSteps(listAdapter<StepEntry>().fromJson(json).orEmpty())
                true
            } else false
            "data/math_history.json" -> if (itemsToRestore.contains(BackupItem.MATH_HISTORY)) {
                database.mathHistoryDao().insertHistories(listAdapter<MathHistory>().fromJson(json).orEmpty())
                true
            } else false
            "data/pdf_metadata.json" -> if (itemsToRestore.contains(BackupItem.PDF_METADATA)) {
                database.pdfMetadataDao().insertMetadataList(listAdapter<PdfMetadata>().fromJson(json).orEmpty())
                true
            } else false
            "data/dashboard_customization.json" -> if (itemsToRestore.contains(BackupItem.DASHBOARD_CUSTOMIZATION)) {
                val parser = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                val payload = parser.decodeFromString(
                    com.frerox.toolz.data.dashboard.DashboardBackupPayload.serializer(),
                    json,
                )
                val sanitized = sanitizeDashboardBackupPayloadForRestore(payload)
                if (sanitized.customActions.size != payload.customActions.size ||
                    sanitized.gridItems.size != payload.gridItems.size
                ) {
                    android.util.Log.w(
                        "LocalBackupManager",
                        "Dashboard restore dropped ${payload.customActions.size - sanitized.customActions.size} invalid custom actions " +
                            "and ${payload.gridItems.size - sanitized.gridItems.size} dangling action tiles",
                    )
                }
                val restored = database.dashboardDao().restoreBackupPayload(sanitized, context.getString(R.string.st_Grid_General))
                if (!restored) {
                    // Empty-payload guard aborted the wipe-and-replace:
                    // report the entry as failed (not counted restored)
                    // instead of silently claiming success.
                    android.util.Log.w(
                        "LocalBackupManager",
                        "Dashboard restore aborted by the empty-payload guard; entry not counted as restored",
                    )
                } else if (payload.recentToolEntries.isNotEmpty() || payload.recentToolsRows != null) {
                    settingsRepository.restoreRecentToolsRaw(
                        entries = payload.recentToolEntries,
                        rows = payload.recentToolsRows,
                    )
                }
                restored
            } else false
            // Remake V2: pdf_annotations dropped — old backups containing the entry
            // are acknowledged and skipped so restore stays forward-compatible.
            "data/pdf_annotations.json" -> true
            "data/catalog_search.json" -> if (itemsToRestore.contains(BackupItem.CATALOG_DATA)) {
                database.catalogSearchDao().insertSearches(listAdapter<CatalogSearchEntry>().fromJson(json).orEmpty())
                true
            } else false
            "data/app_limits.json" -> if (itemsToRestore.contains(BackupItem.OTHERS)) {
                database.appLimitDao().insertLimits(listAdapter<AppLimit>().fromJson(json).orEmpty())
                true
            } else false
            "data/caffeinate.json" -> if (itemsToRestore.contains(BackupItem.OTHERS)) {
                database.caffeinateDao().insertApps(listAdapter<CaffeinateApp>().fromJson(json).orEmpty())
                true
            } else false
            "data/crypto_history.json" -> if (itemsToRestore.contains(BackupItem.OTHERS)) {
                database.cryptoDao().insertHistory(listAdapter<CryptoHistoryEntry>().fromJson(json).orEmpty())
                true
            } else false
            "data/music_tracks.json" -> if (itemsToRestore.contains(BackupItem.MUSIC) || itemsToRestore.contains(BackupItem.OTHERS)) {
                // E2: already restored (and remapped) before the loop so
                // playlists could resolve URIs regardless of entry order.
                if (!musicPreRestored) {
                    val remap = mutableMapOf<String, String>()
                    restoreMusicTracksFromJson(json, remap)
                }
                true
            } else false
            "data/playlists.json" -> if (itemsToRestore.contains(BackupItem.MUSIC) || itemsToRestore.contains(BackupItem.OTHERS)) {
                // E2: new autogen ids (incoming id stripped — never REPLACE a
                // local playlist) and URIs remapped onto live rows; URIs with
                // no row anywhere are dropped.
                val incoming = listAdapter<Playlist>().fromJson(json).orEmpty()
                val liveUris = database.musicDao().getAllTracksSync().map { it.uri }.toSet()
                val existingPlaylists = database.musicDao().getAllPlaylistsSync().toMutableList()
                incoming.forEach { playlist ->
                    val remappedUris = remapPlaylistUris(playlist.trackUris, musicUriRemap, liveUris)
                    if (!restoredPlaylistAlreadyExists(
                            incomingName = playlist.name,
                            incomingIsSystemPlaylist = playlist.isSystemPlaylist,
                            remappedTrackUris = remappedUris,
                            existing = existingPlaylists,
                        )
                    ) {
                        val toInsert = playlist.copy(id = 0, trackUris = remappedUris)
                        database.musicDao().insertPlaylist(toInsert)
                        existingPlaylists += toInsert
                    }
                }
                true
            } else false
            else -> false
        }
    }

    // ── Music restore (E2) ────────────────────────────────────────────────

    /**
     * Restore backed-up tracks by re-anchoring onto live rows (see
     * [remapRestoredMusic]): matched tracks merge their user stats into the
     * live row; unmatched tracks insert as new rows — tombstoned when the
     * file is absent on this device, so a later scan matching by
     * fingerprint/path resurrects them with stats intact. Fills [uriRemap]
     * with backed-up-uri → live-uri for playlist rewriting. Never REPLACE:
     * local rows keep their identity and newer metadata.
     */
    private suspend fun restoreMusicTracksFromJson(json: String, uriRemap: MutableMap<String, String>) {
        val incoming = try {
            listAdapter<MusicTrack>().fromJson(json).orEmpty()
        } catch (e: Exception) {
            android.util.Log.w("LocalBackupManager", "Skipping invalid music_tracks payload", e)
            emptyList()
        }
        if (incoming.isEmpty()) return
        val live = database.musicDao().getAllTracksSync()
        val now = System.currentTimeMillis()
        val plans = remapRestoredMusic(incoming, live, now) { track -> isRestoredTrackFilePresent(track) }
        plans.forEach { plan ->
            when (plan) {
                is RestoredMusicPlan.Merge -> {
                    // Re-read the live row before each merge: two incoming
                    // tracks can map to the same live row, and the second
                    // merge must see the first merge's updated stats.
                    val liveNow = database.musicDao().getTrackByUri(plan.live.uri) ?: plan.live
                    val merged = if (plan.exactUri) {
                        mergeExactUriUserData(liveNow, plan.incoming)
                    } else {
                        mergeUserData(liveNow, plan.incoming)
                    }
                    database.musicDao().updateUserData(
                        uri = liveNow.uri,
                        playCount = merged.playCount,
                        totalListenMs = merged.totalListenMs,
                        lastPlayed = merged.lastPlayed,
                        isFavorite = merged.isFavorite,
                        aiLyrics = merged.aiLyrics,
                        aiArtistVitals = merged.aiArtistVitals,
                        aiSongMeaning = merged.aiSongMeaning,
                        aiRecommendationsJson = merged.aiRecommendationsJson,
                        lastAiSync = merged.lastAiSync,
                        lrcOffsetMs = merged.lrcOffsetMs,
                        karaokeSingCount = merged.karaokeSingCount
                    )
                    uriRemap[plan.incoming.uri] = liveNow.uri
                }
                is RestoredMusicPlan.Insert -> {
                    database.musicDao().insertTrack(plan.row)
                    uriRemap[plan.incoming.uri] = plan.row.uri
                }
            }
        }
    }

    private fun isRestoredTrackFilePresent(track: MusicTrack): Boolean {
        if (isRestoredTrackOnline(track)) return true
        val path = track.path
        if (!path.isNullOrBlank() && path.startsWith("/") && File(path).exists()) return true
        return track.uri.startsWith("content://") && runCatching {
            context.contentResolver.openFileDescriptor(Uri.parse(track.uri), "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    // ── Clipboard restore ─────────────────────────────────────────────────

    /**
     * Restore a v2 clipboard payload. Merge-by-hash: clips already present in
     * the live or trashed history are skipped, so restoring the same archive
     * twice never duplicates rows. Attachment bytes are read from the archive
     * and re-encrypted under this device's key before the clip is inserted.
     */
    private suspend fun restoreClipboardV2(zipFile: ZipFile, json: String) {
        val payload = try {
            clipboardV2Adapter.fromJson(json)
        } catch (e: Exception) {
            android.util.Log.w("LocalBackupManager", "Skipping invalid clipboard v2 payload", e)
            null
        } ?: return

        val itemQuotaBytes = settingsRepository.clipboardItemQuotaMb.first()
            .coerceAtLeast(1) * 1024L * 1024L

        payload.clips.forEach { clip ->
            val stagedBlobs = mutableListOf<BlobRef>()
            var insertedClipId: Int? = null
            var committed = false
            try {
                val storedAttachments = mutableListOf<Pair<ClipboardBackupAttachmentV2, BlobRef>>()
                clip.attachments
                    .filter { it.blobPath?.startsWith(CLIPBOARD_BLOB_PREFIX) == true }
                    .sortedBy { it.position }
                    .forEach { attachment ->
                        val path = attachment.blobPath ?: return@forEach
                        // Stream through the blob store's bounded reader instead
                        // of loading an arbitrarily large zip entry into memory.
                        val blob = try {
                            zipFile.getEntry(path)?.let { entry ->
                                zipFile.getInputStream(entry).use { input ->
                                    clipboardBlobStore.put(
                                        input,
                                        maxBytes = itemQuotaBytes,
                                        protectForStaging = true,
                                    )
                                }
                            }
                        } catch (_: Exception) {
                            null
                        }
                        if (blob != null) {
                            storedAttachments += attachment to blob
                            stagedBlobs += blob
                        }
                    }

                // Image/file clips whose bytes are all missing would be
                // restored as empty, unopenable cards. Skip them instead.
                val requiresAttachment = clip.type in setOf(
                    ClipboardType.IMAGE,
                    ClipboardType.FILE,
                )
                if (storedAttachments.isEmpty() &&
                    (clip.content.isBlank() || requiresAttachment) &&
                    clip.attachments.any { it.blobPath?.startsWith(CLIPBOARD_BLOB_PREFIX) == true }
                ) {
                    android.util.Log.w(
                        "LocalBackupManager",
                        "Skipping clipboard clip with no restorable attachments",
                    )
                    return@forEach
                }

                // Always hash the bytes that were actually restored. The
                // archived hash may predate a fix, or include attachments that
                // failed to import; using it blindly could create a row whose
                // hash no longer matches its content and poison future dedupe.
                val hash = ClipboardHashing.contentHash(
                    content = clip.content,
                    html = clip.htmlContent,
                    attachments = storedAttachments.map { (attachment, blob) ->
                        ClipboardHashAttachment(blob.id, attachment.fileName, attachment.mimeType)
                    },
                )
                val archivedHash = clip.contentHashSha256?.takeIf { it.isNotBlank() }
                if (archivedHash != null &&
                    archivedHash != hash &&
                    database.clipboardDao().getBySha256Any(archivedHash) != null
                ) {
                    // The exact archived clip is already present even though
                    // its attachment set changed.
                    return@forEach
                }
                if (database.clipboardDao().getBySha256Any(hash) != null) {
                    // The same clip (or an identical attachment set) already
                    // exists. Drop only blobs that nothing else references.
                    return@forEach
                }

                val legacyHash = clip.contentHash.takeIf { it != 0 } ?: clip.content.hashCode()
                val contentBytes = clip.content.toByteArray(Charsets.UTF_8).size.toLong()
                val restoredAttachmentBytes = storedAttachments.sumOf { it.second.sizeBytes }
                // Sensitive and locked rows must never expire and must never
                // carry an AI result, even when the archive came from a build
                // that allowed those combinations. A vault match is sensitive
                // even if an older archive did not persist the flag.
                val restoredSensitive = clip.isSensitive ||
                    clip.isLocked ||
                    clip.passwordVaultMatch
                val entry = ClipboardEntry(
                    content = clip.content,
                    timestamp = clip.timestamp,
                    type = clip.type,
                    isPinned = clip.isPinned,
                    previewUrl = clip.previewUrl,
                    sourceApp = clip.sourceApp,
                    summary = if (restoredSensitive) null else clip.summary,
                    isAiProcessed = !restoredSensitive && clip.isAiProcessed,
                    contentHash = legacyHash,
                    source = clip.source,
                    contentHashSha256 = hash,
                    htmlContent = clip.htmlContent,
                    mimeType = clip.mimeType,
                    // Use the bytes actually restored; archived size fields may
                    // be stale or refer to an attachment that failed to import.
                    sizeBytes = contentBytes + restoredAttachmentBytes,
                    attachmentCount = storedAttachments.size,
                    isSensitive = restoredSensitive,
                    sensitivityReason = clip.sensitivityReason
                        ?: if (restoredSensitive) ClipSensitivityReason.EXTRA else null,
                    isLocked = clip.isLocked,
                    passwordVaultMatch = clip.passwordVaultMatch,
                    metadataJson = clip.metadataJson,
                    deletedAt = clip.deletedAt,
                    expiresAt = if (restoredSensitive) null else clip.expiresAt,
                    aiState = if (restoredSensitive) ClipAiState.SKIPPED_SENSITIVE else clip.aiState,
                    aiError = if (restoredSensitive) null else clip.aiError,
                )
                val clipId = database.clipboardDao().insert(entry).toInt()
                insertedClipId = clipId
                if (storedAttachments.isNotEmpty()) {
                    database.clipboardDao().insertAttachments(
                        storedAttachments.mapIndexed { index, (attachment, blob) ->
                            ClipboardAttachment(
                                clipId = clipId,
                                blobId = blob.id,
                                fileName = attachment.fileName,
                                mimeType = attachment.mimeType,
                                sizeBytes = blob.sizeBytes,
                                position = if (attachment.position > 0) attachment.position else index,
                                width = attachment.width,
                                height = attachment.height,
                            )
                        },
                    )
                }
                committed = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("LocalBackupManager", "Skipping clipboard clip during restore", e)
            } finally {
                // Release staging protection before rollback so the blobs we
                // just wrote can actually be deleted when unreferenced.
                clipboardBlobStore.releaseStaged(stagedBlobs.map { it.id })
                if (!committed) {
                    insertedClipId?.let { id ->
                        runCatching {
                            database.clipboardDao().deleteAttachmentsForClip(id)
                            database.clipboardDao().deleteById(id)
                        }
                    }
                    stagedBlobs.forEach { blob ->
                        clipboardBlobStore.deleteIfUnreferenced(blob.id)
                    }
                }
            }
        }
        android.util.Log.i(
            "LocalBackupManager",
            "Clipboard restore: ${payload.clips.size} clips processed",
        )
    }

    /**
     * Legacy `data/clipboard.json` (pre-v2 backups). Rows are merged by their
     * stored hash, or recomputed for very old exports that predate hashing.
     */
    private suspend fun restoreLegacyClipboard(json: String) {
        val incoming = try {
            listAdapter<ClipboardEntry>().fromJson(json).orEmpty()
        } catch (e: Exception) {
            android.util.Log.w("LocalBackupManager", "Skipping invalid legacy clipboard payload", e)
            emptyList()
        }
        incoming.forEach { entry ->
            try {
                val hash = entry.contentHashSha256?.takeIf { it.isNotBlank() }
                    ?: ClipboardHashing.contentHash(entry.content, entry.htmlContent)
                val duplicate = database.clipboardDao().getBySha256Any(hash) != null ||
                    (entry.contentHash != 0 &&
                        database.clipboardDao().getByContentHashAny(entry.contentHash) != null)
                if (!duplicate) {
                    // Legacy archives never carried attachment bytes, so any
                    // attachmentCount in the JSON would point at missing rows.
                    // Enforce the same sensitive invariants as the v2 path.
                    val sensitive = entry.isSensitive ||
                        entry.isLocked ||
                        entry.passwordVaultMatch
                    database.clipboardDao().insert(
                        entry.copy(
                            id = 0,
                            contentHashSha256 = hash,
                            attachmentCount = 0,
                            isSensitive = sensitive,
                            sensitivityReason = entry.sensitivityReason
                                ?: if (sensitive) ClipSensitivityReason.EXTRA else null,
                            expiresAt = if (sensitive) null else entry.expiresAt,
                            summary = if (sensitive) null else entry.summary,
                            isAiProcessed = !sensitive && entry.isAiProcessed,
                            aiState = if (sensitive) {
                                ClipAiState.SKIPPED_SENSITIVE
                            } else {
                                entry.aiState
                            },
                            aiError = if (sensitive) null else entry.aiError,
                        ),
                    )
                }
            } catch (e: Exception) {
                android.util.Log.w("LocalBackupManager", "Skipping legacy clipboard row", e)
            }
        }
    }

    /**
     * Fresh-connection proof that [dbName] opens under [passphrase]:
     * builds a throwaway Room instance, forces it open, reads the version,
     * closes it. Throws on failure. Used to verify rekeys (forward and
     * rollback) before either key is committed to the current slot.
     */
    private fun <T : androidx.room.RoomDatabase> verifyOpensWithPassphrase(
        klass: Class<T>,
        dbName: String,
        passphrase: String,
    ) {
        val probe = Room.databaseBuilder(context, klass, dbName)
            .openHelperFactory(SupportOpenHelperFactory(passphrase.toByteArray(Charsets.UTF_8)))
            .build()
        try {
            probe.openHelper.writableDatabase.version
        } finally {
            runCatching { probe.close() }
        }
    }

    /**
     * WAL checkpoint with busy handling: `PRAGMA wal_checkpoint(FULL)`
     * returns one row `(busy, log, checkpointed)` — busy=1 means a reader
     * blocked the checkpoint, so retry once after 200ms and log the final
     * busy value either way. Busy-after-retry is logged, not thrown (the
     * pre-existing behavior for the main database never failed on busy).
     */
    private fun checkpointWithRetry(label: String, db: androidx.sqlite.db.SupportSQLiteDatabase) {
        fun checkpointOnce(): Int =
            db.query("PRAGMA wal_checkpoint(FULL)").use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
        var busy = checkpointOnce()
        if (busy == 1) {
            android.util.Log.w("LocalBackupManager", "WAL checkpoint ($label) busy; retrying once after 200ms")
            runCatching { Thread.sleep(200) }
            busy = checkpointOnce()
        }
        android.util.Log.i("LocalBackupManager", "WAL checkpoint ($label) busy=$busy")
    }

    private fun checkpointDatabase() {
        checkpointWithRetry("main", database.openHelper.writableDatabase)
        // Whisper DB too (backup export reads its file; rekey must not race
        // an uncheckpointed WAL): best-effort so a whisper hiccup never
        // aborts an otherwise-valid main-database backup/restore.
        runCatching {
            checkpointWithRetry("whisper", whisperDatabase.openHelper.writableDatabase)
        }.onFailure {
            android.util.Log.w("LocalBackupManager", "Whisper WAL checkpoint failed", it)
        }
    }

    private fun addDirectory(
        zip: ZipOutputStream,
        source: File,
        archivePrefix: String,
        entryHashes: MutableMap<String, String>,
        excludedNames: Set<String> = emptySet(),
        excludedTopLevelNames: Set<String> = emptySet()
    ) {
        if (!source.exists()) return
        source.walkTopDown()
            .filter { it.isFile }
            .filterNot { it.name in excludedNames }
            .filterNot { it.absolutePath.contains("${File.separator}cache${File.separator}") }
            .forEach { file ->
                val relative = file.relativeTo(source).invariantSeparatorsPath
                if (relative.substringBefore('/') in excludedTopLevelNames) return@forEach
                addFileEntry(zip, file, "$archivePrefix/$relative", entryHashes)
            }
    }

    private fun addFileEntry(
        zip: ZipOutputStream,
        file: File,
        path: String,
        entryHashes: MutableMap<String, String>
    ) {
        val digest = MessageDigest.getInstance("SHA-256")
        zip.putNextEntry(ZipEntry(path))
        DigestInputStream(FileInputStream(file), digest).use { input ->
            input.copyTo(zip)
        }
        zip.closeEntry()
        entryHashes[path] = digest.digest().toHex()
    }

    private fun addBytesEntry(
        zip: ZipOutputStream,
        path: String,
        bytes: ByteArray,
        entryHashes: MutableMap<String, String>
    ) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(bytes)
        zip.closeEntry()
        entryHashes[path] = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
    }

    private fun addTextEntry(
        zip: ZipOutputStream,
        path: String,
        text: String,
        entryHashes: MutableMap<String, String>?
    ) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        zip.putNextEntry(ZipEntry(path))
        zip.write(bytes)
        zip.closeEntry()
        entryHashes?.put(path, MessageDigest.getInstance("SHA-256").digest(bytes).toHex())
    }

    private fun publishToDocuments(source: File, fileName: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            // Broader MIME type for better visibility in generic pickers
            put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/Toolz_Backups")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IllegalStateException("Could not create backup in Documents")
        try {
            resolver.openOutputStream(uri, "w")?.use { output ->
                FileInputStream(source).use { input -> input.copyTo(output) }
            } ?: throw IllegalStateException("Could not open backup output stream")
            verifyZip(uri)
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    private fun verifyZip(uri: Uri) {
        val temp = File(context.cacheDir, "toolz_verify_${System.currentTimeMillis()}.tzbk")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(temp).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Unable to verify backup at $uri")
        try {
            verifyZip(temp)
        } finally {
            temp.delete()
        }
    }

    private fun verifyZip(file: File) {
        ZipInputStream(FileInputStream(file)).use { zip ->
            while (zip.nextEntry != null) {
                zip.closeEntry()
            }
        }
    }

    private fun readAndVerifyManifest(file: File): ToolzBackupManifest {
        ZipFile(file).use { zipFile ->
            val manifestEntry = zipFile.getEntry("manifest.json") ?: error("Backup manifest missing")
            val manifestJson = zipFile.getInputStream(manifestEntry).bufferedReader().use { it.readText() }
            val manifest = manifestAdapter.fromJson(manifestJson) ?: error("Backup manifest is invalid")
            manifest.entryHashes.forEach { (entryName, expectedHash) ->
                val entry = zipFile.getEntry(entryName) ?: error("Backup entry missing: $entryName")
                val actualHash = zipFile.getInputStream(entry).use { sha256(it) }
                require(actualHash == expectedHash) { "Backup entry hash mismatch: $entryName" }
            }
            return manifest
        }
    }

    private fun restoreEntry(zipFile: ZipFile, entryName: String, targetRoot: File, archivePrefix: String) {
        val relativeName = entryName.removePrefix("$archivePrefix/").takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Invalid backup entry: $entryName")
        val target = resolveSafe(targetRoot, relativeName)
        target.parentFile?.mkdirs()
        zipFile.getInputStream(zipFile.getEntry(entryName)).use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        }
    }

    private fun resolveSafe(root: File, relativeName: String): File {
        val rootCanonical = root.canonicalFile
        val target = File(rootCanonical, relativeName).canonicalFile
        require(target.path == rootCanonical.path || target.path.startsWith(rootCanonical.path + File.separator)) {
            "Unsafe backup path: $relativeName"
        }
        return target
    }

    private fun sha256(file: File): String = FileInputStream(file).use { sha256(it) }

    private fun sha256(input: java.io.InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    companion object {
        const val PAYLOAD_FORMAT_VERSION = 1
        const val DATABASE_NAME = "toolz_db"
        private const val CLIPBOARD_BLOB_PREFIX = "data/clipboard_blobs/"

        // V3-FIX (H-11): whisper_key_trust.xml removed — TOFU key-trust anchors are
        // device-local now; the ESP ciphertext (whisper_key_trust_enc.xml, added to this
        // exclusion list) is useless after cross-device restore since its Keystore key
        // does not travel with the backup.
        private val ENCRYPTED_PREF_FILES = setOf(
            "toolz_vault_prefs.xml",
            "ai_settings.xml",
            "whisper_deleted_msgs.xml",
            "whisper_key_trust_enc.xml",
            "whisper_mute_prefs.xml",
            "whisper_hidden_chats.xml",
            "whisper_outbox.xml"
        )
    }
}

/**
 * Validate a restored dashboard payload's custom actions before
 * `DashboardDao.restoreBackupPayload` wipe-and-replaces them.
 *
 * A backup file is untrusted input: without this pass a crafted/old payload
 * restores actions with blank ids, duplicate ids, whitespace-bearing routes
 * (fed straight into the navigator by the executor), unbounded titles/params,
 * and ACTION_BUTTON/ACTION_WIDGET grid tiles referencing actions that do not
 * exist (rendered as dead blank tiles). Old (pre-custom-actions) payloads
 * carry no actions at all, so their action tiles are dropped instead of
 * resurrecting as blanks. Non-action grid items pass through untouched.
 * Pure — unit-tested without Android.
 */
internal fun sanitizeDashboardBackupPayloadForRestore(
    payload: DashboardBackupPayload,
): DashboardBackupPayload {
    // Per-entry fault isolation: one malformed/hostile action must not
    // abort sanitization (and thus the whole restore) for every other
    // entry — it is simply dropped.
    val keptActions = clampPinnedCustomActions(
        payload.customActions
            .mapNotNull { action ->
                runCatching { sanitizeRestoredCustomActionOrNull(action) }.getOrNull()
            }
            .distinctBy { it.id }
            .take(MAX_RESTORED_CUSTOM_ACTIONS)
    )

    val keptActionIds = keptActions.mapTo(HashSet()) { it.id }
    val keptItems = payload.gridItems.filter { item ->
        item.itemType !in ACTION_GRID_ITEM_TYPES || item.refId in keptActionIds
    }

    return if (keptActions.size == payload.customActions.size &&
        keptItems.size == payload.gridItems.size &&
        keptActions == payload.customActions
    ) {
        payload
    } else {
        payload.copy(customActions = keptActions, gridItems = keptItems)
    }
}

/** Validates/trims one restored action; null drops the entry. Pure. */
private fun sanitizeRestoredCustomActionOrNull(action: CustomActionEntity): CustomActionEntity? {
    val id = action.id.trim()
    if (id.isEmpty() || id.length > MAX_RESTORED_ACTION_ID_LENGTH ||
        !id.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    ) {
        return null
    }
    val title = action.title.trim().take(MAX_RESTORED_ACTION_TEXT_LENGTH)
    if (title.isEmpty()) return null
    val route = action.toolRoute.trim()
    if (route.isEmpty() || route.length > MAX_RESTORED_ACTION_ROUTE_LENGTH ||
        route.any { it.isWhitespace() }
    ) {
        return null
    }
    val typeId = action.actionTypeId.trim()
    if (typeId.isEmpty() || typeId.length > MAX_RESTORED_ACTION_ID_LENGTH) {
        return null
    }
    return action.copy(
        id = id,
        title = title,
        toolRoute = route,
        actionTypeId = typeId,
        subtitle = action.subtitle?.trim()
            ?.take(MAX_RESTORED_ACTION_TEXT_LENGTH)
            ?.ifEmpty { null },
        iconName = action.iconName.trim()
            .take(MAX_RESTORED_ACTION_ID_LENGTH)
            .ifEmpty { "bolt" },
        paramsJson = if (action.paramsJson.length > MAX_RESTORED_PARAMS_LENGTH) {
            "{}"
        } else {
            action.paramsJson.ifBlank { "{}" }
        },
    )
}

/**
 * Clamps pill pins to the first [com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS]
 * in (sortOrder, createdAt, id) order — the same order the pill query
 * uses — unpinning the rest instead of restoring an over-cap pill that
 * the UI can never fully page through. Pure; sortOrder (including the
 * 0 default on pre-v76 backups) is preserved untouched.
 */
internal fun clampPinnedCustomActions(
    actions: List<CustomActionEntity>,
): List<CustomActionEntity> {
    val allowedPinnedIds = actions
        .sortedWith(compareBy({ it.sortOrder }, { it.createdAt }, { it.id }))
        .filter { it.pinToPill }
        .take(com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS)
        .mapTo(HashSet()) { it.id }
    if (actions.count { it.pinToPill } <= allowedPinnedIds.size) return actions
    return actions.map { action ->
        if (action.pinToPill && action.id !in allowedPinnedIds) {
            action.copy(pinToPill = false)
        } else {
            action
        }
    }
}

private const val MAX_RESTORED_CUSTOM_ACTIONS = 500
private const val MAX_RESTORED_ACTION_ID_LENGTH = 64
private const val MAX_RESTORED_ACTION_ROUTE_LENGTH = 128
private const val MAX_RESTORED_ACTION_TEXT_LENGTH = 120
private const val MAX_RESTORED_PARAMS_LENGTH = 16_384

private val ACTION_GRID_ITEM_TYPES = setOf(
    GridItemType.ACTION_BUTTON,
    GridItemType.ACTION_WIDGET,
)

// ── E2 music restore remap (pure; unit-tested without Android) ──────────────

/** What restore should do with one backed-up track. */
internal sealed interface RestoredMusicPlan {
    /**
     * Merge the incoming row's user stats into this live row. [exactUri]
     * marks the exact-uri tier (same track, same device): restore merges
     * counts with max instead of sum so re-restoring is idempotent.
     */
    data class Merge(
        val incoming: MusicTrack,
        val live: MusicTrack,
        val exactUri: Boolean = false,
    ) : RestoredMusicPlan

    /** Insert [row] (prepared by the remap: live when its file exists here,
     * tombstoned otherwise so a future scan can resurrect it by fingerprint). */
    data class Insert(val incoming: MusicTrack, val row: MusicTrack) : RestoredMusicPlan
}

/**
 * Match each backed-up track onto a live row: exact uri first (same-device
 * restore identity), then sourceUrl, then fingerprint, then
 * basename(path)+duration. A tier only yields a singleton — or an exact-uri /
 * single-live candidate — otherwise matching falls through; never merge into
 * an ambiguous row. Unmatched tracks become inserts (tombstoned when
 * [fileExists] is false). Pure: the filesystem probe is injected.
 */
internal fun remapRestoredMusic(
    incoming: List<MusicTrack>,
    live: List<MusicTrack>,
    nowMs: Long,
    fileExists: (MusicTrack) -> Boolean
): List<RestoredMusicPlan> {
    fun basenameOf(track: MusicTrack): String? =
        track.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }

    fun pick(candidates: List<MusicTrack>, incomingTrack: MusicTrack): MusicTrack? = when {
        candidates.isEmpty() -> null
        candidates.size == 1 -> candidates.single()
        else -> candidates.firstOrNull { it.uri == incomingTrack.uri }
            ?: candidates.filter { it.deletedAtMs == 0L }.singleOrNull()
    }

    val liveByUri = live.associateBy { it.uri }
    return incoming.distinctBy { it.uri }.map { inc ->
        val incomingFingerprint = effectiveMusicFingerprint(inc)
        // Bidirectional fingerprint comparison: incoming effective AND
        // incoming recomputed spellings both meet live effective AND live
        // recomputed spellings (stored SQL vs Kotlin recompute may differ
        // on either side).
        val incomingFingerprints = setOf(
            incomingFingerprint,
            musicFingerprint(inc.title, inc.artist, inc.album, inc.duration, inc.sizeBytes),
        ).filter { it.isNotBlank() }.toSet()
        val incSourceUrl = inc.sourceUrl?.trim()?.takeIf { it.isNotEmpty() }
        val tiers = listOf(
            listOfNotNull(liveByUri[inc.uri]),
            if (incSourceUrl == null) emptyList()
            else live.filter { it.sourceUrl?.trim() == incSourceUrl },
            if (incomingFingerprints.isEmpty()) emptyList()
            else live.filter {
                effectiveMusicFingerprint(it) in incomingFingerprints ||
                    musicFingerprint(it.title, it.artist, it.album, it.duration, it.sizeBytes) in
                    incomingFingerprints
            },
            run {
                val base = basenameOf(inc)
                if (base == null) emptyList()
                else live.filter { basenameOf(it) == base && it.duration == inc.duration }
            }
        )
        val match = tiers.firstNotNullOfOrNull { pick(it, inc) }
        if (match != null) {
            RestoredMusicPlan.Merge(inc, match, exactUri = match.uri == inc.uri)
        } else {
            val present = runCatching { fileExists(inc) }.getOrDefault(false)
            RestoredMusicPlan.Insert(
                incoming = inc,
                row = inc.copy(
                    fingerprint = incomingFingerprint,
                    lastSeenMs = if (present) nowMs else inc.lastSeenMs,
                    deletedAtMs = if (present) 0L else nowMs
                )
            )
        }
    }
}

/**
 * Online restored tracks count as present: a non-blank sourceUrl or an
 * http(s) uri streams on demand, so the row must restore live, never
 * tombstoned.
 */
internal fun isRestoredTrackOnline(track: MusicTrack): Boolean =
    !track.sourceUrl.isNullOrBlank() ||
        track.uri.startsWith("http://") ||
        track.uri.startsWith("https://")

/**
 * Idempotent playlist restore: an existing playlist with the same name,
 * system flag, and remapped uri set is the same playlist — skip the insert
 * instead of duplicating it on every restore.
 */
internal fun restoredPlaylistAlreadyExists(
    incomingName: String,
    incomingIsSystemPlaylist: Boolean,
    remappedTrackUris: List<String>,
    existing: List<Playlist>,
): Boolean {
    val remappedSet = remappedTrackUris.toSet()
    return existing.any { existingPlaylist ->
        existingPlaylist.name == incomingName &&
            existingPlaylist.isSystemPlaylist == incomingIsSystemPlaylist &&
            existingPlaylist.trackUris.toSet() == remappedSet
    }
}

/** Rewrite a restored playlist's URIs: remapped first, else kept only when a
 * live row (including a tombstone-inserted one) exists for it. */
internal fun remapPlaylistUris(
    trackUris: List<String>,
    uriRemap: Map<String, String>,
    liveUris: Set<String>
): List<String> = trackUris.mapNotNull { uri ->
    uriRemap[uri] ?: uri.takeIf { it in liveUris }
}.distinct()
