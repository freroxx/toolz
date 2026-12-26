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

package com.frerox.toolz.di

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.frerox.toolz.BuildConfig
import com.frerox.toolz.data.AppDatabase
import com.frerox.toolz.data.notepad.NoteDao
import com.frerox.toolz.data.notepad.NoteAttachmentDao
import com.frerox.toolz.data.music.MusicDao
import com.frerox.toolz.data.steps.StepDao
import com.frerox.toolz.data.math.MathHistoryDao
import com.frerox.toolz.data.pdf.PdfMetadataDao
import com.frerox.toolz.data.notifications.NotificationDao
import com.frerox.toolz.data.focus.AppLimitDao
import com.frerox.toolz.data.focus.CaffeinateDao
import com.frerox.toolz.data.clipboard.ClipboardDao
import com.frerox.toolz.data.todo.TaskDao
import com.frerox.toolz.data.ai.AiDao
import com.frerox.toolz.data.calendar.EventDao
import com.frerox.toolz.data.crypto.CryptoDao
import com.frerox.toolz.data.password.PasswordDao
import com.frerox.toolz.data.search.SearchDao
import com.frerox.toolz.data.device.cache.DeviceSpecsDao
import com.frerox.toolz.data.whisper.WhisperDatabase
import com.frerox.toolz.data.whisper.WhisperMessageDao
import com.frerox.toolz.data.whisper.WhisperStoryLocalDao
import com.frerox.toolz.util.security.KeyManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import net.zetetic.database.sqlcipher.SQLiteNotADatabaseException
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    /**
     * V2-FIX (reviewwhisper.md) H-10: whisper chronological ordering moved from ISO
     * string comparison to a numeric [sortEpoch] column. Adds the column with the same
     * DEFAULT (0) the entity declares via @ColumnInfo, then backfills every existing
     * row by parsing its createdAt (Instant.parse, OffsetDateTime.parse fallback,
     * epoch 0 on failure) through a single prepared statement loop.
     */
    // FIX v1.1.0->v1.1.1: version 44 (v1.1.0) to 52 (v1.1.1) jumped 8 versions
    // but MIGRATION_44_45 was missing, causing "A migration from 44 to 52 was
    // required but not found" and a crash loop at MusicPlayerService startup
    // (the first Hilt injection that opens the DB). v1.1.0 had no destructive
    // fallback disabled, so 44->52 never needed an explicit path. Reconstructed
    // from git history: 44->45 ONLY added whisper_messages, so CREATE TABLE +
    // indices copied verbatim from the exported 47 schema are exact.
    private val MIGRATION_44_45 = object : Migration(44, 45) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `whisper_messages` (`id` TEXT NOT NULL, `senderId` TEXT NOT NULL, " +
                    "`receiverId` TEXT NOT NULL, `content` TEXT NOT NULL, `contentIv` TEXT, " +
                    "`replyToId` TEXT, `isRead` INTEGER NOT NULL, `createdAt` TEXT NOT NULL, " +
                    "`replyToContent` TEXT, `replyToSenderName` TEXT, `isDeletedForEveryone` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_whisper_messages_senderId` ON `whisper_messages` (`senderId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_whisper_messages_receiverId` ON `whisper_messages` (`receiverId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_whisper_messages_createdAt` ON `whisper_messages` (`createdAt`)")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_whisper_messages_senderId_receiverId_createdAt` " +
                    "ON `whisper_messages` (`senderId`, `receiverId`, `createdAt`)"
            )
        }
    }

    // V3-FIX: 45->46 and 46->47 were shipped without migration objects (the old
    // destructive-upgrade era). Devices still on DB 45 (last public release) crashed
    // with "migration from 45 to 49 not found". Reconstructed purely from git
    // history: each bump ONLY added new cache tables, so CREATE TABLE IF NOT EXISTS
    // statements copied verbatim from the exported 49 schema are exact and safe —
    // these are retention-purged caches, but recreating them non-destructively is
    // free, so no user data is lost.
    private val MIGRATION_45_46 = object : Migration(45, 46) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `network_speed_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`timestampMs` INTEGER NOT NULL, `downloadMbps` REAL NOT NULL, `uploadMbps` REAL NOT NULL, " +
                    "`idleLatencyMs` INTEGER, `loadedLatencyMs` INTEGER, `bloatGrade` TEXT, `ssid` TEXT NOT NULL)"
            )
        }
    }

    private val MIGRATION_46_47 = object : Migration(46, 47) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `device_inventory` (`mac` TEXT NOT NULL, `ip` TEXT NOT NULL, " +
                    "`hostname` TEXT NOT NULL, `vendor` TEXT NOT NULL, `typeLabel` TEXT NOT NULL, " +
                    "`firstSeenMs` INTEGER NOT NULL, `lastSeenMs` INTEGER NOT NULL, `isGateway` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`mac`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `scan_snapshots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`timestampMs` INTEGER NOT NULL, `ssid` TEXT NOT NULL, `bssid` TEXT NOT NULL, `json` TEXT NOT NULL)"
            )
        }
    }

    // PHASE 1 (roadmap §1.2): per-row wire protocol version for version negotiation.
    // V6-R7 (#cache): reactions JSON column — reactions render instantly on re-entry.
    private val MIGRATION_50_51 = object : Migration(50, 51) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE whisper_messages ADD COLUMN reactionsJson TEXT NOT NULL DEFAULT ''")
        }
    }

    // P3: whisper prefs→Room consolidation — ciphertext outbox + local tombstones.
    // CREATE statements mirror Room's generated schema for the entities exactly
    // (column order/types/nullability, PKs, indices) so the exported-schema hash
    // validates. Purely additive: no existing table is touched.
    private val MIGRATION_51_52 = object : Migration(51, 52) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `whisper_outbox` (`clientId` TEXT NOT NULL, " +
                    "`senderId` TEXT NOT NULL, `receiverId` TEXT NOT NULL, `encryptedContent` TEXT NOT NULL, " +
                    "`contentIv` TEXT NOT NULL, `replyToId` TEXT, `createdAt` TEXT NOT NULL, " +
                    "`enqueuedAtMs` INTEGER NOT NULL, `attempts` INTEGER NOT NULL, PRIMARY KEY(`clientId`))"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_whisper_outbox_enqueuedAtMs` ON `whisper_outbox` (`enqueuedAtMs`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_whisper_outbox_receiverId` ON `whisper_outbox` (`receiverId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `whisper_local_tombstones` (`messageId` TEXT NOT NULL, " +
                    "`deletedAtMs` INTEGER NOT NULL, PRIMARY KEY(`messageId`))"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_whisper_local_tombstones_deletedAtMs` ON `whisper_local_tombstones` (`deletedAtMs`)")
        }
    }

    // P1-03/P1-04: music_tracks.stableId + indexes for music player performance + future PK migration
    private val MIGRATION_52_53 = object : Migration(52, 53) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE music_tracks ADD COLUMN stableId TEXT NOT NULL DEFAULT ''")
            // Backfill stableId deterministically: prefer path > sourceUrl > uri
            db.execSQL("UPDATE music_tracks SET stableId = COALESCE(path, sourceUrl, uri) WHERE stableId = '' OR stableId IS NULL")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_tracks_lastPlayed` ON `music_tracks` (`lastPlayed`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_tracks_playCount` ON `music_tracks` (`playCount`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_tracks_sourceUrl` ON `music_tracks` (`sourceUrl`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_tracks_path` ON `music_tracks` (`path`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_tracks_stableId` ON `music_tracks` (`stableId`)")
        }
    }

    // Polished huge update 53->54: lrcOffset per track + queue polish stability
    private val MIGRATION_53_54 = object : Migration(53, 54) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE music_tracks ADD COLUMN lrcOffsetMs INTEGER NOT NULL DEFAULT 0")
        }
    }

    // PurgeShot 54->55: durable screenshot auto-deletion queue
    private val MIGRATION_54_55 = object : Migration(54, 55) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `purge_shot_queue` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`fileUriString` TEXT NOT NULL, `displayName` TEXT NOT NULL, `filePath` TEXT, " +
                    "`createdAtMs` INTEGER NOT NULL, `scheduledDeleteAtMs` INTEGER NOT NULL, " +
                    "`durationMillis` INTEGER NOT NULL, `durationLabel` TEXT NOT NULL, " +
                    "`status` TEXT NOT NULL, `sourcePackage` TEXT, `attempts` INTEGER NOT NULL, `lastError` TEXT)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_purge_shot_queue_scheduledDeleteAtMs` ON `purge_shot_queue` (`scheduledDeleteAtMs`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_purge_shot_queue_status` ON `purge_shot_queue` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_purge_shot_queue_fileUriString` ON `purge_shot_queue` (`fileUriString`)")
        }
    }

    // Cleaner v2 55->56: trash queue for file cleaner undo
    private val MIGRATION_55_56 = object : Migration(55, 56) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `cleaner_trash` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`originalPath` TEXT NOT NULL, `trashPath` TEXT, `sizeBytes` INTEGER NOT NULL, " +
                    "`deletedAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, `type` TEXT NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cleaner_trash_deletedAt` ON `cleaner_trash` (`deletedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cleaner_trash_expiresAt` ON `cleaner_trash` (`expiresAt`)")
        }
    }

    // PDF remake 56->57: drop dead pdf_annotations; extend pdf_metadata with reader
    // state + doc identity; add note_attachments + backfill legacy single-slot cols.
    private val MIGRATION_56_57 = object : Migration(56, 57) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DROP TABLE IF EXISTS `pdf_annotations`")
            db.execSQL("ALTER TABLE pdf_metadata ADD COLUMN lastPage INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE pdf_metadata ADD COLUMN lastZoom REAL NOT NULL DEFAULT 1.0")
            db.execSQL("ALTER TABLE pdf_metadata ADD COLUMN readingMode TEXT NOT NULL DEFAULT 'CONTINUOUS'")
            db.execSQL("ALTER TABLE pdf_metadata ADD COLUMN paperMode TEXT NOT NULL DEFAULT 'PAPER'")
            db.execSQL("ALTER TABLE pdf_metadata ADD COLUMN title TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE pdf_metadata ADD COLUMN author TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE pdf_metadata ADD COLUMN pageCount INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `note_attachments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`noteId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `uri` TEXT NOT NULL, " +
                    "`displayName` TEXT, `sizeBytes` INTEGER NOT NULL, `pageHint` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_attachments_noteId` ON `note_attachments` (`noteId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_attachments_kind` ON `note_attachments` (`kind`)")
            // Backfill: one row per legacy non-null slot.
            try {
                db.execSQL(
                    "INSERT INTO note_attachments (noteId, kind, uri, displayName, sizeBytes, pageHint, createdAt) " +
                        "SELECT id, 'PDF', attachedPdfUri, NULL, 0, 0, strftime('%s','now')*1000 FROM notes " +
                        "WHERE attachedPdfUri IS NOT NULL AND attachedPdfUri != ''"
                )
            } catch (_: Exception) { }
            try {
                db.execSQL(
                    "INSERT INTO note_attachments (noteId, kind, uri, displayName, sizeBytes, pageHint, createdAt) " +
                        "SELECT id, 'IMAGE', attachedImageUri, NULL, 0, 0, strftime('%s','now')*1000 FROM notes " +
                        "WHERE attachedImageUri IS NOT NULL AND attachedImageUri != ''"
                )
            } catch (_: Exception) { }
            try {
                db.execSQL(
                    "INSERT INTO note_attachments (noteId, kind, uri, displayName, sizeBytes, pageHint, createdAt) " +
                        "SELECT id, 'AUDIO', attachedAudioUri, attachedAudioName, 0, 0, strftime('%s','now')*1000 FROM notes " +
                        "WHERE attachedAudioUri IS NOT NULL AND attachedAudioUri != ''"
                )
            } catch (_: Exception) { }
        }
    }

    // AI meta 57->58: per-reply provenance for the actions sheet (exact model
    // id + inference wall time). Nullable so legacy rows need no backfill.
    private val MIGRATION_57_58 = object : Migration(57, 58) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE ai_messages ADD COLUMN modelName TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE ai_messages ADD COLUMN responseTimeMs INTEGER DEFAULT NULL")
        }
    }

    private val MIGRATION_58_59 = object : Migration(58, 59) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE clipboard_entries ADD COLUMN contentHash INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE clipboard_entries ADD COLUMN source TEXT DEFAULT NULL")
        }
    }

    // CAL-P1-05: events gains endTimestamp/durationMinutes/recurringRule + indices.
    // Purely additive — no existing column touched, no data loss. Room's expected
    // schema for Recurrence (via CalendarConverters) is TEXT with default 'NONE'.
    // SHARED-FILE PROTOCOL (§7): Todo agent appends its indices to THIS SAME object
    // if both land in one release — do NOT create a competing 59->60 or bump to 61.
    private val MIGRATION_59_60 = object : Migration(59, 60) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE events ADD COLUMN endTimestamp INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE events ADD COLUMN durationMinutes INTEGER NOT NULL DEFAULT 60")
            db.execSQL("ALTER TABLE events ADD COLUMN recurringRule TEXT NOT NULL DEFAULT 'NONE'")
            // Backfill recurringRule from legacy isRecurring/recurringInterval.
            try {
                db.execSQL(
                    "UPDATE events SET recurringRule = UPPER(recurringInterval) " +
                        "WHERE isRecurring = 1 AND recurringInterval IS NOT NULL AND recurringInterval != ''"
                )
            } catch (_: Exception) { }
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_events_timestamp` ON `events` (`timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_events_eventType` ON `events` (`eventType`)")
            // T-P0-01/D-P1-02 (shared-file protocol §7: SAME 59->60, never fork
            // to 61): tasks gains query indices for getActiveTasks
            // (isCompleted+priority+dueDate) and completed queries
            // (isCompleted+completedAt). Matches @Entity(indices) on TaskEntry.
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_isCompleted` ON `tasks` (`isCompleted`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_dueDate` ON `tasks` (`dueDate`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_priority` ON `tasks` (`priority`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_completedAt` ON `tasks` (`completedAt`)")
        }
    }

    private val MIGRATION_49_50 = object : Migration(49, 50) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // FIX: column name is protocolVersion (camelCase) per @ColumnInfo entity,
            // NOT protocol_version. Previous build shipped snake_case and crashed with
            // "Migration didn't properly handle: whisper_messages ... Expected protocolVersion Found protocol_version".
            db.execSQL("ALTER TABLE whisper_messages ADD COLUMN protocolVersion INTEGER NOT NULL DEFAULT 0")
        }
    }

    private val MIGRATION_47_48 = object : Migration(47, 48) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE whisper_messages ADD COLUMN sortEpoch INTEGER NOT NULL DEFAULT 0")

            data class Row(val id: String, val createdAtIso: String?)
            val rows = mutableListOf<Row>()
            db.query("SELECT id, createdAt FROM whisper_messages").use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow("id")
                val createdIdx = cursor.getColumnIndexOrThrow("createdAt")
                while (cursor.moveToNext()) {
                    rows.add(Row(cursor.getString(idIdx), if (cursor.isNull(createdIdx)) null else cursor.getString(createdIdx)))
                }
            }

            db.compileStatement("UPDATE whisper_messages SET sortEpoch = ? WHERE id = ?").use { stmt ->
                for (row in rows) {
                    stmt.clearBindings()
                    stmt.bindLong(1, com.frerox.toolz.data.whisper.WhisperMessageEntity.parseSortEpoch(row.createdAtIso))
                    stmt.bindString(2, row.id)
                    stmt.executeUpdateDelete()
                }
            }
        }
    }

    // V3-FIX: 48 -> 49 adds passwords.isToken (nullable Boolean) so the Whisper
    // account type (64-char anon token vs password) is persisted metadata instead of
    // a vault-name substring heuristic. Matches the @ColumnInfo(defaultValue = "NULL")
    // declared on PasswordEntity.isToken; existing rows stay NULL (= unknown/legacy).
    private val MIGRATION_48_49 = object : Migration(48, 49) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE passwords ADD COLUMN isToken INTEGER DEFAULT NULL")
        }
    }

    // Phase-2 groups 61->62: three new local cache tables (fresh CREATEs, no
    // backfill — a wiped cache only costs a re-sync from the server log) plus
    // the nullable whisper_outbox.groupId column (DEFAULT NULL: every existing
    // 1:1 row migrates untouched) and its index. Purely additive.
    private val MIGRATION_61_62 = object : Migration(61, 62) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `whisper_groups_local` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `epoch` INTEGER NOT NULL, `createdBy` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `whisper_group_members_local` (`groupId` TEXT NOT NULL, `memberId` TEXT NOT NULL, `role` TEXT NOT NULL, `invitedBy` TEXT, PRIMARY KEY(`groupId`, `memberId`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `whisper_group_events_local` (`id` TEXT NOT NULL, `groupId` TEXT NOT NULL, `seq` INTEGER NOT NULL, `epoch` INTEGER NOT NULL, `type` TEXT NOT NULL, `actor` TEXT NOT NULL, `payload` TEXT NOT NULL, `adminSig` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_whisper_group_members_local_groupId` ON `whisper_group_members_local` (`groupId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_whisper_group_events_local_groupId_seq` ON `whisper_group_events_local` (`groupId`, `seq`)")
            db.execSQL("ALTER TABLE whisper_outbox ADD COLUMN groupId TEXT DEFAULT NULL")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_whisper_outbox_groupId` ON `whisper_outbox` (`groupId`)")
        }
    }

    /** Internal for the instrumented migration contract; production builders register it below. */
    internal val MIGRATION_62_63 = object : Migration(62, 63) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `whisper_story_local` (`storyId` TEXT NOT NULL, `ownerId` TEXT NOT NULL, `sealedDescriptor` TEXT NOT NULL, `expiresAtMs` INTEGER NOT NULL, `receiptsEnabled` INTEGER NOT NULL, `state` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`storyId`))")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_whisper_story_local_expiresAtMs` ON `whisper_story_local` (`expiresAtMs`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_whisper_story_local_ownerId_expiresAtMs` ON `whisper_story_local` (`ownerId`, `expiresAtMs`)")
        }
    }

    // Daily Ups v1.1.7 63->64: whisper_outbox.groupMsgKind (nullable TEXT,
    // DEFAULT NULL) so queued group fan-out legs keep their row kind
    // (chat/poll/vote) through a retry instead of replaying as chat.
    // Purely additive; every existing row migrates untouched.
    internal val MIGRATION_63_64 = object : Migration(63, 64) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE whisper_outbox ADD COLUMN groupMsgKind TEXT DEFAULT NULL")
        }
    }

    // Reinstall-proof groups v1.1.7 64->65: whisper_group_events_local gains
    // signerCert (nullable TEXT) — the cached copy of the server row's
    // signer cert. Re-verification of the cached log on a warm device uses
    // the SAME cert the server row carries, so a creator's reinstall (new
    // device key) still verifies history. Purely additive; existing rows
    // migrate as NULL and fall back to legacy current-bundle verification.
    internal val MIGRATION_64_65 = object : Migration(64, 65) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE whisper_group_events_local ADD COLUMN signerCert TEXT DEFAULT NULL")
        }
    }

    // Sent-history self-read v1.1.7 65->66: whisper_self_read stores a
    // Keystore-AES sealed copy of the user's OWN sent plaintext, keyed by
    // (ownerId, messageId) with a content-hash index for previews. It exists
    // because v3 ratchet frames cannot be re-opened by their sender; without it
    // a sent message rendered locked after any process death. Purely additive.
    internal val MIGRATION_65_66 = object : Migration(65, 66) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `whisper_self_read` (" +
                    "`messageId` TEXT NOT NULL, `ownerId` TEXT NOT NULL, " +
                    "`contentHash` TEXT NOT NULL, `sealed` TEXT NOT NULL, " +
                    "`createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`messageId`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_whisper_self_read_ownerId_contentHash` " +
                    "ON `whisper_self_read` (`ownerId`, `contentHash`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_whisper_self_read_ownerId_createdAtMs` " +
                    "ON `whisper_self_read` (`ownerId`, `createdAtMs`)",
            )
        }
    }

    // Notepad V3 60->61: createdAt/updatedAt + query indices; attachment
    // metadata + lookup indices. Purely additive, backfills from timestamp.
    private val MIGRATION_60_61 = object : Migration(60, 61) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notes ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE notes ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            try {
                db.execSQL("UPDATE notes SET createdAt = timestamp WHERE createdAt = 0")
            } catch (_: Exception) { }
            try {
                db.execSQL("UPDATE notes SET updatedAt = timestamp WHERE updatedAt = 0")
            } catch (_: Exception) { }
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_isDeleted` ON `notes` (`isDeleted`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_isPinned_timestamp` ON `notes` (`isPinned`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_deletedTimestamp` ON `notes` (`deletedTimestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_updatedAt` ON `notes` (`updatedAt`)")
            db.execSQL("ALTER TABLE note_attachments ADD COLUMN mimeType TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE note_attachments ADD COLUMN durationMs INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_attachments_noteId_kind` ON `note_attachments` (`noteId`, `kind`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_attachments_uri` ON `note_attachments` (`uri`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_attachments_noteId_uri` ON `note_attachments` (`noteId`, `uri`)")
        }
    }

    /**
     * Idempotent ADD COLUMN for the 66->79 migrations. Alpha builds shared
     * mid-cycle can create a table already carrying a column that a later
     * migration adds (entity changed before the DB version bump), and the
     * unguarded ALTER then crashes startup with "duplicate column name",
     * looping on every launch. Skipping columns that exist keeps canonical
     * upgrades identical while letting skewed dev DBs through.
     */
    internal fun addColumnIfMissing(
        db: SupportSQLiteDatabase,
        table: String,
        column: String,
        ddl: String,
    ) {
        val exists = db.query("PRAGMA table_info(`$table`)").use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == column) return@use true
            }
            false
        }
        if (!exists) db.execSQL(ddl)
    }

    // Clipboard rebuild 66->67: additive rich-clip fields, trash/expiry,
    // sensitive/lock model, AI state machine and the attachment metadata table.
    // No existing column is rewritten and no row is dropped; legacy clips keep
    // their content and become non-sensitive/unlocked until reclassified.
    internal val MIGRATION_66_67 = object : Migration(66, 67) {
        override fun migrate(db: SupportSQLiteDatabase) {
            addColumnIfMissing(db, "clipboard_entries", "contentHashSha256", "ALTER TABLE clipboard_entries ADD COLUMN contentHashSha256 TEXT")
            addColumnIfMissing(db, "clipboard_entries", "htmlContent", "ALTER TABLE clipboard_entries ADD COLUMN htmlContent TEXT")
            addColumnIfMissing(db, "clipboard_entries", "mimeType", "ALTER TABLE clipboard_entries ADD COLUMN mimeType TEXT")
            addColumnIfMissing(db, "clipboard_entries", "sizeBytes", "ALTER TABLE clipboard_entries ADD COLUMN sizeBytes INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "clipboard_entries", "attachmentCount", "ALTER TABLE clipboard_entries ADD COLUMN attachmentCount INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "clipboard_entries", "isSensitive", "ALTER TABLE clipboard_entries ADD COLUMN isSensitive INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "clipboard_entries", "sensitivityReason", "ALTER TABLE clipboard_entries ADD COLUMN sensitivityReason TEXT")
            addColumnIfMissing(db, "clipboard_entries", "isLocked", "ALTER TABLE clipboard_entries ADD COLUMN isLocked INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "clipboard_entries", "passwordVaultMatch", "ALTER TABLE clipboard_entries ADD COLUMN passwordVaultMatch INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "clipboard_entries", "metadataJson", "ALTER TABLE clipboard_entries ADD COLUMN metadataJson TEXT")
            addColumnIfMissing(db, "clipboard_entries", "deletedAt", "ALTER TABLE clipboard_entries ADD COLUMN deletedAt INTEGER")
            addColumnIfMissing(db, "clipboard_entries", "expiresAt", "ALTER TABLE clipboard_entries ADD COLUMN expiresAt INTEGER")
            addColumnIfMissing(db, "clipboard_entries", "aiState", "ALTER TABLE clipboard_entries ADD COLUMN aiState TEXT")
            addColumnIfMissing(db, "clipboard_entries", "aiError", "ALTER TABLE clipboard_entries ADD COLUMN aiError TEXT")
            db.execSQL(
                "UPDATE clipboard_entries SET aiState = CASE WHEN isAiProcessed = 1 THEN 'DONE' ELSE 'IDLE' END",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_clipboard_entries_contentHashSha256` " +
                    "ON `clipboard_entries` (`contentHashSha256`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_clipboard_entries_timestamp` " +
                    "ON `clipboard_entries` (`timestamp`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_clipboard_entries_deletedAt` " +
                    "ON `clipboard_entries` (`deletedAt`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_clipboard_entries_isPinned` " +
                    "ON `clipboard_entries` (`isPinned`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_clipboard_entries_isSensitive` " +
                    "ON `clipboard_entries` (`isSensitive`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `clipboard_attachments` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`clipId` INTEGER NOT NULL, `blobId` TEXT NOT NULL, " +
                    "`fileName` TEXT, `mimeType` TEXT, " +
                    "`sizeBytes` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                    "`width` INTEGER, `height` INTEGER, " +
                    "FOREIGN KEY(`clipId`) REFERENCES `clipboard_entries`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_clipboard_attachments_clipId` " +
                    "ON `clipboard_attachments` (`clipId`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_clipboard_attachments_blobId` " +
                    "ON `clipboard_attachments` (`blobId`)",
            )
        }
    }

    // Whisper message sort index 67->68: whisper_messages orders conversation
    // history by sortEpoch, but the only composite index keyed on participants
    // used createdAt — SQLite therefore sorted every matching row before applying
    // the LIMIT 500. Purely additive index; no row is rewritten or dropped.
    internal val MIGRATION_67_68 = object : Migration(67, 68) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS " +
                    "`index_whisper_messages_senderId_receiverId_sortEpoch` " +
                    "ON `whisper_messages` (`senderId`, `receiverId`, `sortEpoch`)",
            )
        }
    }

    /**
     * Whisper split 68->69: intentionally a no-op.
     *
     * The Whisper entities were removed from [AppDatabase] and moved to
     * [WhisperDatabase] (`toolz_whisper_db`), which is excluded from cloud
     * backup/device transfer. The legacy tables MUST remain readable after this
     * migration because [com.frerox.toolz.data.whisper.WhisperLegacyImporter]
     * copies their rows into the new database on first open and only then drops
     * them. Dropping them here would destroy history before the copy.
     *
     * Room stops validating the unmanaged tables once they leave the entity
     * list, so their continued presence is valid; the importer removes them.
     */
    internal val MIGRATION_68_69 = object : Migration(68, 69) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // No schema change for the tables AppDatabase still owns.
        }
    }

    /**
     * Music listening time 69->70.
     *
     * Adds `totalListenMs` for real "Most played by time" ranking. Existing
     * rows are backfilled from completion count × duration, so a library that
     * already had favourites keeps a sensible order until new time lands.
     * Purely additive; no row is dropped.
     */
    internal val MIGRATION_69_70 = object : Migration(69, 70) {
        override fun migrate(db: SupportSQLiteDatabase) {
            addColumnIfMissing(db, "music_tracks", "totalListenMs", "ALTER TABLE music_tracks ADD COLUMN totalListenMs INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "UPDATE music_tracks SET totalListenMs = " +
                    "CASE WHEN playCount > 0 AND duration > 0 THEN playCount * duration ELSE 0 END"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_music_tracks_totalListenMs` " +
                    "ON `music_tracks` (`totalListenMs`)"
            )
        }
    }

    internal val MIGRATION_70_71 = object : Migration(70, 71) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `web_app_projects` (
                    `id` TEXT NOT NULL,
                    `appName` TEXT NOT NULL,
                    `packageId` TEXT NOT NULL,
                    `versionName` TEXT NOT NULL,
                    `versionCode` INTEGER NOT NULL,
                    `sourceMode` TEXT NOT NULL,
                    `sourceUrl` TEXT NOT NULL,
                    `localBundlePath` TEXT NOT NULL,
                    `entryFile` TEXT NOT NULL,
                    `allowHttp` INTEGER NOT NULL,
                    `iconPath` TEXT NOT NULL,
                    `iconBgColorHex` TEXT NOT NULL,
                    `primaryColorHex` TEXT NOT NULL,
                    `splashColorHex` TEXT NOT NULL,
                    `statusBarColorHex` TEXT NOT NULL,
                    `navBarColorHex` TEXT NOT NULL,
                    `lightStatusBar` INTEGER NOT NULL,
                    `showSplash` INTEGER NOT NULL,
                    `splashDurationMs` INTEGER NOT NULL,
                    `orientation` TEXT NOT NULL,
                    `immersiveMode` INTEGER NOT NULL,
                    `webViewConfigJson` TEXT NOT NULL,
                    `nativeFeaturesJson` TEXT NOT NULL,
                    `linkRulesJson` TEXT NOT NULL,
                    `remoteControlEnabled` INTEGER NOT NULL,
                    `remoteJsInjectionEnabled` INTEGER NOT NULL,
                    `lastBuiltApkPath` TEXT NOT NULL,
                    `lastBuiltAt` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
        }
    }

    internal val MIGRATION_71_72 = object : Migration(71, 72) {
        override fun migrate(db: SupportSQLiteDatabase) {
            addColumnIfMissing(db, "web_app_projects", "lastBuiltApkSizeBytes", "ALTER TABLE `web_app_projects` ADD COLUMN `lastBuiltApkSizeBytes` INTEGER NOT NULL DEFAULT 0")
        }
    }

    internal val MIGRATION_72_73 = object : Migration(72, 73) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `dashboard_homes` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `iconName` TEXT NOT NULL,
                    `accentColorHex` INTEGER,
                    `sortOrder` INTEGER NOT NULL,
                    `isDefault` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `dashboard_grid_items` (
                    `id` TEXT NOT NULL,
                    `homeId` TEXT NOT NULL,
                    `itemType` TEXT NOT NULL,
                    `refId` TEXT NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `spanX` INTEGER NOT NULL,
                    `spanY` INTEGER NOT NULL,
                    `minSpanX` INTEGER NOT NULL,
                    `minSpanY` INTEGER NOT NULL,
                    `maxSpanX` INTEGER NOT NULL,
                    `maxSpanY` INTEGER NOT NULL,
                    `customLabel` TEXT,
                    `customColorHex` INTEGER,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`homeId`) REFERENCES `dashboard_homes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_dashboard_grid_items_homeId_sortOrder` ON `dashboard_grid_items` (`homeId`, `sortOrder`)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `custom_actions` (
                    `id` TEXT NOT NULL,
                    `toolRoute` TEXT NOT NULL,
                    `actionTypeId` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `subtitle` TEXT,
                    `iconName` TEXT NOT NULL,
                    `colorHex` INTEGER NOT NULL,
                    `paramsJson` TEXT NOT NULL,
                    `openToolAfterRun` INTEGER NOT NULL,
                    `pinToPill` INTEGER NOT NULL,
                    `runCount` INTEGER NOT NULL,
                    `lastRunAt` INTEGER,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_custom_actions_toolRoute` ON `custom_actions` (`toolRoute`)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `tool_usage_events` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `route` TEXT NOT NULL,
                    `actionId` TEXT,
                    `timestamp` INTEGER NOT NULL,
                    `hourOfDay` INTEGER NOT NULL,
                    `dayOfWeek` INTEGER NOT NULL,
                    `previousRoute` TEXT,
                    `wasOffline` INTEGER NOT NULL,
                    `batteryLevel` INTEGER NOT NULL,
                    `durationMs` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_tool_usage_events_route_timestamp` ON `tool_usage_events` (`route`, `timestamp`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_tool_usage_events_timestamp` ON `tool_usage_events` (`timestamp`)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `tool_recommendation_feedback` (
                    `route` TEXT NOT NULL,
                    `dismissedUntil` INTEGER NOT NULL,
                    `boostScore` REAL NOT NULL,
                    PRIMARY KEY(`route`)
                )
                """.trimIndent()
            )
        }
    }

    internal val MIGRATION_73_74 = object : Migration(73, 74) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `dashboard_sections` (
                    `id` TEXT NOT NULL,
                    `homeId` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `isEnabled` INTEGER NOT NULL,
                    `isCollapsed` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`homeId`) REFERENCES `dashboard_homes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_dashboard_sections_homeId_sortOrder` ON `dashboard_sections` (`homeId`, `sortOrder`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `dashboard_grid_items_new` (
                    `id` TEXT NOT NULL,
                    `homeId` TEXT NOT NULL,
                    `itemType` TEXT NOT NULL,
                    `refId` TEXT NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `spanX` INTEGER NOT NULL,
                    `spanY` INTEGER NOT NULL,
                    `minSpanX` INTEGER NOT NULL,
                    `minSpanY` INTEGER NOT NULL,
                    `maxSpanX` INTEGER NOT NULL,
                    `maxSpanY` INTEGER NOT NULL,
                    `customLabel` TEXT,
                    `customColorHex` INTEGER,
                    `sectionId` TEXT,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`homeId`) REFERENCES `dashboard_homes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`sectionId`) REFERENCES `dashboard_sections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )

            val now = System.currentTimeMillis()
            val homeIds = mutableListOf<String>()
            db.query("SELECT id FROM dashboard_homes ORDER BY sortOrder ASC").use { c ->
                while (c.moveToNext()) {
                    homeIds += c.getString(0)
                }
            }

            data class LegacyRow(
                val id: String,
                val homeId: String,
                val itemType: String,
                val refId: String,
                val sortOrder: Int,
                val spanX: Int,
                val spanY: Int,
                val minSpanX: Int,
                val minSpanY: Int,
                val maxSpanX: Int,
                val maxSpanY: Int,
                val customLabel: String?,
                val customColorHex: Long?,
            )

            val rowsByHome = mutableMapOf<String, MutableList<LegacyRow>>()
            db.query(
                "SELECT id, homeId, itemType, refId, sortOrder, spanX, spanY, minSpanX, minSpanY, maxSpanX, maxSpanY, customLabel, customColorHex FROM dashboard_grid_items ORDER BY homeId ASC, sortOrder ASC"
            ).use { c ->
                while (c.moveToNext()) {
                    val row = LegacyRow(
                        id = c.getString(0),
                        homeId = c.getString(1),
                        itemType = c.getString(2),
                        refId = c.getString(3),
                        sortOrder = c.getInt(4),
                        spanX = c.getInt(5),
                        spanY = c.getInt(6),
                        minSpanX = c.getInt(7),
                        minSpanY = c.getInt(8),
                        maxSpanX = c.getInt(9),
                        maxSpanY = c.getInt(10),
                        customLabel = if (c.isNull(11)) null else c.getString(11),
                        customColorHex = if (c.isNull(12)) null else c.getLong(12),
                    )
                    rowsByHome.getOrPut(row.homeId) { mutableListOf() }.add(row)
                }
            }

            for (homeId in homeIds) {
                val items = rowsByHome[homeId].orEmpty()
                var sectionOrder = 0
                var currentSectionId: String? = null
                var generalSectionId: String? = null
                var itemOrder = 0

                fun ensureGeneral(): String {
                    generalSectionId?.let { return it }
                    val gid = "sec_${homeId}_general"
                    db.execSQL(
                        "INSERT OR REPLACE INTO `dashboard_sections` (`id`, `homeId`, `title`, `sortOrder`, `isEnabled`, `isCollapsed`, `createdAt`) VALUES (?, ?, ?, ?, 1, 0, ?)",
                        arrayOf<Any>(gid, homeId, "General", sectionOrder++, now)
                    )
                    generalSectionId = gid
                    return gid
                }

                for (row in items) {
                    if (row.itemType == "SECTION_HEADER") {
                        val title = row.customLabel?.takeIf { it.isNotBlank() }
                            ?: row.refId.takeIf { it.isNotBlank() }
                            ?: "Section"
                        val secId = "sec_${homeId}_${sectionOrder}"
                        db.execSQL(
                            "INSERT OR REPLACE INTO `dashboard_sections` (`id`, `homeId`, `title`, `sortOrder`, `isEnabled`, `isCollapsed`, `createdAt`) VALUES (?, ?, ?, ?, 1, 0, ?)",
                            arrayOf<Any>(secId, homeId, title, sectionOrder++, now)
                        )
                        currentSectionId = secId
                    } else {
                        val targetSectionId = currentSectionId ?: ensureGeneral()
                        db.execSQL(
                            "INSERT INTO `dashboard_grid_items_new` (`id`, `homeId`, `itemType`, `refId`, `sortOrder`, `spanX`, `spanY`, `minSpanX`, `minSpanY`, `maxSpanX`, `maxSpanY`, `customLabel`, `customColorHex`, `sectionId`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                            arrayOf<Any?>(
                                row.id,
                                row.homeId,
                                row.itemType,
                                row.refId,
                                itemOrder++,
                                row.spanX,
                                row.spanY,
                                row.minSpanX,
                                row.minSpanY,
                                row.maxSpanX,
                                row.maxSpanY,
                                row.customLabel,
                                row.customColorHex,
                                targetSectionId,
                            )
                        )
                    }
                }

                if (sectionOrder == 0) {
                    ensureGeneral()
                }
            }

            db.execSQL("DROP TABLE `dashboard_grid_items`")
            db.execSQL("ALTER TABLE `dashboard_grid_items_new` RENAME TO `dashboard_grid_items`")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_dashboard_grid_items_homeId_sortOrder` ON `dashboard_grid_items` (`homeId`, `sortOrder`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_dashboard_grid_items_sectionId` ON `dashboard_grid_items` (`sectionId`)"
            )
        }
    }

    internal val MIGRATION_74_75 = object : Migration(74, 75) {
        override fun migrate(db: SupportSQLiteDatabase) {
            addColumnIfMissing(db, "notifications", "isPinned", "ALTER TABLE `notifications` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "notifications", "deletedAt", "ALTER TABLE `notifications` ADD COLUMN `deletedAt` INTEGER DEFAULT NULL")
            addColumnIfMissing(db, "notifications", "subText", "ALTER TABLE `notifications` ADD COLUMN `subText` TEXT DEFAULT NULL")
            addColumnIfMissing(db, "notifications", "bigText", "ALTER TABLE `notifications` ADD COLUMN `bigText` TEXT DEFAULT NULL")
            addColumnIfMissing(db, "notifications", "channelName", "ALTER TABLE `notifications` ADD COLUMN `channelName` TEXT DEFAULT NULL")
            addColumnIfMissing(db, "notifications", "notificationKey", "ALTER TABLE `notifications` ADD COLUMN `notificationKey` TEXT DEFAULT NULL")
            addColumnIfMissing(db, "notifications", "isRemoved", "ALTER TABLE `notifications` ADD COLUMN `isRemoved` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_timestamp` ON `notifications` (`timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_deletedAt` ON `notifications` (`deletedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_isPinned` ON `notifications` (`isPinned`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_packageName` ON `notifications` (`packageName`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_category` ON `notifications` (`category`)")
        }
    }

    // Actions persistence (76): custom_actions.sortOrder gives custom actions
    // an explicit studio order. Purely additive with DEFAULT 0 — existing
    // rows keep their createdAt order in every query (sortOrder ties break
    // by createdAt, id), matching the pre-migration pill/custom lists.
    internal val MIGRATION_75_76 = object : Migration(75, 76) {
        override fun migrate(db: SupportSQLiteDatabase) {
            addColumnIfMissing(db, "custom_actions", "sortOrder", "ALTER TABLE `custom_actions` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0")
        }
    }

    // Music anchoring 76->77: fingerprint/sizeBytes/lastSeenMs/deletedAtMs on
    // music_tracks. Purely additive; the fingerprint backfill mirrors
    // musicFingerprint() in MusicRepository (lower(trim(...)) parts joined by
    // '|', then duration — the column is named `duration` — then sizeBytes).
    // Existing rows keep every stat; deletedAtMs defaults 0 (alive).
    internal val MIGRATION_76_77 = object : Migration(76, 77) {
        override fun migrate(db: SupportSQLiteDatabase) {
            addColumnIfMissing(db, "music_tracks", "fingerprint", "ALTER TABLE `music_tracks` ADD COLUMN `fingerprint` TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "music_tracks", "sizeBytes", "ALTER TABLE `music_tracks` ADD COLUMN `sizeBytes` INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "music_tracks", "lastSeenMs", "ALTER TABLE `music_tracks` ADD COLUMN `lastSeenMs` INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "music_tracks", "deletedAtMs", "ALTER TABLE `music_tracks` ADD COLUMN `deletedAtMs` INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "UPDATE `music_tracks` SET `fingerprint` = " +
                    "lower(trim(`title`)) || '|' || lower(trim(coalesce(`artist`, ''))) || '|' || " +
                    "lower(trim(coalesce(`album`, ''))) || '|' || `duration` || '|' || coalesce(`sizeBytes`, 0) " +
                    "WHERE `fingerprint` = ''"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_tracks_fingerprint` ON `music_tracks` (`fingerprint`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_tracks_deletedAtMs` ON `music_tracks` (`deletedAtMs`)")
        }
    }

    // Battery history 77->78: adds battery_samples for the shared
    // BatteryRepository (drain rate / ETAs / history chart). Purely additive.
    internal val MIGRATION_77_78 = object : Migration(77, 78) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `battery_samples` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`timestampMs` INTEGER NOT NULL, " +
                    "`level` INTEGER NOT NULL, " +
                    "`status` TEXT NOT NULL, " +
                    "`health` TEXT NOT NULL, " +
                    "`pluggedMask` INTEGER NOT NULL, " +
                    "`temperatureTenths` INTEGER, " +
                    "`voltageMv` INTEGER, " +
                    "`currentNowUa` INTEGER, " +
                    "`chargeCounterUah` INTEGER, " +
                    "`capacityMah` INTEGER, " +
                    "`isCharging` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_battery_samples_timestampMs` " +
                    "ON `battery_samples` (`timestampMs`)"
            )
        }
    }

    // AI search honesty 78->79: ai_messages gains searchFailed/searchQuery so
    // replies answered after a failed live search remain labelled. Additive.
    internal val MIGRATION_78_79 = object : Migration(78, 79) {
        override fun migrate(db: SupportSQLiteDatabase) {
            addColumnIfMissing(db, "ai_messages", "searchFailed", "ALTER TABLE `ai_messages` ADD COLUMN `searchFailed` INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "ai_messages", "searchQuery", "ALTER TABLE `ai_messages` ADD COLUMN `searchQuery` TEXT")
        }
    }

    // Karaoke stats 79->80: track total time spent singing per track. Additive.
    internal val MIGRATION_79_80 = object : Migration(79, 80) {
        override fun migrate(db: SupportSQLiteDatabase) {
            addColumnIfMissing(db, "music_tracks", "karaokeListenMs", "ALTER TABLE `music_tracks` ADD COLUMN `karaokeListenMs` INTEGER NOT NULL DEFAULT 0")
        }
    }

    // Toolz Music Wrapped 80->81: permanent play-event log (never pruned on rescan/delete).
    internal val MIGRATION_80_81 = object : Migration(80, 81) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `music_play_events` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`trackUri` TEXT NOT NULL, " +
                    "`stableId` TEXT NOT NULL, " +
                    "`fingerprint` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, " +
                    "`artist` TEXT NOT NULL, " +
                    "`album` TEXT NOT NULL, " +
                    "`sourceUrl` TEXT, " +
                    "`folderName` TEXT NOT NULL, " +
                    "`durationMs` INTEGER NOT NULL, " +
                    "`listenedMs` INTEGER NOT NULL, " +
                    "`completionRatio` REAL NOT NULL, " +
                    "`wasSkipped` INTEGER NOT NULL, " +
                    "`wasCompleted` INTEGER NOT NULL, " +
                    "`isFavoriteAtTime` INTEGER NOT NULL, " +
                    "`startedAtMs` INTEGER NOT NULL, " +
                    "`endedAtMs` INTEGER NOT NULL, " +
                    "`yearMonth` INTEGER NOT NULL, " +
                    "`hourOfDay` INTEGER NOT NULL, " +
                    "`dayOfWeek` INTEGER NOT NULL, " +
                    "`playbackSpeed` REAL NOT NULL, " +
                    "`equalizerPreset` TEXT NOT NULL, " +
                    "`mode` TEXT NOT NULL DEFAULT 'NORMAL', " +
                    "`karaokeScore` INTEGER, " +
                    "`isOffline` INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_play_events_yearMonth` ON `music_play_events` (`yearMonth`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_play_events_startedAtMs` ON `music_play_events` (`startedAtMs`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_play_events_stableId` ON `music_play_events` (`stableId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_play_events_fingerprint` ON `music_play_events` (`fingerprint`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_music_play_events_artist` ON `music_play_events` (`artist`)")
        }
    }

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        System.loadLibrary("sqlcipher")

        val dbName = "toolz_db"
        // acquireMasterPassphrase owns the missing-passphrase recovery
        // (quarantine both DBs + force-mint) so the fail-closed KeyManager
        // guard cannot crash-loop the app. `factory` is a var so the
        // pending-passphrase promotion in the catch below can swap in the
        // promoted key for the rebuild/return instance.
        val passphraseString = acquireMasterPassphrase(context)
        var factory = SupportOpenHelperFactory(passphraseString.toByteArray(Charsets.UTF_8))
        
        // P0-1 FIX (reviewwhisper.md): fallbackToDestructiveMigration(true) would WIPES
        // E2EE history on any schema drift (version bump). For a messenger this is
        // catastrophic — pending outbox, tombstones, queued images become unrecoverable.
        // Explicit migrations only; no destructive fallback on downgrade either —
        // a downgrade surfaces as a missing-migration error and goes through the
        // quarantine-and-rebuild catch below, preserving the original files.
        val builder = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            dbName
        )
        .openHelperFactory(factory)
        // V2-FIX (reviewwhisper.md) H-10: explicit migrations only — every version bump
        // must ship one (see AppDatabase comment).
        .addMigrations(MIGRATION_44_45, MIGRATION_45_46, MIGRATION_46_47, MIGRATION_47_48, MIGRATION_48_49, MIGRATION_49_50, MIGRATION_50_51, MIGRATION_51_52, MIGRATION_52_53, MIGRATION_53_54, MIGRATION_54_55, MIGRATION_55_56, MIGRATION_56_57, MIGRATION_57_58, MIGRATION_58_59, MIGRATION_59_60, MIGRATION_60_61, MIGRATION_61_62, MIGRATION_62_63, MIGRATION_63_64, MIGRATION_64_65, MIGRATION_65_66, MIGRATION_66_67, MIGRATION_67_68, MIGRATION_68_69, MIGRATION_69_70, MIGRATION_70_71, MIGRATION_71_72, MIGRATION_72_73, MIGRATION_73_74, MIGRATION_74_75, MIGRATION_75_76, MIGRATION_76_77, MIGRATION_77_78, MIGRATION_78_79, MIGRATION_79_80, MIGRATION_80_81)
        // Defence in depth (mirrors the Whisper DB): deleted vault rows and
        // rotated-out passwords must overwrite freed pages, not linger.
        .addCallback(object : androidx.room.RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                db.query("PRAGMA secure_delete = ON").close()
            }
        })
        // NOTE: Add explicit Migration objects here when schema changes. Schemas are now
        // EXPORTED to app/schemas (H-10 fix) so diffs are reviewable — never re-introduce
        // fallbackToDestructiveMigration().

        val db = builder.build()

        // Verify database is openable. SQLiteNotADatabaseException occurs when
        // the file exists but isn't a SQLCipher database or the key is wrong.
        // Fixed: do not reuse the same builder after delete (leaks first helper);
        // create a fresh builder.
        try {
            db.openHelper.writableDatabase
        } catch (e: Exception) {
            val isCorruptOrWrongKey = e is SQLiteNotADatabaseException ||
                (e.message?.contains("file is not a database") == true)
            // Legacy-hash recovery: a DB created by a build whose schema differed while
            // the VERSION NUMBER stayed the same makes Room throw
            // "Room cannot verify the data integrity" on every launch (fatal crash at
            // first Hilt injection). Such a schema predates our exported history, so no
            // honest Migration can be written from it — the only correct move is the
            // same one used for corrupt/wrong-key files above: quarantine and rebuild.
            // Going forward this cannot recur silently: schemas are exported
            // (app/schemas) and every version bump MUST ship an explicit Migration.
            val isLegacyHashMismatch = e is IllegalStateException &&
                e.message?.contains("Room cannot verify the data integrity") == true
            // v1.1.0->v1.1.1 FIX: if a user hits a missing migration path (e.g. 44->52
            // before this fix shipped), Room throws "A migration from X to Y was
            // required but not found" on the main thread and crash-loops forever at
            // MusicPlayerService.onCreate. Treat it as unrecoverable schema drift
            // (same as hash mismatch) — quarantine and rebuild so the app can launch;
            // the originals stay on disk for salvage, so this is not silent data loss.
            // A downgrade lands here too: RoomOpenHelper.onDowngrade delegates to
            // onUpgrade, which throws the same "A migration from X to Y was required
            // but not found" message this condition matches (room-runtime 2.8.5).
            // The explicit migrations above make this path unreachable for
            // current/future versions.
            // Also handle "Migration didn't properly handle" (e.g. protocol_version vs
            // protocolVersion typo in 49->50) which leaves the DB in a validated-failure
            // state that otherwise crash-loops forever without recovery.
            val isMissingMigration = e is IllegalStateException &&
                (e.message?.contains("A migration from") == true ||
                    e.message?.contains("Migration didn't properly handle") == true)

            if (isCorruptOrWrongKey || isLegacyHashMismatch || isMissingMigration) {
                // Close the failed instance first: the pending-passphrase
                // probe opens a second instance on the same files, and
                // quarantine renames them — neither is safe while the
                // failed helper holds its connection.
                runCatching { db.close() }
                    .onFailure {
                        android.util.Log.w("DatabaseModule", "Failed to close unopenable main database before recovery", it)
                    }
                // Interrupted-rekey recovery BEFORE quarantine: if the
                // backup key a restore was rekeying to (pending slot)
                // opens these files, promote it and keep the database.
                val promotedPending = promotePendingPassphraseIfOpenable(
                    context, AppDatabase::class.java, dbName, passphraseString,
                )
                if (promotedPending != null) {
                    factory = SupportOpenHelperFactory(promotedPending.toByteArray(Charsets.UTF_8))
                } else {
                    // Quarantine-never-delete: copy and rename db/-wal/-shm
                    // aside (see quarantineDatabaseFiles) so the originals
                    // survive for salvage instead of deleteDatabase
                    // destroying the sidecars unread. A failed main-file
                    // quarantine is fatal — never build fresh over the
                    // leftover files.
                    val quarantined = quarantineDatabaseFiles(context, dbName)
                    if (!quarantined) {
                        throw IllegalStateException(
                            "Failed to quarantine unopenable main database files; refusing to build fresh over leftover files",
                            e,
                        )
                    }
                    android.util.Log.e(
                        "DatabaseModule",
                        "Unopenable database (${e.javaClass.simpleName}: ${e.message}). " +
                            "Quarantined originals aside and rebuilding from scratch.",
                        e
                    )
                }
                // Fresh builder avoids leaking the first helper's connection.
                return Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                    .openHelperFactory(factory)
        .addMigrations(MIGRATION_44_45, MIGRATION_45_46, MIGRATION_46_47, MIGRATION_47_48, MIGRATION_48_49, MIGRATION_49_50, MIGRATION_50_51, MIGRATION_51_52, MIGRATION_52_53, MIGRATION_53_54, MIGRATION_54_55, MIGRATION_55_56, MIGRATION_56_57, MIGRATION_57_58, MIGRATION_58_59, MIGRATION_59_60, MIGRATION_60_61, MIGRATION_61_62, MIGRATION_62_63, MIGRATION_63_64, MIGRATION_64_65, MIGRATION_65_66, MIGRATION_66_67, MIGRATION_67_68, MIGRATION_68_69, MIGRATION_69_70, MIGRATION_70_71, MIGRATION_71_72, MIGRATION_72_73, MIGRATION_73_74, MIGRATION_74_75, MIGRATION_75_76, MIGRATION_76_77, MIGRATION_77_78, MIGRATION_78_79, MIGRATION_79_80, MIGRATION_80_81)
                    .addCallback(object : androidx.room.RoomDatabase.Callback() {
                        override fun onOpen(db: SupportSQLiteDatabase) {
                            db.query("PRAGMA secure_delete = ON").close()
                        }
                    })
                    .build()
            }
            throw e
        }

        return db
    }

    /**
     * Quarantine-never-delete for an unopenable database: copies the main
     * file plus its `-wal`/`-shm` sidecars to `<name>.corrupt.<ts>.bak`
     * (sidecars get `-wal`/`-shm` appended after `.bak`), then renames the
     * originals to `<name>.quarantine.<ts>` (sidecars suffixed the same way).
     * Renaming instead of `deleteDatabase` preserves sidecar originals for
     * salvage/recovery, since deleteDatabase would delete them unread.
     *
     * Returns true when no main file remains at the original path (renamed
     * away, or never existed) — the caller may then build fresh safely.
     * Returns false ONLY when the main-file rename fails; the caller MUST
     * treat that as fatal instead of building fresh over leftover files
     * (the "quarantine poisoning" case). Sidecar renames are retried once
     * after the main rename; a sidecar that still cannot be renamed is
     * deleted explicitly (its `.bak` copy was already made above) so a
     * fresh database never attaches an orphan WAL.
     */
    private fun quarantineDatabaseFiles(context: Context, dbName: String): Boolean {
        // Millis + nanoTime: two faults in the same millisecond (e.g. main
        // provider quarantines both triples back-to-back after a lost
        // passphrase) must not collide on / overwrite each other's copies.
        val ts = "${System.currentTimeMillis()}_${System.nanoTime()}"
        val dbFile = context.getDatabasePath(dbName)
        if (!dbFile.exists()) return true
        val dir = dbFile.parentFile ?: return false

        // Preserve copies first (best-effort per file, loudly logged).
        for (suffix in listOf("", "-wal", "-shm")) {
            val src = if (suffix.isEmpty()) dbFile else java.io.File("${dbFile.path}$suffix")
            if (!src.exists()) continue
            runCatching {
                src.copyTo(
                    java.io.File(dir, "$dbName.corrupt.$ts.bak$suffix"),
                    overwrite = false,
                )
            }.onFailure {
                android.util.Log.w(
                    "DatabaseModule",
                    "Failed to preserve corrupt backup for $dbName$suffix",
                    it,
                )
            }
        }

        // Main file first: if it cannot be renamed away, building fresh
        // would silently stack a new database over the old bytes.
        val mainDest = java.io.File(dir, "$dbName.quarantine.$ts")
        val mainRenamed = runCatching { dbFile.renameTo(mainDest) }.getOrDefault(false)
        if (!mainRenamed) {
            android.util.Log.e(
                "DatabaseModule",
                "Failed to quarantine main database file $dbName to ${mainDest.absolutePath}; refusing to rebuild over it",
            )
            return false
        }
        android.util.Log.w("DatabaseModule", "Quarantined $dbName to ${mainDest.absolutePath}")

        for (suffix in listOf("-wal", "-shm")) {
            val src = java.io.File("${dbFile.path}$suffix")
            if (!src.exists()) continue
            val dest = java.io.File(dir, "$dbName.quarantine.$ts$suffix")
            var renamed = runCatching { src.renameTo(dest) }.getOrDefault(false)
            if (!renamed) {
                android.util.Log.w("DatabaseModule", "Quarantine rename failed for $dbName$suffix; retrying once")
                renamed = runCatching { src.renameTo(dest) }.getOrDefault(false)
            }
            if (!renamed) {
                val deleted = runCatching { src.delete() }.getOrDefault(false)
                android.util.Log.w(
                    "DatabaseModule",
                    "Sidecar $dbName$suffix could not be quarantined; explicit delete of leftover succeeded=$deleted (salvage copy is the .bak made above)",
                )
            }
        }
        return true
    }

    /**
     * Passphrase acquisition with crash-loop escape (P1): the fail-closed
     * guard in [KeyManager.getOrCreateMasterKeyString] throws when prefs were
     * cleared but a database exists. Uncaught, that is a permanent crash loop
     * whose only escape is clear-data. Instead: quarantine BOTH database
     * triples (same passphrase — neither can open without it), then
     * force-mint a fresh key and let the caller build fresh databases from
     * the quarantined originals' replacement. Quarantine failure is fatal
     * (never mint over leftover files the fresh DB would reopen).
     */
    private fun acquireMasterPassphrase(context: Context): String {
        return try {
            KeyManager.getOrCreateMasterKeyString(context)
        } catch (e: IllegalStateException) {
            if (e.message?.contains("passphrase missing but database exists") != true) throw e
            android.util.Log.e(
                "DatabaseModule",
                "Stored vault passphrase is missing but database files exist. " +
                    "Quarantining both databases and force-minting a recovery passphrase.",
                e,
            )
            val mainQuarantined = quarantineDatabaseFiles(context, "toolz_db")
            val whisperQuarantined = quarantineDatabaseFiles(context, WhisperDatabase.DB_NAME)
            if (!mainQuarantined || !whisperQuarantined) {
                throw IllegalStateException(
                    "Vault passphrase missing and database quarantine failed; refusing to mint over leftover files",
                    e,
                )
            }
            KeyManager.forceMintPassphrase(context)
        }
    }

    /**
     * Single-attempt probe (P1 rekey recovery): builds a throwaway Room
     * instance and forces it open with [passphrase], then closes it. The
     * probe deliberately carries no migrations/callbacks — it only proves
     * key + identity on the existing file (a rekey interrupted by process
     * death leaves the file at the current schema version). Returns true
     * iff the file opened; the caller then promotes the pending key and
     * builds the real instance with the full migration chain. The failed
     * original instance must already be closed by the caller.
     */
    private fun <T : androidx.room.RoomDatabase> probeOpenWithPassphrase(
        context: Context,
        klass: Class<T>,
        dbName: String,
        passphrase: ByteArray,
    ): Boolean {
        var probe: T? = null
        return try {
            probe = Room.databaseBuilder(context, klass, dbName)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .build()
            probe.openHelper.writableDatabase.version
            true
        } catch (e: Exception) {
            android.util.Log.w(
                "DatabaseModule",
                "Pending-passphrase probe failed for $dbName (${e.javaClass.simpleName}: ${e.message})",
            )
            false
        } finally {
            runCatching { probe?.close() }
        }
    }

    /**
     * Interrupted-rekey recovery (P1): if a pending passphrase (backup key a
     * restore was rekeying to when the process died) differs from the
     * current key and actually opens the existing files, promote it to
     * current and clear the pending slot. Returns the promoted passphrase,
     * or null to fall through to quarantine. Single probe attempt — if the
     * pending key does not open the file (never rekeyed, or half-rekeyed
     * the other way), quarantine proceeds exactly as before.
     */
    private fun <T : androidx.room.RoomDatabase> promotePendingPassphraseIfOpenable(
        context: Context,
        klass: Class<T>,
        dbName: String,
        currentPassphrase: String,
    ): String? {
        val pending = KeyManager.getPendingPassphrase(context) ?: return null
        if (pending == currentPassphrase) return null
        if (!probeOpenWithPassphrase(context, klass, dbName, pending.toByteArray(Charsets.UTF_8))) {
            android.util.Log.w(
                "DatabaseModule",
                "Pending passphrase does not open $dbName; leaving it in place and falling through to quarantine",
            )
            return null
        }
        KeyManager.storePassphrase(context, pending)
        runCatching { KeyManager.clearPendingPassphrase(context) }
            .onFailure {
                android.util.Log.w("DatabaseModule", "Promoted pending passphrase but failed to clear pending slot", it)
            }
        android.util.Log.e(
            "DatabaseModule",
            "Pending passphrase opens $dbName (interrupted rekey); promoted it to current and proceeding with the existing database",
        )
        return pending
    }

    internal val WHISPER_MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Additive only: existing story rows keep their descriptor and
            // lifecycle state and read as "everyone" until the next sync
            // refreshes the real audience kind.
            addColumnIfMissing(db, "whisper_story_local", "audienceKind", "ALTER TABLE whisper_story_local ADD COLUMN audienceKind TEXT NOT NULL DEFAULT 'everyone'")
        }
    }

    /**
     * Additive plaintext vault (see [com.frerox.toolz.data.whisper.WhisperPlaintextVault]).
     * No existing table is touched, so a failed/partial upgrade cannot lose
     * message ciphertext or self-read copies.
     */
    internal val WHISPER_MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `whisper_plaintext_vault` (" +
                    "`messageId` TEXT NOT NULL, " +
                    "`ownerId` TEXT NOT NULL, " +
                    "`contentHash` TEXT NOT NULL, " +
                    "`sealed` TEXT NOT NULL, " +
                    "`createdAtMs` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`messageId`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_whisper_plaintext_vault_ownerId_contentHash` " +
                    "ON `whisper_plaintext_vault` (`ownerId`, `contentHash`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_whisper_plaintext_vault_ownerId_createdAtMs` " +
                    "ON `whisper_plaintext_vault` (`ownerId`, `createdAtMs`)",
            )
        }
    }

    /**
     * v3->v4 (Dec 2026 audit M9): self-read/plaintext-vault primary keys become
     * composite (ownerId, messageId). The old messageId-only PK let one
     * account's row overwrite (REPLACE) another account's copy on the same
     * install, and deletes by messageId alone destroyed the other owner's
     * row. Rebuild both tables (create-copy-drop-rename) in one transaction;
     * old PK uniqueness is a subset of the new, so plain INSERT is safe.
     * Downgrade note: there is no destructive-downgrade fallback; a downgrade
     * throws a missing-migration error and the provider quarantines the
     * original files before rebuilding - ciphertext rebuilds from the server,
     * sealed copies do not, so they must survive on disk.
     */
    internal val WHISPER_MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            for (table in listOf("whisper_self_read", "whisper_plaintext_vault")) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `${table}_new` (" +
                        "`messageId` TEXT NOT NULL, " +
                        "`ownerId` TEXT NOT NULL, " +
                        "`contentHash` TEXT NOT NULL, " +
                        "`sealed` TEXT NOT NULL, " +
                        "`createdAtMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`ownerId`, `messageId`))",
                )
                db.execSQL(
                    "INSERT INTO `${table}_new` (`messageId`, `ownerId`, `contentHash`, `sealed`, `createdAtMs`) " +
                        "SELECT `messageId`, `ownerId`, `contentHash`, `sealed`, `createdAtMs` FROM `$table`",
                )
                db.execSQL("DROP TABLE `$table`")
                db.execSQL("ALTER TABLE `${table}_new` RENAME TO `$table`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_${table}_ownerId_contentHash` " +
                        "ON `$table` (`ownerId`, `contentHash`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_${table}_ownerId_createdAtMs` " +
                        "ON `$table` (`ownerId`, `createdAtMs`)",
                )
            }
        }
    }

    /**
     * Dedicated encrypted Whisper store. Depends on [AppDatabase] so the v69
     * migration has already run before [WhisperLegacyImporter] reads the legacy
     * tables; the import itself is idempotent and safe to retry.
     *
     * The database file is excluded from backup (see backup_rules.xml and
     * data_extraction_rules.xml). A corrupt/unreadable file is rebuilt instead
     * of crash-looping: the server/ratchet remain the durable source, and this
     * database is a ciphertext cache plus pending-send state.
     */
    @Provides
    @Singleton
    fun provideWhisperDatabase(
        @ApplicationContext context: Context,
        appDatabase: AppDatabase,
        @ApplicationScope appScope: CoroutineScope,
    ): WhisperDatabase {
        System.loadLibrary("sqlcipher")
        val dbName = WhisperDatabase.DB_NAME
        // Same missing-passphrase recovery as the main provider (see
        // acquireMasterPassphrase); `factory` is a var so the catch below
        // can swap in a promoted pending passphrase for build().
        val passphraseString = acquireMasterPassphrase(context)
        var factory = SupportOpenHelperFactory(passphraseString.toByteArray(Charsets.UTF_8))

        fun build(): WhisperDatabase = Room.databaseBuilder(
            context,
            WhisperDatabase::class.java,
            dbName,
        )
            .openHelperFactory(factory)
            .addMigrations(WHISPER_MIGRATION_1_2, WHISPER_MIGRATION_2_3, WHISPER_MIGRATION_3_4)
            // Privacy: a messenger deletes messages, tombstones, expired stories
            // and soon-expired self-read copies. secure_delete makes SQLite
            // overwrite those cells/pages instead of leaving recoverable bytes in
            // free pages (the database is already SQLCipher-encrypted; this is
            // defence in depth against file-level extraction).
            .addCallback(object : androidx.room.RoomDatabase.Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    db.query("PRAGMA secure_delete = ON").close()
                }
            })
            .build()

        var db = build()
        try {
            db.openHelper.writableDatabase
        } catch (e: Exception) {
            val isCorruptOrWrongKey = e is SQLiteNotADatabaseException ||
                (e.message?.contains("file is not a database") == true)
            val isLegacyHashMismatch = e is IllegalStateException &&
                e.message?.contains("Room cannot verify the data integrity") == true
            // Mirror the main builder: a missing migration (including a
            // downgrade, which Room reports with the same message) quarantines
            // and rebuilds instead of crash-looping on every launch.
            val isMissingMigration = e is IllegalStateException &&
                (e.message?.contains("A migration from") == true ||
                    e.message?.contains("Migration didn't properly handle") == true)
            if (!isCorruptOrWrongKey && !isLegacyHashMismatch && !isMissingMigration) throw e
            // Close first (the pending probe and quarantine both need the
            // files free), then interrupted-rekey pending promotion before
            // quarantine — mirrors the main provider.
            runCatching { db.close() }
                .onFailure {
                    android.util.Log.w("DatabaseModule", "Failed to close unopenable whisper database before recovery", it)
                }
            val promotedPending = promotePendingPassphraseIfOpenable(
                context, WhisperDatabase::class.java, dbName, passphraseString,
            )
            if (promotedPending != null) {
                factory = SupportOpenHelperFactory(promotedPending.toByteArray(Charsets.UTF_8))
            } else {
                val quarantined = quarantineDatabaseFiles(context, dbName)
                if (!quarantined) {
                    throw IllegalStateException(
                        "Failed to quarantine unopenable whisper database files; refusing to build fresh over leftover files",
                        e,
                    )
                }
                android.util.Log.e(
                    "DatabaseModule",
                    "Unopenable whisper database (${e.javaClass.simpleName}: ${e.message}). " +
                        "Quarantined originals aside and rebuilding.",
                    e,
                )
            }
            db = build()
            db.openHelper.writableDatabase
        }

        // One-time move of Whisper rows out of toolz_db. Best-effort: on failure
        // the legacy rows remain and the next launch retries, so a transient
        // error can never strand the app or lose history.
        runCatching {
            val startedAt = SystemClock.elapsedRealtime()
            val copied = com.frerox.toolz.data.whisper.WhisperLegacyImporter.migrateIfNeeded(
                legacy = appDatabase.openHelper.writableDatabase,
                target = db.openHelper.writableDatabase,
                // This provider runs during Hilt injection (main thread). The
                // copy/delete/drop must finish before Whisper reads anything,
                // but a VACUUM rewrites the whole legacy database — defer that
                // space reclamation to IO after startup settles.
                scheduleMaintenance = { block ->
                    appScope.launch(Dispatchers.IO) {
                        delay(5_000)
                        block()
                    }
                },
            )
            if (BuildConfig.DEBUG) {
                // Device-verifiable cost of the one-time split (no row content).
                Log.d(
                    "DatabaseModule",
                    "Whisper legacy split: $copied rows in " +
                        "${SystemClock.elapsedRealtime() - startedAt} ms",
                )
            }
        }.onFailure {
            if (com.frerox.toolz.BuildConfig.DEBUG) {
                android.util.Log.e(
                    "DatabaseModule",
                    "Whisper legacy split failed; will retry on next launch",
                    it,
                )
            } else {
                // Release log hygiene: exception messages can carry SQL or file
                // paths; the retry contract is the only actionable detail.
                android.util.Log.e(
                    "DatabaseModule",
                    "Whisper legacy split failed; will retry on next launch",
                )
            }
        }

        return db
    }

    @Provides
    fun provideNoteDao(database: AppDatabase): NoteDao {
        return database.noteDao()
    }

    @Provides
    fun provideWhisperStoryLocalDao(database: WhisperDatabase): WhisperStoryLocalDao {
        return database.whisperStoryLocalDao()
    }

    @Provides
    fun provideWhisperSelfReadDao(database: WhisperDatabase): com.frerox.toolz.data.whisper.WhisperSelfReadDao {
        return database.whisperSelfReadDao()
    }

    @Provides
    @Singleton
    fun provideWhisperPlaintextVaultDao(
        database: WhisperDatabase,
    ): com.frerox.toolz.data.whisper.WhisperPlaintextVaultDao {
        return database.whisperPlaintextVaultDao()
    }

    @Provides
    fun provideMusicDao(database: AppDatabase): MusicDao {
        return database.musicDao()
    }

    @Provides
    fun provideStepDao(database: AppDatabase): StepDao {
        return database.stepDao()
    }

    @Provides
    fun provideMathHistoryDao(database: AppDatabase): MathHistoryDao {
        return database.mathHistoryDao()
    }

    @Provides
    fun provideNoteAttachmentDao(database: AppDatabase): NoteAttachmentDao {
        return database.noteAttachmentDao()
    }

    @Provides
    fun providePdfMetadataDao(database: AppDatabase): PdfMetadataDao {
        return database.pdfMetadataDao()
    }

    @Provides
    fun provideNotificationDao(database: AppDatabase): NotificationDao {
        return database.notificationDao()
    }

    @Provides
    fun provideAppLimitDao(database: AppDatabase): AppLimitDao {
        return database.appLimitDao()
    }

    @Provides
    fun provideCaffeinateDao(database: AppDatabase): CaffeinateDao {
        return database.caffeinateDao()
    }

    @Provides
    fun provideClipboardDao(database: AppDatabase): ClipboardDao {
        return database.clipboardDao()
    }

    @Provides
    fun provideTaskDao(database: AppDatabase): TaskDao {
        return database.taskDao()
    }

    @Provides
    fun provideAiDao(database: AppDatabase): AiDao {
        return database.aiDao()
    }

    @Provides
    fun provideEventDao(database: AppDatabase): EventDao {
        return database.eventDao()
    }

    @Provides
    fun providePasswordDao(database: AppDatabase): PasswordDao {
        return database.passwordDao()
    }

    @Provides
    fun provideSearchDao(database: AppDatabase): SearchDao {
        return database.searchDao()
    }

    @Provides
    fun provideCryptoDao(database: AppDatabase): CryptoDao {
        return database.cryptoDao()
    }

    @Provides
    fun provideDeviceSpecsDao(database: AppDatabase): DeviceSpecsDao {
        return database.deviceSpecsDao()
    }

    @Provides
    fun provideBatterySampleDao(database: AppDatabase): com.frerox.toolz.data.battery.BatterySampleDao {
        return database.batterySampleDao()
    }

    @Provides
    fun provideWhisperMessageDao(database: WhisperDatabase): WhisperMessageDao {
        return database.whisperMessageDao()
    }

    @Provides
    fun provideWhisperOutboxDao(database: WhisperDatabase): com.frerox.toolz.data.whisper.WhisperOutboxDao {
        return database.whisperOutboxDao()
    }

    @Provides
    fun provideWhisperLocalTombstoneDao(database: WhisperDatabase): com.frerox.toolz.data.whisper.WhisperLocalTombstoneDao {
        return database.whisperLocalTombstoneDao()
    }

    @Provides
    fun provideWhisperGroupDao(database: WhisperDatabase): com.frerox.toolz.data.whisper.WhisperGroupDao {
        return database.whisperGroupDao()
    }

    @Provides
    fun provideSpeedHistoryDao(database: AppDatabase): com.frerox.toolz.data.network.SpeedHistoryDao {
        return database.speedHistoryDao()
    }

    @Provides
    fun provideDeviceInventoryDao(database: AppDatabase): com.frerox.toolz.data.network.DeviceInventoryDao {
        return database.deviceInventoryDao()
    }

    @Provides
    fun provideScanSnapshotDao(database: AppDatabase): com.frerox.toolz.data.network.ScanSnapshotDao {
        return database.scanSnapshotDao()
    }

    @Provides
    fun providePurgeShotDao(database: AppDatabase): com.frerox.toolz.data.purgeshot.PurgeShotDao {
        return database.purgeShotDao()
    }

    @Provides
    fun provideCleanerTrashDao(database: AppDatabase): com.frerox.toolz.data.cleaner.trash.CleanerTrashDao {
        return database.cleanerTrashDao()
    }

    @Provides
    fun provideWebAppProjectDao(database: AppDatabase): com.frerox.toolz.data.webtoapp.WebAppProjectDao {
        return database.webAppProjectDao()
    }

    @Provides
    fun provideDashboardDao(database: AppDatabase): com.frerox.toolz.data.dashboard.DashboardDao {
        return database.dashboardDao()
    }
}
