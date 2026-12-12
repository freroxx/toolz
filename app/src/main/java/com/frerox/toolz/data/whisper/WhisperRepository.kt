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

package com.frerox.toolz.data.whisper

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.broadcast.BroadcastPayload
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeOldRecord
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.storage
import io.github.jan.supabase.storage.upload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import com.frerox.toolz.R
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.di.ApplicationScope
import javax.inject.Inject
import javax.inject.Singleton
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

@Singleton
class WhisperRepository @Inject constructor(
    internal val supabase: SupabaseClient,
    // V3-FIX (task F): app context lets the image decode path honor the device pixel
    // budget (maxPixelsForDevice) — previously this class had no Context injection.
    // Phase-3 Daily Ups: widened private→internal — the story publish pipeline runs
    // the same pixel-budgeted preprocessor on this context.
    @dagger.hilt.android.qualifiers.ApplicationContext internal val appContext: android.content.Context,
    internal val crypto: WhisperCrypto,
    // DI seam: interface-typed so an env-switched implementation (staging/test
    // host) can be bound to EncryptedBlobHost via a Hilt @Binds module —
    // WhisperEncryptedImageHost remains the production impl.
    internal val encryptedImageHost: EncryptedBlobHost,
    // Daily Ups (Phase-3): attest-gated edge calls — the ONLY use today is the
    // opportunistic whisper-story-sweep ping that converges story cleanup.
    internal val edgeFunctions: EdgeFunctionClient,
    // Phase-2 groups parity slice: widened private→internal (same precedent)
    // for group delete-for-me tombstones + lazy group-image disk cache.
    internal val deletedStore: WhisperDeletedMessagesStore,
    // Phase-2 groups outbox legs: widened private→internal (same precedent as
    // crypto/encryptedImageHost above) so WhisperRepositoryGroups can enqueue +
    // schedule group fan-out retries without touching any 1:1 call site.
    internal val outgoingQueue: WhisperOutgoingQueue,
    internal val deliveryScheduler: WhisperDeliveryScheduler,
    private val messageDao: WhisperMessageDao,
    // Sent-history self-read: device-sealed copies of the user's OWN outgoing
    // plaintext. Without it, sent v3 ratchet frames render locked forever after a
    // process restart (see WhisperSelfReadStore's class doc).
    private val selfReadStore: WhisperSelfReadStore,
    // Incoming-history vault: Keystore-sealed plaintext of messages this device
    // already opened. Re-serves history after a session reset/sign-in cycle
    // instead of rendering a permanent lock. See WhisperPlaintextVault.
    internal val plaintextVault: WhisperPlaintextVault,
    // Cross-device history archive: only used here to drop a staged restore on
    // account deletion so no sealed plaintext outlives the account.
    private val historyArchive: WhisperHistoryArchive,
    // Daily Ups descriptors are opaque at rest but still account-scoped state: a
    // sign-out or account deletion must never leave them available to the next user.
    // Phase-3 Daily Ups parity slice: widened private→internal (same precedent as
    // crypto/encryptedImageHost above) so WhisperRepositoryStories owns its DAO legs.
    internal val storyLocalDao: WhisperStoryLocalDao,
    private val keyTrustStore: WhisperKeyTrustStore,
    private val accountStore: WhisperAccountStore,
    private val hiddenChatsStore: WhisperHiddenChatsStore,
    // internal so WhisperRepositoryGroups can drop a departed group's mute /
    // read watermark / notification override together with its cached rows.
    internal val mutePrefs: WhisperMutePreferences,
    // Daily Ups local seen set: cleared with the rest of the account's local data.
    private val storySeenStore: WhisperStorySeenStore,
    // Device-local Daily Ups audience preferences (close friends + receipts /
    // save-to-device defaults). Never uploaded; cleared with local data.
    internal val dailyUpsPrefs: WhisperDailyUpsPreferences,
    // Phase-2 groups local UI state (ships in v1.1.8, but must still be
    // wiped on account deletion so a following account never inherits it).
    // internal: the groups lane purges these per group on authoritative removal.
    internal val groupReadStore: WhisperGroupReadStore,
    internal val groupNotifPrefs: WhisperGroupNotifPrefs,
    // Rotate-bookkeeping + undo buffer: both survive sign-out by design, but
    // account deletion is a permanent identity change and must drop them.
    private val keyRotationStore: WhisperKeyRotationStore,
    private val undoBufferStore: WhisperUndoBufferStore,
    // Notification state (ids/dedupe/summary) is account-scoped in practice.
    private val notificationManager: WhisperNotificationManager,
    // H-1 FIX (reviewwhisper.md): channel teardown must run even though the flow's
    // ProducerScope is already cancelled when awaitClose fires — a plain `launch {}`
    // there never executes. This app-lifetime scope survives collection cancellation.
    @ApplicationScope internal val appScope: kotlinx.coroutines.CoroutineScope,
    // V3-FIX (task F): wired so clearAllLocalData also wipes the encrypted image disk
    // cache — sign-out must not leave another account's cached images readable.
    // Phase-2 groups parity slice: widened private→internal for lazy group images.
    internal val imageDiskCache: WhisperImageDiskCache,
    // V6 (planwhisper.md §3.2): Double Ratchet live transport — persistent session
    // state, X3DH factory and SPK private halves for responder bootstrap.
    private val sessionStore: com.frerox.toolz.data.whisper.session.WhisperSessionStore,
    internal val sessionFactory: WhisperSessionFactory,
    // internal (not private): WhisperRepositoryGroups' same-file extensions
    // (group event publish gate) need the publishedSignerCert() pre-insert
    // check — same access the internal crypto/sessionFactory get.
    internal val prekeyManager: WhisperPrekeyManager,
    // Phase-2 groups: local event-log cache DAO (provided by DatabaseModule).
    internal val groupDao: WhisperGroupDao,
    // V6-R7 AVATARS: encrypted-avatar resolver (memory+disk cache) for wipe hooks.
    internal val avatarLoader: com.frerox.toolz.data.whisper.WhisperAvatarLoader,
    // DEV-SPOOF: controlled local-only sandbox. When spoof_whisper is active
    // (master ON), every network entry point below aborts before touching
    // Supabase — sandbox threads are RAM fixtures in FakeWhisperSandbox.
    private val settingsRepository: com.frerox.toolz.data.settings.SettingsRepository,
    // Phase-2 groups self leg: sender-to-self frames for group history (the edge
    // refuses self-bundles, so the self leg rides a dedicated per-install
    // anchor — see [WhisperSelfLegCrypto]).
    private val selfLeg: WhisperSelfLegCrypto,
) {
    internal companion object {
        const val MAX_MESSAGE_CHARS = 8_192
        const val EVENT_DEDUPE_TTL_MS = 30_000L
        const val MAX_RECENT_EVENT_IDS = 1_024
        val SUPPORTED_IMAGE_TYPES = setOf("image/jpeg", "image/png", "image/webp")
        const val MIN_IMAGE_EXPIRY_SECONDS = 60L
        const val MAX_IMAGE_EXPIRY_SECONDS = 15_552_000L
        // V6-R7 avatars: fixed square size for ImgBB-hosted encrypted avatars.
        internal const val AVATAR_SIDE_PX = 256
        // V6-R3: bounded resubscribe attempts per channel per process.
        const val MAX_RESUBSCRIBE_ATTEMPTS = 6
        // V6-R6 (#3): cooldown so the watcher can never amplify a teardown war.
        const val RESUBSCRIBE_MIN_INTERVAL_MS = 2_500L
        // V6-R5 (#4): a typing-signal row younger than this means "typing".
        const val TYPING_SIGNAL_FRESH_MS = 8_000L
        // Reviewed-snapshot freshness for tap-time pinning (audit F-fix):
        // older snapshots fall back to the refetch path.
        const val SNAPSHOT_MAX_AGE_MS = 5 * 60_000L
    }
    internal val db get() = supabase.postgrest
    internal val store get() = supabase.storage
    internal val realtime get() = supabase.realtime
    val myId get() = supabase.auth.currentUserOrNull()?.id ?: ""

    /** Value safe for a uuid PostgREST filter, or null. Blank/non-UUID ids
     *  (e.g. [myId] before a session restores) must never reach the API:
     *  Postgres rejects "" for uuid (22P02) on every poll. */
    internal fun uuidOrNull(value: String): String? =
        value.takeIf { runCatching { java.util.UUID.fromString(it) }.isSuccess }
    internal val sessionStatus get() = supabase.auth.sessionStatus

    // V2-FIX (reviewwhisper.md) L-13: runCatching that never swallows coroutine
    // cancellation — plain runCatching around suspend calls converts a cancelled job
    // into Result.failure, so callers keep "working" a dead scope.
    internal inline fun <T> runCatchingCE(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    internal val profileCache = ConcurrentHashMap<String, WhisperProfile>()
    internal val profileCacheTs = ConcurrentHashMap<String, Long>()
    internal val PROFILE_CACHE_TTL_MS = 5 * 60 * 1000L

    /** Cached only when fresh enough — a permanent cache made profile edits ghost until process death. */
    internal fun cachedProfile(userId: String): WhisperProfile? {
        val ts = profileCacheTs[userId] ?: return null
        if (System.currentTimeMillis() - ts > PROFILE_CACHE_TTL_MS) return null
        return profileCache[userId]
    }

    internal fun cacheProfile(userId: String, profile: WhisperProfile) {
        profileCache[userId] = profile
        profileCacheTs[userId] = System.currentTimeMillis()
    }

    // In-memory partner public keys for offline decryption of cached ciphertext.
    // Only ever populated from authenticated profile reads; the persisted fallback
    // (keyTrustStore) holds the key the user last accepted, so a changed key can
    // never silently decrypt old or new material.
    private val peerKeys = MutableStateFlow<Map<String, String>>(emptyMap())

    // Pairs (userId|publicKey) already surfaced through receiveKeyChanged, so a changed
    // key is signalled only once per change instead of on every profile read.
    private val receiveKeyNotified = Collections.synchronizedSet(mutableSetOf<String>())
    private val _receiveKeyChanged = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Emits a partner userId when their fresh server key differs from the accepted trusted key. */
    val receiveKeyChanged: Flow<String> = _receiveKeyChanged

    internal fun cachePeerKey(userId: String, publicKey: String?) {
        if (!publicKey.isNullOrBlank()) {
            peerKeys.update { it + (userId to publicKey) }
            // Signal a possible key change (MITM / reinstall) once per (user, key) pair so
            // the chat screen can prompt a safety-number review without spamming.
            val trusted = keyTrustStore.knownKey(userId)
            if (trusted != null && trusted != publicKey && receiveKeyNotified.add("$userId|$publicKey")) {
                _receiveKeyChanged.tryEmit(userId)
            }
        }
    }

    // Users this account has blocked, kept in memory for flow-level filtering of cached history.
    internal val blockedIds = MutableStateFlow<Set<String>>(emptySet())

    // Audit H6/B-1: groups whose sealed log-head diverged from our verified
    // head (fork detection). Surfaced via the degraded banner in group chat.
    internal val _groupHeadDivergentIds = MutableStateFlow<Set<String>>(emptySet())
    val groupHeadDivergentIds: kotlinx.coroutines.flow.StateFlow<Set<String>> =
        _groupHeadDivergentIds.asStateFlow()

    /** Trusted key first (TOFU): the in-memory fresh server key is only a first-contact fallback. */
    private fun peerKeyFor(userId: String): String? =
        keyTrustStore.knownKey(userId) ?: peerKeys.value[userId]

    // ===================== V5 SELF-HEALING ENVELOPES =====================
    // Root cause eliminated: the v1 format encrypted to exactly ONE recipient key, so
    // any drift between published and held keys produced permanently unreadable text
    // ("[Encrypted message]"). v5 wraps every message/image/typing event in a
    // kid-tagged multi-key envelope: the sender encrypts to EVERY recipient key it
    // knows about (TOFU-pinned + fresher server-published), and whichever copy matches
    // a key the recipient actually controls opens the message. Key drift degrades to a
    // few minutes of dual-ciphertext instead of permanent loss.

    private val IV_ENVELOPE = "env2"

    // V6 (planwhisper.md §3.2): sentinel for v3 Double Ratchet rows in content_iv.
    private val IV_V3 = com.frerox.toolz.data.whisper.session.WhisperV3Codec.IV_MARK

    // PHASE 1 (roadmap §1.2): protocol version negotiation scaffold.
    // V6: raised to 3 while the ratchet flag is on; envelope-only fleets keep v2.
    private val OUR_PROTOCOL_VERSION: Int
        get() = if (WhisperProtocolConfig.ratchetEnabled)
            WhisperProtocolConfig.RATCHET_PROTOCOL_VERSION
        else WhisperProtocolConfig.LIVE_PROTOCOL_VERSION
    // Session-scoped by design for now; persists with the session store in Phase 3.
    private val peerProtocolFloors = java.util.concurrent.ConcurrentHashMap<String, Int>()

    // P4a: pure decision core lives in [WireProtocol]; these members only adapt it to
    // instance state (maps / session lookups / config). Behavior identical.
    private suspend fun recordPeerProtocolFloor(userId: String, theirVersion: Int) {
        if (theirVersion <= 0) return
        peerProtocolFloors[userId] = WireProtocol.mergePeerFloor(peerProtocolFloors[userId], theirVersion)
        // Audit A-5: v3 proof persists (proven-version, install-wide). v2 is
        // NEVER recorded here (FIX-1 deadlock) — envelope-only proof has its
        // own gated path in decryptRealtimeMessage.
        if (theirVersion >= WhisperProtocolConfig.RATCHET_PROTOCOL_VERSION) {
            val (merged, ts) = WireProtocol.mergeProven(
                keyTrustStore.provenVersion(userId),
                keyTrustStore.provenTimestamp(userId),
                theirVersion, System.currentTimeMillis(),
            )
            runCatchingCE { keyTrustStore.recordProvenVersion(userId, merged, ts) }
        }
    }

    /**
     * Audit A-5: records a proven envelope-only (v2) peer. Callers gate this
     * on bundle proof that no v3-capable identity exists (pre-Phase-2
     * binding/SPK absence) — never on envelope receipt alone (FIX-1).
     */
    private suspend fun recordProvenEnvelopeOnly(userId: String) {
        val (merged, ts) = WireProtocol.mergeProven(
            keyTrustStore.provenVersion(userId),
            keyTrustStore.provenTimestamp(userId),
            2, System.currentTimeMillis(),
        )
        runCatchingCE { keyTrustStore.recordProvenVersion(userId, merged, ts) }
        ProtocolDiagnostics.increment("v3.provenEnvelopeOnly")
    }

    /** Version we must address `userId` with. Never above what this build can speak. */
    private fun negotiatedVersionFor(userId: String): Int =
        WireProtocol.negotiatedVersion(
            ourVersion = OUR_PROTOCOL_VERSION,
            ourMaxSpeakable = if (WhisperProtocolConfig.ratchetEnabled)
                WhisperProtocolConfig.RATCHET_PROTOCOL_VERSION
            else WhisperProtocolConfig.LIVE_PROTOCOL_VERSION,
            recordedPeerFloor = peerProtocolFloors[userId],
        )

    // ───────────────────────── V6 DOUBLE RATCHET (v3 wire) ─────────────────────────

    /**
     * P7b: retry suppression after a failed v3 establish (was a 60s protocol-wide
     * cooldown in the envelope-first era; now it only prevents hammering the bundle
     * endpoint — delivery itself always has the envelope fallback).
     */
    private val V3_ESTABLISH_RETRY_SUPPRESSION_MS = WireProtocol.DEFAULT_V3_RETRY_SUPPRESSION_MS
    /** Slack when dating rows vs session creation (device clock skew tolerance). */
    private val CLOCK_SKEW_SLACK_MS = 5 * 60_000L
    private val establishAttemptAtMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /**
     * Send rule (planwhisper.md §3.5): speak v3 only to peers that already hold an
     * established ratchet session here, or to unproven peers while the establish
     * cooldown is clear (fresh conversations bootstrap this way). Peers recorded at
     * floor 2 (envelope-only) are never re-attempted within the cooldown.
     */
    /**
     * P7b (user-approved): RATCHET-FIRST. Fresh contacts attempt X3DH + Double
     * Ratchet on the very first send; only a FAILED establish (or a peer proven to
     * be envelope-only) rides the V5 envelope ladder. The envelope fallback is and
     * remains unconditional, so no message can ever be blocked by session problems.
     */
    /** True when [id] is one of this install's own account ids (audit R10 scoping). */
    internal fun isLocalAccountId(id: String): Boolean =
        id.isNotBlank() && (id == myId || id in accountStore.localAccountIds())

    private suspend fun shouldUseV3(peerId: String): Boolean = WireProtocol.shouldUseV3(
        ratchetEnabled = WhisperProtocolConfig.ratchetEnabled,
        // Audit R9: disk-hydrating load, not RAM-only peek (cold-process sends
        // must see persisted sessions as live/proven).
        hasLiveSession = sessionStore.load(peerId) != null,
        // Audit A-5: persisted proven-version replaces the RAM-only floor
        // (which only ever recorded v3 anyway — the floor<3 branch was dead).
        provenVersion = keyTrustStore.provenVersion(peerId),
        provenAtMs = keyTrustStore.provenTimestamp(peerId),
        ratchetProtocolVersion = WhisperProtocolConfig.RATCHET_PROTOCOL_VERSION,
        lastEstablishAttemptAtMs = establishAttemptAtMs[peerId]
            ?: keyTrustStore.lastEstablishAttempt(peerId),
        nowMs = System.currentTimeMillis(),
        retrySuppressionMs = V3_ESTABLISH_RETRY_SUPPRESSION_MS,
    )

    /** Associated data binds every ratchet frame to its routing direction. */
    private fun adBytes(senderId: String, receiverId: String): ByteArray =
        "$senderId|$receiverId".toByteArray(Charsets.UTF_8)

    /**
     * Outgoing ratchet seal. Returns (v3-frame-json, "v3") or null on ANY failure.
     *
     * Phase-1A DOWNGRADE FAIL-CLOSED: null means "v3 unavailable" — the caller
     * decides whether an envelope fallback is allowed. Proven v3 peers
     * (sessionProven) must NEVER silently downgrade; only unproven peers may
     * fall back to envelopes.
     *
     * Phase-1A also removed handshake-insurance: [insuranceEnvelope] is accepted
     * for compat but IGNORED — new v3 frames never carry a v2 copy (a proven-FS
     * frame must not smuggle a static-ECDH fallback). Legacy inbound rows with
     * "env" still open via tryInsurance for backward compat.
     */
    // Phase-2 groups: extension domain (WhisperRepositoryGroups) seals one inner
    // frame per member through this unmodified 1:1 path — widened, not rewritten.
    internal suspend fun sealWithRatchet(
        senderId: String,
        receiverId: String,
        plaintext: String,
        // Phase-1A: new sends never carry insurance (param ignored, compat only).
        insuranceEnvelope: String? = null,
    ): Pair<String, String>? = try {
        // Audit R7: the C1 pin-block marker gates every transport here
        // (1:1 + group fan-out), not just the sendMessage preflight.
        if (keyTrustStore.pinBlocked(receiverId) != null) {
            ProtocolDiagnostics.increment("v3.sealBlockedPin")
            return null
        }
        sessionStore.mutexFor(receiverId).withLock {
            val live = if (sessionStore.sessionDesyncDetected(receiverId)) {
                // openV3Frame proved the peer is actively using a different session
                // (same-install account switch, stale/mis-swept state, or one side
                // lost its file). Start a NEWER session here: this very frame carries
                // its handshake and the peer's acceptSameInstall rule takes it,
                // converging both sides instead of both talking past each other.
                establishOutboundLocked(receiverId)?.also {
                    sessionStore.clearSessionDesync(receiverId)
                    ProtocolDiagnostics.increment("v3.desyncReset")
                    ProtocolDiagnostics.log("v3: peer desync — started fresh session ${it.sessionId}")
                } ?: sessionStore.load(receiverId)
            } else {
                sessionStore.load(receiverId) ?: establishOutboundLocked(receiverId)
            }
            val ratchet = live?.ratchet ?: return@withLock null
            val sealed = ratchet.encrypt(plaintext.toByteArray(Charsets.UTF_8), adBytes(senderId, receiverId))
            // Keep attaching the handshake header until the peer proves they
            // hold this session (sessionProven = true). openV3Frame handles
            // same-session replays idempotently, so attaching x3dh until proven
            // prevents permanent deadlocks if an initial 1:1 send or partial
            // group fan-out fails before reaching the server.
            val x3dh = if (!live.sessionProven) live.pendingHeader else null
            if (live.sessionProven) live.pendingHeader = null
            live.dirty = true
            sessionStore.save(receiverId, live)
            ProtocolDiagnostics.increment("v3.sealed")
            com.frerox.toolz.data.whisper.session.WhisperV3Codec.encode(
                live.sessionId, sealed.header, sealed.ciphertextPacked, x3dh,
            ) to IV_V3
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        ProtocolDiagnostics.increment("v3.sealFail")
        android.util.Log.w("WhisperRepo", "v3 seal failed — fail-closed: no silent downgrade here" + ": ${e.javaClass.simpleName}")
        null
    }

    // ── Self-addressed group frames (groups self leg) ─────────────────────────
    // The sender is always a fan-out target: their own leg comes back to THIS
    // device and is what renders their own history from the server rows. The
    // 1:1 ratchet path cannot serve it (the edge refuses self-bundles), so the
    // self leg rides the dedicated per-install anchor in [WhisperSelfLegCrypto]
    // — a degenerate one-frame session, re-readable deterministically forever,
    // keyed to this install's Keystore like every other private half.
    // Callers must treat null like a failed peer leg; there is no envelope
    // fallback for group rows (fail-closed fan-out).

    /** Seals a group frame to MYSELF. Returns (v3-frame-json, "v3") like [sealWithRatchet]. */
    internal suspend fun sealGroupSelfFrame(
        meId: String,
        plaintext: String,
    ): Pair<String, String>? {
        val out = selfLeg.seal(plaintext.toByteArray(Charsets.UTF_8), meId, adBytes(meId, meId))
        if (out == null) {
            ProtocolDiagnostics.increment("v3.selfSealFail")
            android.util.Log.w("WhisperRepo", "self-leg seal failed — group frame fan-out fails closed")
            return null
        }
        ProtocolDiagnostics.increment("v3.selfSealed")
        return out.first to IV_V3
    }

    /** Opens a self-addressed group frame (only sensible for senderId == meId). */
    internal fun openGroupSelfFrame(meId: String, rawContent: String): String? {
        val opened = selfLeg.open(rawContent, meId, adBytes(meId, meId))
        if (opened == null) {
            ProtocolDiagnostics.increment("v3.selfLocked")
            return null
        }
        ProtocolDiagnostics.increment("v3.selfOpened")
        return opened.decodeToString()
    }

    /** Phase-1A: true once a frame from THIS session opened via the pure ratchet path. */
    fun isPeerSessionProven(peerId: String): Boolean =
        sessionStore.peek(peerId)?.sessionProven == true

    /** Disk-hydrating variant for suspend send paths (audit R9 cold-process). */
    private suspend fun isPeerSessionProvenLoaded(peerId: String): Boolean =
        sessionStore.load(peerId)?.sessionProven == true

    /** Phase-1A per-message FS badge helper (v + sessionProven exposed for UI). */
    fun messageFsProtected(msg: WhisperMessage): Boolean =
        msg.fsProtected && (msg.contentIv == IV_V3 || isPeerSessionProven(if (msg.senderId == myId) msg.receiverId else msg.senderId))

    /**
     * X3DH initiate → Double Ratchet initiator state, persisted with its pending
     * handshake header. Caller MUST hold [sessionStore.mutexFor]. Null on any failure.
     *
     * Residual-downgrade bookkeeping: every failure path records one consecutive
     * failure in the session store; success resets the count. At 3 consecutive
     * failures the send path blocks the insecure envelope fallback (retry later).
     */
    private suspend fun establishOutboundLocked(peerId: String): com.frerox.toolz.data.whisper.session.WhisperSessionStore.Live? {
        val attemptAt = System.currentTimeMillis()
        establishAttemptAtMs[peerId] = attemptAt
        // Audit A-5: persist attempt + failure state across process death.
        runCatchingCE { keyTrustStore.recordEstablishAttempt(peerId, attemptAt) }
        val initiated = sessionFactory.initiateSession(peerId).fold(
            onSuccess = { it },
            onFailure = { cause ->
                ProtocolDiagnostics.increment("v3.establishFail")
                sessionStore.recordEstablishFailure(peerId)
                runCatchingCE { keyTrustStore.recordEstablishFailure(peerId) }
                // C1: pin mismatch is a key-change event, not a transport
                // failure — surface it like ECDH CHANGED (deduped emission)
                // so the banner + send block engage. The factory already
                // recorded the blocked marker.
                if (cause is WhisperSessionFactory.PeerIdentityChangedException) {
                    ProtocolDiagnostics.increment("x3dh.pinMismatchSend")
                    if (receiveKeyNotified.add("$peerId|x3dh-pin")) {
                        _receiveKeyChanged.tryEmit(peerId)
                    }
                }
                return null
            },
        )
        val skWrapped = crypto.wrapWithKeystoreAes(initiated.sessionKey) ?: run {
            ProtocolDiagnostics.increment("v3.establishFail")
            sessionStore.recordEstablishFailure(peerId)
                runCatchingCE { keyTrustStore.recordEstablishFailure(peerId) }
            return null
        }
        val ratchet = runCatching {
            com.frerox.toolz.data.whisper.session.WhisperRatchet.initiator(
                initiated.sessionKey, initiated.remoteRatchetPubB64,
            )
        }.getOrNull() ?: run {
            ProtocolDiagnostics.increment("v3.establishFail")
            sessionStore.recordEstablishFailure(peerId)
                runCatchingCE { keyTrustStore.recordEstablishFailure(peerId) }
            return null
        }
        val live = com.frerox.toolz.data.whisper.session.WhisperSessionStore.Live(
            sessionId = sessionFactory.sessionIdFor(initiated.sessionKey),
            x3dhKeyWrapped = skWrapped,
            peerIkB64 = initiated.remoteIdentityIkB64,
            // The initiator's own creation stamp; also carried in the header so a
            // same-install responder stores the SAME ordering value.
            createdAtMs = initiated.header.createdMs.takeIf { it > 0 }
                ?: System.currentTimeMillis(),
            pendingHeader = initiated.header,
            ratchet = ratchet,
        )
        sessionStore.save(peerId, live)
        // Audit R4: pins land only now — DH succeeded and the session is
        // persisted. A transient bad bundle / low-order failure above can
        // no longer poison identity pins.
        runCatchingCE {
            keyTrustStore.pinPeerIdentity(
                userId = peerId,
                ik = initiated.remoteIdentityIkB64,
                signer = initiated.remoteSignerX509B64,
                signerHistory = initiated.remoteSignerHistoryB64,
            )
        }
        sessionStore.recordEstablishSuccess(peerId)
        runCatchingCE { keyTrustStore.recordEstablishSuccess(peerId) }
        ProtocolDiagnostics.log("v3: established outbound session ${live.sessionId}")
        return live
    }

    /**
     * Ratchet-gap recovery: a `WhisperRatchetLostMessage` caused by a skipped-key
     * gap overflow (> MAX_SKIPPED) means this session can never catch up — start a
     * fresh handshake fire-and-forget (rate-limited to one attempt per 30s per
     * peer) instead of leaving the conversation permanently locked. The current
     * message still renders locked (honest placeholder); everything newer flows
     * once the peer's next frame bootstraps the new session. Emits [ratchetGapNotice]
     * so the UI can show "Missed too many messages - starting fresh session, ask
     * peer to resend".
     */
    private val lastGapHandshakeAtMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val _ratchetGapNotice = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Emits a peerId whenever a ratchet gap overflow starts a fresh handshake. */
    val ratchetGapNotice: Flow<String> = _ratchetGapNotice

    internal fun handleRatchetGap(peerId: String) {
        val now = System.currentTimeMillis()
        if (!WireProtocol.shouldRefreshOnGap(lastGapHandshakeAtMs[peerId], now)) return
        lastGapHandshakeAtMs[peerId] = now
        ProtocolDiagnostics.increment("ratchet.gapHandshake")
        ProtocolDiagnostics.log("ratchet.gap: Missed too many messages - starting fresh session, ask peer to resend")
        _ratchetGapNotice.tryEmit(peerId)
        appScope.launch {
            runCatching {
                sessionStore.mutexFor(peerId).withLock {
                    if (establishOutboundLocked(peerId) != null) {
                        sessionStore.clearSessionDesync(peerId)
                    }
                }
            }
        }
    }

    /**
     * V5.2 OUT-OF-THE-BOX guarantee: whenever this device detects that incoming mail
     * was sealed to a key it does not hold, it republishes its CURRENT public key
     * immediately. The sender's very next message then opens cleanly — no rotation,
     * no verification popups. Idempotent; no-ops when already in sync.
     */
    suspend fun republishLocalKeyIfStale(): Boolean {
        val currentId = myId
        if (currentId.isBlank()) {
            ProtocolDiagnostics.increment("heal.skip.noauth")
            return false
        }
        val localPub = crypto.getPublicKeyBase64() ?: run {
            ProtocolDiagnostics.increment("heal.skip.nokey")
            return false
        }
        val remote = runCatchingCE {
            db.from("profiles").select { filter { eq("id", currentId) } }
                .decodeSingleOrNull<WhisperProfile>()
        }.getOrNull()
        if (remote == null) {
            ProtocolDiagnostics.increment("heal.skip.selectFailed")
            ProtocolDiagnostics.log("heal: select own profile failed (network/RLS)")
            return false
        }
        val serverKey = remote.publicKey
        if (serverKey == localPub) {
            ProtocolDiagnostics.increment("heal.inSync")
            return false // already in sync
        }
        if (serverKey != null && crypto.hasStagedAliases()) {
            ProtocolDiagnostics.increment("heal.skip.stagedBlocked")
            return false // mid-rotation
        }
        val body = buildJsonObject {
            put("public_key", localPub)
            // Audit F4: heal publishes carry no ROTv2 cert by design — clear
            // stale rotation fields so they cannot attach to this key.
            put("rotation_cert", kotlinx.serialization.json.JsonNull)
            put("rotation_counter", kotlinx.serialization.json.JsonNull)
            put("rotation_ts", kotlinx.serialization.json.JsonNull)
            put("updated_at", java.time.Instant.now().toString())
        }
        val updateOk = runCatching { updateProfileRowWithFreshness(currentId, body) }.fold(
            onSuccess = { true },
            onFailure = {
                ProtocolDiagnostics.increment("heal.updateFailed")
                android.util.Log.e("WhisperRepo", "republish failed" + ": ${it.javaClass.simpleName}")
                ProtocolDiagnostics.log("heal: update failed: ${it.message}")
                false
            },
        )
        if (!updateOk) return false
        // Confirm the write landed — catches silent RLS/trigger drops.
        val confirm = runCatchingCE {
            db.from("profiles").select { filter { eq("id", currentId) } }
                .decodeSingleOrNull<WhisperProfile>()?.publicKey
        }.getOrNull()
        if (confirm == localPub) {
            ProtocolDiagnostics.increment("heal.confirmed")
            ProtocolDiagnostics.log("heal: confirmed server now matches device")
        } else {
            ProtocolDiagnostics.increment("heal.confirmFailed")
            ProtocolDiagnostics.log("heal: confirm mismatch after update server=${confirm?.let { WhisperEnvelope.keyId(it) } ?: "null"} local=${WhisperEnvelope.keyId(localPub)}")
            return false
        }
        profileCache.remove(currentId); profileCacheTs.remove(currentId)
        ProtocolDiagnostics.increment("key.republished")
        ProtocolDiagnostics.log("keyHeal: republished current key on stale detection")
        return true
    }

    // FIX-5: heartbeat-driven prekey resilience + self-verify (targets persistent publishFail).
    private var lastPrekeySelfVerifyAtMs: Long = 0L

    suspend fun runPrekeyHealthCheck() {
        val uid = myId
        if (uid.isBlank()) return
        val now = System.currentTimeMillis()
        val lastAttempt = prekeyManager.lastPublishAttemptAtMs
        val lastOk = prekeyManager.lastPublishOk
        // Retry if last publish failed, or never attempted, or stale >15min and pool likely low.
        val shouldRetryPublish = lastOk == false ||
            lastOk == null && lastAttempt == 0L ||
            (now - lastAttempt > 15 * 60 * 1000L && lastOk == true)
        if (shouldRetryPublish) {
            val res = prekeyManager.ensurePublished(uid)
            if (res.isFailure) {
                ProtocolDiagnostics.increment("prekeys.healthRetryFailed")
            } else {
                ProtocolDiagnostics.increment("prekeys.healthRetryOk")
            }
        }
        // Self-verify our own bundle (fetch + signature check) at most every 30min.
        if (now - lastPrekeySelfVerifyAtMs > 30 * 60 * 1000L) {
            lastPrekeySelfVerifyAtMs = now
            val selfOk = try {
                // Use suspend fetchAndVerifyBundle for our own id without consuming an OPK
                sessionFactory.fetchAndVerifyBundle(uid, consumeOpk = false).isSuccess
            } catch (_: Exception) { false }
            if (selfOk) {
                ProtocolDiagnostics.increment("prekeys.selfVerifyOk")
            } else {
                ProtocolDiagnostics.increment("prekeys.selfVerifyFail")
                ProtocolDiagnostics.log("prekeys: self-verify failed for own bundle")
            }
        }
    }

    /**
     * V5.1 RELIABILITY: profile updates that publish a NEW public key must also move
     * `updated_at`, otherwise every contact classifies the change as CHANGED instead
     * of ROTATED_AUTO and the manual verify dance returns. Some hosted schemas gate
     * that column behind a trigger — so we attempt the bump and transparently retry
     * without it if PostgREST rejects the field.
     */
    internal suspend fun updateProfileRowWithFreshness(
        currentId: String,
        body: kotlinx.serialization.json.JsonObject,
    ) {
        runCatching {
            db.from("profiles").update(body) { filter { eq("id", currentId) } }
        }.getOrElse { failed ->
            val msg = failed.message.orEmpty()
            val restStatus = (failed as? io.github.jan.supabase.exceptions.RestException)?.statusCode
            val stampRejected = restStatus == 400 || msg.contains("updated_at", ignoreCase = true)
            val stripped = kotlinx.serialization.json.JsonObject(
                body.toMap() - "updated_at",
            )
            if (!stampRejected || stripped == body) throw failed
            android.util.Log.w("WhisperRepo", "updated_at bump rejected; retried without stamp")
            db.from("profiles").update(stripped) { filter { eq("id", currentId) } }
        }
    }

    private fun oldKeyPlaceholder(): String =
        WhisperTombstone.LOCKED_OLDER_KEY

    /**
     * Phase-1A FAIL-CLOSED recipient set: the pinned (TOFU) key plus in-memory
     * views, BEFORE cert filtering. First contact (no pin) returns whatever is
     * known (TOFU bootstrap); pinned peers are narrowed by
     * [filterKeysChainedToPinned] in [buildEnvelopeString].
     */
    private fun recipientKeyCandidates(userId: String): LinkedHashMap<String, String> {
        val candidates = LinkedHashMap<String, String>()
        peerKeys.value[userId]?.let { candidates[WhisperEnvelope.keyId(it)] = it }
        peerKeyFor(userId)?.let { candidates.putIfAbsent(WhisperEnvelope.keyId(it), it) }
        return LinkedHashMap(candidates.entries.take(3).associateBy({ it.key }) { it.value })
    }

    /**
     * Phase-1A fail-closed chain filter. Only the pinned key — or a candidate
     * chaining to it via a valid rotation cert — may receive ciphertext.
     * Rotation certs are looked up per-candidate via [rotationCertFor]
     * (the peer's published profile record).
     */
    internal fun filterKeysChainedToPinned(
        pinnedKeyB64: String?,
        candidates: Map<String, String>,
        records: Map<String, WireProtocol.RotationCertRecord?> = emptyMap(),
        pinnedSignerB64: String? = null,
        lastCounter: Long = 0L,
        signerCandidates: List<String> = emptyList(),
    ): Map<String, String> = WireProtocol.filterKeysChainedToPinned(
        pinnedKeyB64, candidates, records, pinnedSignerB64, lastCounter,
        signerCandidates = signerCandidates,
    )

    /**
     * Signer candidates for ROTv2 verification (audit R2/R6): the pinned
     * current signer, then every pinned historical signer. A cert signed by
     * ANY of them chains — signer rotation alone does not break ECDH
     * continuity while the IK pin still anchors identity.
     */
    private fun rotationSignerCandidates(userId: String): List<String> =
        (listOfNotNull(keyTrustStore.pinnedSigner(userId)) +
            keyTrustStore.pinnedSignerHistory(userId)).distinct()

    /** True when [record] chains [newKey] to [prevKey] under a pinned signer. */
    private fun chainedRotation(
        userId: String,
        prevKeyB64: String,
        newKeyB64: String,
        record: WireProtocol.RotationCertRecord?,
    ): Boolean =
        record != null && verifyingSigner(userId, prevKeyB64, newKeyB64, record) != null

    /** The pinned signer (current or historical) verifying this cert, or null. */
    private fun verifyingSigner(
        userId: String,
        prevKeyB64: String,
        newKeyB64: String,
        record: WireProtocol.RotationCertRecord,
    ): String? = rotationSignerCandidates(userId).firstOrNull { signer ->
        WireProtocol.verifyRotationCert(
            prevKeyB64, newKeyB64, record.certB64,
            record.counter, record.tsMs, lastRotationCounterFor(userId),
            signer, maxAgeMs = WireProtocol.ECDH_ROTATION_MAX_AGE_MS,
            allowStalePast = true,
        )
    }

    /**
     * ROTv2 transport record for a candidate public key, from the peer's
     * published profile row (`rotation_cert` + `rotation_counter` +
     * `rotation_ts`). Fail-closed: any transport error or unusable record
     * reads as "no cert" (null), so the candidate is treated as unchained
     * (CHANGED) rather than trusted. Replaces the old cert-only lookup
     * that discarded counter/ts and made ROTv2 unverifiable (audit H2).
     */
    private suspend fun rotationCertRecordFor(
        candidatePubB64: String,
    ): WireProtocol.RotationCertRecord? =
        runCatchingCE { prekeyManager.fetchRotationStateForPublicKey(candidatePubB64) }
            .getOrNull()

    /**
     * FIX-4 helper (Phase-1A fail-closed): builds a V5 envelope for [content]
     * addressed to [receiverId], sealing ONLY to the pinned key or keys chaining
     * to it via a valid rotation cert. A server "fresh" key that does not chain
     * is DROPPED (never fan-out sealed) — callers must block the send and emit
     * the key-change warning instead.
     * Drops are counted so the next diagnostics export names whether the fresh key
     * was unusable (parse failure) vs. simply unchained.
     */
    private suspend fun buildEnvelopeString(
        content: String,
        receiverId: String,
        receiverPubKey: String?,
        senderId: String,
        // Audit M11: story descriptors must seal ONLY to the recipient's
        // current server key (or a cert-chained successor) — never to a
        // pinned key the peer has rotated away from (dead private half =
        // permanently unreadable leg that still publishes).
        currentServerKeyOnly: Boolean = false,
    ): String? {
        val raw = recipientKeyCandidates(receiverId).toMutableMap()
        receiverPubKey?.let { raw.putIfAbsent(WhisperEnvelope.keyId(it), it) }
        val pinned = keyTrustStore.knownKey(receiverId)
        // Explicit loop (not associateWith): record fetch is suspend.
        // The pinned key needs no cert — the chain filter keeps it
        // unconditionally — so skip its round trip on the send hot path.
        val records = LinkedHashMap<String, WireProtocol.RotationCertRecord?>(raw.size)
        for (pub in raw.values) {
            records[pub] = if (pub == pinned) null else rotationCertRecordFor(pub)
        }
        val candidates = filterKeysChainedToPinned(
            pinned, raw, records,
            pinnedSignerB64 = keyTrustStore.pinnedSigner(receiverId),
            lastCounter = lastRotationCounterFor(receiverId),
            signerCandidates = rotationSignerCandidates(receiverId),
        ).toMutableMap()
        if (currentServerKeyOnly && receiverPubKey != null && receiverPubKey != pinned) {
            // The pinned leg is dead weight: the peer destroyed that private
            // half at rotation. Seal only to the current/chained key.
            candidates.remove(WhisperEnvelope.keyId(pinned ?: ""))
        }
        val droppedUnchained = raw.size - candidates.size
        if (droppedUnchained > 0) {
            ProtocolDiagnostics.increment("send.unchainedKeyDropped")
            ProtocolDiagnostics.log(
                "send.unchainedDropped[$receiverId]: dropped $droppedUnchained/${raw.size} unchained kids=" +
                    (raw.keys - candidates.keys),
            )
            if (receiveKeyNotified.add("$receiverId|${receiverPubKey ?: "?"}")) {
                _receiveKeyChanged.tryEmit(receiverId)
            }
        }
        if (candidates.isEmpty()) return null
        var dropped = 0
        val entries = candidates.mapNotNull { (kid, pub) ->
            crypto.encryptMessage(content, pub, senderId, receiverId)?.let { Triple(kid, it.second, it.first) }
                ?: run { dropped++; null }
        }
        if (dropped > 0) {
            ProtocolDiagnostics.increment("send.encryptDropped")
            ProtocolDiagnostics.logThrottled(
                "sendEncryptDropped", "send.encryptDropped",
                event = "send encrypt dropped $dropped/${candidates.size} kids=${candidates.keys} own=${WhisperEnvelope.ownKid(crypto)}",
            )
        }
        if (entries.isEmpty()) return null
        return WhisperEnvelope.encode(entries, crypto.getPublicKeyBase64())
    }

    /**
     * Daily Ups (Phase-3): static-envelope sealing for story descriptors.
     *
     * Reuses the chat send path verbatim (pinned-key chain filter + rotation
     * certs) but as a STANDALONE expression: a story descriptor is sealed
     * exactly ONCE per recipient and never rides a Double Ratchet session, so
     * publishing cannot establish, advance or disturb any session state.
     * Null means "no trusted key for this recipient" — callers fail closed.
     */
    /**
     * Audit M11 preflight: true only when a story descriptor for [userId]
     * would seal to a READABLE key — the server's current key, chained to
     * the pin by a valid ROTv2 cert (verified against the pinned signer).
     * A pinned-but-rotated-away key (dead private half) must fail here,
     * before any upload, instead of publishing an unreadable leg.
     */
    internal suspend fun storyRecipientKeyFor(userId: String): String? {
        // Audit R7: stories honor the C1 pin-block marker like 1:1 sends.
        if (keyTrustStore.pinBlocked(userId) != null) return null
        val fresh = getProfile(userId, forceRefresh = true).getOrNull()?.publicKey
        val pinned = keyTrustStore.knownKey(userId)
        val record = if (!fresh.isNullOrBlank() && fresh != pinned) {
            rotationCertRecordFor(fresh)
        } else {
            null
        }
        val chained = record != null && pinned != null &&
            chainedRotation(userId, pinned, fresh!!, record)
        val recipient = WireProtocol.storyRecipientKey(pinned, fresh, chained)
        // Audit R1: chained rotation adopts atomically (key+counter), never
        // counter-only — otherwise the next classification replays-fails.
        if (chained && record != null && fresh != null && fresh != pinned) {
            runCatchingCE {
                keyTrustStore.rememberRotatedKey(userId, fresh, record.counter)
            }
            cachePeerKey(userId, fresh)
        }
        return recipient
    }

    internal suspend fun canSealStaticTo(userId: String): Boolean =
        storyRecipientKeyFor(userId) != null

    internal suspend fun sealStaticEnvelope(content: String, toUserId: String): String? {
        // Audit M11: always resolve the CURRENT server key and require a
        // readable recipient (see storyRecipientKeyFor). Null fails closed
        // and publishes nothing.
        val recipientKey = storyRecipientKeyFor(toUserId) ?: run {
            ProtocolDiagnostics.increment("story.sealDeadPin")
            val freshKid = getProfile(toUserId, forceRefresh = true).getOrNull()?.publicKey
                ?.let { WhisperEnvelope.keyId(it) } ?: "?"
            if (receiveKeyNotified.add("$toUserId|$freshKid")) _receiveKeyChanged.tryEmit(toUserId)
            return null
        }
        return buildEnvelopeString(
            content = content,
            receiverId = toUserId,
            receiverPubKey = recipientKey,
            currentServerKeyOnly = true,
            senderId = myId,
        )
    }

    /**
     * Daily Ups: opens a static envelope WITHOUT touching protocol state — no
     * ratchet sessions, no pin adoption, no self-heal, no memo cache. Trials,
     * most-likely-first: the envelope's in-band sender key (the poster sealed
     * with their current key and it always rides in ik), then the pinned key.
     * AEAD decides; a copy that opens under the wrong candidate is impossible
     * (GCM tags bind sender/receiver AAD semantics through encryptMessage).
     */
    internal fun openStaticEnvelope(content: String, fromUserId: String): String? {
        val entries = WhisperEnvelope.decode(content) ?: return null
        val candidates = buildList {
            add(WhisperEnvelope.inBandSenderKey(content))
            add(runCatching { keyTrustStore.knownKey(fromUserId) }.getOrNull())
        }.filterNotNull().distinct()
        if (candidates.isEmpty()) return null
        for ((_, ivB64, ctB64) in entries) {
            for (pub in candidates) {
                val plain = crypto.decryptMessage(
                    cipherText = ctB64,
                    ivBase64 = ivB64,
                    peerPublicKeyBase64 = pub,
                    senderId = fromUserId,
                    receiverId = myId,
                    messageCreatedAtEpochMs = Long.MAX_VALUE,
                )
                if (plain != null) return plain
            }
        }
        return null
    }

    /**
     * Phase-1A PROOF-GATED adoption: a fresh server/in-band key is pinned ONLY
     * when it equals the trusted pin already, or chains to it via a valid
     * ROTv2 rotation cert verified under the peer's pinned protocol signer
     * (90-day persisted window, monotonic counter). The in-band `ik` stays
     * decrypt-trial material only — NEVER adopted on trial success alone.
     * Verified (QR) peers never auto-adopt: any difference requires manual
     * re-verify. Without a cert this is a no-op that emits the warning.
     */
    private suspend fun adoptFreshKeyIfFresh(
        userId: String,
        freshPublicKey: String?,
        rotationRecord: WireProtocol.RotationCertRecord? = null,
    ) {
        if (freshPublicKey.isNullOrBlank()) return
        val trusted = peerKeyFor(userId)
        if (trusted == freshPublicKey) return
        if (trusted != null && keyTrustStore.isVerified(userId)) {
            ProtocolDiagnostics.log("keyAdopt: blocked (verified peer) for ${userId.take(6)}…")
            if (receiveKeyNotified.add("$userId|$freshPublicKey")) _receiveKeyChanged.tryEmit(userId)
            return
        }
        if (trusted == null) {
            // First contact TOFU only — no prior pin to protect.
            runCatchingCE {
                keyTrustStore.rememberKey(userId, freshPublicKey)
            }
            cachePeerKey(userId, freshPublicKey)
            ProtocolDiagnostics.increment("key.autoAdopted")
            ProtocolDiagnostics.log("keyAdopt: TOFU pinned fresh key for ${userId.take(6)}…")
            return
        }
        // ROTv2 only (v1 deleted): cert must verify under the signer's PIN
        // (pinned with this peer's ECDH pin at C1), counter monotonic, ts
        // within the persisted-cert window. Accepted counter+key persist
        // atomically so a crash cannot accept the key but replay the cert.
        val record = rotationRecord ?: rotationCertRecordFor(freshPublicKey)
        val chained = record != null &&
            chainedRotation(userId, trusted, freshPublicKey, record)
        if (chained && record != null) {
            runCatchingCE {
                keyTrustStore.rememberRotatedKey(userId, freshPublicKey, record.counter)
            }
            cachePeerKey(userId, freshPublicKey)
            ProtocolDiagnostics.increment("key.autoAdopted")
            ProtocolDiagnostics.log("keyAdopt: adopted cert-chained key for ${userId.take(6)}…")
            return
        }
        ProtocolDiagnostics.log("keyAdopt: skipped (no valid rotation cert) for ${userId.take(6)}…")
        if (receiveKeyNotified.add("$userId|$freshPublicKey")) _receiveKeyChanged.tryEmit(userId)
    }

    /** ROTv2 anti-replay: last accepted rotation counter for a peer (0 = none yet). */
    private fun lastRotationCounterFor(userId: String): Long =
        keyTrustStore.rotationCounter(userId)

    /**
     * Single decryption entry point for every stored form:
     *  - v3 ratchet frames (iv == "v3" sentinel) -> per-peer Double Ratchet;
     *  - legacy v1 rows (real per-row iv) -> memoized direct decrypt;
     *  - v5 envelopes (iv == sentinel) -> try each entry against the kids this device
     *    can open (its own current key, or the partner key used when I sent it).
     * Returns null when nothing opens the content (caller renders the locked marker).
     */
    private suspend fun decryptUnified(
        rawContent: String,
        ivMark: String?,
        partnerId: String,
        msgSenderId: String,
        msgReceiverId: String,
        createdAtEpochMs: Long,
        extraFreshPeerKey: String? = null,
    ): String? {
        // V6 (planwhisper.md §3.4): v3 Double Ratchet frames open first; the entire
        // legacy ladder below stays intact for peers without a session.
        if (ivMark == IV_V3 || com.frerox.toolz.data.whisper.session.WhisperV3Codec.isV3(rawContent)) {
            return openV3Frame(rawContent, partnerId, msgSenderId, msgReceiverId, createdAtEpochMs)
        }
        // V5.2 — THE decisive fix for the field-reported "[Encrypted with an older
        // key]" bug: candidate PEER keys are tried exhaustively per envelope entry.
        // The previous version selected the right ciphertext copy but then derived the
        // shared secret with the (possibly stale) pinned key only, discarding the very
        // fresh key the retry had just fetched.
        val isEnvelope = ivMark == IV_ENVELOPE || WhisperEnvelope.isEnvelope(rawContent)

        if (!isEnvelope) {
            var result = peerKeyFor(partnerId)?.let {
                decryptMemoized(rawContent, ivMark, it, msgSenderId, msgReceiverId, createdAtEpochMs)
            }
            if (result == null && extraFreshPeerKey != null && extraFreshPeerKey != peerKeyFor(partnerId)) {
                result = decryptMemoized(rawContent, ivMark, extraFreshPeerKey, msgSenderId, msgReceiverId, createdAtEpochMs)
            }
            return maybeHealFromPlaintext(result, msgSenderId, partnerId, createdAtEpochMs)
        }

        val entries = WhisperEnvelope.decode(rawContent)
        if (entries == null) {
            ProtocolDiagnostics.increment("envelope.decodeFail")
            return null
        }

        // Every partner public key we might need to derive with, most-likely-first.
        // Phase-1A: the envelope's IN-BAND sender key joins the TRIAL set only —
        // it may open a row (availability) but is NEVER adopted into trust
        // (see adoptFreshKeyIfFresh / decryptRealtimeMessage proof gating).
        val peerCandidates = buildList {
            add(peerKeyFor(partnerId))
            add(extraFreshPeerKey)
            add(peerKeys.value[partnerId])
            add(WhisperEnvelope.inBandSenderKey(rawContent))
        }.filterNotNull().distinct()

        val myKid = WhisperEnvelope.ownKid(crypto)
        val sentByMe = msgSenderId == myId

        var ladderResult: String? = null
        loop@ for ((kid, ivB64, ctB64) in entries) {
            val peerPubs: List<String> = when {
                // Copy encrypted to MY key (incoming): derive with partner's key(s).
                !sentByMe -> peerCandidates
                // Copy encrypted to the PARTNER key named by kid (my sent rows):
                // use exactly that key — recover it from candidates by kid match.
                else -> peerCandidates.filter { WhisperEnvelope.keyId(it) == kid }
            }
            for (pub in peerPubs) {
                val plain = decryptMemoized(ctB64, ivB64, pub, msgSenderId, msgReceiverId, createdAtEpochMs)
                if (plain != null) { ladderResult = plain; break@loop }
            }
        }

        if (ladderResult == null) {
            ProtocolDiagnostics.increment("envelope.locked")
            // V6-R6: throttled — render loops re-decrypt whole history and this line
            // used to flood the 60-line ring buffer, crowding out keystate/rt.* lines.
            ProtocolDiagnostics.logThrottled(
                "envLocked", "envelope.locked",
                event = "envelope locked: entries=${entries.map { it.first }} peers=${peerCandidates.map { WhisperEnvelope.keyId(it) }} own=$myKid sentByMe=$sentByMe",
            )
            // V6-R6 (#2): convergence trigger — an incoming envelope sealed to a kid
            // that is NOT our current one means the partner used a stale copy of OUR
            // published key. Fire the republish immediately so the partner's NEXT send
            // (force-refreshing) converges without any manual rotate+verify step.
            // Deduped by the method's own server-compare.
            if (!sentByMe && entries.none { (kid, _, _) -> kid == myKid }) {
                ProtocolDiagnostics.increment("keyDrift.sealedToUnknownOwnKid")
                appScope.launch { runCatching { republishLocalKeyIfStale() } }
            }
        }
        return maybeHealFromPlaintext(ladderResult, msgSenderId, partnerId, createdAtEpochMs)
    }

    /**
     * V6-R2 self-heal gate (review fix): heal decisions need the OPENED plaintext,
     * because image attachments ride the SAME envelope shape as text — tearing down
     * on wire shape alone made every received image nuke an otherwise-healthy ratchet
     * session. Only a successfully opened TEXT payload from the partner proves their
     * current (non-v3) capability; locked rows and images must never heal.
     */
    private suspend fun maybeHealFromPlaintext(
        opened: String?,
        msgSenderId: String,
        partnerId: String,
        createdAtEpochMs: Long,
    ): String? {
        if (opened != null && msgSenderId != myId &&
            !opened.startsWith(WhisperImageAttachment.MESSAGE_PREFIX)
        ) {
            maybeTeardownStaleSession(partnerId, createdAtEpochMs)
        }
        return opened
    }

    /**
     * V6 (planwhisper.md §3.4): opens an incoming v3 Double Ratchet frame.
     *
     * Handshake handling — the `x3dh` key rides only on a session's FIRST frame:
     *  - no stored session, or acceptance gate passes (identity changed / lower-sid
     *    tie-break) → respondToHeader + responder ratchet bootstrap;
     *  - same-session replay → skipped (re-running X3DH would reset advanced chains);
     *  - rejected racing handshake → frame renders locked once; the deterministic
     *    tie-break guarantees both sides converge on ONE session.
     *
     * Legacy `env` insurance (pre-Phase-1A rows) is additionally gated by
     * [WhisperV3Codec.LEGACY_ENV_CUTOFF_MS]: rows created after 2026-12-01 never
     * open via `env` (rejected fail-closed). A gap-overflow lock
     * (`WhisperRatchetLostMessage` from a > MAX_SKIPPED gap) triggers
     * [handleRatchetGap] — a fresh handshake — instead of a permanent lock.
     */
    // Phase-2 groups: same widening — each fan-out frame opens here verbatim.
    internal suspend fun openV3Frame(
        rawContent: String,
        partnerId: String,
        msgSenderId: String,
        msgReceiverId: String,
        rowCreatedAtEpochMs: Long = Long.MAX_VALUE,
    ): String? {
        val codec = com.frerox.toolz.data.whisper.session.WhisperV3Codec
        val frame = codec.parse(rawContent) ?: run {
            ProtocolDiagnostics.increment("v3.parseFail")
            return null
        }
        // LEGACY insurance path (pre-Phase-1A): old v3 rows may carry a parallel
        // v2 "env" copy. New sends never produce it (see sealWithRatchet), but
        // inbound legacy frames still try it before rendering locked — unless the
        // row was created after LEGACY_ENV_CUTOFF_MS (2026-12-01), in which case
        // the insurance copy is rejected fail-closed (replay/misbehaving peer).
        suspend fun tryInsurance(): String? {
            if (!codec.insuranceAllowed(rowCreatedAtEpochMs)) {
                ProtocolDiagnostics.increment("v3.insuranceCutoff")
                ProtocolDiagnostics.log("v3: insurance rejected (row past env cutoff) for ${partnerId.take(6)}…")
                return null
            }
            @Suppress("DEPRECATION")
            val env = frame.insuranceEnvelope ?: return null
            val opened = decryptUnified(
                rawContent = env,
                ivMark = IV_ENVELOPE,
                partnerId = partnerId,
                msgSenderId = msgSenderId,
                msgReceiverId = msgReceiverId,
                createdAtEpochMs = System.currentTimeMillis(),
            )
            if (opened != null) {
                ProtocolDiagnostics.increment("v3.insuranceOpened")
                ProtocolDiagnostics.log("v3: opened via insurance fallback for ${partnerId.take(6)}…")
            } else {
                ProtocolDiagnostics.increment("v3.insuranceFailed")
            }
            return opened
        }
        return sessionStore.mutexFor(partnerId).withLock {
            // 1. Optional first-frame handshake.
            val wire = frame.x3dh
            if (wire != null) {
                val existing = sessionStore.load(partnerId)
                // SAME-INSTALL RULE (two accounts, one device): both accounts share
                // this install's *software X25519* identity, so the `peer identity
                // changed` reinstall signal can never fire between them. The check
                // must be [WhisperPrekeyManager.isOwnIdentityPublicKey] — the old
                // `crypto.isCurrentPublicKey` compares the hardware P-256 envelope
                // key and was therefore always false, leaving the bug unfixed.
                //
                // Accounts on one install are sequential (only one is signed in at
                // a time), so the session created LATER on this device is
                // authoritative and both sides converge on it (see
                // [acceptSameInstall]). This replaces the old unconditional accept,
                // which let each side adopt the other's session — A on S_B, B on
                // S_A — so each could read only its own outgoing messages.
                // Audit R10: same-install only for KNOWN LOCAL account ids —
                // an operator serving our own bundle under a victim id must
                // not pass as "self" and overwrite that victim's pin.
                val sameInstall = isLocalAccountId(partnerId) &&
                    prekeyManager.isOwnIdentityPublicKey(wire.ikPubB64)
                val replay = existing != null &&
                    existing.sessionId == frame.sessionId && existing.ratchet != null
                // C1 responder pin gate (audit C1): the X3DH IK is pinned per
                // peer on first handshake (initiator bundle or responder
                // header). A later header naming a different IK — the classic
                // server MITM re-handshake — is REJECTED here, before any
                // session is built (not even retained read-only). Replays of
                // an already-bootstrapped session and the same-install case
                // are exempt. The signer's pin fills in on the next bundle
                // fetch (headers carry no signer); IK-only gate here.
                if (!replay && !sameInstall) {
                    val pinnedIk = keyTrustStore.pinnedIk(partnerId)
                    // Audit R7 partial-pin: signer pinned but IK never learned —
                    // cross-check the header IK against a verified bundle
                    // (consumeOpk=false) before accepting/pinning anything.
                    // Bundle unavailable (offline) defers: accept without
                    // pinning, retry on the next frame.
                    if (pinnedIk == null && keyTrustStore.pinnedSigner(partnerId) != null) {
                        val bundle = sessionFactory
                            .fetchAndVerifyBundle(partnerId, consumeOpk = false)
                            .getOrNull()
                        if (bundle != null && bundle.identityIkB64 != wire.ikPubB64) {
                            ProtocolDiagnostics.increment("x3dh.pinMismatchPartial")
                            runCatchingCE {
                                val kid = com.frerox.toolz.crypto.SessionCrypto
                                    .sha256(java.util.Base64.getDecoder().decode(wire.ikPubB64))
                                    .joinToString("") { "%02x".format(it) }.take(12)
                                keyTrustStore.markPinBlocked(partnerId, kid)
                            }
                            if (receiveKeyNotified.add("$partnerId|x3dh-pin")) {
                                _receiveKeyChanged.tryEmit(partnerId)
                            }
                            tryInsurance()?.let {
                                return@withLock maybeHealFromPlaintext(it, msgSenderId, partnerId, System.currentTimeMillis())
                            }
                            return@withLock null
                        }
                    }
                    if (pinnedIk != null && pinnedIk != wire.ikPubB64) {
                        ProtocolDiagnostics.increment("x3dh.pinMismatch")
                        runCatchingCE {
                            val kid = com.frerox.toolz.crypto.SessionCrypto
                                .sha256(java.util.Base64.getDecoder().decode(wire.ikPubB64))
                                .joinToString("") { "%02x".format(it) }.take(12)
                            keyTrustStore.markPinBlocked(partnerId, kid)
                        }
                        if (receiveKeyNotified.add("$partnerId|x3dh-pin")) {
                            _receiveKeyChanged.tryEmit(partnerId)
                        }
                        tryInsurance()?.let {
                            return@withLock maybeHealFromPlaintext(it, msgSenderId, partnerId, System.currentTimeMillis())
                        }
                        return@withLock null
                    }
                }
                val accept = when {
                    // Idempotent redelivery of a handshake we already bootstrapped:
                    // re-running X3DH here would reset the advanced ratchet chains.
                    replay -> false
                    existing == null -> true
                    sameInstall -> existing.acceptSameInstall(frame.sessionId, wire.createdMs)
                    else -> existing.canAcceptHandshake(wire.ikPubB64, frame.sessionId, wire.createdMs)
                }
                // A frame still ACTIVE (row newer than our session) that is not on
                // our session proves the peer is using another session right now.
                // Flag it so the next outbound send starts a newer session the peer
                // will accept. Stale history rows (older than our session) never
                // trigger a reset, so re-rendering old history cannot churn sessions.
                fun markActiveDesync() {
                    val live = existing ?: return
                    // Only PEER frames prove peer session state. Our own undecryptable
                    // history (no self-read copy) must never trigger a reset.
                    if (msgSenderId == myId) return
                    if (rowCreatedAtEpochMs >= live.createdAtMs) {
                        sessionStore.markSessionDesync(partnerId)
                        ProtocolDiagnostics.increment("v3.desyncMarked")
                    }
                }
                // Build responder state for the incoming X3DH header. Null when the
                // SPK/OPK private halves are gone (rotation raced us).
                fun buildResponderLive(): com.frerox.toolz.data.whisper.session.WhisperSessionStore.Live? {
                    val hdr = codec.toFactoryHeader(wire)
                    if (!sessionFactory.respondToHeader(partnerId, hdr)) return null
                    val sk = sessionFactory.sessionKeyFor(partnerId) ?: return null
                    val spkPriv = prekeyManager.privateKeyForKid(hdr.spkKid) ?: return null
                    val skWrapped = crypto.wrapWithKeystoreAes(sk) ?: return null
                    // createdAtMs is the INITIATOR's session creation time (same
                    // clock for a same-install peer), not "accepted now" — that is
                    // what makes the newer-session-wins rule total.
                    return com.frerox.toolz.data.whisper.session.WhisperSessionStore.Live(
                        sessionId = frame.sessionId,
                        x3dhKeyWrapped = skWrapped,
                        peerIkB64 = wire.ikPubB64,
                        createdAtMs = wire.createdMs.takeIf { it > 0 }
                            ?: System.currentTimeMillis(),
                        pendingHeader = null,
                        ratchet = com.frerox.toolz.data.whisper.session.WhisperRatchet.responder(
                            sk, spkPriv,
                            java.util.Base64.getEncoder().encodeToString(
                                com.frerox.toolz.crypto.SessionCrypto.publicFromPrivate(spkPriv),
                            ),
                        ),
                    )
                }
                if (replay) {
                    ProtocolDiagnostics.increment("v3.handshakeReplay")
                    // Fall through: step 2 opens this frame on the advanced primary
                    // (the ratchet's `consumed` memory makes replays idempotent).
                } else if (!accept) {
                    ProtocolDiagnostics.increment("v3.handshakeRejected")
                    // Older same-install session, or a racing initiator that lost
                    // the cross-device tie-break. Our session stays authoritative,
                    // but the superseded one is retained READ-ONLY: the peer's
                    // frames already sent on it (the user's just-sent message)
                    // still open.
                    //
                    // Idempotent: history re-emissions replay this handshake row
                    // many times. Rebuilding the responder would REWIND and destroy
                    // the advanced superseded ratchet, so only derive it when we do
                    // not already hold that session read-only.
                    val alreadyRetained =
                        sessionStore.loadSecondary(partnerId, frame.sessionId) != null
                    val retained = alreadyRetained || buildResponderLive()?.also {
                        // Best-effort persist; altMemory already holds it, so a disk
                        // failure must not stop us opening this very frame below.
                        runCatching { sessionStore.saveSecondary(partnerId, it) }
                    } != null
                    if (retained) {
                        ProtocolDiagnostics.increment("v3.handshakeRetained")
                        // Fall through: step 2 decrypts THIS frame on the retained
                        // session — otherwise the message that carried the losing
                        // handshake could never be read on this device.
                    } else {
                        markActiveDesync()
                        tryInsurance()?.let { return@withLock maybeHealFromPlaintext(it, msgSenderId, partnerId, System.currentTimeMillis()) }
                        return@withLock null
                    }
                } else {
                    val accepted = buildResponderLive()
                    if (accepted == null) {
                        // SPK/OPK privates no longer held (rotation raced us).
                        ProtocolDiagnostics.increment("v3.respondFail")
                        markActiveDesync()
                        tryInsurance()?.let { return@withLock maybeHealFromPlaintext(it, msgSenderId, partnerId, System.currentTimeMillis()) }
                        return@withLock null
                    }
                    // save() demotes a displaced primary to a read-only
                    // secondary automatically, so old frames stay readable.
                    sessionStore.save(partnerId, accepted)
                    sessionStore.clearSessionDesync(partnerId)
                    // Audit R4: IK pinning deferred to after successful frame
                    // AEAD (step 3 below) — a garbage first frame must not
                    // poison the pin and lock out the genuine peer.
                    ProtocolDiagnostics.log("v3: accepted peer session ${frame.sessionId}")
                }
            }

            // 2. Locate ratchet state for THIS session id: the primary first, then
            //    a superseded decrypt-only session kept by a same-install convergence.
            val live = sessionStore.load(partnerId)
            val bySid = if (live?.sessionId == frame.sessionId) live
                else sessionStore.loadSecondary(partnerId, frame.sessionId)
            val ratchet = bySid?.ratchet
            if (bySid == null || ratchet == null) {
                ProtocolDiagnostics.increment("v3.noSession")
                // The peer is actively sending on a session we do not hold (a pure
                // frame, or a handshake we could not retain). Both same-install and
                // cross-device peers recover deterministically: the next outbound send
                // starts a newer session, which the peer accepts. Ignore stale history rows.
                if (live != null &&
                    msgSenderId != myId &&
                    rowCreatedAtEpochMs >= live.createdAtMs
                ) {
                    sessionStore.markSessionDesync(partnerId)
                    ProtocolDiagnostics.increment("v3.desyncMarked")
                }
                tryInsurance()?.let { return@withLock maybeHealFromPlaintext(it, msgSenderId, partnerId, System.currentTimeMillis()) }
                return@withLock null
            }

            // 3. Decrypt and persist the advanced state immediately — process death
            // between decrypt and save would otherwise replay-consume message keys.
            val plain = try {
                ratchet.decrypt(
                    com.frerox.toolz.data.whisper.session.WhisperRatchet.Header(frame.dhPub(), frame.pn, frame.n),
                    frame.ciphertextPacked(),
                    adBytes(msgSenderId, msgReceiverId),
                )
            } catch (e: com.frerox.toolz.data.whisper.session.WhisperRatchetLostMessage) {
                ProtocolDiagnostics.increment("v3.locked")
                android.util.Log.w("WhisperRepo", "v3 frame locked (${e.javaClass.simpleName})")
                // Gap overflow (> MAX_SKIPPED) can never catch up — start a fresh
                // handshake instead of leaving the conversation permanently locked.
                // Other losses (retired key, bad AEAD) keep the honest placeholder
                // and rely on server catch-up.
                if (WireProtocol.isGapLoss(e.message)) handleRatchetGap(partnerId)
                tryInsurance()?.let { return@withLock maybeHealFromPlaintext(it, msgSenderId, partnerId, System.currentTimeMillis()) }
                return@withLock null
            }
            recordPeerProtocolFloor(partnerId, WhisperProtocolConfig.RATCHET_PROTOCOL_VERSION)
            // Audit R4/R2: frame AEAD verified — now pin the header IK, and
            // fill the signer pin from a verified bundle when it was never
            // established (responder-only contacts had no signer anchor).
            if (wire != null) {
                runCatchingCE {
                    // Audit R5/R7: cross-check against a verified bundle FIRST
                    // when the signer pin is missing; never pin a header IK
                    // that a verified bundle contradicts (old-device session
                    // frames must not poison the pin after an Absent re-pin).
                    val bundle = if (keyTrustStore.pinnedSigner(partnerId) == null) {
                        (sessionFactory.fetchBundleOutcome(partnerId)
                            as? WhisperSessionFactory.BundleFetchOutcome.Verified)?.bundle
                    } else {
                        null
                    }
                    if (bundle != null) {
                        // Verified bundle CONTRADICTS header IK: pin nothing
                        // (audit R7) — bundle fill on next trust read wins.
                        if (bundle.identityIkB64 == wire.ikPubB64) {
                            val ownIkPin = prekeyManager.ownIdentityPublicKeyB64()
                            val ownSignerPin = crypto.protocolSigningPublicKeyBase64()
                            val bundleSameInstall = isLocalAccountId(partnerId) &&
                                ownIkPin != null && ownSignerPin != null &&
                                bundle.identityIkB64 == ownIkPin &&
                                bundle.signerX509B64 == ownSignerPin
                            val decision = WireProtocol.decidePeerPin(
                                keyTrustStore.pinnedIk(partnerId),
                                keyTrustStore.pinnedSigner(partnerId),
                                bundle.identityIkB64, bundle.signerX509B64,
                                isSameInstall = bundleSameInstall,
                                pinnedSignerHistory = keyTrustStore.pinnedSignerHistory(partnerId),
                            )
                            if (decision != WireProtocol.PinDecision.REJECT) {
                                keyTrustStore.pinPeerIdentity(
                                    userId = partnerId,
                                    ik = bundle.identityIkB64,
                                    signer = bundle.signerX509B64,
                                    signerHistory = bundle.signerCertsB64,
                                )
                            }
                        }
                    } else {
                        // No verified bundle (absent/transport): AEAD success
                        // itself proves the header IK for this sender.
                        keyTrustStore.pinPeerIdentity(partnerId, ik = wire.ikPubB64)
                    }
                }
            }
            bySid.sessionProven = true
            bySid.pendingHeader = null
            bySid.dirty = true
            if (bySid === live) sessionStore.save(partnerId, bySid)
            else runCatching { sessionStore.saveSecondary(partnerId, bySid) }
            ProtocolDiagnostics.increment("v3.opened")
            plain.decodeToString()
        }
    }

    /**
     * V6 self-heal (planwhisper.md §4.3): fresh non-v3 TEXT traffic from a peer we
     * hold a session with means THEY lost it (reinstall / lost handshake frame).
     * Drop ours so the next outbound re-initiates. Callers gate on opened plaintext
     * ([maybeHealFromPlaintext]) so images and locked rows never trigger this;
     * freshness is judged against the session's creation time with clock-skew slack
     * so cached history never tears down state either.
     */
    private suspend fun maybeTeardownStaleSession(peerId: String, rowEpochMs: Long) {
        val live = sessionStore.peek(peerId) ?: return
        // P4a: pure freshness gate — see [WireProtocol.shouldTeardownStaleSession].
        val stale = WireProtocol.shouldTeardownStaleSession(
            rowEpochMs = rowEpochMs,
            sessionCreatedAtMs = live.createdAtMs,
            nowMs = System.currentTimeMillis(),
            clockSkewSlackMs = CLOCK_SKEW_SLACK_MS,
        )
        if (!stale) return
        sessionStore.delete(peerId)
        establishAttemptAtMs.remove(peerId)
        ProtocolDiagnostics.increment("v3.peerReset")
        ProtocolDiagnostics.log("v3: non-v3 traffic from ${peerId.take(6)}… — dropping session for re-handshake")
    }


    /**
     * Decrypts a cached ciphertext message for display, falling back to a neutral
     * marker.
     *
     * [selfRead] is the bulk preload of device-sealed self copies for this
     * conversation (own rows only). The read paths preload it once per emission so
     * this per-row function never issues one query per message; null means "no
     * preload" and enables a single targeted lookup instead.
     */
    private suspend fun WhisperMessage.decryptContent(
        peerKey: String?,
        extraFresh: String? = null,
        selfRead: Map<String, String>? = null,
    ): WhisperMessage {
        // FIX-1 (field bug "v3 never attempted between existing pairs"): this CACHED
        // HISTORY path no longer records protocol floors. Rendering months-old v5
        // envelopes used to pin the partner at floor=2 for the whole process, which
        // made shouldUseV3() permanently false — the Double Ratchet silently died
        // for any pair with history, forcing everything onto the envelope path.
        // Live capability is proven exclusively by decryptRealtimeMessage.
        if (isDeletedForEveryone) return this
        if (contentIv == null && !WhisperEnvelope.isEnvelope(content)) return this
        val partnerId = if (senderId == myId) receiverId else senderId
        // SELF-READ: the sender's ratchet cannot re-open frames it sealed, and while
        // Room stores ciphertext only, an own row would otherwise render locked after
        // every process restart. The in-process memo is the hot path; the sealed
        // self-read row is the durable one (survives restarts and account switches).
        // This applies to envelope rows too: an identity rotation would otherwise
        // orphan the user's own history. Own rows with no copy (sent by another
        // device, or before this build) still fall through to the normal path.
        if (senderId == myId) {
            val memoHit = synchronized(sentV3PlaintextMemo) { sentV3PlaintextMemo[id] }
            val ownPlaintext = memoHit
                ?: selfRead?.get(id)
                ?: if (selfRead == null) {
                    runCatchingCE { selfReadStore.recall(myId, id) }.getOrNull()
                } else {
                    // Non-null map == the caller already bulk-queried every own row.
                    null
                }
            if (ownPlaintext != null) {
                if (memoHit == null) {
                    synchronized(sentV3PlaintextMemo) { sentV3PlaintextMemo[id] = ownPlaintext }
                }
                ProtocolDiagnostics.increment("v3.selfMemoHit")
                return copy(content = ownPlaintext)
            }
            ProtocolDiagnostics.increment("v3.selfMemoMiss")
        }
        val decrypted = runCatchingCE {
            decryptUnified(
                rawContent = content,
                ivMark = contentIv,
                partnerId = partnerId,
                msgSenderId = senderId,
                msgReceiverId = receiverId,
                createdAtEpochMs = WhisperMessageEntity.parseSortEpoch(createdAt),
                extraFreshPeerKey = extraFresh ?: peerKey,
            )
        }.getOrNull()
        if (decrypted != null) {
            // Durable history: opening a frame destroys its ratchet key, so keep
            // a device-sealed copy before the session can ever be lost.
            if (senderId != myId) rememberIncomingAsync(id, decrypted, content)
            return copy(content = decrypted)
        }
        // Session lost/rotated: re-serve plaintext this device already opened
        // rather than painting a permanent lock over recoverable history.
        val vaultHit = runCatchingCE { plaintextVault.recall(myId, id) }.getOrNull()
        if (vaultHit != null) {
            ProtocolDiagnostics.increment("vault.hit")
            return copy(content = vaultHit)
        }
        // V6-R6: throttled — see envelope.locked note above.
        ProtocolDiagnostics.increment("decrypt.locked")
        ProtocolDiagnostics.logThrottled("decryptLocked", "decrypt.locked", event = "decrypt locked (cached row)")
        return copy(content = oldKeyPlaceholder())
    }

    /** Fire-and-forget so a bulk history render never pays a DB write per row. */
    private fun rememberIncomingAsync(messageId: String, plaintext: String, ciphertext: String) {
        val owner = myId
        if (owner.isBlank() || messageId.isBlank() || plaintext.isBlank()) return
        appScope.launch {
            runCatching { plaintextVault.remember(owner, messageId, plaintext, ciphertext) }
        }
    }

    /**
     * LRU memo for [crypto.decryptMessage]. Keyed by (direction, key, iv, ciphertext);
     * bounded to 512 entries so plaintext memory stays capped. Only successful
     * decryptions are cached (failures stay cheap and retryable).
     */
    private val decryptMemo = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>): Boolean = size > 512
    }

    /**
     * In-process plaintext cache for sent v3 (Double Ratchet) messages.
     *
     * The Double Ratchet protocol is one-directional: the sender's ratchet state can
     * only encrypt; it cannot re-open frames it produced. Room stores ciphertext only
     * (never plaintext on disk). Without this memo, sent v3 rows show "locked" after
     * any Room re-emission (including the initial one after app start if the row was
     * seeded from a realtime push before the memo was populated).
     *
     * Keyed by stable server message ID (UUID). Bounded to 1 000 entries; MRU eviction
     * keeps the most recently sent messages hot. Cleared on sign-out alongside every
     * other in-memory key material.
     */
    internal val sentV3PlaintextMemo = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>): Boolean = size > 1_000
    }

    private fun decryptMemoized(
        rawCipher: String,
        ivBase64: String?,
        peerKey: String,
        senderId: String,
        receiverId: String,
        messageCreatedAtEpochMs: Long,
    ): String? {
        if (ivBase64.isNullOrBlank()) return null
        val memoKey = "$senderId\u0000$receiverId\u0000$peerKey\u0000$ivBase64\u0000$rawCipher"
        synchronized(decryptMemo) { decryptMemo[memoKey]?.let { return it } }
        // V3-FIX: forwards the row's creation time so crypto can scope its legacy fallback.
        val out = crypto.decryptMessage(rawCipher, ivBase64, peerKey, senderId, receiverId, messageCreatedAtEpochMs)
            ?: return null
        synchronized(decryptMemo) { decryptMemo[memoKey] = out }
        return out
    }
    // Cache conversations list to avoid full reload on every new message in the chats hub
    // L-3 FIX (reviewwhisper.md): one @Volatile immutable snapshot instead of two
    // independently-volatile fields (value + timestamp could tear across threads).
    private data class ConversationsCacheEntry(val value: List<WhisperConversation>, val at: Long)
    @Volatile private var conversationsCache: ConversationsCacheEntry? = null
    private val CONVERSATIONS_CACHE_TTL = 30_000L // 30 seconds

    // Persistent broadcast channels keyed by channel name — shared across send/react/delete
    // so we don't subscribe to a brand-new channel object for each outgoing event.
    internal val broadcastChannelCache = mutableMapOf<String, io.github.jan.supabase.realtime.RealtimeChannel>()
    internal val channelMutex = Mutex()
    // Reference-counted group change lanes keyed by channel name. The hub and an
    // open chat must share one realtime channel instead of evicting each other
    // (see GroupChangeLane in WhisperRepositoryGroups.kt).
    internal val groupChangeLanes = mutableMapOf<String, GroupChangeLane>()
    internal val groupLaneMutex = Mutex()
    // Serializes outbox flushes so concurrent worker lanes can never double-insert a row.
    private val flushMutex = Mutex()
    private val recentlyEmittedMessageIds = ConcurrentHashMap<String, Long>()

    internal suspend fun getOrJoinBroadcastChannel(name: String): io.github.jan.supabase.realtime.RealtimeChannel {
        // Read the cache and channel status under the lock, but never hold the mutex across
        // subscribe(): subscribing may block, and holding it would stall every other channel op.
        val cached = channelMutex.withLock {
            broadcastChannelCache[name]?.let {
                try {
                    if (it.status.value == io.github.jan.supabase.realtime.RealtimeChannel.Status.SUBSCRIBED) {
                        return@withLock it
                    }
                } catch (_: Exception) {}
                // V6-R6 (#3): attribution log — see watchChannelHealth cooldown note.
                ProtocolDiagnostics.log("rt.teardown[$name]: join-evict(not-SUBSCRIBED)")
                runCatchingCE { realtime.removeChannel(it) }
            }
            null
        }
        if (cached != null) return cached

        val channel = supabase.channel(name)
        channel.subscribe()

        // Re-check under the lock before inserting: another lane may have joined the same
        // channel while we were subscribing. The double-subscribe race is acceptable; the
        // cache keeps a single entry, preferring the one that is already SUBSCRIBED.
        return channelMutex.withLock {
            val concurrent = broadcastChannelCache[name]
            if (concurrent != null) {
                try {
                    if (concurrent.status.value == io.github.jan.supabase.realtime.RealtimeChannel.Status.SUBSCRIBED) {
                        // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around suspend call.
                        ProtocolDiagnostics.log("rt.teardown[$name]: join-race-loser")
                        runCatchingCE { realtime.removeChannel(channel) }
                        return@withLock concurrent
                    }
                } catch (_: Exception) {}
            }
            broadcastChannelCache[name] = channel
            channel
        }
    }

    internal suspend fun removeCachedChannel(name: String, channel: io.github.jan.supabase.realtime.RealtimeChannel) {
        channelMutex.withLock {
            if (broadcastChannelCache[name] === channel) broadcastChannelCache.remove(name)
        }
        // V6-R6 (#3): every teardown names its reason — the "SUBSCRIBED → UNSUBSCRIBING
        // within 70ms" flap in field logs was unattributable without this.
        ProtocolDiagnostics.log("rt.teardown[$name]: collector-cancelled")
        // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around suspend call.
        runCatchingCE { realtime.removeChannel(channel) }
    }

    /**
     * V6-R3 FIX (field report "realtime dead until chat re-entry"): hosted realtime
     * silently drops channels on network switches, socket idle, or device sleep —
     * Postgres flows then never emit again while collectors stay attached. The
     * client keeps the SAME channel object usable, so watching [RealtimeChannel.status]
     * and re-subscribing that instance resumes delivery without rebuilding any
     * collector. Bounded retries; the returned job must be cancelled before
     * [removeCachedChannel] during teardown (otherwise it would resurrect the channel).
     */
    internal fun watchChannelHealth(
        scope: kotlinx.coroutines.CoroutineScope,
        name: String,
        channel: io.github.jan.supabase.realtime.RealtimeChannel,
    ): kotlinx.coroutines.Job = scope.launch {
        var wasSubscribed = false
        var attempts = 0
        var prevStatus: io.github.jan.supabase.realtime.RealtimeChannel.Status? = null
        // V6-R6 (#3): minimum interval between our own subscribe attempts. Field logs
        // showed a teardown war (subscribe → instant remove → resubscribe, ~500ms
        // cycles) that this cooldown defuses while the attribution logs name the
        // real canceller.
        var lastSubscribeAttemptAtMs = 0L
        channel.status.collect { st ->
            // V6-R5 (#3): every transition lands in the diagnostics buffer — a dead
            // lane with a healthy-looking status is exactly what the exports must show.
            if (st != prevStatus) {
                ProtocolDiagnostics.log("rt.status[$name]: $prevStatus → $st")
                prevStatus = st
            }
            when {
                st == io.github.jan.supabase.realtime.RealtimeChannel.Status.SUBSCRIBED -> {
                    wasSubscribed = true
                    attempts = 0
                    lastSubscribeAttemptAtMs = System.currentTimeMillis()
                }
                st == io.github.jan.supabase.realtime.RealtimeChannel.Status.UNSUBSCRIBED &&
                    wasSubscribed && attempts < MAX_RESUBSCRIBE_ATTEMPTS -> {
                    // V6-R6 FIX: the previous skip-when-too-soon logic left the lane
                    // PERMANENTLY dead when a teardown landed inside the cooldown
                    // window (status never transitions again → collector idles).
                    // Cooldown is now a delayed retry — always recovers.
                    attempts++
                    val now = System.currentTimeMillis()
                    val earliest = lastSubscribeAttemptAtMs + RESUBSCRIBE_MIN_INTERVAL_MS
                    if (earliest > now) kotlinx.coroutines.delay(earliest - now)
                    lastSubscribeAttemptAtMs = System.currentTimeMillis()
                    ProtocolDiagnostics.increment("rt.resubscribe")
                    android.util.Log.w("WhisperRepo", "realtime channel $name dropped — resubscribing ($attempts)")
                    kotlinx.coroutines.delay(500L * attempts)
                    runCatchingCE { channel.subscribe(blockUntilSubscribed = false) }
                        .onFailure { ProtocolDiagnostics.increment("rt.resubscribeFail") }
                }
            }
        }
    }

    /**
     * P5 ADAPTIVE POLLING helper: quiet-period exponential backoff for the REST
     * fallback lanes. Activity (anything that produced an emission or a state
     * change) resets to step 0 so delivery SLAs under real traffic are identical;
     * silence stretches the cadence to save battery/server load. Every stretch is
     * counted in diagnostics so field regressions are provable.
     */
    internal class QuietBackoff(private val stepsMs: List<Long>, private val tag: String) {
        private var level = 0
        fun delayMs(): Long = stepsMs[level]
        fun onQuiet() {
            if (level < stepsMs.size - 1) {
                level++
                ProtocolDiagnostics.increment("$tag.pollSlowTick")
            }
        }
        fun onActivity() { level = 0 }
    }

    /** Broadcast and Postgres changes describe the same write; emit it only once to consumers. */
    internal fun shouldEmitMessage(id: String): Boolean {
        if (id.isBlank()) return true
        val now = System.currentTimeMillis()
        val previous = recentlyEmittedMessageIds.putIfAbsent(id, now)
        if (recentlyEmittedMessageIds.size > MAX_RECENT_EVENT_IDS) {
            // Age-based eviction keeps the map bounded; entries older than 30s are stale
            // enough that a duplicate may safely be emitted again.
            recentlyEmittedMessageIds.entries.removeIf { (_, timestamp) -> now - timestamp > EVENT_DEDUPE_TTL_MS }
            // If still over the cap (burst of long-lived ids), drop the oldest third
            // regardless of age so the map can never grow unbounded.
            if (recentlyEmittedMessageIds.size > MAX_RECENT_EVENT_IDS) {
                val idsByAge = recentlyEmittedMessageIds.entries.sortedBy { it.value }
                idsByAge.take(idsByAge.size / 3).forEach { recentlyEmittedMessageIds.remove(it.key) }
            }
        }
        if (previous == null) return true
        if (now - previous <= EVENT_DEDUPE_TTL_MS) return false
        recentlyEmittedMessageIds[id] = now
        return true
    }

    // Fix: badge stuck after read — hub cached conversations for 30s and poll backoff
    // delayed read-flip propagation. Emit an instant invalidation signal so the hub
    // reloads immediately after any mark-read / delete / send path.
    private val _conversationsInvalidated = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val conversationsInvalidated: Flow<Unit> = _conversationsInvalidated

    fun invalidateConversationsCache() {
        conversationsCache = null
        _conversationsInvalidated.tryEmit(Unit)
    }

    /**
     * L-4: performs up to [times] TOTAL attempts (the final attempt happens after the
     * loop). 4xx (except 408/429) and CancellationException abort immediately.
     */
    private suspend fun <T> retryWithBackoff(
        times: Int = 3,
        initialDelayMs: Long = 300,
        maxDelayMs: Long = 1200,
        factor: Double = 2.0,
        block: suspend () -> T
    ): T {
        var currentDelay = initialDelayMs
        repeat(times - 1) {
            try {
                return block()
            } catch (e: Exception) {
                // V2-FIX (reviewwhisper.md) L-16: only transport-level faults are worth a
                // retry. Deterministic failures (malformed payload / serialization /
                // bad argument) and CancellationException must surface immediately.
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is kotlinx.serialization.SerializationException) throw e
                if (e is IllegalArgumentException) throw e
                if (e is io.github.jan.supabase.exceptions.RestException && e.statusCode in 400..404) throw e
                if (e !is java.io.IOException) throw e
                kotlinx.coroutines.delay(currentDelay)
                currentDelay = (currentDelay * factor).toLong().coerceAtMost(maxDelayMs)
            }
        }
        return block()
    }

    // PROFILES
    // PROFILES
    // ─────────────────────────────────────────────────────────────
    // MESSAGES & REALTIME CHAT
    // ─────────────────────────────────────────────────────────────

    private fun conversationKey(userA: String, userB: String): String =
        if (userA < userB) "${userA}_${userB}" else "${userB}_${userA}"

    /**
     * Bulk preload of the sealed self-read copies for a conversation's own rows.
     * Ids already present in the in-process memo are skipped, so a Room re-emission
     * only queries for rows that genuinely have no copy (e.g. history sent from
     * another device) instead of re-unwrapping the whole thread on every insert.
     */
    private suspend fun selfReadCopies(
        ownerId: String,
        messageIds: List<String>,
    ): Map<String, String> {
        if (ownerId.isBlank() || messageIds.isEmpty()) return emptyMap()
        val missing = messageIds.filter { id ->
            synchronized(sentV3PlaintextMemo) { sentV3PlaintextMemo[id] } == null
        }
        if (missing.isEmpty()) return emptyMap()
        return runCatchingCE { selfReadStore.recallAll(ownerId, missing) }.getOrDefault(emptyMap())
    }

    /** Drops the memo + sealed copies for a message the user deleted. */
    private suspend fun forgetSelfRead(messageId: String) {
        synchronized(sentV3PlaintextMemo) { sentV3PlaintextMemo.remove(messageId) }
        runCatchingCE { selfReadStore.forget(myId, messageId) }
        runCatchingCE { plaintextVault.forget(myId, messageId) }
    }

    /**
     * Bumped by [retryLockedDecryptions] so [getMessagesFlow] re-runs the whole
     * decryption pass even though neither Room nor the peer key changed. This is
     * what turns a stale lock marker into a successful decrypt without forcing the
     * user to leave and re-enter the chat.
     */
    private val decryptionRetryEpoch = MutableStateFlow(0L)

    fun getMessagesFlow(otherUserId: String): Flow<List<WhisperMessage>> {
        val currentId = myId
        if (currentId.isBlank()) return flowOf(emptyList())
        // Room stores only ciphertext. Decrypt at read time with the accepted peer key so
        // nothing plaintext ever lands on disk, while the UI still renders full history.
        // Entrance lag fix: heavy ECDH decrypt runs off Main (Default) so churning 500
        // messages never freezes composition; combine itself is also flowOn Default.
        return combine(
            messageDao.getMessages(currentId, otherUserId),
            peerKeys.map { it[otherUserId] },
            blockedIds,
            decryptionRetryEpoch,
        ) { entities, inMemoryKey, blocked, _ ->
            withContext(Dispatchers.Default) {
                val peerKey = keyTrustStore.knownKey(otherUserId) ?: inMemoryKey
                // One bulk query: own rows resolve from their sealed self copy, which is
                // what keeps sent (especially v3) history readable across restarts.
                val selfRead = selfReadCopies(
                    currentId,
                    entities.filter { it.senderId == currentId }.map { it.id },
                )
                // Audit M9: tombstoned rows observed in cache forget their
                // sealed copies centrally (idempotent per emission).
                entities.filter { it.isDeletedForEveryone }.forEach { forgetSelfRead(it.id) }
                entities
                    // Never resurrect delete-for-me tombstones from the Room cache.
                    .filterNot { deletedStore.isMessageDeleted(it.id) }
                    // Hidden/blocked partners keep only the user's own outgoing rows.
                    .filter { it.senderId == currentId || otherUserId !in blocked }
                    // Pass inMemoryKey as extraFresh so that, in the window between app
                    // start and the first getMessages() sync (which calls adoptFreshKeyIfFresh),
                    // envelope rows can still decrypt against a freshly fetched server key
                    // that hasn't been committed to the trust store yet.
                    .map { it.toModel().decryptContent(peerKey, extraFresh = inMemoryKey, selfRead = selfRead) }
            }
        }.flowOn(Dispatchers.Default)
    }

    /** Key used to decrypt a partner's cached ciphertext (accepted key, never a changed one). */
    fun getDecryptionKey(peerId: String): String? = peerKeyFor(peerId)

    /**
     * Bounded self-heal for cached lock markers.
     *
     * A locked row is usually caused by Room hydrating before the peer key has been
     * fetched (cold start / process death), not by permanently lost key material.
     * Force-refreshing the profile re-populates [peerKeys] (and auto-adopts a
     * cert-chained rotation when one exists); bumping the epoch then makes
     * [getMessagesFlow] re-decrypt every cached row for this conversation.
     *
     * Returns false when there is no fresh profile/key to try. Callers must cap the
     * number of attempts per chat — this method never loops on its own.
     */
    suspend fun retryLockedDecryptions(otherUserId: String): Boolean {
        val currentId = myId
        if (currentId.isBlank() || otherUserId.isBlank() || otherUserId == currentId) return false
        val profile = getProfile(otherUserId, forceRefresh = true).getOrNull() ?: return false
        val freshKey = profile.publicKey
        if (!freshKey.isNullOrBlank()) {
            // TOFU rules still apply inside adoptFreshKeyIfFresh: verified peers and
            // untrusted key swaps are never silently accepted during self-heal.
            adoptFreshKeyIfFresh(otherUserId, freshKey)
            cachePeerKey(otherUserId, freshKey)
        }
        decryptionRetryEpoch.update { it + 1 }
        ProtocolDiagnostics.increment("decrypt.selfHealRetry")
        ProtocolDiagnostics.log(
            "decrypt.selfHeal: epoch bumped for ${otherUserId.take(6)}… (hasKey=${!freshKey.isNullOrBlank()})"
        )
        return true
    }

    suspend fun getMessages(otherUserId: String, limit: Int = 100, beforeCreatedAt: String? = null): Result<List<WhisperMessage>> = runCatching {
        val currentId = myId
        if (currentId.isBlank()) return Result.success(emptyList())
        
        val partnerProfile = getProfile(otherUserId, forceRefresh = true).getOrNull()
        // V5.1: converge on the peer's current key before touching cached rows.
        partnerProfile?.publicKey?.let { adoptFreshKeyIfFresh(otherUserId, it) }

        // If I blocked this user, do not load their incoming messages
        val isBlocked = isUserBlockedByMe(otherUserId)

        val rawMessages = retryWithBackoff {
            db.from("messages")
                .select {
                    filter {
                        or {
                            and {
                                eq("sender_id", currentId)
                                eq("receiver_id", otherUserId)
                            }
                            and {
                                eq("sender_id", otherUserId)
                                eq("receiver_id", currentId)
                            }
                        }
                        if (beforeCreatedAt != null) lt("created_at", beforeCreatedAt)
                    }
                    order("created_at", Order.DESCENDING)
                    limit(limit.toLong())
                }
                .decodeList<WhisperMessage>()
        }

        // Filter out locally deleted messages (and the partner's rows while blocked)
        val visibleRaw = rawMessages
            .filter { msg -> (!isBlocked || msg.senderId == currentId) && !deletedStore.isMessageDeleted(msg.id) }

        // Audit M9: server tombstones forget sealed copies AND are evicted
        // from the Room cache instead of being re-cached below.
        val tombstonedFetched = visibleRaw.filter { it.isDeletedForEveryone }
        tombstonedFetched.forEach { msg ->
            forgetSelfRead(msg.id)
            runCatchingCE { messageDao.deleteMessage(msg.id) }
        }
        val liveRaw = visibleRaw.filterNot { it.isDeletedForEveryone }

        // Decrypt with the trusted key only (never a changed fresh server key), falling
        // back to a neutral marker instead of leaking raw ciphertext.
        // Entrance lag fix: batch decrypt off Main (P-256 ECDH per row is heavy).
        // Own rows resolve from their device-sealed self copy first: the sender's own
        // ratchet can never re-open the frame it sealed, so without this every sent v3
        // row would come back from the server as locked.
        // Decrypt in chronological (oldest-first) order so handshake frames and
        // earlier DH ratchet chains are always processed before newer frames;
        // decrypting newest-first would hit v3.noSession or retire older DH keys.
        val chronologicalRaw = liveRaw.asReversed()
        val ownIds = chronologicalRaw.filter { it.senderId == currentId }.map { it.id }
        val selfRead = selfReadCopies(currentId, ownIds)
        // Reactions are independent of decrypt — fetch concurrently instead of
        // serializing behind it (one RTT off cold-chat first paint).
        val (decryptedMessages, reactionsMap) = coroutineScope {
            val reactionsDeferred = async {
                val ids = chronologicalRaw.map { it.id }.filter { it.isNotBlank() }
                runCatchingCE { getReactionsForMessages(ids).getOrDefault(emptyMap()) }.getOrDefault(emptyMap())
            }
            val decrypted = withContext(Dispatchers.Default) {
                chronologicalRaw.map { msg ->
                    msg.decryptContent(peerKeyFor(otherUserId), partnerProfile?.publicKey, selfRead = selfRead)
                }
            }
            decrypted to reactionsDeferred.await()
        }


        val idToMsgMap = decryptedMessages.associateBy { it.id }

        // Enrich with reply-to snippets and reactions
        val finalMessages = decryptedMessages.map { msg ->
            val replySnippet = msg.replyToId?.let { replyId ->
                idToMsgMap[replyId]?.let { target ->
                    val senderName = if (target.senderId == currentId) {
                        "You"
                    } else {
                        partnerProfile?.effectiveName ?: "User"
                    }
                    val content = if (target.content.startsWith("whisper:image:")) {
                        "Image"
                    } else {
                        target.content.take(100)
                    }
                    Pair(content, senderName)
                }
            }
            msg.copy(
                replyToContent = replySnippet?.first,
                replyToSenderName = replySnippet?.second,
                reactions = reactionsMap[msg.id] ?: emptyList()
            )
        }
        
        // Cache fetched messages as ciphertext only (never the decrypted plaintext)
        if (liveRaw.isNotEmpty()) {
            // V6-R7 (#cache): persist last-known reactions alongside the rows so the
            // Room flow renders them instantly on re-entry.
            messageDao.insertMessages(liveRaw.map { msg ->
                msg.copy(reactions = reactionsMap[msg.id] ?: msg.reactions).toEntity()
            })
        }

        // chronologicalRaw was already reversed to ascending order above.
        finalMessages
    }

    /**
     * Heal-then-recheck send adjudication (audit round 3): runs the same
     * trust logic as [getKeyTrustInfo] BEFORE a send decides to block.
     * Returns true when the send may proceed — clean MATCH, same-install
     * adopt, cert-chained ROTATED_AUTO adopt (one cert re-fetch on CHANGED:
     * a transient lookup failure must not toast-and-drop a message a retry
     * would send), or a stale pin-block marker contradicted by a verified
     * bundle deciding non-REJECT against current pins.
     * Returns false ONLY for genuine CHANGED / pin REJECT / a marker with no
     * verified bundle to adjudicate against — callers block fail-closed and
     * the banner's explicit Review/Update tap is the resolution, by design.
     * No trust is widened: every heal path requires a signature-verified
     * bundle matching existing pins, a ROTv2 cert chaining to the pinned
     * signer with monotonic counter, or keys equal to this install's own.
     */
    internal suspend fun resolveSendTrust(
        receiverId: String,
        receiverProfile: WhisperProfile?,
    ): Boolean {
        // Identity triage first (was after the gates): a broken own alias
        // made same-install detection false on the first send.
        if (crypto.repairActiveIdentityIfBroken()) {
            ProtocolDiagnostics.log("send: identity repaired — republishing public key")
            appScope.launch { runCatching { republishLocalKeyIfStale() } }
        }
        val receiverPubKey = receiverProfile?.publicKey
        var knownKey = keyTrustStore.knownKey(receiverId)
        if (knownKey != null && receiverPubKey != null && knownKey != receiverPubKey) {
            // Same-install alt (local account, server key is our own live
            // ECDH): cryptographic self-proof — adopt atomically.
            val sameInstallEcdh = isLocalAccountId(receiverId) &&
                receiverPubKey == crypto.getPublicKeyBase64()
            if (sameInstallEcdh) {
                runCatchingCE { keyTrustStore.rememberKey(receiverId, receiverPubKey) }
                cachePeerKey(receiverId, receiverPubKey)
                ProtocolDiagnostics.increment("key.sameInstallEcdhAdopt")
                knownKey = receiverPubKey
            } else {
                // ECDH strict classify (cert-chained ROTATED_AUTO adopts;
                // anything else is genuine CHANGED). One retry: the cert
                // lookup swallows transport errors to null, which classifies
                // CHANGED — a blip must not block a chained rotation.
                var adopted = false
                for (attempt in 0..1) {
                    val record = rotationCertRecordFor(receiverPubKey)
                    val strict = WireProtocol.classifyKeyChangeStrict(
                        knownKey = knownKey,
                        currentKey = receiverPubKey,
                        isVerified = keyTrustStore.isVerified(receiverId),
                        rotationCert = record?.certB64,
                        counter = record?.counter ?: 0L,
                        tsMs = record?.tsMs ?: 0L,
                        lastCounter = lastRotationCounterFor(receiverId),
                        signerPub = (if (record != null) {
                            verifyingSigner(receiverId, knownKey ?: return false, receiverPubKey, record)
                        } else {
                            null
                        }) ?: keyTrustStore.pinnedSigner(receiverId) ?: "",
                        maxAgeMs = WireProtocol.ECDH_ROTATION_MAX_AGE_MS,
                        allowStalePast = true,
                    )
                    if (strict == KeyTrustStatus.ROTATED_AUTO) {
                        if (receiveKeyNotified.add("$receiverId|$receiverPubKey")) {
                            _receiveKeyChanged.tryEmit(receiverId)
                        }
                        if (record != null) {
                            runCatchingCE {
                                keyTrustStore.rememberRotatedKey(receiverId, receiverPubKey, record.counter)
                            }
                            cachePeerKey(receiverId, receiverPubKey)
                        }
                        ProtocolDiagnostics.log("keyDrift: cert-chained rotation for ${receiverId.take(6)}…")
                        adopted = true
                        knownKey = receiverPubKey
                        break
                    }
                    if (strict == KeyTrustStatus.MATCH) {
                        adopted = true
                        break
                    }
                    // CHANGED: loop retries the cert lookup once, then blocks.
                    if (attempt == 1) {
                        if (receiveKeyNotified.add("$receiverId|$receiverPubKey")) {
                            _receiveKeyChanged.tryEmit(receiverId)
                        }
                        ProtocolDiagnostics.increment("send.fail.key_changed")
                        ProtocolDiagnostics.log("send.fail[key_changed]: pinned≠server for ${receiverId.take(6)}… — blocked until review")
                        return false
                    }
                }
                if (!adopted) return false
            }
        }
        // Pin-block marker adjudication: a verified bundle deciding
        // non-REJECT against current pins proves the marker stale (the exact
        // heal getKeyTrustInfo performed AFTER the send had already thrown)
        // — clear it and proceed in THIS call. No verified bundle means the
        // marker cannot be adjudicated here: blocked, resolved by the
        // banner's reviewed-snapshot tap (never by server say-so alone).
        if (keyTrustStore.pinBlocked(receiverId) != null) {
            val bundle = (sessionFactory.fetchBundleOutcome(receiverId)
                as? WhisperSessionFactory.BundleFetchOutcome.Verified)?.bundle
                ?: return false
            val ownIk = prekeyManager.ownIdentityPublicKeyB64()
            val ownSigner = crypto.protocolSigningPublicKeyBase64()
            val bundleSameInstall = isLocalAccountId(receiverId) && ownIk != null && ownSigner != null &&
                bundle.identityIkB64 == ownIk && bundle.signerX509B64 == ownSigner
            val decision = WireProtocol.decidePeerPin(
                keyTrustStore.pinnedIk(receiverId),
                keyTrustStore.pinnedSigner(receiverId),
                bundle.identityIkB64, bundle.signerX509B64,
                isSameInstall = bundleSameInstall,
                pinnedSignerHistory = keyTrustStore.pinnedSignerHistory(receiverId),
            )
            if (decision == WireProtocol.PinDecision.REJECT) {
                ProtocolDiagnostics.increment("send.fail.x3dh_key_changed")
                if (receiveKeyNotified.add("$receiverId|x3dh-pin")) {
                    _receiveKeyChanged.tryEmit(receiverId)
                }
                return false
            }
            runCatchingCE {
                keyTrustStore.pinPeerIdentity(
                    userId = receiverId,
                    ik = bundle.identityIkB64,
                    signer = bundle.signerX509B64,
                    signerHistory = bundle.signerCertsB64,
                    clearBlocked = true,
                )
            }
            ProtocolDiagnostics.increment("trust.markerHealedOnSend")
        }
        return true
    }


    suspend fun sendMessage(
        receiverId: String,
        content: String,
        replyToId: String? = null
    ): Result<WhisperMessage> = runCatching {
        // DEV-SPOOF gate: sandboxed Whisper never reaches the server.
        try {
            if (settingsRepository.isSandboxNow(DevToolId.WHISPER.prefKey)) {
                android.util.Log.w("DevSpoof", "Blocked Whisper sendMessage — sandbox active (local only)")
                throw com.frerox.toolz.data.developer.SpoofSandboxException(com.frerox.toolz.data.developer.DevToolId.WHISPER)
            }
        } catch (e: com.frerox.toolz.data.developer.SpoofSandboxException) { throw e } catch (_: Exception) { }
        val currentId = myId
        // V6-R6: every send-failure exit names itself in diagnostics — field exports
        // previously showed only "IllegalStateException" with zero attribution.
        fun sendFail(code: String, detail: String): Nothing {
            ProtocolDiagnostics.increment("send.fail.$code")
            ProtocolDiagnostics.log("send.fail[$code]: $detail")
            error(detail)
        }
        if (currentId.isBlank()) sendFail("noauth", "User not authenticated")
        if (isUserBlockedByMe(receiverId)) {
            sendFail("blocked_by_me", "You have blocked this user. Unblock to send messages.")
        }
        if (isUserBlockedByOther(receiverId)) {
            sendFail("blocked_by_other", "You have been blocked by this user.")
        }
        require(content.isNotBlank() && content.length <= MAX_MESSAGE_CHARS) { "Message must be between 1 and $MAX_MESSAGE_CHARS characters." }
        val receiverProfile = getProfile(receiverId, forceRefresh = true).getOrNull()
        // Audit heal-then-recheck (round 3): resolveSendTrust runs the SAME
        // adjudication getKeyTrustInfo uses — same-install adopt, cert-chain
        // adopt with one lookup retry, pin-block marker vs verified bundle —
        // BEFORE blocking. Healable states send in THIS call; previously the
        // gates threw first and the heal landed afterwards (toast-and-drop,
        // then a manual re-send mysteriously worked). Genuine CHANGED still
        // blocks here, fail-closed.
        if (!resolveSendTrust(receiverId, receiverProfile)) {
            sendFail(
                "key_changed",
                "Partner key changed. Review the safety number before sending.",
            )
        }
        val receiverPubKey = receiverProfile?.publicKey
        // Phase-1A: envelopes seal ONLY to the pinned key (+ cert-chained keys).
        // An unproven server key never receives a copy (see buildEnvelopeString).
        // Identity triage runs inside resolveSendTrust (before the gates).
        // V6 negotiation: the format actually sent is chosen per-peer below — v3
        // ratchet frames when a session exists, the V5 envelope ladder otherwise.
        val negotiatedVersion = negotiatedVersionFor(receiverId)
        check(negotiatedVersion <= OUR_PROTOCOL_VERSION) {
            "Peer requires wire version $negotiatedVersion which this client cannot speak yet."
        }
        // P0 TELEMETRY: fleet wire-version distribution — the data the Phase-7b
        // ratchet-first / v3-mandatory decisions are gated on.
        ProtocolDiagnostics.increment("send.negotiated.v$negotiatedVersion")
        ProtocolDiagnostics.increment("send.negotiated.total")
        // V6 (planwhisper.md §3.2): Double Ratchet first; Phase-1A DOWNGRADE
        // FAIL-CLOSED — a proven v3 peer never silently falls back to the v2
        // envelope. Only unproven peers may use the envelope path.
        // Phase-1A: no insurance envelope on new frames (see sealWithRatchet).
        var encryptedPair: Pair<String, String>? = null
        var v3AttemptedProven = false
        if (shouldUseV3(receiverId)) {
            v3AttemptedProven = isPeerSessionProvenLoaded(receiverId)
            ProtocolDiagnostics.log("send: negotiated v3 to ${receiverId.take(6)}…")
            encryptedPair = sealWithRatchet(currentId, receiverId, content)
            if (encryptedPair == null && v3AttemptedProven) {
                ProtocolDiagnostics.increment("send.fail.v3_downgrade_blocked")
                ProtocolDiagnostics.log("send.fail[v3_downgrade_blocked]: proven v3 peer — blocked insecure fallback")
                if (receiveKeyNotified.add("$receiverId|v3-downgrade")) {
                    _receiveKeyChanged.tryEmit(receiverId)
                }
                sendFail(
                    "v3_downgrade_blocked",
                    "Peer supports v3, blocked insecure fallback. Retry when the session recovers.",
                )
            }
        } else {
            ProtocolDiagnostics.log("send: negotiated v$negotiatedVersion to ${receiverId.take(6)}… (envelope)")
        }
        if (encryptedPair == null) {
            // Envelope fallback is allowed ONLY for unproven peers (v3 was not
            // attempted, or the session was never proven). Proven peers returned
            // above instead of downgrading.
            // Residual-downgrade N-block: with no live/proven session and 3
            // consecutive handshake failures, the envelope fallback would silently
            // drop to static-ECDH (no forward secrecy) under persistent failure —
            // block with a retry-later warning instead. The failure streak is
            // persisted (A-5) but decays: failures older than
            // DOWNGRADE_FAIL_STALE_MS no longer count, and a block first forces
            // ONE fresh establish attempt (suppression bypass) so a transient
            // outage window cannot wedge this peer until manual intervention.
            val hasLiveSession = sessionStore.load(receiverId) != null
            val sessionProven = isPeerSessionProvenLoaded(receiverId) || v3AttemptedProven
            val failedEstablishes = maxOf(
                sessionStore.failedEstablishCount(receiverId),
                keyTrustStore.establishFailCount(receiverId),
            )
            if (WireProtocol.shouldBlockDowngradeAfterFails(
                    hasLiveSession, sessionProven, failedEstablishes,
                    lastFailureAtMs = keyTrustStore.establishLastFailureAt(receiverId),
                )
            ) {
                encryptedPair = sealWithRatchet(currentId, receiverId, content)
                if (encryptedPair == null) {
                    ProtocolDiagnostics.increment("send.blocked.downgrade_N")
                    ProtocolDiagnostics.log("send.blocked[downgrade_N]: handshake failed ${failedEstablishes}x for ${receiverId.take(6)}… — blocked insecure fallback, retry later")
                    if (receiveKeyNotified.add("$receiverId|downgrade-N")) {
                        _receiveKeyChanged.tryEmit(receiverId)
                    }
                    sendFail(
                        "downgrade_blocked_N",
                        "Handshake repeatedly failed (3x) - blocked insecure fallback, retry later",
                    )
                }
            }
            if (encryptedPair == null) {
                val hasAnyCandidate = recipientKeyCandidates(receiverId).isNotEmpty() || receiverPubKey != null
                val envelope = buildEnvelopeString(content, receiverId, receiverPubKey, currentId)
                    ?: sendFail(
                        if (!hasAnyCandidate) "no_key" else "encrypt_failed",
                        if (!hasAnyCandidate) "Secure delivery unavailable: no encryption key for this user (server row blank or unreadable)."
                        else "Secure delivery failed: could not encrypt for any known key.",
                    )
                encryptedPair = envelope to IV_ENVELOPE
            }
        }
        // Client-generated UUID makes the insert idempotent: if the server accepted the row
        // but the response was lost, retries and the outbox flush hit the same primary key
        // and are recognized as already-delivered instead of duplicating the message.
        val clientId = java.util.UUID.randomUUID().toString()
        val insert = run {
            WhisperMessageInsert(
                id = clientId,
                senderId = currentId,
                receiverId = receiverId,
                content = encryptedPair.first,
                contentIv = encryptedPair.second,
                replyToId = replyToId
            )
        }
        // SELF-READ: persist BEFORE the network insert. The server echo (realtime) and the
        // first Room emission can both arrive before the insert response, and either one
        // would otherwise paint a one-frame "locked" placeholder (the reported flicker).
        // The memo covers this process; the sealed row covers every later process.
        synchronized(sentV3PlaintextMemo) { sentV3PlaintextMemo[clientId] = content }
        selfReadStore.remember(currentId, clientId, content, insert.content)
        // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around suspend retry loop.
        val insertedMsg = runCatchingCE {
            retryWithBackoff(times = 4, initialDelayMs = 500, maxDelayMs = 4_000) {
                db.from("messages").insert(insert) { select() }.decodeSingle<WhisperMessage>()
            }
        }.getOrElse {
            // Preserve only ciphertext. The periodic network-constrained worker retries after
            // process death or an offline transition without leaving cleartext on disk.
            val queued = WhisperQueuedMessage(
                clientId = clientId,
                senderId = currentId,
                receiverId = receiverId,
                encryptedContent = encryptedPair.first,
                contentIv = encryptedPair.second,
                replyToId = replyToId,
                createdAt = java.time.Instant.now().toString(),
            )
            outgoingQueue.enqueue(queued)
            deliveryScheduler.scheduleNow()
            
            val pendingMsg = WhisperMessage(
                id = clientId,
                senderId = currentId,
                receiverId = receiverId,
                content = queued.encryptedContent,
                contentIv = queued.contentIv,
                replyToId = replyToId,
                isPending = true,
                createdAt = queued.createdAt
            )
            // Cache pending ciphertext (never plaintext) so Room never holds cleartext;
            // getMessagesFlow decrypts it on read via peerKeyFor.
            messageDao.insertMessage(pendingMsg.toEntity())
            // Self-read material was already written above, so the queued row renders
            // plaintext immediately and survives process death until the flush lands.
            // Return plaintext for immediate UI; only ciphertext is persisted.
            return@runCatching pendingMsg.copy(content = content, contentIv = null)
        }
        
        val clearMsg = insertedMsg.copy(content = content)
        // Cache the successfully sent message as ciphertext only (never the plaintext).
        // getMessagesFlow decrypts it on read using the recipient's accepted public key.
        // The self-read copy + memo were written before the insert (see above).
        //
        // The server row already exists at this point: a local Room failure must NOT
        // turn a delivered message into a user-visible send failure (which would
        // invite a resend with a new clientId and create a duplicate). Log the cache
        // miss through diagnostics and return the successful message.
        runCatching { messageDao.insertMessage(insertedMsg.toEntity()) }
            .onFailure {
                ProtocolDiagnostics.increment("send.localCacheFail")
                WhisperErrorMapper.log(it, "send.localCache")
            }

        // Invalidate conversation cache so the chats list refreshes
        invalidateConversationsCache()

        clearMsg
    }

    /** Encrypts image bytes on-device, then uploads only ciphertext through the authenticated Edge Function. */
    suspend fun sendEncryptedImage(
        receiverId: String,
        imageBytes: ByteArray,
        mimeType: String,
        expiresAfterSeconds: Long? = null,
        replyToId: String? = null,
    ): Result<WhisperMessage> = runCatching {
        // DEV-SPOOF gate: sandboxed Whisper never uploads ciphertext.
        try {
            if (settingsRepository.isSandboxNow(DevToolId.WHISPER.prefKey)) {
                android.util.Log.w("DevSpoof", "Blocked Whisper sendEncryptedImage — sandbox active (local only)")
                throw com.frerox.toolz.data.developer.SpoofSandboxException(com.frerox.toolz.data.developer.DevToolId.WHISPER)
            }
        } catch (e: com.frerox.toolz.data.developer.SpoofSandboxException) { throw e } catch (_: Exception) { }
        require(mimeType in SUPPORTED_IMAGE_TYPES) { "Whisper supports JPEG, PNG, and WebP images." }
        require(expiresAfterSeconds == null || expiresAfterSeconds in MIN_IMAGE_EXPIRY_SECONDS..MAX_IMAGE_EXPIRY_SECONDS) {
            "Disappearing images must expire between 1 minute and 180 days."
        }
        val myIdNow = myId
        if (myIdNow.isBlank()) error("User not authenticated")
        // V2-FIX (reviewwhisper.md) L-15: hoist the same block-status checks sendMessage
        // performs ABOVE the ciphertext upload — a blocked pair previously burned
        // bandwidth storing an encrypted blob host-side before failing on send.
        if (isUserBlockedByMe(receiverId)) {
            error("You have blocked this user. Unblock to send messages.")
        }
        if (isUserBlockedByOther(receiverId)) {
            error("You have been blocked by this user.")
        }
        val receiverProfile = getProfile(receiverId, forceRefresh = true).getOrNull()
            ?: error("Secure image delivery is unavailable because this user has no encryption key.")
        // Heal-then-recheck (same adjudication as text sends): a cert-chained
        // rotation adopts here, so the chain filter below keeps the candidate
        // instead of failing an image the text path would have sent.
        if (!resolveSendTrust(receiverId, receiverProfile)) {
            error("Partner key changed. Review the safety number before sending.")
        }
        val knownImg = keyTrustStore.knownKey(receiverId)
        val rawImg = recipientKeyCandidates(receiverId).toMutableMap()
        // Explicit loop (not associateWith): record fetch is suspend.
        // The pinned key needs no cert (kept unconditionally by the
        // chain filter) — skip its round trip on the send hot path.
        val imgRecords = LinkedHashMap<String, WireProtocol.RotationCertRecord?>(rawImg.size)
        for (pub in rawImg.values) {
            imgRecords[pub] = if (pub == knownImg) null else rotationCertRecordFor(pub)
        }
        val imgCandidates = filterKeysChainedToPinned(
            knownImg, rawImg, imgRecords,
            pinnedSignerB64 = keyTrustStore.pinnedSigner(receiverId),
            lastCounter = lastRotationCounterFor(receiverId),
            signerCandidates = rotationSignerCandidates(receiverId),
        ).toMutableMap()
        if (rawImg.size > imgCandidates.size) {
            ProtocolDiagnostics.increment("send.unchainedKeyDropped")
            if (receiveKeyNotified.add("$receiverId|img-key-changed")) _receiveKeyChanged.tryEmit(receiverId)
            error("Partner key changed. Review the safety number before sending.")
        }
        if (imgCandidates.isEmpty()) error("Secure image delivery is unavailable because this user has no encryption key.")
        val imgEntries = imgCandidates.mapNotNull { (kid, pub) ->
            crypto.encryptAttachment(imageBytes, pub, myIdNow, receiverId)?.let {
                Triple(kid, it.second, android.util.Base64.encodeToString(it.first, android.util.Base64.NO_WRAP))
            }
        }.ifEmpty { error("This image is too large or could not be encrypted.") }
        // V6-R5 FIX (#1): self-addressed copy. The recipient-key copies are only
        // re-openable by the sender while the exact partner pub used stays known —
        // after ANY partner rotation the sender could never display their own sent
        // image again ("very long loading → Couldn't load", sender-only). A copy
        // sealed to OUR OWN current public key makes the sender view deterministic;
        // receivers skip this entry by kid-match (they don't hold our private key).
        val allEntries = buildList {
            addAll(imgEntries)
            crypto.getPublicKeyBase64()?.let { ownPub ->
                crypto.encryptAttachment(imageBytes, ownPub, myIdNow, receiverId)?.let { sealed ->
                    val kid = WhisperEnvelope.keyId(ownPub)
                    if (none { it.first == kid }) {
                        add(Triple(
                            kid,
                            sealed.second,
                            android.util.Base64.encodeToString(sealed.first, android.util.Base64.NO_WRAP),
                        ))
                    }
                }
            }
        }
        // Never `!!` on wire encoding: a null envelope must fail the send with a
        // user-visible error, not crash the process after the upload path begins.
        val envelope = WhisperEnvelope.encode(allEntries, crypto.getPublicKeyBase64())
            ?: error("This image could not be encrypted for delivery.")
        val cipherBytes = envelope.toByteArray(Charsets.UTF_8)
        val iv = IV_ENVELOPE
        
        val (uploadUrl, attachmentId) = encryptedImageHost.upload(
            cipherBytes = cipherBytes,
            name = "whisper_${System.currentTimeMillis()}",
            expirationSeconds = expiresAfterSeconds,
        ).getOrThrow()
        
        val expiresAt = expiresAfterSeconds?.let { java.time.Instant.now().epochSecond + it }
        val attachment = WhisperImageAttachment(
            url = uploadUrl,
            iv = iv,
            mimeType = mimeType,
            attachmentId = attachmentId,
            expiresAtEpochSeconds = expiresAt,
            sizeBytes = imageBytes.size,
        )
        try {
            sendMessage(receiverId, attachment.toMessageContent(), replyToId).getOrThrow()
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Cancellation can race a server insert; never delete a blob that may
            // already be referenced by a delivered message.
            throw e
        } catch (t: Throwable) {
            // sendMessage only fails BEFORE the server row exists (local cache writes
            // after a successful insert are non-fatal now), so this ciphertext will
            // never be reachable: delete it instead of leaking an orphan blob.
            runCatching { encryptedImageHost.delete(uploadUrl, attachmentId) }
                .onFailure { ProtocolDiagnostics.increment("imgSend.orphanDeleteFail") }
            throw t
        }
    }

    suspend fun downloadEncryptedImage(
        attachment: WhisperImageAttachment,
        peerId: String?,
        peerPublicKey: String?,
        // V3-FIX (scoped legacy-AAD retirement): creation time of the message carrying
        // this attachment; scopes crypto's constant-AAD legacy retry to pre-cutoff
        // images only. Default = never-legacy for any caller that cannot date the row.
        messageCreatedAtEpochMs: Long = Long.MAX_VALUE,
    ): Result<ByteArray> = runCatching {
        if (attachment.expiresAtEpochSeconds != null && java.time.Instant.now().epochSecond >= attachment.expiresAtEpochSeconds) {
            error("This disappearing image has expired.")
        }
        // V6-R4: stage timings in the diagnostics buffer — "very long loading then
        // Couldn't load" reports need the failing STAGE, not just the exception class.
        val t0 = System.currentTimeMillis()
        val rawBytes = encryptedImageHost.download(attachment.url).getOrThrow()
        ProtocolDiagnostics.log("img: downloaded ${rawBytes.size}B in ${System.currentTimeMillis() - t0}ms")

        // 1. Attempt to decode via lossless PNG transport (ImgBB host)
        // V3-FIX (task F): thread the device pixel budget through decode() — low-RAM
        // devices now cap at 4 MP instead of the blanket 8 MP default. The default
        // parameter on decode() is kept so unit tests without a Context still compile.
        val decodedPng = WhisperImageCipherTransport.decode(
            rawBytes,
            WhisperImageCipherTransport.maxPixelsForDevice(appContext),
        )
        val candidateCipher = decodedPng ?: rawBytes

        // 2. Decrypt bound to the original direction. The AAD binds (senderId, receiverId),
        // so we MUST try both real orderings: the partner sent it to me (peer, me), or I
        // sent it to the partner (me, peer). decryptAttachment also keeps an internal
        // constant-AAD fallback for legacy rows created before direction binding.
        val myIdNow = myId
        // V3-FIX: forward the message timestamp so the fallback stays pre-cutoff-only.
        fun tryDecrypt(bytes: ByteArray, iv: String?, sender: String, receiver: String, pub: String) =
            crypto.decryptAttachment(bytes, iv ?: attachment.iv, pub, sender, receiver, messageCreatedAtEpochMs)

        // V5.2: try EVERY plausible partner public key, not just the one handed in —
        // stale pins must never decide whether an image opens.
        // V6-R5 FIX (#1): include OUR OWN public key as a candidate — the envelope now
        // carries a self-addressed copy so senders can always re-open their own sends.
        val peerCandidates = buildList {
            add(peerPublicKey)
            peerId?.takeIf { it != myIdNow }?.let {
                add(peerKeys.value[it])
                add(peerKeyFor(it))
            }
            add(crypto.getPublicKeyBase64())
        }.filterNotNull().distinct()

        val envelopeEntries = runCatching {
            WhisperEnvelope.decode(candidateCipher.decodeToString())
                ?: decodedPng?.let { WhisperEnvelope.decode(rawBytes.decodeToString()) }
        }.getOrNull()

        // V6-R7: in-band sender key joins the trial set (same rationale as text path).
        val inBandPub = runCatching {
            WhisperEnvelope.inBandSenderKey(candidateCipher.decodeToString())
                ?: decodedPng?.let { WhisperEnvelope.inBandSenderKey(rawBytes.decodeToString()) }
        }.getOrNull()
        val baseCandidates = (peerCandidates + listOfNotNull(inBandPub)).distinct()

        val ownKid = WhisperEnvelope.ownKid(crypto)

        // V6-R3 FIX (field report "image sending damaged"): after a partner rotates,
        // every LOCAL view of their key can be stale simultaneously. The whole matrix
        // is therefore one retryable attempt; on total failure we force ONE fresh
        // profile fetch and retry before surfacing the honest failure.
        fun attempt(candidates: List<String>): ByteArray? {
            // V6-R5 FIX (#1): explicit DIRECTION PAIRS. The old "sent-by-me" family was
            // Triple(myId, "", pub) whose empty-receiver resolution produced an impossible
            // (me, me) AAD — own sent images only ever opened via the legacy fallback.
            val directions: List<Pair<String, String>> = buildList {
                if (!peerId.isNullOrBlank() && peerId != myIdNow) {
                    add(peerId to myIdNow)  // partner's sends: AAD (partner, me)
                    add(myIdNow to peerId)  // MY sends:        AAD (me, partner)
                }
                add("" to myIdNow)          // legacy constant-direction rows
            }
            return if (envelopeEntries != null) {
                envelopeEntries.firstNotNullOfOrNull { (kid, ivB64, ctB64) ->
                    val bytes = runCatching {
                        android.util.Base64.decode(ctB64, android.util.Base64.NO_WRAP)
                    }.getOrNull() ?: return@firstNotNullOfOrNull null
                    val pubs = when {
                        kid == ownKid || peerId.isNullOrBlank() || peerId == myIdNow -> candidates
                        else -> candidates.filter { WhisperEnvelope.keyId(it) == kid }.ifEmpty { candidates }
                    }
                    pubs.firstNotNullOfOrNull { pub ->
                        directions.firstNotNullOfOrNull { (sender, receiver) ->
                            tryDecrypt(
                                bytes, ivB64,
                                sender.ifEmpty { peerId ?: "" },
                                receiver,
                                pub,
                            )
                        } ?: runCatching {
                            // direct direction attempt with this pub
                            crypto.decryptAttachment(bytes, ivB64, pub, peerId ?: myIdNow, myIdNow, messageCreatedAtEpochMs)
                        }.getOrNull()
                    }
                }
            } else {
                candidates.firstNotNullOfOrNull { pub ->
                    directions.firstNotNullOfOrNull { (sender, receiver) ->
                        tryDecrypt(candidateCipher, null, sender.ifEmpty { peerId ?: "" }, receiver, pub)
                    }
                } ?: decodedPng?.let {
                    candidates.firstNotNullOfOrNull { pub ->
                        directions.firstNotNullOfOrNull { (sender, receiver) ->
                            tryDecrypt(rawBytes, null, sender.ifEmpty { peerId ?: "" }, receiver, pub)
                        }
                    }
                }
            }
        }

        var decrypted = attempt(baseCandidates)
        if (decrypted == null && !peerId.isNullOrBlank() && peerId != myIdNow) {
            val fresh = getProfile(peerId, forceRefresh = true).getOrNull()?.publicKey
            if (fresh != null && fresh !in baseCandidates) {
                ProtocolDiagnostics.log("imageHeal: retrying with freshly fetched partner key")
                decrypted = attempt(baseCandidates + fresh)
            }
        }
        decrypted ?: run {
            ProtocolDiagnostics.increment("image.decryptFail")
            ProtocolDiagnostics.log(
                "img: decrypt FAILED after ${System.currentTimeMillis() - t0}ms — entries=${envelopeEntries?.size ?: 0}, candidates=${peerCandidates.size}, png=${decodedPng != null}",
            )
            error("Unable to decrypt this image on this device.")
        }
    }


    /** True when the server rejected an insert because the row already exists (idempotent client UUID retry). */
    private fun isDuplicateKeyError(e: Throwable): Boolean =
        (e is io.github.jan.supabase.exceptions.RestException && e.statusCode == 409) ||
            e.message?.contains("duplicate key", ignoreCase = true) == true ||
            e.message?.contains("23505") == true

    /**
     * V2-FIX (reviewwhisper.md) L-21: single builder for the authoritative cached row of a
     * delivered queue entry — previously duplicated verbatim in the success and
     * duplicate-key branches and able to drift apart silently.
     */
    private fun deliveredRowFor(queued: WhisperQueuedMessage): WhisperMessage = WhisperMessage(
        id = queued.clientId,
        senderId = queued.senderId,
        receiverId = queued.receiverId,
        content = queued.encryptedContent,
        contentIv = queued.contentIv,
        replyToId = queued.replyToId,
        createdAt = queued.createdAt
    )

    /** Commits a delivered queue entry into the Room cache, replacing the pending ghost row. */
    private suspend fun commitDeliveredRow(queued: WhisperQueuedMessage) {
        runCatchingCE { messageDao.deleteMessage(queued.clientId) }
        runCatchingCE { messageDao.insertMessage(deliveredRowFor(queued).toEntity()) }
    }

    /** Replays only this signed-in user's ciphertext outbox; safe to call repeatedly. */
    suspend fun flushOutgoingMessages(): Int {
        if (myId.isBlank()) return 0
        return flushMutex.withLock {
            var delivered = 0
            outgoingQueue.entries().filter { it.senderId == myId && it.groupId == null }.forEach { queued ->
                if (queued.attempts >= 8) {
                    android.util.Log.w("WhisperRepo", "Dropping undeliverable queued message after ${queued.attempts} attempts")
                    outgoingQueue.remove(queued.clientId)
                    // Surface the permanent loss so the UI can toast it instead of silently
                    // swallowing the user's message.
                    outgoingQueue.noteDropped(queued.clientId)
                    return@forEach
                }
                // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around suspend call.
                val result = runCatchingCE {
                    db.from("messages").insert(
                        WhisperMessageInsert(
                            id = queued.clientId,
                            senderId = queued.senderId,
                            receiverId = queued.receiverId,
                            content = queued.encryptedContent,
                            contentIv = queued.contentIv,
                            replyToId = queued.replyToId,
                            createdAt = queued.createdAt,
                        )
                    )
                }
                if (result.isSuccess || result.exceptionOrNull()?.let { isDuplicateKeyError(it) } == true) {
                    if (result.isFailure) {
                        // The row already exists server-side (a prior attempt delivered it but
                        // the response was lost): treat as delivered, never duplicate.
                        android.util.Log.i("WhisperRepo", "Queued message already delivered server-side")
                    }
                    outgoingQueue.remove(queued.clientId)
                    // Remove the pending ghost row from Room and insert authoritative ciphertext
                    // so UI shows it even before getMessages realtime catch-up.
                    commitDeliveredRow(queued)
                    delivered++
                } else {
                    outgoingQueue.replace(queued.copy(attempts = queued.attempts + 1))
                }
            }
            if (delivered > 0) invalidateConversationsCache()
            delivered
        }
    }

    // ─────────────────────────────────────────────────────────────
    // REACTIONS
    // ─────────────────────────────────────────────────────────────

    suspend fun toggleReaction(messageId: String, emoji: String, otherUserId: String? = null): Result<Unit> = runCatching {
        if (messageId.isBlank()) return@runCatching
        val existing = db.from("message_reactions").select {
            filter {
                eq("message_id", messageId)
                eq("user_id", myId)
                eq("emoji", emoji)
            }
        }.decodeList<WhisperMessageReactionRow>().firstOrNull()

        if (existing != null) {
            db.from("message_reactions").delete {
                filter { eq("id", existing.id) }
            }
        } else {
            // V2-FIX (reviewwhisper.md) R-M8: a concurrent device may insert the same
            // reaction between our SELECT and INSERT — duplicate key then means
            // "already reacted", so the toggle must proceed to the DELETE path instead
            // of surfacing an error.
            val inserted = runCatchingCE {
                db.from("message_reactions").insert(
                    WhisperMessageReactionInsert(messageId = messageId, userId = myId, emoji = emoji)
                )
            }
            val insertError = inserted.exceptionOrNull()
            when {
                inserted.isSuccess -> Unit
                insertError != null && isDuplicateKeyError(insertError) -> {
                    db.from("message_reactions").delete {
                        filter {
                            eq("user_id", myId)
                            eq("message_id", messageId)
                            eq("emoji", emoji)
                        }
                    }
                }
                else -> throw insertError ?: IllegalStateException("Reaction toggle failed")
            }
        }

        // V2-FIX (reviewwhisper.md) R-M1: dead reaction_update broadcast removed — it was
        // consumed nowhere and leaked interaction metadata. Reactions propagate via the
        // Postgres Changes subscription in subscribeToChat.
    }

    suspend fun getReactionsForMessages(messageIds: List<String>): Result<Map<String, List<WhisperReactionSummary>>> = runCatching {
        if (messageIds.isEmpty()) return@runCatching emptyMap()
        val rows = db.from("message_reactions").select {
            filter {
                isIn("message_id", messageIds)
            }
        }.decodeList<WhisperMessageReactionRow>()

        val result = mutableMapOf<String, MutableList<WhisperReactionSummary>>()
        val groupedByMsg = rows.groupBy { it.messageId }
        for ((msgId, msgRows) in groupedByMsg) {
            val byEmoji = msgRows.groupBy { it.emoji }
            val summaries = byEmoji.map { (emoji, rList) ->
                WhisperReactionSummary(
                    emoji = emoji,
                    count = rList.size,
                    userIds = rList.map { it.userId },
                    reactedByMe = rList.any { it.userId == myId }
                )
            }
            result[msgId] = summaries.toMutableList()
        }
        result
    }

    // H-5 FIX (reviewwhisper.md): the unused `senderDisplayName` parameter was removed —
    // it invited drift with WhisperTombstone.CONTENT_PREFIX while the server write only
    // ever used DISPLAY_TEXT. The tombstone is written from the single shared constant.
    suspend fun deleteMessageForEveryone(messageId: String, otherUserId: String): Result<Unit> = runCatching {
        // A message still in the local outbox was never delivered server-side: drop it
        // locally instead of attempting a server tombstone that cannot match a row.
        // (Client ids are now plain UUIDs, so also check queue membership directly.)
        if (messageId.startsWith("queued_") || outgoingQueue.entries().any { it.clientId == messageId }) {
            outgoingQueue.remove(messageId)
            messageDao.deleteMessage(messageId)
            forgetSelfRead(messageId)
            invalidateConversationsCache()
            return@runCatching
        }

        // 1. Fetch message to check for attachments. Room holds ciphertext, so decrypt with
        // the accepted peer key before parsing the attachment envelope.
        fun attachmentOf(m: WhisperMessage): WhisperImageAttachment? {
            val raw = if (m.contentIv != null) {
                // V3-FIX: pass the row's createdAt so the legacy fallback stays pre-cutoff-only.
                crypto.decryptMessage(
                    m.content, m.contentIv, peerKeyFor(otherUserId), m.senderId, m.receiverId,
                    WhisperMessageEntity.parseSortEpoch(m.createdAt),
                ) ?: m.content
            } else m.content
            return WhisperImageAttachment.fromMessageContent(raw)
        }
        val message = messageDao.getMessageById(messageId)
        var attachment: WhisperImageAttachment? = message?.let { attachmentOf(it.toModel()) }
        if (attachment == null) {
            // V2-FIX (reviewwhisper.md) R-M3: the Room row may be missing or undecryptable
            // (evicted cache / other device). Own sent rows are RLS-visible — fetch the
            // row server-side and retry decryption before giving up on blob deletion.
            // If still undecryptable, log and continue with the tombstone.
            val remoteRow = runCatchingCE {
                db.from("messages").select {
                    filter { eq("id", messageId); eq("sender_id", myId) }
                    limit(1)
                }.decodeList<WhisperMessage>().firstOrNull()
            }.getOrNull()
            attachment = remoteRow?.let(::attachmentOf)
            if (remoteRow != null && attachment == null) {
                android.util.Log.w("WhisperRepo", "deleteMessageForEveryone: attachment content still undecryptable; continuing with tombstone only")
            }
        }
        
        // 2. Update database with tombstone, selecting back the rows it affected so a
        // mismatch (0 rows) is surfaced instead of silently "succeeding".
        val tombstone = WhisperTombstone.DISPLAY_TEXT
        val updated = db.from("messages").update(
            buildJsonObject {
                put("content", tombstone)
                put("content_iv", null as String?)
            }
        ) {
            filter {
                eq("id", messageId)
                eq("sender_id", myId)
            }
            select()
        }.decodeList<WhisperMessage>()
        
        // 3. Erase from local cache only when the server accepted the tombstone.
        if (updated.isNotEmpty()) {
            messageDao.deleteMessage(messageId)
            forgetSelfRead(messageId)
            invalidateConversationsCache()
            // 4. Only now delete remote attachment — if tombstone RLS rejects (0 rows),
            // the blob must remain so a retry can still succeed.
            attachment?.let { att ->
                // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around suspend call.
                runCatchingCE { encryptedImageHost.delete(att.url, att.attachmentId) }
            }
        } else {
            error("This message could not be deleted. It may have been removed already.")
        }
    }

    suspend fun deleteMessageForMe(messageId: String): Result<Unit> = runCatching {
        if (messageId.isBlank()) return@runCatching
        // 1. Mark as deleted locally (commit on IO) and mirror remotely so eviction never resurrects
        deletedStore.markMessageDeletedSuspend(messageId)
        // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around suspend call.
        runCatchingCE { syncDeletedTombstonesRemote(listOf(messageId)) }
        // 2. Erase from local Room cache
        messageDao.deleteMessage(messageId)
        forgetSelfRead(messageId)
        // 3. Invalidate conversation cache
        invalidateConversationsCache()
    }

    /** V6-R7 (#cache): persist last-known reactions for a cached row (instant re-entry). */
    suspend fun cacheReactions(messageId: String, summaries: List<WhisperReactionSummary>) {
        runCatchingCE { messageDao.updateReactionsJson(messageId, WhisperMessageEntity.encodeReactions(summaries)) }
    }

    suspend fun markMessagesAsRead(senderId: String): Result<Unit> = runCatching {
        // FIX: optimistic local update first — prevents ghost unread if server is
        // slow/fails (previously server-first left local stale and badge re-appeared).
        messageDao.markAsRead(senderId, myId)
        invalidateConversationsCache()
        val readSenderId = uuidOrNull(senderId)
        val readReceiverId = uuidOrNull(myId)
        if (readSenderId != null && readReceiverId != null) {
            try {
                db.from("messages").update({ set("is_read", true) }) {
                    filter { eq("sender_id", readSenderId); eq("receiver_id", readReceiverId); eq("is_read", false) }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                ProtocolDiagnostics.increment("markRead.serverFailed")
                // Keep local as read; server will converge on next sync/heartbeat.
                android.util.Log.w("WhisperRepo", "markAsRead server update failed, local kept as read" + ": ${e.javaClass.simpleName}")
            }
        }
    }

    /**
     * Realtime decrypt with TOFU: try the trusted (accepted) key first; only on a FIRST
     * contact (no trusted key yet) fetch the fresh server key once; anything else renders
     * as a neutral placeholder instead of chasing profiles or leaking raw ciphertext.
     */
    private suspend fun decryptRealtimeMessage(msg: WhisperMessage, peerId: String): String {
        // Server rows carry no version column; infer from wire shape.
        val wireVersion = when {
            com.frerox.toolz.data.whisper.session.WhisperV3Codec.isV3(msg.content) ->
                WhisperProtocolConfig.RATCHET_PROTOCOL_VERSION
            WhisperEnvelope.isEnvelope(msg.content) -> WhisperEnvelope.VERSION
            else -> 0
        }
        // FIX-1: only a v3 frame proves the peer can parse v3. An envelope v2
        // proves nothing about v3 capability — recording it as floor=2 permanently
        // deadlocked ratchet-first (shouldUseV3 false forever after any history
        // render). Live v3 frames still record, everything else is ignored.
        if (wireVersion == WhisperProtocolConfig.RATCHET_PROTOCOL_VERSION && msg.senderId != myId) {
            recordPeerProtocolFloor(peerId, wireVersion)
        }
        // Audit A-5 envelope proof: wireVersion==2 alone proves NOTHING about
        // v3 capability (FIX-1). Record proven=2 only when the peer has no
        // live session, is not already proven, AND the bundle fetch fails
        // specifically at identity-binding/prekey absence (pre-v3 client).
        if (wireVersion == WhisperEnvelope.VERSION && msg.senderId != myId &&
            sessionStore.load(peerId) == null &&
            keyTrustStore.provenVersion(peerId) != 2
        ) {
            val bundleError = sessionFactory
                .fetchAndVerifyBundle(peerId, consumeOpk = false)
                .exceptionOrNull()
            val bundleProofMsg = bundleError?.message.orEmpty()
            if (bundleError != null &&
                (bundleProofMsg.contains("identity binding", ignoreCase = true) ||
                    bundleProofMsg.contains("prekey bundle", ignoreCase = true))
            ) {
                recordProvenEnvelopeOnly(peerId)
            }
        }
        if (msg.isDeletedForEveryone) {
            // Audit M9: central tombstone forget — every lane funnels through
            // here, so vault/self-read copies die with the server tombstone.
            forgetSelfRead(msg.id)
            return msg.content
        }
        if (msg.contentIv == null && !WhisperEnvelope.isEnvelope(msg.content)) return msg.content
        // SELF-READ: the server echoes our own row back to this device. The sender's
        // ratchet cannot re-open it, so attempting the normal path here painted the
        // locked placeholder for a frame (and permanently in push/restore lanes)
        // before the Room emission healed it. Resolve from the memo/self copy first.
        if (msg.senderId == myId) {
            val memoHit = synchronized(sentV3PlaintextMemo) { sentV3PlaintextMemo[msg.id] }
            val own = memoHit
                ?: runCatchingCE { selfReadStore.recall(myId, msg.id) }.getOrNull()
            if (own != null) {
                if (memoHit == null) {
                    synchronized(sentV3PlaintextMemo) { sentV3PlaintextMemo[msg.id] = own }
                }
                return own
            }
        }
        // V3-FIX: date the row once — scopes the legacy fallback to pre-cutoff messages.
        val createdAtEpochMs = WhisperMessageEntity.parseSortEpoch(msg.createdAt)
        // V5.1: never give up on the first (possibly stale) pin — retry against a
        // freshly fetched key and ADOPT it when it opens the message. This is the
        // anti-"rotate on both devices" fix for the live path.
        val trusted = peerKeyFor(peerId)
        val direct = decryptUnified(
            rawContent = msg.content,
            ivMark = msg.contentIv,
            partnerId = peerId,
            msgSenderId = msg.senderId,
            msgReceiverId = msg.receiverId,
            createdAtEpochMs = createdAtEpochMs,
        )
        if (direct != null) {
            if (msg.senderId != myId) rememberIncomingAsync(msg.id, direct, msg.content)
            return direct
        }

        val fresh = getProfile(peerId, forceRefresh = true).getOrNull()?.publicKey
        if (fresh != null && fresh != trusted) {
            val retried = decryptUnified(
                rawContent = msg.content,
                ivMark = msg.contentIv,
                partnerId = peerId,
                msgSenderId = msg.senderId,
                msgReceiverId = msg.receiverId,
                createdAtEpochMs = createdAtEpochMs,
                extraFreshPeerKey = fresh,
            )
            if (retried != null) {
                // Phase-1A PROOF-GATED adoption: a successful trial decrypt with a
                // fresh/in-band key is NOT trust — it only proves the sender holds
                // the matching private half, not that the key is the pinned
                // identity. Pin it ONLY when it equals the pin (no-op) or chains
                // via a valid rotation cert; verified peers never auto-adopt.
                // Trial plaintext is still returned (availability), but trust
                // stays fail-closed and the key-change warning fires.
                val record = rotationCertRecordFor(fresh)
                val chained = trusted != null && record != null &&
                    chainedRotation(peerId, trusted, fresh, record)
                if (trusted == null) {
                    // First-contact TOFU: no pin yet, safe to pin the proven key.
                    runCatchingCE { keyTrustStore.rememberKey(peerId, fresh) }
                    cachePeerKey(peerId, fresh)
                    ProtocolDiagnostics.increment("key.adoptedByProof")
                } else if (!keyTrustStore.isVerified(peerId) && chained && record != null) {
                    runCatchingCE {
                        keyTrustStore.rememberRotatedKey(peerId, fresh, record.counter)
                    }
                    cachePeerKey(peerId, fresh)
                    ProtocolDiagnostics.increment("key.adoptedByProof")
                } else {
                    ProtocolDiagnostics.log("key.adoptBlocked: trial opened but no cert/verified for ${peerId.take(6)}…")
                    if (receiveKeyNotified.add("$peerId|$fresh")) _receiveKeyChanged.tryEmit(peerId)
                }
                if (msg.senderId != myId) rememberIncomingAsync(msg.id, retried, msg.content)
                return retried
            }
        }
        // V5.2 out-of-the-box: incoming mail we cannot open means OUR published key is
        // stale — republish now so the partner's NEXT message opens without any manual
        // step. (The current message may stay locked; that ciphertext predates the fix.)
        runCatching {
            if (msg.senderId != myId) republishLocalKeyIfStale()
        }
        // History vault: this device opened the frame before, so serve that copy
        // instead of a permanent lock (e.g. after a session reset or re-install).
        val vaultHit = runCatchingCE { plaintextVault.recall(myId, msg.id) }.getOrNull()
        if (vaultHit != null) {
            ProtocolDiagnostics.increment("vault.hit")
            return vaultHit
        }
        return oldKeyPlaceholder()
    }

    /**
     * Dual-Channel Realtime Chat Flow:
     * Combines Supabase Realtime Broadcast (<50ms) + Postgres Changes for messages and reactions.
     */
    fun subscribeToChat(otherUserId: String): Flow<WhisperChatEvent> = callbackFlow {
        // V2-FIX (reviewwhisper.md) R-M4: buffer enlarged (256) so a slow UI collector
        // cannot silently drop realtime events via a failed trySend on the default
        // 64-slot rendezvous channel; every failed delivery is now logged too.
        val currentId = myId
        if (currentId.isEmpty() || otherUserId.isEmpty()) {
            close()
            return@callbackFlow
        }

        val convoKey = conversationKey(currentId, otherUserId)
        // V2-FIX (reviewwhisper.md) R-M2: this Postgres-changes lane previously shared
        // the "chat_<conversationKey>" name with broadcast-lane channels, so two lanes
        // could remove each other's cached channel object (orphaned subscriptions).
        // The chat subscription now owns a distinct "chatpg_" namespace.
        val channelName = "chatpg_$convoKey"

        // CRITICAL: Supabase caches channel objects. If we get a cached channel that's already
        // subscribed, calling postgresChangeFlow will crash. We MUST remove any existing channel
        // first to ensure we start with a clean, unsubscribed channel object.
        channelMutex.withLock {
            broadcastChannelCache[channelName]?.let {
                // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around suspend call.
                ProtocolDiagnostics.log("rt.teardown[$channelName]: pre-subscribe-clean(chatpg)")
                runCatchingCE { realtime.removeChannel(it) }
                broadcastChannelCache.remove(channelName)
            }
        }
        
        val channel = supabase.channel(channelName)

        // V6-R5: shared realtime-activity clock — updated by BOTH postgres collectors
        // below and read by the polling fallback. Declared before the collectors.
        val lastRealtimeEventAtMs = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())

        // Listen for Postgres Changes on messages. Realtime broadcasts are deliberately
        // NOT consumed: they cannot prove sender identity and are therefore never used as
        // a message source, cache fill, or notification trigger.
        //
        // P0-2 FIX (reviewwhisper.md): both flows now carry SERVER-SIDE filters instead of
        // streaming every RLS-visible row of the whole table and filtering client-side.
        // Realtime supports a single-column filter per subscription, so the conversation is
        // expressed as TWO subscriptions on one channel; RLS guarantees rows outside this
        // conversation can never appear under these filters:
        //   • partner → me:      sender_id = otherUserId  (∩ RLS: receiver_id = me)
        //   • me → partner:      receiver_id = otherUserId (∩ RLS: sender_id = me)
        val incomingChanges = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "messages"
            // Single-column filter per subscription (API constraint); RLS supplies the
            // receiver_id = auth.uid() half of the conjunction.
            filter("sender_id", FilterOperator.EQ, otherUserId)
        }
        val outgoingChanges = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "messages"
            filter("receiver_id", FilterOperator.EQ, otherUserId)
        }
        val pMsgJob = launch {
            merge(incomingChanges, outgoingChanges).collect { action ->
                try {
                    if (action != null) lastRealtimeEventAtMs.set(System.currentTimeMillis())
                    val msg = when (action) {
                        is PostgresAction.Insert -> action.decodeRecord<WhisperMessage>()
                        is PostgresAction.Update -> action.decodeRecord<WhisperMessage>()
                        is PostgresAction.Delete -> action.decodeOldRecord<WhisperMessage>()
                        else -> null
                    }
                    if (msg != null && (
                        (msg.senderId == otherUserId && msg.receiverId == myId) ||
                        (msg.senderId == myId && msg.receiverId == otherUserId)
                    )) {
                        if (isUserBlockedByMe(msg.senderId)) return@collect

                        // Hard server-side row deletion: mirror it in the cache immediately.
                        if (action is PostgresAction.Delete) {
                            launch {
                                messageDao.deleteMessage(msg.id)
                                forgetSelfRead(msg.id)
                            }
                            // V2-FIX (reviewwhisper.md) R-M4: log failed deliveries instead of dropping silently.
                            if (shouldEmitMessage(msg.id)) {
                                if (trySend(WhisperChatEvent.DeleteEvent(msg.id)).isFailure) {
                                    android.util.Log.w("WhisperRepo", "DeleteEvent dropped (collector slow or closed)")
                                }
                            }
                            return@collect
                        }

                        // Decrypt with the trusted key only (TOFU): a changed key can never
                        // silently decrypt material, and decrypt failures never leak ciphertext.
                        val decrypted = decryptRealtimeMessage(msg, otherUserId)

                        val finalMsg = msg.copy(content = decrypted)
                        
                        // Sync ciphertext to cache in background (never the decrypted plaintext).
                        // Tombstones erase the row; delete-for-me tombstones must never resurrect
                        // through a realtime Update, so skipped rows are simply not re-inserted.
                        launch {
                            when {
                                msg.isDeletedForEveryone -> {
                                    messageDao.deleteMessage(msg.id)
                                    forgetSelfRead(msg.id)
                                }
                                deletedStore.isMessageDeleted(msg.id) -> Unit
                                else -> messageDao.insertMessage(msg.toEntity())
                            }
                        }

                        // Tombstone updates bypass the dedupe window (a message emitted
                        // minutes earlier must still surface its deletion), and so do all
                        // UPDATE events: read-receipt flips typically land within seconds of
                        // the INSERT and must never be swallowed by the 30 s dedupe window.
                        if (action is PostgresAction.Update || msg.isDeletedForEveryone || shouldEmitMessage(msg.id)) {
                            // V2-FIX (reviewwhisper.md) R-M4: log failed deliveries instead of dropping silently.
                            if (trySend(WhisperChatEvent.MessageEvent(finalMsg)).isFailure) {
                                android.util.Log.w("WhisperRepo", "MessageEvent dropped (collector slow or closed)")
                            }
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("WhisperRepo", "Postgres message realtime error: ${e.javaClass.simpleName}" + ": ${e.javaClass.simpleName}")
                }
            }
        }

        // Listen for Postgres Changes on message_reactions
        val postgresReactionChanges = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "message_reactions"
        }
        val pReactionJob = launch {
            postgresReactionChanges.collect { action ->
                try {
                    if (action != null) lastRealtimeEventAtMs.set(System.currentTimeMillis())
                    val row = when (action) {
                        is PostgresAction.Insert -> action.decodeRecord<WhisperMessageReactionRow>()
                        is PostgresAction.Update -> action.decodeRecord<WhisperMessageReactionRow>()
                        is PostgresAction.Delete -> action.decodeOldRecord<WhisperMessageReactionRow>()
                        else -> null
                    }
                    if (row != null) {
                        // V2-FIX (reviewwhisper.md) R-M4: log failed deliveries instead of dropping silently.
                        if (trySend(WhisperChatEvent.ReactionEvent(row.messageId, row.userId, row.emoji)).isFailure) {
                            android.util.Log.w("WhisperRepo", "ReactionEvent dropped (collector slow or closed)")
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("WhisperRepo", "Postgres reaction realtime error: ${e.javaClass.simpleName}" + ": ${e.javaClass.simpleName}")
                }
            }
        }

        channel.subscribe()
        channelMutex.withLock {
            broadcastChannelCache[channelName] = channel
        }
        // V6-R3: auto-heal dropped realtime channels (messages + reactions).
        val healthJob = watchChannelHealth(this, channelName, channel)

        // ── V6-R4 POLLING FALLBACK (field report: live lanes dead until re-entry) ──
        // Websocket delivery must never be a single point of failure. While the
        // channel is NOT subscribed, this lane polls recent rows over REST and emits
        // the SAME events the realtime collector would — new messages, read-receipt
        // flips, tombstones and authoritative reaction snapshots.
        //
        // V6-R5 FIX (#3), two blind spots removed:
        //  1. SEED SWALLOW — the first pass used to silently mark rows "seen", so any
        //     message arriving between screen-open and the first tick was never emitted
        //     (exact "must re-enter the chat" symptom). Rows newer than [flowStartMs]
        //     now ALWAYS emit, even during seeding.
        //  2. STATUS TRUST — polling was skipped while status *claimed* SUBSCRIBED; a
        //     half-dead socket silenced everything. Suppression is now activity-based:
        //     poll whenever no realtime event has landed for >15s.
        val seenState = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Boolean>>()
        val reactionSig = java.util.concurrent.ConcurrentHashMap<String, String>()
        val flowStartMs = System.currentTimeMillis()
        var seeded = false
        var lastStatusSubscribed = false
        // P5: quiet backoff — 3s under activity (identical SLA to before), 6s/12s when
        // consecutive passes find nothing new.
        val pollBackoff = QuietBackoff(listOf(3_000L, 6_000L, 12_000L), tag = "chat")
        val pollJob = launch {
            while (isActive) {
                // V6-R7: 3s cadence + 5s activity window — worst-case delivery gap for
                // ANY lane failure drops to ~3s while a healthy socket still costs zero.
                // P5: idle stretches lengthen the cadence; any observed change resets it.
                kotlinx.coroutines.delay(pollBackoff.delayMs())
                try {
                    val nowSubscribed =
                        channel.status.value == io.github.jan.supabase.realtime.RealtimeChannel.Status.SUBSCRIBED
                    // V6-R6: recovery catch-up — the moment the socket lane comes back,
                    // run one immediate diff so nothing delivered server-side during
                    // the outage waits for the next cadence tick.
                    val justRecovered = nowSubscribed && !lastStatusSubscribed
                    lastStatusSubscribed = nowSubscribed
                    if (!justRecovered &&
                        System.currentTimeMillis() - lastRealtimeEventAtMs.get() < 5_000
                    ) {
                        continue
                    }
                    ProtocolDiagnostics.increment("rt.pollTick")
                    var sawChange = false
                    val rows = retryWithBackoff(times = 2, initialDelayMs = 200, maxDelayMs = 400) {
                        db.from("messages").select {
                            filter {
                                or {
                                    and { eq("sender_id", currentId); eq("receiver_id", otherUserId) }
                                    and { eq("sender_id", otherUserId); eq("receiver_id", currentId) }
                                }
                            }
                            order("created_at", Order.DESCENDING)
                            limit(30)
                        }.decodeList<WhisperMessage>()
                    }
                    for (msg in rows.reversed()) {
                        if (deletedStore.isMessageDeleted(msg.id)) continue
                        if (msg.isDeletedForEveryone) {
                            if (seenState.remove(msg.id) != null) {
                                messageDao.deleteMessage(msg.id)
                                forgetSelfRead(msg.id)
                                trySend(WhisperChatEvent.DeleteEvent(msg.id))
                            }
                            continue
                        }
                        val stateKey = msg.content to msg.isRead
                        val prev = seenState.put(msg.id, stateKey)
                        if (prev == stateKey && seeded) continue // unchanged, already emitted
                        sawChange = true
                        if (!seeded && prev == null) {
                            // Seed pass: emit ONLY rows that arrived after the flow
                            // started; pre-existing history was already rendered.
                            val arrivedAfterOpen = runCatching {
                                WhisperMessageEntity.parseSortEpoch(msg.createdAt) > flowStartMs
                            }.getOrDefault(false)
                            if (!arrivedAfterOpen) continue
                        }
                        val decrypted = decryptRealtimeMessage(msg, otherUserId)
                        val finalMsg = msg.copy(content = decrypted)
                        launch {
                            if (!deletedStore.isMessageDeleted(msg.id)) {
                                messageDao.insertMessage(msg.toEntity())
                            }
                        }
                        if (prev != null || shouldEmitMessage(msg.id)) {
                            trySend(WhisperChatEvent.MessageEvent(finalMsg))
                        }
                    }
                    seeded = true
                    // Authoritative reaction snapshots for everything on screen.
                    val ids = seenState.keys.toList()
                    if (ids.isNotEmpty()) {
                        val map = getReactionsForMessages(ids).getOrDefault(emptyMap())
                        for ((mid, summaries) in map) {
                            val sig = summaries.joinToString("|") { s ->
                                "${s.emoji}:${s.userIds.sorted().joinToString(",")}"
                            }
                            if (reactionSig.put(mid, sig) != sig && summaries.isNotEmpty()) {
                                sawChange = true
                                trySend(WhisperChatEvent.ReactionSnapshotEvent(mid, summaries))
                            }
                        }
                    }
                    // P5: feed the adaptive cadence.
                    if (sawChange) pollBackoff.onActivity() else pollBackoff.onQuiet()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ProtocolDiagnostics.increment("rt.pollError")
                    android.util.Log.w("WhisperRepo", "chat poll failed: ${e.javaClass.simpleName}")
                }
            }
        }

        awaitClose {
            healthJob.cancel()
            pollJob.cancel()
            pMsgJob.cancel()
            pReactionJob.cancel()
            // H-1 FIX: appScope, not ProducerScope — the flow scope is already cancelled
            // when this callback runs, so a plain launch here would never execute.
            appScope.launch {
                removeCachedChannel(channelName, channel)
            }
        }
    }.buffer(capacity = 256)

    fun subscribeToIncomingMessages(userId: String): Flow<WhisperMessage> = callbackFlow {
        // V2-FIX (reviewwhisper.md) R-M4: buffer enlarged + failed deliveries logged
        // (see subscribeToChat).
        if (userId.isEmpty()) {
            close()
            return@callbackFlow
        }

        val channelName = "whisper-user-inbox-$userId"
        channelMutex.withLock {
            broadcastChannelCache[channelName]?.let {
                // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around suspend call.
                ProtocolDiagnostics.log("rt.teardown[$channelName]: pre-subscribe-clean(inbox)")
                runCatchingCE { realtime.removeChannel(it) }
            }
            broadcastChannelCache.remove(channelName)
        }

        val channel = supabase.channel(channelName)

        // Listen to database messages table changes. Realtime broadcasts are deliberately
        // NOT consumed: they cannot prove sender identity and are never used as a
        // message source or notification trigger.
        //
        // P0-2 FIX: scoped server-side to rows involving [userId] via two single-column
        // filters (Realtime allows one column filter per subscription). RLS constrains
        // visibility, so the pair exactly covers "every message this user participates in"
        // instead of the whole table.
        val asReceiverChanges = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "messages"
            filter("receiver_id", FilterOperator.EQ, userId)
        }
        val asSenderChanges = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "messages"
            filter("sender_id", FilterOperator.EQ, userId)
        }
        // V6-R7 parity with the chat poller: a shared realtime-activity clock.
        // Channel status alone lies when the socket is half-dead; polling is
        // suppressed only while real events are actually landing.
        val lastRealtimeEventAtMs = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())
        // Shared seen-state across realtime dbJob and inboxPollJob so an Insert
        // delivered over the socket is never re-emitted 30s later by the REST poller
        // as a duplicate ghost notification once shouldEmitMessage()'s short TTL expires.
        val inboxSeen = java.util.concurrent.ConcurrentHashMap<String, Boolean>() // id -> isRead
        val dbJob = launch {
            merge(asReceiverChanges, asSenderChanges).collect { action ->
                try {
                    lastRealtimeEventAtMs.set(System.currentTimeMillis())
                    val msg = when (action) {
                        is PostgresAction.Insert -> action.decodeRecord<WhisperMessage>()
                        is PostgresAction.Update -> action.decodeRecord<WhisperMessage>()
                        else -> null
                    }
                    if (msg != null && (msg.receiverId == userId || msg.senderId == userId)) {
                        if (isUserBlockedByMe(msg.senderId)) return@collect
                        // Never surface or re-notify a message the user deleted for themselves.
                        if (deletedStore.isMessageDeleted(msg.id)) return@collect

                        val prevRead = inboxSeen.put(msg.id, msg.isRead)
                        if (action is PostgresAction.Update) {
                            val isMeaningfulUpdate = prevRead != msg.isRead || msg.isDeletedForEveryone
                            if (!isMeaningfulUpdate) return@collect
                        }

                        val otherId = if (msg.senderId == userId) msg.receiverId else msg.senderId

                        // Decrypt with the trusted key only (TOFU); first contact fetches
                        // the fresh key once, otherwise the placeholder is shown.
                        val decrypted = decryptRealtimeMessage(msg, otherId)

                        if (action is PostgresAction.Update) {
                            recentlyEmittedMessageIds[msg.id] = System.currentTimeMillis()
                            if (trySend(msg.copy(content = decrypted)).isFailure) {
                                android.util.Log.w("WhisperRepo", "Incoming message update dropped (collector slow or closed)")
                            }
                        } else if (shouldEmitMessage(msg.id)) {
                            // V2-FIX (reviewwhisper.md) R-M4: log failed deliveries instead of dropping silently.
                            if (trySend(msg.copy(content = decrypted)).isFailure) {
                                android.util.Log.w("WhisperRepo", "Incoming message event dropped (collector slow or closed)")
                            }
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("WhisperRepo", "Realtime collect error: ${e.javaClass.simpleName}" + ": ${e.javaClass.simpleName}")
                }
            }
        }

        channel.subscribe()
        channelMutex.withLock {
            broadcastChannelCache[channelName] = channel
        }
        // V6-R3: auto-heal dropped realtime channels (inbox lane).
        val healthJob = watchChannelHealth(this, channelName, channel)

        // ── V6-R7 NOTIFICATION SOLIDITY: inbox poll fallback ──
        // Missed notifications were reported repeatedly. Same contract as the chat
        // poller: while no realtime event has landed for >10s, REST-poll recent rows
        // and emit anything NEW through this flow — the collector above applies its
        // existing notification rules (mute/hidden/current-chat) unchanged.
        var lastInboxStatusSubscribed = false
        var inboxSeeded = false
        val inboxFlowStartMs = System.currentTimeMillis()
        // FIX: faster fallback for notifications (was 8s, now 3s base) — delayed
        // notifications were reported when FCM + realtime both missed.
        val inboxBackoff = QuietBackoff(listOf(3_000L, 8_000L, 16_000L), tag = "inbox")
        val inboxPollJob = launch {
            while (isActive) {
                kotlinx.coroutines.delay(inboxBackoff.delayMs())
                try {
                    val nowSubscribed =
                        channel.status.value == io.github.jan.supabase.realtime.RealtimeChannel.Status.SUBSCRIBED
                    val justRecovered = nowSubscribed && !lastInboxStatusSubscribed
                    lastInboxStatusSubscribed = nowSubscribed
                    // V6-R7 FIX: same 5s activity window as the chat poller. The
                    // previous status-based skip trusted a half-dead socket and
                    // silenced notifications until the screen was reopened.
                    if (!justRecovered &&
                        System.currentTimeMillis() - lastRealtimeEventAtMs.get() < 5_000
                    ) {
                        continue
                    }
                    if (!dbJob.isActive) continue
                    ProtocolDiagnostics.increment("inbox.pollTick")
                    var sawChange = false
                    val rows = runCatchingCE {
                        db.from("messages").select {
                            filter { or { eq("sender_id", userId); eq("receiver_id", userId) } }
                            order("created_at", Order.DESCENDING)
                            limit(30)
                        }.decodeList<WhisperMessage>()
                    }.getOrDefault(emptyList())
                    for (msg in rows.reversed()) {
                        if (msg.id.isBlank() || deletedStore.isMessageDeleted(msg.id)) continue
                        val prev = inboxSeen.put(msg.id, msg.isRead)
                        if (prev != null && prev == msg.isRead) continue
                        // V6-R5 SEED-SWALLOW FIX: the first pass used to silently mark
                        // everything seen, dropping messages that arrived between flow
                        // start and the first tick. Emit rows newer than flowStartMs.
                        if (!inboxSeeded && prev == null) {
                            val graceStartMs = if (!msg.isRead && msg.receiverId == userId) {
                                inboxFlowStartMs - 15_000L
                            } else {
                                inboxFlowStartMs
                            }
                            val arrivedAfterOpen = runCatching {
                                WhisperMessageEntity.parseSortEpoch(msg.createdAt) > graceStartMs
                            }.getOrDefault(false)
                            if (!arrivedAfterOpen) continue
                        }
                        val isNewMessage = prev == null
                        val isReadFlip = prev != null && prev != msg.isRead
                        // P5: a read-flip or brand-new row is activity for the cadence.
                        sawChange = true
                        inboxBackoff.onActivity()
                        // FIX: read flips must bypass dedupe (shouldEmit blocks within 30s)
                        // so the UI can immediately clear badge/notification instead of
                        // ghosting as unread for 30s.
                        if (isReadFlip) {
                            recentlyEmittedMessageIds[msg.id] = System.currentTimeMillis()
                            trySend(msg)
                        } else if (isNewMessage) {
                            if (shouldEmitMessage(msg.id)) trySend(msg)
                        }
                    }
                    inboxSeeded = true
                    if (!sawChange) inboxBackoff.onQuiet()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    ProtocolDiagnostics.increment("inbox.pollError")
                }
            }
        }

        awaitClose {
            healthJob.cancel()
            inboxPollJob.cancel()
            dbJob.cancel()
            // H-1 FIX: see subscribeToChat — cleanup must survive collection cancellation.
            appScope.launch {
                removeCachedChannel(channelName, channel)
            }
        }
    }.buffer(capacity = 256)


    // CLEAR CHAT
    suspend fun clearMessagesForRange(
        otherUserId: String,
        fromIso: String? = null,
        toIso: String? = null
    ): Result<List<WhisperMessage>> = runCatching {
        val currentId = myId
        if (currentId.isBlank()) return Result.success(emptyList())

        // Paginated select to avoid silent truncation (was single limit 500 → 600-msg history left 100 resurrecting).
        // "clear history" must remove partner's messages locally too, not just my sent rows.
        val allToDelete = mutableListOf<WhisperMessage>()
        var page = 0
        while (true) {
            val batch = db.from("messages").select {
                filter {
                    or {
                        and { eq("sender_id", currentId); eq("receiver_id", otherUserId) }
                        and { eq("sender_id", otherUserId); eq("receiver_id", currentId) }
                    }
                    if (fromIso != null) gte("created_at", fromIso)
                    if (toIso != null) lte("created_at", toIso)
                }
                range((page * 500L), ((page + 1) * 500L - 1))
            }.decodeList<WhisperMessage>()
            if (batch.isEmpty()) break
            allToDelete.addAll(batch)
            if (batch.size < 500) break
            page++
            if (page > 100) break // safety cap 50k — covers hoarders, prevents infinite loop on stable feed
        }

        val toDeleteIds = allToDelete.map { it.id }.filter { it.isNotBlank() }
        // V6-R6 SCOPE FIX: clearing history is now STRICTLY LOCAL — the partner's view
        // is untouched. The old flow deleted MY sent rows server-side, which erased
        // them from the partner's chat too (they were my rows, after all). Now:
        //   - local tombstones (per-user, persistent) hide everything on THIS device;
        //   - remote per-user tombstone mirror kept ONLY for this account's own
        //     reinstall consistency (partner never reads another user's rows);
        //   - NO server message deletion at all.
        if (toDeleteIds.isNotEmpty()) {
            // Await durability before erasing Room — otherwise reload could resurrect.
            deletedStore.markMessagesDeletedSuspend(toDeleteIds)
            runCatchingCE { syncDeletedTombstonesRemote(toDeleteIds) }
            toDeleteIds.forEach { messageDao.deleteMessage(it) }
            runCatchingCE { selfReadStore.forgetMany(currentId, toDeleteIds) }
            runCatchingCE { plaintextVault.forgetMany(currentId, toDeleteIds) }
        }
        invalidateConversationsCache()
        allToDelete
    }

    // ── Server tombstones: mirror local deletes so eviction never resurrects ──
    @Serializable
    private data class TombstoneRow(@SerialName("message_id") val messageId: String)

    private suspend fun syncDeletedTombstonesRemote(messageIds: List<String>) {
        if (messageIds.isEmpty() || myId.isBlank()) return
        val rows = messageIds.filter { it.isNotBlank() }.map { mapOf("user_id" to myId, "message_id" to it) }
        // Upsert idempotently; ignore RLS/unique errors (best-effort, local is authoritative)
        for (chunk in rows.chunked(200)) {
            // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around suspend call.
            runCatchingCE { db.from("whisper_deleted_tombstones").upsert(chunk) }
        }
    }

    private suspend fun removeRemoteTombstones(messageIds: List<String>) {
        if (messageIds.isEmpty() || myId.isBlank()) return
        for (chunk in messageIds.filter { it.isNotBlank() }.chunked(200)) {
            // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around suspend call.
            runCatchingCE { db.from("whisper_deleted_tombstones").delete { filter { isIn("message_id", chunk) } } }
        }
    }

    suspend fun pullRemoteTombstones(): Result<Unit> = runCatchingCE {
        if (myId.isBlank()) return@runCatchingCE
        // V2-FIX (reviewwhisper.md) L-19: paginate — a >500-row tombstone table used to be
        // silently truncated, resurrecting cleared messages after reinstall.
        var page = 0
        while (true) {
            val rows = db.from("whisper_deleted_tombstones").select {
                filter { eq("user_id", myId) }
                range(page * 500L, ((page + 1) * 500L - 1))
            }.decodeList<TombstoneRow>()
            if (rows.isEmpty()) break
            deletedStore.markMessagesDeletedSuspend(rows.map { it.messageId })
            if (rows.size < 500) break
            page++
        }
    }

    suspend fun restoreMessages(messages: List<WhisperMessage>): Result<Unit> = runCatching {
        if (messages.isEmpty()) return@runCatching
        // P2 FIX: Ensure caller passes ciphertext (undo path does). Plaintext must never resurrect.
        messages.forEach { msg ->
            require(msg.contentIv != null || WhisperTombstone.isTombstone(msg.content) || msg.content == WhisperTombstone.LEGACY_ENCRYPTED) {
                "restoreMessages requires ciphertext: id=${msg.id} has plain content without IV/tombstone"
            }
        }
        // RLS only allows inserting rows I authored (sender_id = auth.uid()), so a clear-chat
        // undo can NEVER re-insert the partner's rows server-side. Order matters:
        //  1. Re-insert MY rows first — if this fails (offline etc.) nothing else changed,
        //     so the undo bar stays alive and the user can retry within the window.
        //  2. Remove my tombstones for ALL ids — always permitted by RLS (own rows), and
        //     required so eviction/reinstall cannot re-delete what we just restored.
        //  3. Restore locally: partner rows resurrect from the Room cache only.
        val mine = messages.filter { it.senderId == myId }
        if (mine.isNotEmpty()) {
            fun insertFor(msg: WhisperMessage) = WhisperMessageInsert(
                id = msg.id,
                senderId = msg.senderId,
                receiverId = msg.receiverId,
                content = msg.content,
                contentIv = msg.contentIv,
                isRead = msg.isRead,
                createdAt = msg.createdAt
            )
            // V2-FIX (reviewwhisper.md) R-M5: make restore idempotent — a duplicate-key
            // error means some/all of MY rows already exist server-side from an earlier
            // attempt; replay one row at a time so genuinely-new rows still land while
            // duplicates are treated as already-done instead of failing the batch.
            val batchInsert = runCatchingCE { db.from("messages").insert(mine.map { insertFor(it) }) }
            val batchError = batchInsert.exceptionOrNull()
            when {
                batchInsert.isSuccess -> Unit
                batchError != null && isDuplicateKeyError(batchError) ->
                    mine.forEach { msg ->
                        val single = runCatchingCE { db.from("messages").insert(listOf(insertFor(msg))) }
                        val singleError = single.exceptionOrNull()
                        if (singleError != null && !isDuplicateKeyError(singleError)) throw singleError
                    }
                else -> throw batchError ?: IllegalStateException("restoreMessages failed")
            }
        }
        removeRemoteTombstones(messages.map { it.id })
        deletedStore.unmarkMessagesDeleted(messages.map { it.id })
        // Restore ALL rows locally (mine + partner's) from the persisted undo buffer;
        // partner rows live only on this device since RLS forbids re-inserting them server-side.
        // M-12 FIX (reviewwhisper.md): restored partner rows are marked unread — the old
        // code resurrected stale read receipts that had already been reported server-side.
        messageDao.insertMessages(messages.map { msg ->
            if (msg.senderId == myId) msg.toEntity() else msg.copy(isRead = false).toEntity()
        })
        invalidateConversationsCache()
    }

    /**
     * Resolves partner profiles (and the blocker set) in ONE query pair instead of an
     * N+1 fan of per-user requests. Keeps the same in-memory side effects as getProfile
     * (profile cache + peer key cache) so decryption behavior is unchanged.
     */
    internal suspend fun batchProfilesById(userIds: List<String>): Pair<Set<String>, Map<String, WhisperProfile>> {
        if (userIds.isEmpty()) return emptySet<String>() to emptyMap()
        // Blocks + profiles are independent selects — run them concurrently
        // (this pair was paid sequentially up to 3x per hub open). A profiles
        // failure still propagates (audit R-H2 below); blocks failure degrades empty.
        val (blockedPartnerIds, profilesById) = coroutineScope {
            val blockedDeferred = async {
                runCatching {
                    db.from("whisper_blocks").select { filter { eq("blocker_id", myId) } }
                        .decodeList<WhisperBlock>().map { it.blockedId }.toSet()
                }.getOrDefault(emptySet())
            }
            val profilesDeferred = async {
                db.from("profiles").select { filter { isIn("id", userIds) } }
                    .decodeList<WhisperProfile>().associateBy { it.id }
            }
            blockedDeferred.await() to profilesDeferred.await()
        }

        profilesById.values.forEach { profile ->
            cacheProfile(profile.id, profile)
            cachePeerKey(profile.id, profile.publicKey)
        }
        return blockedPartnerIds to profilesById
    }

    suspend fun getConversations(forceRefresh: Boolean = false): Result<List<WhisperConversation>> = runCatching {
        val currentId = myId
        if (currentId.isBlank()) return Result.success(emptyList())

        val now = System.currentTimeMillis()
        if (!forceRefresh) conversationsCache?.let { cached ->
            if (now - cached.at < CONVERSATIONS_CACHE_TTL) return Result.success(cached.value)
        }
        @Serializable
        data class ConvRow(
            @SerialName("partner_id") val partnerId: String = "",
            @SerialName("last_content") val lastContent: String = "",
            @SerialName("last_content_iv") val lastContentIv: String? = null,
            @SerialName("last_created_at") val lastCreatedAt: String = "",
            @SerialName("unread_count") val unreadCount: Long = 0,
        )

        // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around the suspend RPC call.
        val rows = runCatchingCE {
            db.rpc("get_conversations", buildJsonObject { put("p_user_id", currentId) })
                .decodeList<ConvRow>()
        }.getOrNull()

        if (rows != null) {
            // Batch the block + profile lookups into single queries instead of N+1 per row.
            val (blockedPartnerIds, profilesById) = batchProfilesById(rows.map { it.partnerId })
            val conversations = mutableListOf<WhisperConversation>()
            for (row in rows) {
                if (row.partnerId in blockedPartnerIds) continue
                val profile = profilesById[row.partnerId] ?: continue
                val decryptedContent = if (WhisperTombstone.isTombstone(row.lastContent)) {
                    WhisperTombstone.DISPLAY_TEXT
                } else if (row.lastContentIv != null) {
                    // TOFU-consistent with getMessages: prefer the ACCEPTED trusted key so a
                    // changed (possibly malicious) server key can never silently decrypt the
                    // preview; fall back to the fresh key only on true first contact.
                    // M-2 FIX: routed through the memoized decrypt — the double direction
                    // attempt used to cost two full ECDH derives per conversation row.
                    // V3-FIX: lastCreatedAt scopes the legacy fallback to pre-cutoff rows.
                    // V6-R2: previewKey removed — decryptUnified resolves keys internally;
                    // the variable was dead and its TOFU comment misleading.
                    //
                    // OWN-PREVIEW: the RPC row carries no message id, so an own sent v3
                    // frame is resolved by ciphertext hash from the sealed self-read copy.
                    // Without this the user's own latest message previewed as locked.
                    val ownPreview = if (row.lastContentIv == IV_V3) {
                        runCatchingCE { selfReadStore.recallByCiphertext(myId, row.lastContent) }.getOrNull()
                    } else {
                        null
                    }
                    ownPreview ?: if (row.lastContentIv == IV_V3 || profile.publicKey != null) {
                        val createdAtEpochMs = WhisperMessageEntity.parseSortEpoch(row.lastCreatedAt)
                        runCatchingCE {
                            val primary = decryptUnified(row.lastContent, row.lastContentIv, row.partnerId, row.partnerId, myId, createdAtEpochMs)
                            if (primary != null || row.lastContentIv == IV_V3) primary
                            else decryptUnified(row.lastContent, row.lastContentIv, row.partnerId, myId, row.partnerId, createdAtEpochMs)
                        }.getOrNull()
                    } else {
                        null
                    } ?: runCatchingCE {
                        // Vault: a message this device already opened can preview
                        // correctly even after its session was lost.
                        plaintextVault.recallByCiphertext(myId, row.lastContent)
                    }.getOrNull() ?: WhisperTombstone.LOCKED_PLACEHOLDER
                } else WhisperTombstone.LEGACY_ENCRYPTED

                // V2-FIX (reviewwhisper.md) L-24: renamed — "fake" implied mock/test data.
                val previewMsg = WhisperMessage(
                    id = "",
                    senderId = row.partnerId,
                    receiverId = myId,
                    content = decryptedContent,
                    isRead = row.unreadCount == 0L,
                    createdAt = row.lastCreatedAt,
                )
                conversations.add(WhisperConversation(profile, previewMsg, row.unreadCount.toInt()))
            }
            // Accepted friends must appear in Messages even before the first message:
            // append empty-preview placeholders after the real threads.
            mergeAcceptedFriendConversations(conversations, blockedPartnerIds, profilesById)
        } else {
            // Fallback when RPC is unavailable: paginate instead of truncating at 200, otherwise
            // users with >200 messages silently lose conversations.
            // P1-13 FIX: Cap raised from 2000 to 10000 (20 pages) to cover power users.
            val allMessages = mutableListOf<WhisperMessage>()
            var fbPage = 0
            while (allMessages.size < 10000) {
                val batch = db.from("messages")
                    .select {
                        filter {
                            or {
                                eq("sender_id", myId)
                                eq("receiver_id", myId)
                            }
                        }
                        order("created_at", Order.DESCENDING)
                        range((fbPage * 500L), ((fbPage + 1) * 500L - 1))
                    }
                    .decodeList<WhisperMessage>()
                if (batch.isEmpty()) break
                allMessages.addAll(batch)
                if (batch.size < 500) break
                fbPage++
                if (fbPage > 19) break // cap 10000, enough to rebuild convos for hoarders
            }

            val grouped = allMessages.groupBy { msg ->
                if (msg.senderId == myId) msg.receiverId else msg.senderId
            }
            // Batch the block + profile lookups into single queries instead of N+1 per row.
            val (blockedPartnerIds, profilesById) = batchProfilesById(grouped.keys.toList())
            val conversations = mutableListOf<WhisperConversation>()
            for ((partnerId, msgs) in grouped) {
                if (partnerId in blockedPartnerIds) continue
                val visibleMsgs = msgs.filter { !deletedStore.isMessageDeleted(it.id) }
                if (visibleMsgs.isEmpty()) continue
                val profile = profilesById[partnerId] ?: continue
                val lastMsg = visibleMsgs.first()
                // TOFU-consistent preview decryption (see RPC path above).
                val decryptedContent = if (lastMsg.isDeletedForEveryone) {
                    WhisperTombstone.DISPLAY_TEXT
                } else if (lastMsg.contentIv != null) {
                    // V2-FIX (reviewwhisper.md) L-22: route the fallback preview decryption
                    // through decryptMemoized like the RPC path — every hub rebuild used to
                    // pay a full ECDH derive per conversation for the same cached ciphertext.
                    // Actual direction first, then the reversed fallback for legacy rows.
                    // V3-FIX: createdAt scopes the legacy fallback to pre-cutoff rows.
                    // OWN-PREVIEW: own rows have a sealed self copy (the sender's ratchet
                    // cannot re-open them); resolve it before the key paths.
                    val ownPreview = if (lastMsg.senderId == myId) {
                        runCatchingCE { selfReadStore.recall(myId, lastMsg.id) }.getOrNull()
                    } else {
                        null
                    }
                    ownPreview ?: if ((peerKeyFor(partnerId) ?: profile.publicKey) != null) {
                        val previewEpochMs = WhisperMessageEntity.parseSortEpoch(lastMsg.createdAt)
                        runCatchingCE {
                            decryptUnified(lastMsg.content, lastMsg.contentIv, partnerId, lastMsg.senderId, lastMsg.receiverId, previewEpochMs)
                                ?: decryptUnified(lastMsg.content, lastMsg.contentIv, partnerId, lastMsg.receiverId, lastMsg.senderId, previewEpochMs)
                        }.getOrNull()
                    } else {
                        null
                    } ?: runCatchingCE {
                        plaintextVault.recallByCiphertext(myId, lastMsg.content)
                    }.getOrNull() ?: WhisperTombstone.LOCKED_PLACEHOLDER
                } else WhisperTombstone.LEGACY_ENCRYPTED

                val unread = visibleMsgs.count { it.receiverId == myId && !it.isRead }
                conversations.add(WhisperConversation(profile, lastMsg.copy(content = decryptedContent), unread))
            }
            val sorted = conversations.sortedByDescending { it.lastMessage.createdAt }
            // Same placeholder contract as the RPC branch; keep them after real threads.
            mergeAcceptedFriendConversations(sorted, blockedPartnerIds, profilesById)
        }.also { result ->
            conversationsCache = ConversationsCacheEntry(result, System.currentTimeMillis())
        }
    }


    // V2-FIX (reviewwhisper.md) R-M1: typing/presence BROADCAST emissions removed — they
    // were consumed nowhere meaningful and leaked interaction metadata (who types to whom,
    // when devices go online/offline) to anyone guessing the channel name. Presence stays
    // authoritative via profiles.last_seen_at ([updateLastSeen]); the subscribe flows below
    // keep their public Flow APIs but now rely on authenticated Postgres/DB data only.
    // ── V6-R5 (#4): DB-backed typing signal (see 20260831_whisper_typing_signal.sql) ──

    private val typingSignalLastSentAtMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Throttled to ~1 write per 4s while typing; token is opaque random per write. */
    private suspend fun sendTypingSignalDb(receiverId: String) {
        uuidOrNull(receiverId) ?: return
        uuidOrNull(myId) ?: return
        val now = System.currentTimeMillis()
        if (now - (typingSignalLastSentAtMs[receiverId] ?: 0L) < 3_000) return
        typingSignalLastSentAtMs[receiverId] = now
        runCatchingCE {
            db.from("whisper_typing_signals").upsert(
                mapOf(
                    "sender_id" to myId,
                    "receiver_id" to receiverId,
                    "signal" to java.util.UUID.randomUUID().toString().replace("-", ""),
                    "updated_at" to java.time.OffsetDateTime.now().toString(),
                ),
            )
        }.onFailure { ProtocolDiagnostics.increment("typing.dbWriteFail") }
    }

    private suspend fun clearTypingSignalDb(receiverId: String) {
        uuidOrNull(receiverId) ?: return
        uuidOrNull(myId) ?: return
        if (typingSignalLastSentAtMs.remove(receiverId) == null) return // never sent → nothing to clear
        runCatchingCE {
            db.from("whisper_typing_signals").delete {
                filter { eq("sender_id", myId); eq("receiver_id", receiverId) }
            }
        }
    }

    @Serializable
    private data class TypingSignalRow(
        @SerialName("signal") val signal: String,
        @SerialName("updated_at") val updatedAt: String,
    )

    /**
     * Receiver half of the DB-backed typing lane: REST read of the partner's row.
     * A row younger than [TYPING_SIGNAL_FRESH_MS] means the partner is typing.
     * Returns null when the row is absent/unreadable; age decides liveness —
     * a crashed sender needs no cleanup write since the row simply goes stale.
     */
    private suspend fun readTypingSignal(receiverId: String): Boolean? {
        // No session yet (myId "") or unresolved partner: skip the request
        // entirely — null maps to "not typing" in the poll loop.
        val senderId = uuidOrNull(receiverId) ?: return null
        val myUuid = uuidOrNull(myId) ?: return null
        return runCatchingCE {
            db.from("whisper_typing_signals").select {
                filter { eq("sender_id", senderId); eq("receiver_id", myUuid) }
                limit(1)
            }.decodeList<TypingSignalRow>().firstOrNull()
        }.getOrNull()?.let { row ->
            runCatching {
                val age = System.currentTimeMillis() -
                    java.time.OffsetDateTime.parse(row.updatedAt).toInstant().toEpochMilli()
                age in 0..TYPING_SIGNAL_FRESH_MS
            }.getOrDefault(false)
        }
    }

    suspend fun sendTypingStatus(targetUserId: String, isTyping: Boolean) {
        // DEV-SPOOF gate: no typing signals leave the device in sandbox.
        try {
            if (settingsRepository.isSandboxNow(DevToolId.WHISPER.prefKey)) return
        } catch (_: Exception) { }
        // V4-FIX (field report): typing died when the plaintext R-M1 emissions were
        // removed. Restored with an ENCRYPTED payload — the boolean is sealed with the
        // pairwise attachment cipher (bound AAD), so eavesdroppers on the public
        // channel see random bytes and outsiders cannot forge valid events.
        runCatching {
            // V6-R5 (#4): DB-backed signal — reliable even when broadcasts die.
            if (isTyping) sendTypingSignalDb(targetUserId) else clearTypingSignalDb(targetUserId)
            // V6-R3: cached read (no RPC when fresh) keeps the candidate keys from
            // going fully stale across the partner's rotation — sealing typing pings
            // to a long-expired key made receivers skip them by kid-match alone.
            getProfile(targetUserId).getOrNull()
            // V5: seal the typing ping for EVERY known recipient key so key drift can
            // never silently kill typing again.
            val candidates = recipientKeyCandidates(targetUserId)
            if (candidates.isEmpty()) return
            val plain = buildJsonObject {
                put("is_typing", isTyping)
                put("ts", java.time.Instant.now().toEpochMilli())
            }.toString().toByteArray()
            val entries = candidates.mapNotNull { (kid, pub) ->
                crypto.encryptAttachment(plain, pub, myId, targetUserId)?.let {
                    Triple(kid, it.second, android.util.Base64.encodeToString(it.first, android.util.Base64.NO_WRAP))
                }
            }
            if (entries.isEmpty()) return
            // A null envelope means no entry was encodable; skip this typing beat
            // instead of throwing through the broadcast path.
            val envelope = WhisperEnvelope.encode(entries, crypto.getPublicKeyBase64()) ?: return
            val channel = getOrJoinBroadcastChannel("typing_" + conversationKey(myId, targetUserId))
            channel.broadcast(
                event = "typing",
                payload = BroadcastPayload.Json(buildJsonObject { put("env", envelope) }),
            )
        }
    }

    fun subscribeToTypingStatus(otherUserId: String): Flow<Boolean> = callbackFlow {
        val name = "typing_" + conversationKey(myId, otherUserId)
        val channel = getOrJoinBroadcastChannel(name)
        val broadcasts = channel.broadcastFlow("typing")
        // V6-R3: broadcast channels die with the socket just like postgres lanes —
        // heal them identically or typing indicators silently vanish.
        val healthJob = watchChannelHealth(this, name, channel)

        // V6-R5 (#4): PRIMARY typing lane — poll the DB signal. Deterministic and
        // socket-independent; the broadcast collector below stays as a fast-path.
        //
        // P5 ADAPTIVE CADENCE: fast (1.5s) while the socket lane is healthy AND
        // recently delivered something typing-related; otherwise a calm 10s heartbeat.
        // Correctness is preserved by two facts: (a) senders ALSO broadcast instantly,
        // so a healthy socket delivers the indicator via the fast path regardless of
        // cadence, and (b) any state CHANGE (either lane) re-arms fast polling. The
        // old fixed 1.5s REST write-read loop ran unconditionally per open chat —
        // this removes ~97% of those calls during idle chats without weakening the
        // V6-R5 reliability fix (DB remains the source of truth).
        var lastEmittedTyping: Boolean? = null
        val lastTypingLaneEventAtMs = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())
        fun armFastTypingPolling() { lastTypingLaneEventAtMs.set(System.currentTimeMillis()) }
        fun emitTyping(value: Boolean) {
            if (value != lastEmittedTyping) {
                lastEmittedTyping = value
                armFastTypingPolling()
                trySend(value)
            }
        }
        val dbPollJob = launch {
            while (isActive) {
                val laneHealthy = channel.status.value ==
                    io.github.jan.supabase.realtime.RealtimeChannel.Status.SUBSCRIBED
                val recentLaneEvent =
                    System.currentTimeMillis() - lastTypingLaneEventAtMs.get() < 30_000
                kotlinx.coroutines.delay(if (laneHealthy && recentLaneEvent) 1_500L else 10_000L)
                try {
                    // V6-R6: null (no/stale row) must map to FALSE and be emitted —
                    // skipping null froze the indicator "on" whenever the sender's
                    // clear-delete landed without a broadcast to carry the false.
                    emitTyping(readTypingSignal(otherUserId) == true)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    ProtocolDiagnostics.increment("typing.pollError")
                }
            }
        }
        val job = launch { broadcasts.collect { rb ->
            try {
                val outer = (rb.payload as? BroadcastPayload.Json)?.value?.jsonObject ?: return@collect
                val env = outer["env"]?.jsonPrimitive?.content ?: return@collect
                val entries = WhisperEnvelope.decode(env) ?: return@collect
                if (isUserBlockedByMe(otherUserId)) return@collect
                // Open with whichever of OUR keys the sender sealed for; only a holder
                // of the pairwise secret can produce ciphertext that authenticates.
                val ownKid = WhisperEnvelope.ownKid(crypto) ?: return@collect
                val entry = entries.firstOrNull { it.first == ownKid } ?: return@collect
                fun openWith(pub: String?) = pub?.let {
                    crypto.decryptAttachment(
                        cipherBytes = android.util.Base64.decode(entry.third, android.util.Base64.NO_WRAP),
                        ivBase64 = entry.second,
                        senderPublicKeyBase64 = it,
                        senderId = otherUserId,
                        receiverId = myId,
                        messageCreatedAtEpochMs = System.currentTimeMillis(),
                    )
                }
                // V6-R3 FIX (field report "typing indicators vanished"): the sender may
                // have sealed to a NEWER key than any local view holds after their
                // rotation. Try every local candidate, then force ONE fresh profile
                // fetch and retry before giving up.
                val candidates = buildList {
                    add(peerKeys.value[otherUserId])
                    add(peerKeyFor(otherUserId))
                    add(WhisperEnvelope.inBandSenderKey(env)) // V6-R7
                }.filterNotNull().distinct()
                var plain = candidates.firstNotNullOfOrNull(::openWith)
                if (plain == null) {
                    val fresh = getProfile(otherUserId, forceRefresh = true).getOrNull()?.publicKey
                    if (fresh != null && fresh !in candidates) {
                        plain = openWith(fresh)
                    }
                }
                plain ?: return@collect
                // P5: a live typing broadcast re-arms fast DB polling too.
                armFastTypingPolling()
                val isTyping = Json.parseToJsonElement(plain.decodeToString()).jsonObject["is_typing"]?.jsonPrimitive?.booleanOrNull ?: false
                emitTyping(isTyping)
            } catch (_: Exception) { }
        } }
        awaitClose {
            healthJob.cancel()
            dbPollJob.cancel()
            job.cancel(); appScope.launch { removeCachedChannel(name, channel) }
        }
    }

    suspend fun sendPresence(targetUserId: String, isOnline: Boolean) {
        // Intentional no-op (broadcast emission removed); callers keep last_seen_at fresh
        // via [updateLastSeen] instead.
    }

    fun subscribeToPresence(otherUserId: String): Flow<Pair<Boolean, String?>> = callbackFlow {
        val name = "presence_${conversationKey(myId, otherUserId)}"
        val channel = supabase.channel(name)

        // V2-FIX (reviewwhisper.md) R-M1: the realtime broadcast lane was removed;
        // DB last_seen_at updates are the sole remaining presence source.
        // V2-FIX (reviewwhisper.md) R-M6: server-side filter scoped to exactly this
        // partner's profile row instead of streaming every RLS-visible profile change.
        val changes = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "profiles"
            filter("id", FilterOperator.EQ, otherUserId)
        }
        // V6-R6: declared before the collectors that stamp it (activity-based
        // suppression for the presence poll fallback below).
        val lastPresenceEventAtMs = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())
        val dbJob = launch {
            changes.collect { action ->
                try {
                    // V6-R6: realtime presence events suppress the polling fallback.
                    if (action != null) lastPresenceEventAtMs.set(System.currentTimeMillis())
                    val profile = when (action) {
                        is PostgresAction.Insert -> action.decodeRecord<WhisperProfile>()
                        is PostgresAction.Update -> action.decodeRecord<WhisperProfile>()
                        else -> null
                    }
                    if (profile != null && profile.id == otherUserId) {
                        val lastSeen = profile.lastSeenAt
                        if (lastSeen != null) {
                            val lastSeenTs = java.time.OffsetDateTime.parse(lastSeen).toInstant()
                            val isOnline = java.time.Instant.now().minusSeconds(120).isBefore(lastSeenTs)
                            trySend(Pair(isOnline, lastSeen))
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        channel.subscribe()
        channelMutex.withLock {
            broadcastChannelCache[name] = channel
        }
        // V6-R3: auto-heal dropped realtime channels (presence).
        val presenceHealthJob = watchChannelHealth(this, name, channel)

        // V6-R4: presence polling fallback — online/last_seen stays fresh even when
        // the websocket lane is down (REST read of the partner's profile row).
        // V6-R6 (#presence): same activity-based rule as the chat poller — a socket
        // that CLAIMS healthy but delivers nothing can no longer freeze presence.
        // P5: quiet backoff around the original 10s cadence; any CHANGED reading
        // (online flag or timestamp) resets to fast cadence.
        var lastPresenceReading: Pair<Boolean, String>? = null
        val presenceBackoff = QuietBackoff(listOf(10_000L, 20_000L, 40_000L), tag = "presence")
        val presencePollJob = launch {
            while (isActive) {
                kotlinx.coroutines.delay(presenceBackoff.delayMs())
                try {
                    if (System.currentTimeMillis() - lastPresenceEventAtMs.get() < 25_000) {
                        continue
                    }
                    val profile = runCatchingCE {
                        db.from("profiles").select { filter { eq("id", otherUserId) } }
                            .decodeList<WhisperProfile>().firstOrNull()
                    }.getOrNull() ?: continue
                    val lastSeen = profile.lastSeenAt ?: continue
                    val lastSeenTs = java.time.OffsetDateTime.parse(lastSeen).toInstant()
                    val reading = Pair(java.time.Instant.now().minusSeconds(120).isBefore(lastSeenTs), lastSeen)
                    if (reading != lastPresenceReading) {
                        lastPresenceReading = reading
                        presenceBackoff.onActivity()
                    } else {
                        presenceBackoff.onQuiet()
                    }
                    trySend(reading)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    ProtocolDiagnostics.increment("rt.presencePollError")
                }
            }
        }

        awaitClose {
            presenceHealthJob.cancel()
            presencePollJob.cancel()
            dbJob.cancel()
            appScope.launch { removeCachedChannel(name, channel) } // H-1 FIX
        }
    }

    // ─────────────────────────────────────────────────────────────
    // KEY TRUST & VERIFICATION
    // ─────────────────────────────────────────────────────────────

    /**
     * Phase-1A FAIL-CLOSED single source of truth for classifying a partner key
     * change. Time windows never auto-accept (a MITM rotates "fresh" too):
     * MATCH iff the server key equals the pinned TOFU key; any other difference
     * is CHANGED unless a rotation cert chains the new key to the pin (and the
     * peer was not QR-verified — verified safety numbers always need manual
     * re-verify). Kept as a suspend adapter over the pure
     * [WireProtocol.classifyKeyChangeStrict] for the trust store + profile row.
     *
     * ROTv2 only (v1 deleted): the published record (cert+counter+ts) is
     * fetched via [rotationCertRecordFor] and verified under the signer's
     * PIN with the 90-day persisted window. A null record (no usable cert)
     * or a blank pinned signer is CHANGED by design (fail closed).
     */
    private suspend fun classifyKeyChange(
        otherUserId: String,
        profile: WhisperProfile,
    ): KeyTrustStatus {
        val current = profile.publicKey.orEmpty()
        val known = keyTrustStore.knownKey(otherUserId)
        if (known == null || known == current || current.isBlank()) return KeyTrustStatus.MATCH
        // Audit RC1: same-install alt accounts share this install's ECDH.
        // Server key == our own live ECDH pub + peer is a local account =>
        // MATCH with atomic re-pin (heal paths publish without certs).
        if (isLocalAccountId(otherUserId) && current == crypto.getPublicKeyBase64()) {
            runCatchingCE { keyTrustStore.rememberKey(otherUserId, current) }
            cachePeerKey(otherUserId, current)
            ProtocolDiagnostics.increment("key.sameInstallEcdhAdopt")
            return KeyTrustStatus.MATCH
        }
        val record = rotationCertRecordFor(current)
        return WireProtocol.classifyKeyChangeStrict(
            knownKey = known,
            currentKey = current,
            isVerified = keyTrustStore.isVerified(otherUserId),
            rotationCert = record?.certB64,
            counter = record?.counter ?: 0L,
            tsMs = record?.tsMs ?: 0L,
            lastCounter = lastRotationCounterFor(otherUserId),
            signerPub = (if (record != null) {
                verifyingSigner(otherUserId, known, current, record)
            } else {
                null
            }) ?: keyTrustStore.pinnedSigner(otherUserId) ?: "",
            maxAgeMs = WireProtocol.ECDH_ROTATION_MAX_AGE_MS,
            allowStalePast = true,
        )
    }

    /**
     * Phase-1A deprecated: time-window freshness no longer confers trust.
     * Kept for compat; always consult [classifyKeyChangeStrict] instead.
     */
    @Deprecated("Fail-closed: freshness no longer auto-accepts. Use strict classification.")
    private fun isFreshServerRotation(profile: WhisperProfile?): Boolean {
        val updatedAt = profile?.updatedAt ?: return false
        val ageMs = runCatching {
            java.time.OffsetDateTime.parse(updatedAt).toInstant().toEpochMilli()
                .let { System.currentTimeMillis() - it }
        }.getOrNull()
        @Suppress("DEPRECATION")
        return WireProtocol.isFreshServerRotation(ageMs, WhisperKeyRotationStore.FRESH_ROTATION_WINDOW_MS)
    }

    /**
     * Builds a [KeyTrustInfo] for a conversation partner. On first encounter the key is
     * silently remembered as known (TOFU — M-1: this read-path pinning is deliberate:
     * the first chat/profile view IS first contact, and the pin must be durable so a
     * later server-side key swap can never silently decrypt old or new material).
     * Only a *change* of a previously known key ever surfaces via [classifyKeyChange].
     */
    /** Own composite identity fingerprint (ECDH+IK+signer), null if any part is unavailable. */
    private fun ownCompositeFingerprint(): String? =
        WhisperCrypto.computeIdentityFingerprint(
            crypto.getPublicKeyBase64(),
            prekeyManager.ownIdentityPublicKeyB64(),
            crypto.protocolSigningPublicKeyBase64(),
        )

    suspend fun getKeyTrustInfo(otherUserId: String): KeyTrustInfo {
        val legacyMy = crypto.getPublicKeyBase64()?.let { crypto.fingerprint(it) }
        val myFingerprint = ownCompositeFingerprint()
        // Force a fresh read so a changed key is never hidden behind the profile cache.
        val profile = getProfile(otherUserId, forceRefresh = true).getOrNull()
            ?: return KeyTrustInfo(myFingerprint = myFingerprint, legacyMyFingerprint = legacyMy)
        val currentKey = profile.publicKey
        if (currentKey.isNullOrBlank()) {
            return KeyTrustInfo(myFingerprint = myFingerprint, legacyMyFingerprint = legacyMy)
        }

        // C1: bundle identity (IK/signer) for pinning + composite fingerprint.
        // consumeOpk=false — this is a read-only trust surface, never a session.
        // Audit F1: reason-classified outcome drives the reviewed snapshot the
        // Verify/Accept tap will pin (zero refetch at tap time).
        val outcome = sessionFactory.fetchBundleOutcome(otherUserId)
        val bundle = (outcome as? WhisperSessionFactory.BundleFetchOutcome.Verified)?.bundle
        val bundleState = when (outcome) {
            is WhisperSessionFactory.BundleFetchOutcome.Verified -> "verified"
            WhisperSessionFactory.BundleFetchOutcome.Absent -> "absent"
            WhisperSessionFactory.BundleFetchOutcome.SigFail -> "sigfail"
            WhisperSessionFactory.BundleFetchOutcome.Transport -> "transport"
        }
        // Audit R5: never synthesize a Frankenstein composite (current ECDH +
        // stale pinned IK/signer from a different device state). Bundle-derived
        // or fully-pinned-and-matching only; otherwise null (UI shows legacy).
        // Audit R5/F6: composite ONLY from a live verified bundle — mixing
        // current ECDH with stale pinned IK/signer yields a fingerprint no
        // device holds (QR can never match). Bundle-less => null; UIs fall
        // back to the legacy ECDH fingerprint explicitly labeled as such.
        val compositePartner = bundle?.let {
            WhisperCrypto.computeIdentityFingerprint(
                currentKey, it.identityIkB64, it.signerX509B64,
            )
        }

        val known = keyTrustStore.knownKey(otherUserId)
        if (known == null) {
            // TOFU first contact (see KDoc): record and report MATCH without scary UI.
            // ECDH == current by construction here, so IK/signer may TOFU-pin too.
            keyTrustStore.rememberKey(otherUserId, currentKey)
            if (bundle != null) {
                runCatchingCE {
                    keyTrustStore.pinPeerIdentity(
                        userId = otherUserId,
                        ik = bundle.identityIkB64,
                        signer = bundle.signerX509B64,
                        signerHistory = bundle.signerCertsB64,
                        // Round-3: verified bundle + ECDH just remembered on
                        // first contact — a leftover marker must not leave
                        // "MATCH banner, sends blocked" as a stable state.
                        clearBlocked = true,
                    )
                }
            }
            return KeyTrustInfo(
                status = KeyTrustStatus.MATCH,
                partnerFingerprint = compositePartner,
                myFingerprint = myFingerprint,
                legacyPartnerFingerprint = crypto.fingerprint(currentKey),
                legacyMyFingerprint = legacyMy,
                isVerified = false,
                reviewedEcdhB64 = currentKey,
                reviewedIkB64 = bundle?.identityIkB64,
                reviewedSignerB64 = bundle?.signerX509B64,
                reviewedSignerHistory = bundle?.signerCertsB64.orEmpty(),
                bundleState = bundleState,
                capturedAtMs = System.currentTimeMillis(),
            )
        }

        var status = classifyKeyChange(otherUserId, profile)
        // C1: an IK/signer pin mismatch is CHANGED even when ECDH matches.
        if (bundle != null) {
            val ownIk = prekeyManager.ownIdentityPublicKeyB64()
            val ownSigner = crypto.protocolSigningPublicKeyBase64()
            val sameInstall = isLocalAccountId(otherUserId) && ownIk != null && ownSigner != null &&
                bundle.identityIkB64 == ownIk && bundle.signerX509B64 == ownSigner
            val decision = WireProtocol.decidePeerPin(
                keyTrustStore.pinnedIk(otherUserId),
                keyTrustStore.pinnedSigner(otherUserId),
                bundle.identityIkB64, bundle.signerX509B64, sameInstall,
                pinnedSignerHistory = keyTrustStore.pinnedSignerHistory(otherUserId),
            )
            if (decision == WireProtocol.PinDecision.REJECT) {
                // Audit F5: read paths NEVER mutate the blocked marker — a
                // trust-info REJECT surfaces CHANGED for this read only.
                // The marker is set by handshake paths (enforce/responder).
                status = KeyTrustStatus.CHANGED
                ProtocolDiagnostics.increment("x3dh.pinMismatchInfo")
            } else if (status == KeyTrustStatus.MATCH) {
                // Fill unpinned IK/signer components only while ECDH matches —
                // never lock an attacker IK behind an ECDH-only accept.
                // Same-install full match also clears a stale blocked marker
                // (server cannot forge: bundle keys equal this install's own).
                runCatchingCE {
                    keyTrustStore.pinPeerIdentity(
                        userId = otherUserId,
                        ik = bundle.identityIkB64,
                        signer = bundle.signerX509B64,
                        signerHistory = bundle.signerCertsB64,
                        // Audit R3: a verified bundle deciding MATCH against
                        // current pins self-heals a stale marker (no tap needed).
                        clearBlocked = true,
                    )
                }
            }
        }

        // Audit R3: a recorded pin-block marker surfaces as CHANGED even when
        // ECDH matches again (e.g. after Accept re-pinned) — the Review/Accept
        // affordance must not vanish while sends are still blocked. Manual
        // re-pin (pinCurrentIdentities) clears the marker.
        if (keyTrustStore.pinBlocked(otherUserId) != null) {
            status = KeyTrustStatus.CHANGED
        }
        // Audit R1: ROTATED_AUTO classification adopts atomically here too
        // (key+counter), so a later send/classify cannot replay-fail.
        if (status == KeyTrustStatus.ROTATED_AUTO) {
            val record = rotationCertRecordFor(currentKey)
            if (record != null) {
                runCatchingCE {
                    keyTrustStore.rememberRotatedKey(otherUserId, currentKey, record.counter)
                }
                cachePeerKey(otherUserId, currentKey)
            }
        }

        // V6-R5 (#2): per-chat-open key-state snapshot in the diagnostics buffer.
        // Only kid prefixes (8-hex, already public on the wire) and booleans — never
        // raw keys or fingerprints. This is what makes residual drift visible in a
        // diagnostics export instead of requiring guesswork.
        ProtocolDiagnostics.log(
            "keystate[${otherUserId.take(6)}…]: pinned=${known?.let { WhisperEnvelope.keyId(it) } ?: "-"} " +
                "server=${WhisperEnvelope.keyId(currentKey)} " +
                "device=${crypto.getPublicKeyBase64()?.let { WhisperEnvelope.keyId(it) } ?: "-"} " +
                "match=${status == KeyTrustStatus.MATCH} verified=${keyTrustStore.verifiedKey(otherUserId) == currentKey} " +
                "staged=${crypto.hasStagedAliases()}",
        )

        // Phase-1A: ANY non-MATCH (CHANGED or cert-chained ROTATED_AUTO) emits the
        // key-change signal once per (user,key) so the UI banner + send-block
        // stay in sync with cachePeerKey/sendMessage. CHANGED blocks sends until
        // review; ROTATED_AUTO (valid cert only) is informational.
        if ((status == KeyTrustStatus.ROTATED_AUTO || status == KeyTrustStatus.CHANGED) &&
            receiveKeyNotified.add("$otherUserId|$currentKey")
        ) {
            _receiveKeyChanged.tryEmit(otherUserId)
        }

        // P0-1: copy aligned to the REAL 30-day interval (was "every week").
        // V2-FIX (reviewwhisper.md) L-12: ROTATED_MANUAL branch pruned — classifyKeyChange
        // can only return MATCH / ROTATED_AUTO / CHANGED, so that arm was unreachable.
        // The enum value itself is kept (the UI still references it).
        val rotateMsg = when (status) {
            KeyTrustStatus.ROTATED_AUTO -> UiText.StringResource(
                R.string.st_Whisper_KeyRotate_AutoMonthly,
                WhisperKeyRotationStore.ROTATE_INTERVAL_MS / (24L * 60 * 60 * 1000),
            )
            else -> null
        }
        return KeyTrustInfo(
            status = status,
            partnerFingerprint = compositePartner,
            myFingerprint = myFingerprint,
            legacyPartnerFingerprint = crypto.fingerprint(currentKey),
            legacyMyFingerprint = legacyMy,
            isVerified = status == KeyTrustStatus.MATCH && keyTrustStore.isVerified(otherUserId),
            reviewedEcdhB64 = currentKey,
            reviewedIkB64 = bundle?.identityIkB64,
            reviewedSignerB64 = bundle?.signerX509B64,
            reviewedSignerHistory = bundle?.signerCertsB64.orEmpty(),
            bundleState = bundleState,
            capturedAtMs = System.currentTimeMillis(),
            rotateMessage = rotateMsg,
            isExpectedRotation = status == KeyTrustStatus.ROTATED_AUTO,
        )
    }

    /**
     * Manual re-pin (Accept/Verify): pins the partner's CURRENT identities
     * atomically and clears the pin-blocked marker + failure streak — the
     * user explicitly reviewed this exact identity set.
     *
     * Audit R8: bundle-less peers (~38% of fleet: no binding/SPK ever
     * published) can never satisfy a bundle fetch, so Accept must not
     * deadlock on it — fall back to an ECDH-only pin (composite verified
     * stays false until a bundle exists and the user re-verifies). Commit
     * failure propagates as false (no fake "verified" UI).
     */
    private suspend fun pinCurrentIdentities(
        otherUserId: String,
        verified: Boolean,
        snapshot: KeyTrustInfo? = null,
    ): Boolean {
        // Audit design (tap = reviewed snapshot, zero network): a fresh
        // snapshot from getKeyTrustInfo IS the identity on screen. Pinning
        // it refetch-free removes the display-vs-tap race entirely.
        val snapEcdh = snapshot?.reviewedEcdhB64?.takeIf { it.isNotBlank() }
        val snapAgeMs = if (snapshot != null && snapshot.capturedAtMs > 0) {
            System.currentTimeMillis() - snapshot.capturedAtMs
        } else {
            Long.MAX_VALUE
        }
        if (snapEcdh != null && snapAgeMs in 0..SNAPSHOT_MAX_AGE_MS) {
            val committed = when (snapshot?.bundleState) {
                "verified" -> keyTrustStore.pinPeerIdentity(
                    userId = otherUserId,
                    ecdh = snapEcdh,
                    ik = snapshot.reviewedIkB64,
                    signer = snapshot.reviewedSignerB64,
                    signerHistory = snapshot.reviewedSignerHistory,
                    verified = verified,
                    clearBlocked = true,
                )
                "sigfail" -> {
                    // Signature-invalid bundle: Verify is disabled in UI for
                    // this state; Accept pins ECDH-only (never verified).
                    if (verified) return false
                    keyTrustStore.pinPeerIdentity(
                        userId = otherUserId,
                        ecdh = snapEcdh,
                        verified = false,
                        clearBlocked = true,
                        clearIdentityPins = true,
                    )
                }
                else -> keyTrustStore.pinPeerIdentity(
                    userId = otherUserId,
                    ecdh = snapEcdh,
                    verified = false,
                    clearBlocked = true,
                    clearIdentityPins = true,
                )
            }
            if (!committed) return false
            finishManualPin(otherUserId, snapEcdh)
            return true
        }
        val profile = getProfile(otherUserId, forceRefresh = true).getOrNull() ?: return false
        val currentKey = profile.publicKey?.takeIf { it.isNotBlank() } ?: return false
        val record = rotationCertRecordFor(currentKey)
        val storedCounter = keyTrustStore.rotationCounter(otherUserId)
        // Audit F1: reason-aware bundle handling. Deterministically-absent
        // bundles (no binding/SPK — the user's tap re-anchors ECDH-only and
        // CLEARS stale IK/signer pins in the same commit); SPK-signature
        // failure is a hard fail (never ECDH-only accept); transport/quota/
        // attest failures retry briefly, then fail WITHOUT pinning.
        var outcome = sessionFactory.fetchBundleOutcome(otherUserId)
        var transportRetries = 0
        while (outcome is WhisperSessionFactory.BundleFetchOutcome.Transport &&
            transportRetries < 2
        ) {
            transportRetries++
            ProtocolDiagnostics.increment("trust.bundleRetry.transport")
            kotlinx.coroutines.delay(600L * transportRetries)
            outcome = sessionFactory.fetchBundleOutcome(otherUserId)
        }
        val committed = when (outcome) {
            is WhisperSessionFactory.BundleFetchOutcome.Verified -> {
                val bundle = outcome.bundle
                keyTrustStore.pinPeerIdentity(
                    userId = otherUserId,
                    ecdh = currentKey,
                    ik = bundle.identityIkB64,
                    signer = bundle.signerX509B64,
                    signerHistory = bundle.signerCertsB64,
                    ecdhRotationCounter = maxOf(storedCounter, record?.counter ?: 0L),
                    verified = verified,
                    clearBlocked = true,
                )
            }
            WhisperSessionFactory.BundleFetchOutcome.Absent -> {
                keyTrustStore.pinPeerIdentity(
                    userId = otherUserId,
                    ecdh = currentKey,
                    ecdhRotationCounter = maxOf(storedCounter, record?.counter ?: 0L),
                    verified = verified,
                    clearBlocked = true,
                    clearIdentityPins = true,
                )
            }
            // Audit F1: SigFail (Frankenstein SPK) and persistent transport
            // failure must NOT loop forever — the user's tap IS the review.
            // Pin ECDH-only (never marked verified), clear stale IK/signer
            // pins atomically; session establishment stays sig-gated at send
            // time (envelope path remains available to the pinned ECDH).
            WhisperSessionFactory.BundleFetchOutcome.SigFail -> {
                ProtocolDiagnostics.increment("trust.pinSigFailEcdhOnly")
                keyTrustStore.pinPeerIdentity(
                    userId = otherUserId,
                    ecdh = currentKey,
                    ecdhRotationCounter = maxOf(storedCounter, record?.counter ?: 0L),
                    verified = false,
                    clearBlocked = true,
                    clearIdentityPins = true,
                )
            }
            WhisperSessionFactory.BundleFetchOutcome.Transport -> {
                ProtocolDiagnostics.increment("trust.pinTransportEcdhOnly")
                keyTrustStore.pinPeerIdentity(
                    userId = otherUserId,
                    ecdh = currentKey,
                    ecdhRotationCounter = maxOf(storedCounter, record?.counter ?: 0L),
                    verified = false,
                    clearBlocked = true,
                    clearIdentityPins = true,
                )
            }
        }
        if (!committed) return false
        finishManualPin(otherUserId, currentKey)
        return true
    }

    /** Shared manual-pin tail: cache, session invalidation, streak + dedupe reset (audit F5/F1a). */
    private suspend fun finishManualPin(otherUserId: String, currentKey: String) {
        cachePeerKey(otherUserId, currentKey)
        // Audit F5: invalidate the orphaned ratchet session so the next send
        // establishes fresh against the re-pinned identity.
        runCatchingCE { sessionStore.delete(otherUserId) }
        sessionStore.recordEstablishSuccess(otherUserId)
        runCatchingCE { keyTrustStore.recordEstablishSuccess(otherUserId) }
        // Audit F1a: reset dedupe so a future episode re-emits the banner.
        receiveKeyNotified.remove("$otherUserId|x3dh-pin")
        receiveKeyNotified.remove("$otherUserId|$currentKey")
    }

    /** Mark the partner's current keys as verified (composite compared in person). */
    suspend fun verifyUserKey(otherUserId: String, snapshot: KeyTrustInfo? = null): Boolean =
        pinCurrentIdentities(otherUserId, verified = true, snapshot = snapshot)

    /** Accept the partner's new keys without verifying them in person. */
    suspend fun acceptNewKey(otherUserId: String, snapshot: KeyTrustInfo? = null): Boolean =
        pinCurrentIdentities(otherUserId, verified = false, snapshot = snapshot)

    /**
     * ECDH identity rotation with ROTv2 minting (audit H2, Dec 2026).
     *
     * Exact sequence: signer must be published first (peers verify the cert
     * against the pinned signer); stage a fresh keypair; sign
     * `ROTv2(old,new,counter,ts)` with the protocol signer BEFORE switching;
     * publish key+cert+counter+ts in ONE atomic profile update; only then
     * commit the staged alias (which destroys the old private half last).
     * Peers who pinned the old key auto-accept via the cert chain; peers
     * with no pin TOFU as before. Heal paths (republish/divergence) must NOT
     * mint — they remain manual CHANGED by design.
     */
    suspend fun rotateEcdhKey(): Result<Unit> = runCatching {
        val uid = myId
        check(uid.isNotBlank()) { "not signed in" }
        prekeyManager.ensurePublished(uid).getOrThrow()
        val oldPub = crypto.getPublicKeyBase64() ?: error("current identity unavailable")
        val staged = crypto.stageNewKeyPair() ?: error("key staging failed")
        val counter = prekeyManager.ecdhRotationCounter() + 1
        val ts = System.currentTimeMillis()
        val cert = crypto.signRotationCert(oldPub, staged.publicKeyBase64, counter, ts)
            ?: run {
                crypto.abortStagedKeyPair(staged)
                error("rotation cert signing failed")
            }
        val publish = updateProfile(
            WhisperProfileUpdate(
                publicKey = staged.publicKeyBase64,
                rotationCert = cert,
                rotationCounter = counter,
                rotationTs = ts,
            ),
        )
        if (publish.isFailure) {
            // Ambiguous transport failure: the server may already carry the
            // staged key. Re-read before deciding abort vs proceed.
            val serverKey = getProfile(uid, forceRefresh = true).getOrNull()?.publicKey
            when (serverKey) {
                staged.publicKeyBase64 -> {
                    ProtocolDiagnostics.increment("keyRotate.ambiguousPublished")
                    // fall through to commit
                }
                oldPub -> {
                    crypto.abortStagedKeyPair(staged)
                    error("rotation publish failed")
                }
                else -> {
                    // Unknown server state: leave the staged pair for startup
                    // heal triage rather than destroying evidence.
                    ProtocolDiagnostics.increment("keyRotate.ambiguousUnknown")
                    error("rotation publish failed")
                }
            }
        }
        if (!crypto.commitStagedKeyPair(staged)) {
            // Server already carries the staged key; best-effort rollback of
            // the published row. Peers who already auto-accepted the staged
            // key will see CHANGED (manual accept) — documented residual.
            ProtocolDiagnostics.increment("keyRotate.commitFailed")
            runCatching { updateProfile(WhisperProfileUpdate(publicKey = oldPub)) }
            error("rotation commit failed")
        }
        prekeyManager.rememberEcdhRotationCounter(counter)
        keyRotationStore.markRotated()
        ProtocolDiagnostics.increment("keyRotate.completed")
        Unit
    }

    /**
     * H-2 FIX (reviewwhisper.md): tears down every cached realtime channel (leaves the
     * socket-level subscriptions). Previously sign-out/account-deletion left channels
     * named with the old user's IDs subscribed until process death.
     */
    suspend fun removeAllCachedChannels() {
        val toRemove = channelMutex.withLock { broadcastChannelCache.values.toList() }
        broadcastChannelCache.clear()
        // Shared group change lanes own a background collect job: cancel them so a
        // removed channel is never observed by a live producer after sign-out.
        val lanes = groupLaneMutex.withLock {
            val snapshot = groupChangeLanes.values.toList()
            groupChangeLanes.clear()
            snapshot
        }
        lanes.forEach { it.scope.cancel() }
        // V2-FIX (reviewwhisper.md) L-13: CE-safe runCatching around suspend call.
        ProtocolDiagnostics.log("rt.teardown[all]: signout-wipe (${toRemove.size} channels)")
        toRemove.forEach { runCatchingCE { realtime.removeChannel(it) } }
    }

    /**
     * Drops every in-memory cache scoped to the signed-in account so a sign-out can
     * never bleed one user's conversations, keys, blocks or dedupe state into the next.
     * Does NOT touch persisted stores (Room, outbox, key trust) — those are account data.
     */
    fun clearSessionScopedCaches() {
        conversationsCache = null
        profileCache.clear(); profileCacheTs.clear()
        peerKeys.value = emptyMap()
        blockedIds.value = emptySet()
        blockedByMeCache.clear()
        blockedCacheLoadedAtMs = 0L
        blockedByOtherCheckedAtMs.clear()
        recentlyEmittedMessageIds.clear()
        receiveKeyNotified.clear()
        synchronized(decryptMemo) { decryptMemo.clear() }
        // SELF-READ: drop this account's in-process sent plaintext and every live
        // ratchet. Disk state is kept (own history + session files are per account and
        // must still hydrate when this account signs back in) — only the memory that
        // must never cross accounts is dropped.
        synchronized(sentV3PlaintextMemo) { sentV3PlaintextMemo.clear() }
        sessionStore.clearMemory()
        // Audit M12: the factory's peer-keyed in-memory session keys +
        // signer cache, and the per-account handshake rate-limit stamps,
        // must not cross accounts either. peerProtocolFloors stays: it is
        // a property of the peer's client, like the install-wide trust pins.
        sessionFactory.clearMemoryCaches()
        clearPublishedEventSha8()
        establishAttemptAtMs.clear()
        lastGapHandshakeAtMs.clear()
        clearFriendNamesCache()
        avatarLoader.clear() // V6-R7: account switch must not serve old avatars
        // H-2: channels are torn down asynchronously on the app scope — sign-out must
        // not block on network I/O, but the stale channels must not survive either.
        appScope.launch { removeAllCachedChannels() }
        appScope.launch { runCatchingCE { storyLocalDao.clearActive() } }
    }

    /**
     * Wipes every byte of whisper data this device holds for the signed-in account:
     * Room cache, tombstones, outbox, key trust records, hidden chats, mutes, caches,
     * realtime channels and the E2EE key pair. Called after a successful server-side
     * account deletion.
     */
    suspend fun clearAllLocalData() {
        removeAllCachedChannels()
        // Notifications and the clipboard expiry worker are account-scoped UI state:
        // nothing from the deleted identity may remain on the shade or in a durable
        // WorkManager row.
        notificationManager.clearAllWhisperNotifications()
        runCatching {
            androidx.work.WorkManager.getInstance(appContext)
                .cancelUniqueWork(com.frerox.toolz.worker.WhisperClipboardClearWorker.UNIQUE_WORK_NAME)
        }
        runCatching { com.frerox.toolz.util.SensitiveClipboard.clear(appContext) }
        // V3-FIX (task F): drop the encrypted image disk cache with the rest of the
        // account's local data so a following sign-in starts from a clean slate.
        imageDiskCache.clearAll()
        messageDao.clearAll()
        storyLocalDao.clearAll()
        // The group cache is local-only metadata (group names, members, signed
        // event log). Account deletion must not leave it in toolz_whisper_db,
        // even while the Groups UI stays disabled.
        groupDao.clearAllMembers()
        groupDao.clearAllEvents()
        groupDao.clearAllGroups()
        selfReadStore.clearAll()
        plaintextVault.clearAll()
        historyArchive.clearPending()
        deletedStore.clearAll()
        // V6 (planwhisper.md §3.1): ratchet sessions die with the account — a later
        // sign-in must never inherit another identity's chains.
        sessionStore.deleteAll()
        outgoingQueue.clearAll()
        keyTrustStore.clearAll()
        hiddenChatsStore.clearAll()
        mutePrefs.clearAll()
        storySeenStore.clearAll()
        dailyUpsPrefs.clearAll()
        // Hidden groups parity: read watermarks, notification toggles and the undo
        // buffer are local-only account state; deletion must not leave them behind.
        groupReadStore.clearAll()
        groupNotifPrefs.clearAll()
        keyRotationStore.clear()
        undoBufferStore.clear()
        // Protocol state (software X25519 identity seed, SPK/OPK private halves,
        // published signer) and the group self-leg keys are identity material.
        prekeyManager.clear()
        selfLeg.clearForUser(myId)
        profileCache.clear(); profileCacheTs.clear()
        peerKeys.value = emptyMap()
        blockedIds.value = emptySet()
        blockedByMeCache.clear()
        blockedCacheLoadedAtMs = 0L
        blockedByOtherCheckedAtMs.clear()
        conversationsCache = null
        // V2-FIX (reviewwhisper.md) L-20: also clear the realtime dedupe set and the
        // key-change notification memory so a fresh account never inherits them.
        recentlyEmittedMessageIds.clear()
        receiveKeyNotified.clear()
        synchronized(decryptMemo) { decryptMemo.clear() }
        // Audit M12: account deletion must also drop the factory's in-memory
        // session keys/signer cache, the sent-plaintext memo, and every
        // protocol-attempt/floor map — none may survive into a new account.
        sessionFactory.clearMemoryCaches()
        clearPublishedEventSha8()
        synchronized(sentV3PlaintextMemo) { sentV3PlaintextMemo.clear() }
        peerProtocolFloors.clear()
        establishAttemptAtMs.clear()
        lastGapHandshakeAtMs.clear()
        avatarLoader.clear()
        // V6-R7 AVATARS: best-effort removal of the ImgBB-hosted avatar before the
        // identity is destroyed (after this, the URL fragment handle is all that
        // remains and the blob would orphan until expiry).
        runCatching {
            val row = runCatchingCE {
                db.from("profiles").select { filter { eq("id", myId) } }
                    .decodeSingleOrNull<WhisperProfile>()
            }.getOrNull()
            val url = row?.avatarUrl
            if (!url.isNullOrBlank() && url.contains("i.ibb.co")) {
                encryptedImageHost.delete(
                    url.substringBefore("#att="),
                    url.substringAfter("#att=", "").takeIf { it.isNotBlank() },
                )
            }
        }
        crypto.resetKeyPair()
        crypto.resetProtocolSigningKey()
    }
}
