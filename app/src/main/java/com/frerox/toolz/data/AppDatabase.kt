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

package com.frerox.toolz.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.frerox.toolz.data.CommonConverters
import com.frerox.toolz.data.catalog.CatalogSearchEntry
import com.frerox.toolz.data.catalog.CatalogSearchDao
import com.frerox.toolz.data.notepad.Note
import com.frerox.toolz.data.notepad.NoteAttachment
import com.frerox.toolz.data.notepad.NoteDao
import com.frerox.toolz.data.notepad.NoteAttachmentDao
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.data.music.Playlist
import com.frerox.toolz.data.music.MusicDao
import com.frerox.toolz.data.steps.StepEntry
import com.frerox.toolz.data.steps.StepDao
import com.frerox.toolz.data.math.MathHistory
import com.frerox.toolz.data.math.MathHistoryDao
import com.frerox.toolz.data.pdf.PdfMetadata
import com.frerox.toolz.data.pdf.PdfMetadataDao
import com.frerox.toolz.data.notifications.NotificationEntry
import com.frerox.toolz.data.notifications.NotificationDao
import com.frerox.toolz.data.focus.AppLimit
import com.frerox.toolz.data.focus.AppLimitDao
import com.frerox.toolz.data.focus.CaffeinateApp
import com.frerox.toolz.data.focus.CaffeinateDao
import com.frerox.toolz.data.clipboard.ClipboardEntry
import com.frerox.toolz.data.clipboard.ClipboardAttachment
import com.frerox.toolz.data.clipboard.ClipboardDao
import com.frerox.toolz.data.todo.TaskEntry
import com.frerox.toolz.data.todo.TaskDao
import com.frerox.toolz.data.todo.TodoConverters
import com.frerox.toolz.data.ai.AiChat
import com.frerox.toolz.data.ai.AiMessage
import com.frerox.toolz.data.ai.AiDao
import com.frerox.toolz.data.calendar.EventEntry
import com.frerox.toolz.data.calendar.EventDao
import com.frerox.toolz.data.calendar.CalendarConverters
import com.frerox.toolz.data.password.PasswordEntity
import com.frerox.toolz.data.password.PasswordDao
import com.frerox.toolz.data.crypto.CryptoDao
import com.frerox.toolz.data.crypto.CryptoHistoryEntry
import com.frerox.toolz.data.search.BookmarkEntry
import com.frerox.toolz.data.search.QuickLinkEntry
import com.frerox.toolz.data.search.SearchDao
import com.frerox.toolz.data.search.SearchHistoryEntry
import com.frerox.toolz.data.device.cache.DeviceSpecCacheEntity
import com.frerox.toolz.data.device.cache.DeviceSpecsDao
import com.frerox.toolz.data.device.cache.DeviceSpecConverters
import com.frerox.toolz.data.network.DeviceInventoryDao
import com.frerox.toolz.data.network.DeviceInventoryEntity
import com.frerox.toolz.data.network.ScanSnapshotDao
import com.frerox.toolz.data.network.ScanSnapshotEntity
import com.frerox.toolz.data.network.SpeedHistoryEntity
import com.frerox.toolz.data.network.SpeedHistoryDao
import com.frerox.toolz.data.cleaner.trash.CleanerTrashDao
import com.frerox.toolz.data.cleaner.trash.CleanerTrashEntity
import com.frerox.toolz.data.purgeshot.PurgeShotDao
import com.frerox.toolz.data.purgeshot.PurgeShotEntity
import com.frerox.toolz.data.webtoapp.WebAppProjectDao
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.data.dashboard.DashboardDao
import com.frerox.toolz.data.dashboard.DashboardGridItemEntity
import com.frerox.toolz.data.dashboard.DashboardHomeEntity
import com.frerox.toolz.data.dashboard.DashboardSectionEntity
import com.frerox.toolz.data.dashboard.ToolRecommendationFeedbackEntity
import com.frerox.toolz.data.battery.BatterySampleEntity
import com.frerox.toolz.data.battery.BatterySampleDao
import com.frerox.toolz.data.dashboard.ToolUsageEventEntity

@Database(
    entities = [
        Note::class,
        NoteAttachment::class,
        MusicTrack::class,
        Playlist::class,
        StepEntry::class,
        MathHistory::class,
        PdfMetadata::class,
        NotificationEntry::class,
        AppLimit::class,
        CaffeinateApp::class,
        ClipboardEntry::class,
        ClipboardAttachment::class,
        TaskEntry::class,
        AiChat::class,
        AiMessage::class,
        EventEntry::class,
        PasswordEntity::class,
        SearchHistoryEntry::class,
        BookmarkEntry::class,
        QuickLinkEntry::class,
        CryptoHistoryEntry::class,
        DeviceSpecCacheEntity::class,
        CatalogSearchEntry::class,
        // Whisper ciphertext moved to WhisperDatabase (v69) so cloud backup can
        // exclude it at file level. The legacy tables are drained and dropped by
        // WhisperLegacyImporter on first launch; see DatabaseModule.MIGRATION_68_69.
        SpeedHistoryEntity::class,
        DeviceInventoryEntity::class,
        ScanSnapshotEntity::class,
        PurgeShotEntity::class,
        CleanerTrashEntity::class,
        WebAppProjectEntity::class,
        DashboardHomeEntity::class,
        DashboardSectionEntity::class,
        DashboardGridItemEntity::class,
        CustomActionEntity::class,
        ToolUsageEventEntity::class,
        ToolRecommendationFeedbackEntity::class,
        BatterySampleEntity::class
    ],
    // V3-FIX: 49 adds passwords.isToken (nullable Boolean, DEFAULT NULL) so Whisper
    // account type (anon token vs password) is stored metadata instead of a vault
    // name-substring heuristic. See MIGRATION_48_49 in DatabaseModule.
    // P3: 52 adds whisper_outbox + whisper_local_tombstones (see MIGRATION_51_52).
    // Music P1: 53 adds music_tracks.stableId + indexes for lastPlayed/playCount/sourceUrl/path (see MIGRATION_52_53).
    // Music Polished 54 adds music_tracks.lrcOffsetMs + dedup unique stability (see MIGRATION_53_54).
    // Cleaner v2 56 adds cleaner_trash (see MIGRATION_55_56).
    // PurgeShot 55 adds purge_shot_queue (see MIGRATION_54_55).
    // PDF remake 57: drops pdf_annotations, extends pdf_metadata (lastPage/lastZoom/
    // readingMode/paperMode/title/author/pageCount), adds note_attachments with
    // backfill from notes.attached* columns (see MIGRATION_56_57).
    // AI meta 58: ai_messages gains modelName + responseTimeMs (nullable, shown
    // in the message actions sheet; see MIGRATION_57_58).
    // Clipboard revamp 59: clipboard_entries gains contentHash + source for
    // honest dedup (re-copy bumps timestamp instead of dropping).
    // Calendar P1-05 (60): events gains endTimestamp/durationMinutes/recurringRule
    // + indices on timestamp/eventType (see MIGRATION_59_60 in DatabaseModule).
    // NOTE (shared-file protocol §7): Todo agent also needs 59->60 for its indices.
    // If Todo lands in the same release, APPEND its CREATE INDEX statements to the
    // SAME MIGRATION_59_60 object instead of bumping to 61 — never fork versions.
    // Notepad V3 (61): notes gains createdAt/updatedAt + query indices;
    // note_attachments gains mimeType/durationMs + (noteId,kind)/(uri)/
    // (noteId,uri) indices (see MIGRATION_60_61).
    // Phase-2 groups (62): whisper_groups_local + whisper_group_members_local
    // + whisper_group_events_local caches; whisper_outbox gains nullable
    // groupId (1:1 rows migrate untouched, DEFAULT NULL) + index
    // (see MIGRATION_61_62). Purely additive — no existing table altered
    // beyond the nullable outbox column.
    // Daily Ups (63): whisper_story_local stores only opaque, session-sealed
    // descriptors and lifecycle metadata; see MIGRATION_62_63 in DatabaseModule.
    // 64: whisper_outbox.groupMsgKind keeps queued group legs' row kind through
    // retries (see MIGRATION_63_64 in DatabaseModule).
    // Reinstall-proof groups (65): whisper_group_events_local gains nullable
    // signerCert — the cached copy of the server row's signer cert so the
    // warm-device log re-verification uses the SAME key the event was
    // published with (creator reinstall keeps verifying history; see
    // MIGRATION_64_65 in DatabaseModule). Purely additive.
    // Sent-history self-read (66): whisper_self_read holds device-sealed copies of
    // the user's OWN sent plaintext (Keystore AES, bound to the message id) so a
    // sent v3 frame stays readable after process death — v3 ratchet frames cannot
    // be re-opened by their sender. Account-keyed; wiped on account deletion.
    // Clipboard rebuild (67): clipboard_entries gains rich content fields
    // (html/mime/size/attachments), the sensitive/locked model, trash/expiry and
    // the AI state machine; clipboard_attachments stores content-addressed,
    // encrypted blob metadata. Purely additive — existing clips survive.
    // Whisper message sort index (68): whisper_messages gains
    // (senderId, receiverId, sortEpoch) so the conversation query can satisfy
    // its ORDER BY sortEpoch without a full sort (see MIGRATION_67_68).
    // Purely additive.
    // Whisper split (69): every Whisper ciphertext table moved to the separate
    // `toolz_whisper_db` (see WhisperDatabase), which is excluded from cloud
    // backup and device transfer. AppDatabase no longer declares those entities;
    // MIGRATION_68_69 is intentionally a no-op because the legacy tables must
    // stay readable until WhisperLegacyImporter has copied their rows and
    // dropped them. No non-Whisper table changes.
    // Music listening time (70): music_tracks gains totalListenMs so "Most
    // played" ranks by time spent listening instead of completion count. The
    // migration backfills it from playCount * duration, which preserves the old
    // ordering for existing libraries until fresh time is recorded.
    // Web-to-App Studio (71): adds web_app_projects table (see MIGRATION_70_71).
    // Web-to-App Studio (72): adds lastBuiltApkSizeBytes to web_app_projects (see MIGRATION_71_72).
    // Dashboard Overhaul (73): adds dashboard_homes, dashboard_grid_items, custom_actions,
    // tool_usage_events, and tool_recommendation_feedback (see MIGRATION_72_73).
    // Dashboard V3 (74): adds dashboard_sections and dashboard_grid_items.sectionId FK
    // migrating SECTION_HEADER rows into sections (see MIGRATION_73_74).
    // Notification Vault V2 (75): notifications gains isPinned/deletedAt/subText/
    // bigText/channelName/notificationKey/isRemoved + indices (see MIGRATION_74_75).
    // Actions persistence (76): custom_actions gains sortOrder (studio order,
    // DEFAULT 0 so pre-existing rows keep createdAt ordering; see MIGRATION_75_76).
    // Music anchoring (77): music_tracks gains fingerprint/sizeBytes/lastSeenMs/
    // deletedAtMs (tombstones) so scan re-indexes and backup restores re-anchor
    // by content instead of the mutable content:// URI (see MIGRATION_76_77).
    // Battery history (78): adds battery_samples (see MIGRATION_77_78).
    // Purely additive — periodic level/status/current readings for drain
    // rate, ETAs and the Battery screen history chart.
    // AI search honesty (79): ai_messages gains searchFailed/searchQuery so a
    // reply produced after a failed live search stays labelled after reload
    // (see MIGRATION_78_79). Purely additive with safe defaults.
    // Karaoke stats (80): music_tracks gains karaokeListenMs so per-track Stats
    // shows total time spent singing in karaoke mode (see MIGRATION_79_80).
    version = 80,
    // H-10 FIX (reviewwhisper.md): schemas are now exported to app/schemas (see
    // build.gradle.kts room.schemaLocation). Every future bump MUST ship a Migration —
    // the DatabaseModule comment documents this contract too.
    exportSchema = true
)
@TypeConverters(CommonConverters::class, TodoConverters::class, DeviceSpecConverters::class, CalendarConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun noteAttachmentDao(): NoteAttachmentDao
    abstract fun musicDao(): MusicDao
    abstract fun stepDao(): StepDao
    abstract fun mathHistoryDao(): MathHistoryDao
    abstract fun pdfMetadataDao(): PdfMetadataDao
    abstract fun notificationDao(): NotificationDao
    abstract fun appLimitDao(): AppLimitDao
    abstract fun caffeinateDao(): CaffeinateDao
    abstract fun clipboardDao(): ClipboardDao
    abstract fun taskDao(): TaskDao
    abstract fun aiDao(): AiDao
    abstract fun eventDao(): EventDao
    abstract fun passwordDao(): PasswordDao
    abstract fun searchDao(): SearchDao
    abstract fun cryptoDao(): CryptoDao
    abstract fun deviceSpecsDao(): DeviceSpecsDao
    abstract fun catalogSearchDao(): CatalogSearchDao
    abstract fun speedHistoryDao(): SpeedHistoryDao
    abstract fun deviceInventoryDao(): DeviceInventoryDao
    abstract fun scanSnapshotDao(): ScanSnapshotDao
    abstract fun purgeShotDao(): PurgeShotDao
    abstract fun cleanerTrashDao(): CleanerTrashDao
    abstract fun webAppProjectDao(): WebAppProjectDao
    abstract fun dashboardDao(): DashboardDao
    abstract fun batterySampleDao(): BatterySampleDao
}
