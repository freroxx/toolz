/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.whisper

import androidx.compose.runtime.Immutable
import com.frerox.toolz.BuildConfig
import com.frerox.toolz.R
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Base64
import java.util.UUID

// ────────────────────────────────────────────────────────────────────────────
// Daily Ups (v1.1.7) — client side of the story plane.
//
// ARCHITECTURE (mirrors server section 20261018_whisper_stories_actions.sql):
//  - A story is ONE preprocessed photo (EXIF/GPS stripped, 1920 long edge,
//    JPEG q82 / lossless PNG for alpha) sealed with a fresh AES-256-GCM key
//    and uploaded through the SAME whisper-image-upload edge chat pictures
//    use — with ImgBB expiration=86400 as defense-in-depth behind the
//    server's own 24h lifecycle.
//  - Distribution is NEVER a Double Ratchet frame: the descriptor
//    (`whisper:story:{...}`) is sealed ONCE per friend in a V2 static
//    envelope ([WhisperRepository.sealStaticEnvelope] — pinned-key chain,
//    no session state) and stored in the whisper_story_recipients row.
//    Friends added later see nothing prior: the audience snaps at publish
//    time; a block re-check happens server-side on every read.
//  - The poster keeps a SELF-sealed descriptor (state='own' row) so their
//    copy re-opens offline and still carries the delete capability for a
//    best-effort whisper-image-delete.
//  - Views/reactions are RPC-mediated; the poster fetches counts on demand.
//    The story id always comes from the ROW (server truth) — never from the
//    descriptor, which only carries media + policy facts.
//  - Cleanup: SQL watchdog rows + the whisper-story-sweep edge function;
//    clients only PING the sweep opportunistically (fire-and-forget).
//
// LOCAL CACHE INVARIANT (WhisperStoryLocalEntity): rows hold only opaque
// sealed envelopes + lifecycle metadata. This file is the only component
// that opens them, and it never persists a plaintext descriptor or key.
// ────────────────────────────────────────────────────────────────────────────

/** Compile-time switchboard for the Daily Ups surface.
 *
 * Daily Ups ship in v1.1.8. The hub, composer, stories bar, routes and deep
 * links are all live; this flag remains as a one-line emergency kill switch. */
object WhisperDailyUpsConfig {
    /** Master kill switch for the whole feature surface. */
    const val ENABLED = true

    /** Server re-writes expiry anyway; clients mirror 24h for labels. */
    const val TTL_MS = 24 * 60 * 60 * 1000L

    /** Server enforced (whisper_story_publish_quota, one UTC-day bucket). */
    const val DAILY_LIMIT = 5

    /** Server enforced (inline guard in whisper_story_publish). */
    const val MAX_RECIPIENTS = 96

    /** Server rejects story writes below this (client_version_code >= 18). */
    const val MIN_VERSION_CODE = 18

    /** ImgBB defense-in-depth: the hosted copy self-expires behind the purge. */
    const val UPLOAD_TTL_SECONDS = 24 * 60 * 60L

    /** Server bound: sealed_descriptor holds 1..32768 chars. */
    const val DESCRIPTOR_MAX_CHARS = 32_768

    /** One fetch page for friends' envelopes; newest-first at the SQL layer. */
    const val SYNC_PAGE = 200

    /**
     * Envelope pages read per reconcile. A busy audience can legitimately hold
     * more than one page of live stories (a story fans out to up to 96 friends
     * and each poster may publish 5/UTC-day; a rolling 24h window can span two
     * UTC days), so one page would silently hide older-but-live friends' ups.
     * Five pages (1 000 envelopes) covers that ceiling; each page is persisted
     * before the next is fetched, so peak memory stays one page.
     */
    const val SYNC_MAX_PAGES = 5

    /** The exact emoji palette the server validates (whisper_story_react). */
    val REACTION_EMOJIS: List<String> = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

    const val SYNC_TIMEOUT_MS = 30_000L
    const val PUBLISH_TIMEOUT_MS = 150_000L
    const val IMAGE_TIMEOUT_MS = 45_000L
}

/** Daily Ups compile gate; mirrors [requireGroupsEnabled]. */
internal fun requireDailyUpsEnabled() {
    check(WhisperDailyUpsConfig.ENABLED) { "Daily Ups are disabled in this release" }
}

/**
 * The sealed payload every recipient (and the poster) receives. Deliberately
 * tiny and stable: single-letter keys and a distinguishing prefix against
 * paste-in or cross-message confusion. [imageKeyB64] is the AES-256 story
 * image key (32 bytes → 44 base64 chars); the GCM nonce rides at the head of
 * the sealed transport blob, exactly like chat pictures.
 *
 * [attachmentId] is the ImgBB delete capability the upload edge returned —
 * present ONLY in the poster's self-sealed copy; viewers never hold it.
 */
@Serializable
data class WhisperStoryDescriptor(
    @SerialName("v") val version: Int = 1,
    @SerialName("u") val hostUrl: String,
    @SerialName("k") val imageKeyB64: String,
    @SerialName("x") val expiresAtMs: Long,
    @SerialName("r") val receiptsEnabled: Boolean = false,
    @SerialName("a") val attachmentId: String? = null,
) {
    fun encode(): String = PREFIX + json.encodeToString(serializer(), this)

    companion object {
        const val PREFIX = "whisper:story:"
        const val VERSION = 1

        private val json = Json { encodeDefaults = false }

        /** Strict decode: prefix required, shape validated, nothing permissive. */
        fun decode(raw: String): WhisperStoryDescriptor? {
            if (!raw.startsWith(PREFIX)) return null
            val body = runCatching {
                json.decodeFromString(serializer(), raw.removePrefix(PREFIX))
            }.getOrNull() ?: return null
            if (body.version != VERSION) return null
            // 32 bytes base64 → exactly 44 chars; anything else is tampering.
            if (body.imageKeyB64.length != 44) return null
            if (body.hostUrl.isBlank() || body.expiresAtMs <= 0L) return null
            return body
        }
    }
}

/** Decrypted bytes of a Daily Up photo, ready for the viewer UI. */
class WhisperStoryImage internal constructor(
    val bytes: ByteArray,
)

/**
 * Receipts snapshot of ONE of my own stories, fetched on demand. RLS lets
 * the poster read every view/reaction row; viewers only ever see their own.
 */
@Immutable
data class WhisperStoryReceiptSnapshot(
    val storyId: String,
    /** Viewer ids with a receipt row (receipts on) — names resolve client-side. */
    val viewerIds: List<String>,
    /** One toggleable emoji per viewer: viewerId → emoji. */
    val reactions: Map<String, String>,
)

// ────────────────────────────────────────────────────────────────────────────
// Server row DTOs (decode-only; ignoreUnknownKeys throughout)
// ────────────────────────────────────────────────────────────────────────────

@Serializable
private data class StoryRecipientJoinedRow(
    @SerialName("story_id") val storyId: String,
    @SerialName("sealed_descriptor") val sealedDescriptor: String,
    @SerialName("story") val story: StoryServerRow? = null,
)

@Serializable
private data class StoryServerRow(
    val id: String = "",
    @SerialName("poster_id") val posterId: String,
    val state: String,
    @SerialName("receipts_enabled") val receiptsEnabled: Boolean = false,
    @SerialName("audience_kind") val audienceKind: String = "everyone",
    @SerialName("expires_at") val expiresAt: String,
)

@Serializable
private data class StoryViewRow(
    @SerialName("story_id") val storyId: String,
    @SerialName("viewer_id") val viewerId: String,
)

@Serializable
private data class StoryReactionRow(
    @SerialName("story_id") val storyId: String,
    @SerialName("user_id") val userId: String,
    val emoji: String,
)

@Serializable
private data class StoryQuotaRow(
    @SerialName("successful_count") val successfulCount: Int,
)

// ────────────────────────────────────────────────────────────────────────────
// Observations (local cache; server truth arrives via [syncDailyUps])
// ────────────────────────────────────────────────────────────────────────────

/** Friends' live stories (oldest-expiring first — the viewer's reading order). */
fun WhisperRepository.observeFriendDailyUps(nowMs: Long = System.currentTimeMillis()): Flow<List<WhisperStoryLocalEntity>> =
    storyLocalDao.observeActive(nowMs)

/** My own live stories (the My Ups strip), scoped to the active account. */
@OptIn(ExperimentalCoroutinesApi::class)
fun WhisperRepository.observeMyDailyUps(nowMs: Long = System.currentTimeMillis()): Flow<List<WhisperStoryLocalEntity>> =
    sessionStatus
        .map { (it as? SessionStatus.Authenticated)?.session?.user?.id.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList())
            else storyLocalDao.observeOwn(nowMs, uid)
        }

// ────────────────────────────────────────────────────────────────────────────
// Publish
// ────────────────────────────────────────────────────────────────────────────

/**
 * Outcome of a successful publish: the descriptor that was shared, how many
 * friends actually received a leg, and how many were skipped because their
 * secure session could not be sealed to (rotated key without a chainable
 * cert — see [partitionStoryAudience]). Skipped friends simply have no
 * recipient row; the UI surfaces the count so the shrink is never silent.
 */
data class DailyUpPublishOutcome(
    val descriptor: WhisperStoryDescriptor,
    val sharedWithCount: Int,
    val skippedCount: Int,
)

/**
 * Pure partition of a wanted audience into publishable legs vs skipped
 * friends. The stored audience label must describe the snapshot actually
 * published, so ANY skip downgrades the label to CUSTOM — a subset publish
 * labelled "everyone"/"close" would misstate who can open it. Order of the
 * wanted list is preserved; duplicates collapse first.
 */
internal data class StoryAudiencePartition(
    val publishTo: List<String>,
    val skipped: List<String>,
    val effectiveKind: WhisperStoryAudience,
)

internal fun partitionStoryAudience(
    wanted: List<String>,
    sealable: Set<String>,
    kind: WhisperStoryAudience,
): StoryAudiencePartition {
    val distinct = wanted.distinct()
    val publishTo = distinct.filter { it in sealable }
    val skipped = distinct.filterNot { it in sealable }
    return StoryAudiencePartition(
        publishTo = publishTo,
        skipped = skipped,
        effectiveKind = if (skipped.isEmpty()) kind else WhisperStoryAudience.CUSTOM,
    )
}

/**
 * Publishes one story to the explicit [audienceIds] snapshot with [audienceKind]
 * as its label (everyone / close friends / custom). The caller computes the
 * snapshot from the device-local close-friends list and/or a hand-picked set;
 * the server still validates that every recipient is a current, unblocked
 * friend, so a stale local list can only shrink the audience, never widen it.
 *
 * Fail-closed ordering: partition audience → preprocess → seal → host →
 * seal audience legs → ONE publish RPC (atomic server side: story +
 * recipients + quota) → local own-row. Sealing stays fail-closed PER LEG:
 * a friend whose key rotated without a chainable cert is skipped (never
 * sealed to an untrusted fresh key) and reported in the outcome; only a
 * fully unreachable audience fails the whole publish, before any upload.
 * Throws [IllegalStateException]s mapped by [mapDailyUpError]; the caller
 * toasts and keeps the draft.
 */
suspend fun WhisperRepository.publishDailyUp(
    photoBytes: ByteArray,
    mimeType: String,
    receiptsEnabled: Boolean,
    audienceIds: Set<String>,
    audienceKind: WhisperStoryAudience,
): Result<DailyUpPublishOutcome> = runCatching {
    requireDailyUpsEnabled()
    val me = requireStoryMe()
    storyIo(WhisperDailyUpsConfig.PUBLISH_TIMEOUT_MS) {
        // Audience FIRST: an empty or too-large audience must fail closed
        // BEFORE the expensive preprocess + upload. Otherwise a rejected
        // publish left an orphaned hosted blob with no story row.
        val audience = audienceIds
            .filter { it != me }
            .distinct()
        check(audience.isNotEmpty()) { "no audience" }
        check(audience.size <= WhisperDailyUpsConfig.MAX_RECIPIENTS) {
            "audience too large (${audience.size})"
        }

        // M11 successor: partition BEFORE upload, fail-closed PER LEG. A
        // leg seals only to a READABLE current key (pinned==fresh or
        // cert-chained — WireProtocol.storyRecipientKey; a rotated-away
        // pin is a permanently locked descriptor). Friends who rotated
        // without a chainable cert are skipped for THIS publish (reported
        // in the outcome, never sealed to the untrusted fresh key alone)
        // instead of blocking the whole audience — with 30-day rotations
        // that all-or-nothing check locked every poster out entirely.
        // Zero sealable legs still fails here, before any upload or quota
        // spend. Draft is kept either way.
        val sealable = audience.filter { canSealStaticTo(it) }
        val partition = partitionStoryAudience(audience, sealable.toSet(), audienceKind)
        check(partition.publishTo.isNotEmpty()) { "no reachable audience" }

        val prep = preprocessDailyUpPhoto(appContext, photoBytes, mimeType)
        val photo = when (prep) {
            is DailyUpPhotoPreparation.Ready -> prep.photo
            is DailyUpPhotoPreparation.Rejected ->
                throw IllegalStateException(rejectionMessage(prep.reason))
        }

        val (sealed, key) = newGroupPictureSeal(photo.bytes)
        val (hostUrl, attachmentId) = encryptedImageHost
            .upload(sealed, "story-$me-${System.currentTimeMillis()}", WhisperDailyUpsConfig.UPLOAD_TTL_SECONDS)
            .getOrThrow()
        require(hostUrl.isNotBlank() && !attachmentId.isNullOrBlank()) { "Picture upload failed." }

        // One descriptor per friend; story id comes later from the RPC (rows
        // carry it), so the leg payload stays key/host-facts only.
        val baseDescriptor = WhisperStoryDescriptor(
            hostUrl = hostUrl,
            imageKeyB64 = Base64.getEncoder().encodeToString(key),
            expiresAtMs = System.currentTimeMillis() + WhisperDailyUpsConfig.TTL_MS,
            receiptsEnabled = receiptsEnabled,
        )
        // Seal legs for the preflighted subset. A leg that fails HERE (key
        // changed between preflight and sealing) is skipped like a
        // preflight skip — the publish proceeds for the remaining legs.
        // If every leg fails we still publish nothing; the hosted blob
        // self-expires on the host within 24h.
        val legs = mutableListOf<Pair<String, String>>()
        val legSkipped = mutableListOf<String>()
        for (friendId in partition.publishTo) {
            val sealedDescriptor = sealStaticEnvelope(baseDescriptor.encode(), friendId)
            if (sealedDescriptor == null) legSkipped += friendId
            else legs += friendId to sealedDescriptor
        }
        check(legs.isNotEmpty()) { "no reachable audience" }
        val skipped = partition.skipped + legSkipped
        // The stored label must describe the snapshot actually published:
        // a subset publish is a custom audience whatever was picked.
        val effectiveKind =
            if (skipped.isEmpty()) audienceKind else WhisperStoryAudience.CUSTOM
        if (skipped.isNotEmpty()) {
            ProtocolDiagnostics.increment("story.publishSkippedAudience")
        }

        // Seal the poster's own copy BEFORE the publish RPC. If this fails the
        // story would be live for the audience but unreadable (and unrecoverable:
        // the server never stores the poster's descriptor) for its author, and a
        // retry would double-post a second story. Fail closed here instead —
        // nothing is published and the uploaded blob is the caller's to retry.
        val selfDescriptor = sealDescriptorToSelf(
            baseDescriptor.copy(attachmentId = attachmentId),
        ) ?: throw IllegalStateException("could not start your secure session")

        // ONE stable client id for every attempt: the server's idempotency
        // probe (poster_id, client_id) returns the live story without touching
        // quota or the audience snapshot, so an ambiguous timeout can be
        // retried safely instead of double-posting or orphaning the upload.
        val clientId = UUID.randomUUID().toString()
        val publishBody = buildJsonObject {
            put("p_client_id", clientId)
            put("p_host_url", hostUrl)
            put("p_host_object_id", attachmentId)
            put("p_receipts_enabled", receiptsEnabled)
            put("p_audience_kind", effectiveKind.wire)
            put("p_recipients", buildJsonArray {
                legs.forEach { (rid, sealed) ->
                    add(buildJsonObject {
                        put("r", rid)
                        put("d", sealed)
                    })
                }
            })
            put("p_client_version_code", BuildConfig.VERSION_CODE)
        }
        val published = runCatching {
            db.rpc("whisper_story_publish", publishBody).decodeAs<StoryServerRow>()
        }.getOrElse { first ->
            // Retry once unless the server gave a deterministic rejection
            // (validation/quota/version): those fail identically on replay.
            if (!isRetryableStoryPublishFailure(first)) throw first
            db.rpc("whisper_story_publish", publishBody).decodeAs<StoryServerRow>()
        }

        val expiresAtMs = runCatching { Instant.parse(published.expiresAt).toEpochMilli() }
            .getOrElse { System.currentTimeMillis() + WhisperDailyUpsConfig.TTL_MS }

        // Self leg: same facts + delete capability, sealed to myself, so My
        // Ups re-opens locally and can still whisper-image-delete early.
        // The story is ALREADY published at this point: a local write failure
        // must never be reported as a publish failure. Reporting one would
        // invite a retry that posts a SECOND live story and burns another
        // quota slot; the audience copy is what matters and it exists.
        runCatching {
            plaintextVault.remember(
                ownerId = me,
                messageId = "own_story_desc:${published.id}",
                plaintext = selfDescriptor,
                ciphertext = "",
            )
            storyLocalDao.upsert(
                WhisperStoryLocalEntity(
                    storyId = published.id,
                    ownerId = me,
                    sealedDescriptor = selfDescriptor,
                    expiresAtMs = expiresAtMs,
                    receiptsEnabled = receiptsEnabled,
                    state = STORY_STATE_OWN,
                    updatedAtMs = System.currentTimeMillis(),
                    audienceKind = effectiveKind.wire,
                ),
            )
        }.onFailure { e ->
            android.util.Log.e(
                "WhisperStories",
                "published story local self-row write failed (story ${published.id}): ${e.message}",
            )
        }
        kickDailyUpSweep()
        DailyUpPublishOutcome(
            descriptor = baseDescriptor,
            sharedWithCount = legs.size,
            skippedCount = skipped.size,
        )
    }
}

/**
 * True when a publish RPC failure may be a lost/ambiguous response rather than
 * a deterministic rejection. Only these are retried with the SAME client id;
 * validation/quota/version failures would fail identically on replay.
 */
private fun isRetryableStoryPublishFailure(e: Throwable): Boolean {
    val msg = e.message.orEmpty().lowercase()
    return listOf(
        "timed out", "timeout", "connection", "socket", "network", "unable to resolve",
        "eof", "unexpected end", "502", "503", "504", "bad gateway", "service unavailable",
        "gateway timeout",
    ).any { it in msg }
}

/** Stable failure vocabulary for preprocessing (mapped by [mapDailyUpError]). */
private fun rejectionMessage(reason: DailyUpPhotoRejection): String = when (reason) {
    DailyUpPhotoRejection.UNSUPPORTED -> "unsupported photo format"
    DailyUpPhotoRejection.INPUT_TOO_LARGE -> "photo too large"
    DailyUpPhotoRejection.DECODE_FAILED -> "photo decoding failed"
    DailyUpPhotoRejection.OUTPUT_TOO_LARGE -> "photo too large"
    DailyUpPhotoRejection.METADATA_REMAINS -> "photo metadata could not be stripped"
}

// ────────────────────────────────────────────────────────────────────────────
// Sync (server → local cache reconcile; pull-only on hub/screen loads)
// ────────────────────────────────────────────────────────────────────────────

/**
 * Reconciles the local story cache with the server. Bounded by page limits;
 * prune decisions run client-side against what RLS returns — a friend's
 * deleted story (or a new block, either direction) simply stops having rows
 * here after the next sync.
 *
 * The opportunistic sweep ping piggybacks HERE (not only on publish) so a
 * hub open converges any leftover hosted copies without a worker.
 */
private val storySyncMutex = Mutex()

suspend fun WhisperRepository.syncDailyUps(): Result<Unit> = storySyncMutex.withLock {
    runCatching {
        requireDailyUpsEnabled()
        val me = requireStoryMe()
        storyIo(WhisperDailyUpsConfig.SYNC_TIMEOUT_MS) {
        val nowMs = System.currentTimeMillis()
        val isoNow = Instant.ofEpochMilli(nowMs).toString()

        // 1. My own published rows (poster-side RLS; metadata only — no keys).
        val ownRows = db.from("whisper_stories").select {
            filter {
                eq("poster_id", me)
                eq("state", "published")
                gt("expires_at", isoNow)
            }
            order("expires_at", Order.ASCENDING)
            limit(WhisperDailyUpsConfig.SYNC_PAGE.toLong())
        }.decodeList<StoryServerRow>()

        // 2. My addressed envelopes joined with their story row. Inner join:
        //    RLS-invisible stories (unpublished/expired/blocked/vanished)
        //    drop out — nothing unreadable is ever cached.
        // Newest envelopes first: with a page cap, the freshest stories must win
        // the page — oldest-first could permanently starve a busy audience of
        // everything posted after the first page of ever-received rows. Because
        // every live story is at most 24h old, all live rows precede every
        // expired one under this order; the loop keeps paging while a page is
        // full so a genuinely busy audience is not silently cut at one page.
        val freshIds = mutableSetOf<String>()
        var offset = 0L
        var exhaustivelyRead = false
        val maxRows = (WhisperDailyUpsConfig.SYNC_PAGE * WhisperDailyUpsConfig.SYNC_MAX_PAGES).toLong()
        while (offset < maxRows) {
            val page = db.from("whisper_story_recipients").select(
                Columns.raw("story_id,sealed_descriptor,story:whisper_stories!inner(id,poster_id,state,receipts_enabled,audience_kind,expires_at)"),
            ) {
                filter { eq("recipient_id", me) }
                order("created_at", Order.DESCENDING)
                range(offset, offset + WhisperDailyUpsConfig.SYNC_PAGE - 1)
            }.decodeList<StoryRecipientJoinedRow>()
            // Persist this page before decoding the next: peak memory is one
            // page of descriptors, not the whole 1 000-row window.
            for (row in page) {
                val story = row.story ?: continue
                val serverExpiry = runCatching { Instant.parse(story.expiresAt).toEpochMilli() }
                    .getOrElse { continue }
                storyLocalDao.upsert(
                    WhisperStoryLocalEntity(
                        storyId = row.storyId,
                        ownerId = story.posterId,
                        sealedDescriptor = row.sealedDescriptor,
                        expiresAtMs = serverExpiry,
                        receiptsEnabled = story.receiptsEnabled,
                        state = STORY_STATE_ACTIVE,
                        updatedAtMs = nowMs,
                        audienceKind = WhisperStoryAudience.fromWire(story.audienceKind).wire,
                    ),
                )
                freshIds += row.storyId
            }
            if (page.size < WhisperDailyUpsConfig.SYNC_PAGE) {
                exhaustivelyRead = true
                break
            }
            offset += WhisperDailyUpsConfig.SYNC_PAGE
        }

        // ── own rows: refresh server-authoritative expiry; NEVER clobber the
        // self-sealed descriptor (it is publish-time-only state). If a secondary
        // account on this device overwrote the storyId row with state='active'
        // and clearActive() dropped it on switch-back, restore from plaintextVault.
        for (row in ownRows) {
            val serverExpiry = runCatching { Instant.parse(row.expiresAt).toEpochMilli() }
                .getOrElse { continue }
            val audienceKind = WhisperStoryAudience.fromWire(row.audienceKind).wire
            val local = storyLocalDao.byId(row.id)
            if (local == null || local.state != STORY_STATE_OWN || local.ownerId != me) {
                val restoredDesc = plaintextVault.recall(me, "own_story_desc:${row.id}") ?: continue
                storyLocalDao.upsert(
                    WhisperStoryLocalEntity(
                        storyId = row.id,
                        ownerId = me,
                        sealedDescriptor = restoredDesc,
                        expiresAtMs = serverExpiry,
                        receiptsEnabled = row.receiptsEnabled,
                        state = STORY_STATE_OWN,
                        updatedAtMs = nowMs,
                        audienceKind = audienceKind,
                    ),
                )
            } else if (local.expiresAtMs != serverExpiry || local.audienceKind != audienceKind) {
                storyLocalDao.upsert(
                    local.copy(
                        expiresAtMs = serverExpiry,
                        audienceKind = audienceKind,
                        updatedAtMs = nowMs,
                    ),
                )
            }
        }

        // ── prune local rows the server no longer lets us read.
        // Only prune after an exhaustive read: hitting the page cap means older
        // still-readable rows simply fell outside the window, and deleting them
        // would make them vanish until a later sync re-fetched them.
        if (exhaustivelyRead) {
            for (stale in storyLocalDao.listActive(nowMs)) {
                if (stale.storyId !in freshIds) storyLocalDao.delete(stale.storyId)
            }
        }
        if (ownRows.size < WhisperDailyUpsConfig.SYNC_PAGE) {
            val ownIds = ownRows.map { it.id }.toSet()
            for (stale in storyLocalDao.listOwn(nowMs, me)) {
                if (stale.storyId !in ownIds) storyLocalDao.delete(stale.storyId)
            }
        }
        storyLocalDao.deleteDue(nowMs, 50)

        kickDailyUpSweep()
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// Open (viewer / my-up download + decrypt)
// ────────────────────────────────────────────────────────────────────────────

private suspend fun WhisperRepository.storyDescriptor(
    entity: WhisperStoryLocalEntity,
): WhisperStoryDescriptor? {
    if (entity.sealedDescriptor.isBlank()) return null
    val plain = openStaticEnvelope(entity.sealedDescriptor, entity.ownerId) ?: return null
    return WhisperStoryDescriptor.decode(plain)
}

/**
 * Downloads and decrypts a story image. Mapped failures: locked (descriptor
 * unopenable — e.g. the poster rotated keys after I cached it), corrupt
 * (host returned garbage), offline (host failure). Expiry is judged locally
 * on the cached row before this is called; the server judges it for RPCs.
 */
suspend fun WhisperRepository.downloadDailyUpImage(storyId: String): Result<WhisperStoryImage> = runCatching {
    requireDailyUpsEnabled()
    storyIo(WhisperDailyUpsConfig.IMAGE_TIMEOUT_MS) {
        val row = storyLocalDao.byId(storyId) ?: throw IllegalStateException("no such story")
        // Local expiry is authoritative for the UI: never spend a download +
        // decrypt on a row whose 24h window already closed (the sweep may not
        // have pruned it yet on this device).
        if (row.expiresAtMs <= System.currentTimeMillis()) {
            throw IllegalStateException("no such story")
        }
        val desc = storyDescriptor(row)
            ?: throw IllegalStateException(if (row.sealedDescriptor.isBlank()) "no such story" else "locked story")
        // The sealed descriptor carries its own expiry; reject an expired or
        // malformed key before touching the host.
        if (desc.expiresAtMs in 1..System.currentTimeMillis()) {
            throw IllegalStateException("no such story")
        }
        val key = runCatching { Base64.getDecoder().decode(desc.imageKeyB64) }.getOrNull()
        require(key != null && key.size == 32) { "corrupt story image" }
        val hosted = encryptedImageHost.download(desc.hostUrl).getOrThrow()
        // The viewer collects on Main: unwrap + AES-GCM (several megabytes)
        // belongs off the UI thread, like the avatar loader already does.
        withContext(Dispatchers.Default) {
            var sealed = WhisperImageCipherTransport.decode(hosted)
                ?: throw IllegalStateException("corrupt story image")
            // Backwards compatibility for any story uploaded with double-transport encoding:
            // if the unwrapped payload is another valid transport PNG, peel the second layer.
            val inner = WhisperImageCipherTransport.decode(sealed)
            if (inner != null) {
                sealed = inner
            }
            val plain = openGroupPictureBytes(sealed, key)
                ?: throw IllegalStateException("corrupt story image")
            WhisperStoryImage(plain)
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// View receipts + reactions
// ────────────────────────────────────────────────────────────────────────────

/**
 * Marks a story viewed. Idempotent on the server; a view row is written ONLY
 * when the poster enabled receipts (the RPC decides — the client never
 * makes that choice).
 */
suspend fun WhisperRepository.markDailyUpViewed(storyId: String): Result<Unit> = runCatching {
    requireDailyUpsEnabled()
    requireStoryMe()
    storyIo(WhisperDailyUpsConfig.SYNC_TIMEOUT_MS) {
        db.rpc(
            "whisper_story_view",
            buildJsonObject {
                put("p_story_id", storyId)
                put("p_client_version_code", BuildConfig.VERSION_CODE)
            },
        )
    }
}

/** Toggles a single emoji reaction (server enforces the one-per-viewer PK). */
suspend fun WhisperRepository.toggleDailyUpReaction(
    storyId: String,
    emoji: String,
    on: Boolean,
): Result<Unit> = runCatching {
    requireDailyUpsEnabled()
    requireStoryMe()
    require(emoji in WhisperDailyUpsConfig.REACTION_EMOJIS) { "unknown reaction emoji" }
    storyIo(WhisperDailyUpsConfig.SYNC_TIMEOUT_MS) {
        db.rpc(
            "whisper_story_react",
            buildJsonObject {
                put("p_story_id", storyId)
                put("p_emoji", emoji)
                put("p_on", on)
                put("p_client_version_code", BuildConfig.VERSION_CODE)
            },
        )
    }
}

/**
 * MY current reaction per story (RLS: authors read their own row). The
 * viewer uses this to render the "already reacted" state without exposing
 * anyone else's rows.
 */
suspend fun WhisperRepository.fetchMyDailyUpReactions(
    storyIds: List<String>,
): Result<Map<String, String>> = runCatching {
    requireDailyUpsEnabled()
    val me = requireStoryMe()
    val ids = boundedStoryIds(storyIds)
    if (ids.isEmpty()) return@runCatching emptyMap()
    storyIo(WhisperDailyUpsConfig.SYNC_TIMEOUT_MS) {
        db.from("whisper_story_reactions").select {
            filter { isIn("story_id", ids); eq("user_id", me) }
        }.decodeList<StoryReactionRow>().associate { it.storyId to it.emoji }
    }
}

/**
 * Fetches who viewed / reacted to MY stories. Passing someone else's story
 * id simply returns nothing (RLS hides the rows — never an error).
 */
suspend fun WhisperRepository.fetchDailyUpReceipts(
    storyIds: List<String>,
): Result<List<WhisperStoryReceiptSnapshot>> = runCatching {
    requireDailyUpsEnabled()
    val me = requireStoryMe()
    val ids = boundedStoryIds(storyIds)
    if (ids.isEmpty()) return@runCatching emptyList()
    storyIo(WhisperDailyUpsConfig.SYNC_TIMEOUT_MS) {
        val views = db.from("whisper_story_views").select {
            filter { isIn("story_id", ids) }
        }.decodeList<StoryViewRow>()
        val reactions = db.from("whisper_story_reactions").select {
            filter { isIn("story_id", ids) }
        }.decodeList<StoryReactionRow>()
        val viewsByStory = views.groupBy { it.storyId }
        val reactionsByStory = reactions.groupBy { it.storyId }
        ids.map { id ->
            WhisperStoryReceiptSnapshot(
                storyId = id,
                viewerIds = viewsByStory[id].orEmpty().map { it.viewerId },
                reactions = reactionsByStory[id].orEmpty().associate { it.userId to it.emoji },
            )
        }
    }
}

/**
 * Dedupes + caps caller-supplied story ids to one server page. The UI can
 * hand over an entire combined list; an uncapped `in.(...)` filter would blow
 * past the URL/row budget once a user follows many posters.
 */
private fun boundedStoryIds(storyIds: List<String>): List<String> =
    storyIds.asSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .take(WhisperDailyUpsConfig.SYNC_PAGE)
        .toList()

/** Stories I posted so far TODAY (server quota: 5 per UTC day). */
suspend fun WhisperRepository.dailyUpsPostedToday(): Int =
    dailyUpsPostedTodayOrNull() ?: 0

/**
 * Quota fallback rule shared by the hub and the composer: a failed read
 * (null) keeps the last known count instead of advertising a fresh day.
 */
internal fun quotaAfterRead(previous: Int, fresh: Int?): Int = fresh ?: previous

/**
 * Quota read that keeps "unknown" apart from "none spent".
 *
 * A failed read (offline, timeout, signed out) used to come back as 0, so a
 * transient error overwrote a correct 4/5 meter with 5/5 — the composer then
 * let the user pick, crop and upload a photo the server rejects for quota.
 * Callers pass null through unchanged and keep their last known value.
 */
suspend fun WhisperRepository.dailyUpsPostedTodayOrNull(): Int? {
    if (!WhisperDailyUpsConfig.ENABLED) return 0
    val me = myId
    if (me.isBlank()) return null
    // Quota is advisory client-side; the server is the real ceiling.
    return runCatching {
        storyIo(WhisperDailyUpsConfig.SYNC_TIMEOUT_MS) {
            val today = LocalDate.now(ZoneOffset.UTC).toString()
            db.from("whisper_story_publish_quota").select {
                filter { eq("poster_id", me); eq("day", today) }
            }.decodeList<StoryQuotaRow>().sumOf { it.successfulCount }
        }
    }.getOrNull()?.coerceIn(0, WhisperDailyUpsConfig.DAILY_LIMIT)
}

// ────────────────────────────────────────────────────────────────────────────
// Delete (poster side; server owns the lifecycle)
// ────────────────────────────────────────────────────────────────────────────

/**
 * Deletes MY story end-to-end:
 *  1. `whisper_story_delete` → state='delete_pending' (RLS hides the story
 *     immediately; the day's quota stays spent — it is a per-day budget);
 *  2. drops the local own row (the UI stops listing it);
 *  3. best-effort host delete through the chat-picture whisper-image-delete
 *     edge (ownership = poster). A failure here only means the sweep does it.
 */
suspend fun WhisperRepository.deleteDailyUp(storyId: String): Result<Unit> = runCatching {
    requireDailyUpsEnabled()
    val me = requireStoryMe()
    // Read the self-sealed row BEFORE the server lifecycle moves on: the
    // delete below (and any later sync) removes it — after that the delete
    // capability is unreachable and only the sweep could still act.
    val ownCopy = storyIo(WhisperDailyUpsConfig.SYNC_TIMEOUT_MS) {
        storyLocalDao.byId(storyId)?.takeIf { it.ownerId == me && it.state == STORY_STATE_OWN }
    }
    storyIo(WhisperDailyUpsConfig.SYNC_TIMEOUT_MS) {
        db.rpc(
            "whisper_story_delete",
            buildJsonObject { put("p_story_id", storyId) },
        )
    }
    // Local row dies regardless: the server row is now delete_pending and any
    // later sync would prune it anyway.
    storyLocalDao.delete(storyId)
    runCatching { plaintextVault.forget(me, "own_story_desc:$storyId") }
    runCatching {
        val local = ownCopy ?: return@runCatching
        storyIo(WhisperDailyUpsConfig.IMAGE_TIMEOUT_MS) {
            val desc = storyDescriptor(local) ?: return@storyIo
            encryptedImageHost.delete(desc.hostUrl, desc.attachmentId)
        }
    }
    kickDailyUpSweep()
}

// ────────────────────────────────────────────────────────────────────────────
// Internals
// ────────────────────────────────────────────────────────────────────────────

internal const val STORY_STATE_ACTIVE = "active"
internal const val STORY_STATE_OWN = "own"

/** Authenticated id or a mapped throw; mirrors the groups file's requireMe(). */
private fun WhisperRepository.requireStoryMe(): String {
    val me = myId
    require(me.isNotBlank()) { "Sign in to share Daily Ups." }
    return me
}

private suspend fun <T> storyIo(timeoutMs: Long, block: suspend () -> T): T =
    withContext(Dispatchers.IO) {
        withTimeout(timeoutMs) { block() }
    }

/**
 * Seals a descriptor to MYSELF: ECDH against my own static key, one envelope
 * entry, in-band key set ([WhisperRepository.sealStaticEnvelope] cannot do
 * this — there is no self pin). A poster who cannot re-open their story is
 * useless, so a failure here fails the whole publish.
 */
private fun WhisperRepository.sealDescriptorToSelf(descriptor: WhisperStoryDescriptor): String? {
    val pub = crypto.getPublicKeyBase64() ?: return null
    val (ct, iv) = crypto.encryptMessage(
        plainText = descriptor.encode(),
        peerPublicKeyBase64 = pub,
        senderId = myId,
        receiverId = myId,
    ) ?: return null
    return WhisperEnvelope.encode(listOf(Triple(WhisperEnvelope.keyId(pub), iv, ct)), pub)
}

// Sweep ping throttle: publish + every hub open call [kickDailyUpSweep], and
// the edge function is attest-gated + billed per invocation. One ping per
// minute with a single in-flight call is plenty — the SQL watchdog/ImgBB
// expiry are the real backstops.
private const val SWEEP_MIN_INTERVAL_MS = 60_000L
private val sweepInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

@Volatile
private var lastSweepPingAtMs = 0L

/**
 * Fire-and-forget sweep ping (attest-gated edge). The SQL watchdog and
 * ImgBB expiration both degrade gracefully, so a failure here is invisible:
 * logged at info, never thrown, never awaited by callers.
 */
private fun WhisperRepository.kickDailyUpSweep() {
    val now = System.currentTimeMillis()
    if (now - lastSweepPingAtMs < SWEEP_MIN_INTERVAL_MS) return
    if (!sweepInFlight.compareAndSet(false, true)) return
    lastSweepPingAtMs = now
    appScope.launch {
        try {
            runCatching {
                edgeFunctions.execute(
                    EdgeFunctionClient.Request(
                        function = "whisper-story-sweep",
                        jsonBody = "{}",
                        authMode = EdgeFunctionClient.AuthMode.USER,
                    ),
                )
            }.onFailure { e ->
                android.util.Log.i("WhisperStories", "sweep ping skipped: ${e.message}")
            }
        } finally {
            sweepInFlight.set(false)
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// Error mapping (consumed by the story UI; mirrors mapGroupError)
// ────────────────────────────────────────────────────────────────────────────

fun mapDailyUpError(raw: String?): Int? {
    if (raw.isNullOrBlank()) return null
    val msg = raw.lowercase()
    return when {
        "quota exceeded" in msg ->
            R.string.st_Whisper_DailyUp_ErrQuota
        // Server: audience fell out of current friendships / block ledger.
        "story audience must be current friends" in msg || "not a member" in msg ->
            R.string.st_Whisper_DailyUp_ErrNotFriend
        "audience too large" in msg ->
            R.string.st_Whisper_DailyUp_ErrAudience
        "stale client version" in msg ->
            R.string.st_Whisper_DailyUp_ErrVersion
        "unknown reaction emoji" in msg || "story reactions are for the audience" in msg ->
            R.string.st_Whisper_DailyUp_ErrReaction
        "unsupported photo format" in msg ->
            R.string.st_Whisper_DailyUp_ErrUnsupported
        "photo too large" in msg ->
            R.string.st_Whisper_DailyUp_ErrTooBig
        "photo decoding failed" in msg ->
            R.string.st_Whisper_DailyUp_ErrDecode
        "photo metadata could not be stripped" in msg ->
            R.string.st_Whisper_DailyUp_ErrMetadata
        // Publish-side: NO selected friend could be sealed to. Distinct
        // copy from the viewer-side "locked" — nothing was uploaded and
        // the remedy is opening a chat (re-verify), not "opening" this up.
        "no reachable audience" in msg ->
            R.string.st_Whisper_DailyUp_ErrNoReachable
        "locked story" in msg ->
            R.string.st_Whisper_DailyUp_ErrLocked
        "corrupt story image" in msg ->
            R.string.st_Whisper_DailyUp_ErrCorrupt
        "no such story" in msg ->
            R.string.st_Whisper_DailyUp_ErrExpired
        // The host wraps its own rejection (e.g. the edge 429 daily cap). The
        // specific cap must outrank the generic host phrases below, which would
        // otherwise turn a non-retryable quota stop into "check your connection".
        "daily upload limit" in msg ->
            R.string.st_Whisper_Error_UploadLimit
        "picture upload failed" in msg ->
            R.string.st_Whisper_DailyUp_ErrUpload
        "encrypted image upload failed" in msg ->
            R.string.st_Whisper_DailyUp_ErrUpload
        "could not start your secure session" in msg ->
            R.string.st_Whisper_DailyUp_ErrUnreachable
        "sign in to share daily ups" in msg || "authenticated caller required" in msg ->
            R.string.st_Whisper_DailyUp_ErrAuth
        "timed out" in msg || "timeout" in msg ->
            R.string.st_Whisper_DailyUp_ErrSync
        else -> null
    }
}

/** Resolves a Daily Up error to display text (mapped string or the raw message). */
fun dailyUpErrorText(context: android.content.Context, e: Throwable?): String {
    val raw = e?.message
    val res = mapDailyUpError(raw)
    return if (res != null) context.getString(res) else raw
        ?: context.getString(R.string.st_Whisper_DailyUp_ErrSync)
}

/** Live Supabase Realtime events for Daily Ups (new friend ups, deletions, reactions). */
sealed interface DailyUpRealtimeEvent {
    data class NewStory(val storyId: String, val posterId: String) : DailyUpRealtimeEvent
    data class StoryRemoved(val storyId: String) : DailyUpRealtimeEvent
    data class Reaction(val storyId: String, val reactorId: String, val emoji: String) : DailyUpRealtimeEvent
}

/**
 * Subscribes to live Daily Up updates via Supabase Realtime for [userId].
 * Reconciles the local Room cache via [syncDailyUps] on story inserts/deletes
 * so story rings appear and disappear immediately without polling.
 */
fun WhisperRepository.subscribeToDailyUpEvents(userId: String): Flow<DailyUpRealtimeEvent> = callbackFlow {
    if (!WhisperDailyUpsConfig.ENABLED || userId.isBlank()) {
        close()
        return@callbackFlow
    }
    val channelName = "whisper_stories_$userId"
    runCatchingCE {
        realtime.subscriptions[channelName]?.let { realtime.removeChannel(it) }
    }
    val ch = realtime.channel(channelName)
    val recipientChanges = ch.postgresChangeFlow<PostgresAction>(schema = "public") {
        table = "whisper_story_recipients"
        filter("recipient_id", FilterOperator.EQ, userId)
    }
    val storyChanges = ch.postgresChangeFlow<PostgresAction>(schema = "public") {
        table = "whisper_stories"
    }
    val reactionChanges = ch.postgresChangeFlow<PostgresAction>(schema = "public") {
        table = "whisper_story_reactions"
    }

    val recipientJob = launch {
        recipientChanges.collect { action ->
            if (action is PostgresAction.Insert) {
                val storyId = runCatching {
                    action.record["story_id"]?.jsonPrimitive?.content.orEmpty()
                }.getOrDefault("")
                if (storyId.isNotBlank()) {
                    runCatchingCE { syncDailyUps() }
                    val local = runCatchingCE { storyLocalDao.byId(storyId) }.getOrNull()
                    val posterId = local?.ownerId.orEmpty()
                    if (posterId.isNotBlank() && posterId != userId) {
                        trySend(DailyUpRealtimeEvent.NewStory(storyId, posterId))
                    }
                }
            }
        }
    }

    val storyJob = launch {
        storyChanges.collect { action ->
            when (action) {
                is PostgresAction.Delete -> {
                    val storyId = runCatching {
                        action.oldRecord["id"]?.jsonPrimitive?.content.orEmpty()
                    }.getOrDefault("")
                    runCatchingCE { syncDailyUps() }
                    if (storyId.isNotBlank()) trySend(DailyUpRealtimeEvent.StoryRemoved(storyId))
                }
                is PostgresAction.Update -> {
                    val state = runCatching {
                        action.record["state"]?.jsonPrimitive?.content.orEmpty()
                    }.getOrDefault("")
                    if (state != "published") {
                        val storyId = runCatching {
                            action.record["id"]?.jsonPrimitive?.content.orEmpty()
                        }.getOrDefault("")
                        runCatchingCE { syncDailyUps() }
                        if (storyId.isNotBlank()) trySend(DailyUpRealtimeEvent.StoryRemoved(storyId))
                    }
                }
                else -> Unit
            }
        }
    }

    val reactionJob = launch {
        reactionChanges.collect { action ->
            val rec = when (action) {
                is PostgresAction.Insert -> action.record
                is PostgresAction.Update -> action.record
                else -> null
            } ?: return@collect
            val storyId = runCatching { rec["story_id"]?.jsonPrimitive?.content.orEmpty() }.getOrDefault("")
            val reactorId = runCatching { rec["user_id"]?.jsonPrimitive?.content.orEmpty() }.getOrDefault("")
            val emoji = runCatching { rec["emoji"]?.jsonPrimitive?.content.orEmpty() }.getOrDefault("")
            if (storyId.isNotBlank() && reactorId.isNotBlank() && reactorId != userId && emoji.isNotBlank()) {
                val local = runCatchingCE { storyLocalDao.byId(storyId) }.getOrNull()
                if (local?.state == STORY_STATE_OWN && local.ownerId == userId) {
                    trySend(DailyUpRealtimeEvent.Reaction(storyId, reactorId, emoji))
                }
            }
        }
    }

    ch.subscribe(blockUntilSubscribed = true)

    awaitClose {
        recipientJob.cancel()
        storyJob.cancel()
        reactionJob.cancel()
        appScope.launch { runCatchingCE { realtime.removeChannel(ch) } }
    }
}
