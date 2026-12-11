/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.whisper

/**
 * Phase-2 GROUPS DOMAIN of [WhisperRepository], following the
 * WhisperRepositorySocial.kt extraction pattern (extension functions, no
 * call-site changes). v1.1.7 dev, feature-flag ON — every entry point still
 * requires [WhisperGroupsConfig.ENABLED] first, and the server enforces
 * client_version_code >= 18 on every group write.
 *
 * Transport design (pairwise fan-out, ≤12 members):
 * - The sender seals ONE inner envelope per member through the UNMODIFIED
 *   1:1 session path (same seal/open, same 1:1 AAD `sender|receiver`). The
 *   inner envelope carries {g, e, s, body} so groupId + epoch ride INSIDE
 *   the AEAD ciphertext — stronger than AAD (which is exactly why there is
 *   no separate group AAD domain: the binding is encrypted, not adjacent).
 * - The server row (`whisper_group_messages.content`) holds a map of
 *   memberId → v3-frame-json. Each member opens only their own frame with
 *   their own 1:1 session, then verifies the inner envelope matches the
 *   row (groupId + epoch equality) — fail closed on any mismatch.
 * - Membership is built from verified `whisper_group_events` ONLY
 *   ([applyEvents]), never from the server members table. Admin ops are
 *   signed with the admin's protocol signing key
 *   (WhisperCrypto.signProtocol / verifyProtocol); the signature covers
 *   "WG-EVENT|groupId|seq|epoch|type|actor|payloadJson". Adds go through
 *   persistent invites: INVITE (signed, no state change) → JOIN (self-signed,
 *   requires a prior INVITE event for the actor) → member; DECLINE/CANCEL
 *   only clear pending. A `picture` admin event carries the group picture
 *   (URL server-visible, image key sealed per member).
 * - Removed members stop receiving frames (they are simply not in the
 *   fan-out set); post-add members see nothing prior (no history frames
 *   are ever re-sealed to them); a stale-epoch row is rejected both by
 *   the server trigger AND here before any decrypt is attempted.
 */

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeOldRecord
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.Order

/** Compile-time gate for the Groups surface.
 *
 * Groups ship in v1.1.8. Every entry point still checks this flag first so a
 * future emergency kill-switch is one line, but the data layer, SQL, edge
 * functions and screens are all live here. Server-side, every group write still
 * requires client_version_code >= 18. */
object WhisperGroupsConfig {
    /** Master switch — every group entry point must check this first. */
    const val ENABLED = true

    /** Max members per group, mirrored by SQL (member-cap trigger) and UI. */
    const val MAX_MEMBERS = 12

    /** Minimum client versionCode allowed to write group tables (SQL CHECK). */
    const val GROUP_MIN_VERSION_CODE = 18

    /** Max group display-name length (client + UI enforce, server stores). */
    const val MAX_GROUP_NAME_CHARS = 64

    /** Max group description length (signed SETTINGS event). */
    const val MAX_GROUP_DESC_CHARS = 140

    /** Envelope version written into every inner frame and row map. */
    const val ENVELOPE_VERSION = 1

    /**
     * Audit H6/B-2: hash-chain PUBLISHING switch. The verifier is dual-mode
     * (legacy + chained) NOW; publishing flips on in the NEXT release together
     * with the SQL group-write version floor, so old readers (which would
     * degrade at the first chained event) are flushed from the fleet first.
     */
    const val CHAIN_PUBLISH_ENABLED = false

    /** Fan-out quota: 50 msgs/day x MAX_MEMBERS (mirrors SQL v_limit 600). */
    const val DAILY_ENVELOPE_BUDGET = 600

    /** Max signed event payload. PICTURE carries one sealed key frame per
     *  member (12) plus the URL; 64 KiB leaves ample headroom while rejecting
     *  a hostile multi-megabyte row before it can be parsed or re-signed. */
    const val MAX_EVENT_PAYLOAD_CHARS = 64 * 1024

    /** Max protocol signature length (base64 P-256/ECDSA). */
    const val MAX_EVENT_SIGNATURE_CHARS = 4 * 1024

    /** Max published signer cert length (base64 X.509). */
    const val MAX_EVENT_SIGNER_CERT_CHARS = 16 * 1024

    /** Max event-log rows a single sync will verify (runaway-log guard). */
    const val MAX_VERIFIED_EVENTS = 5_000

    /** Event-log page size: PostgREST caps an unbounded select (1 000 rows on
     *  Supabase), so a full pull must page explicitly to reach the cap above. */
    const val EVENT_PAGE_SIZE = 500L

    /** Network ceiling per group op: loads always settle (error + retry), never hang. */
    const val OP_TIMEOUT_MS = 30_000L

    /** Concurrent per-group sync legs. Each leg fetches + verifies a full log;
     *  unbounded fan-out over many groups is a socket/CPU storm. */
    const val GROUP_SYNC_CONCURRENCY = 4

    /** Friend-name cache TTL (every chat load resolves names; avoid refetch). */
    const val FRIEND_NAMES_TTL_MS = 60_000L
}

/**
 * Bounds any group network op: a hung PostgREST/bundle call surfaces as a
 * mapped error instead of an infinite spinner (the "does not load" class).
 */
private suspend fun <T> groupIo(block: suspend () -> T): T =
    kotlinx.coroutines.withTimeout(WhisperGroupsConfig.OP_TIMEOUT_MS) { block() }

/** Friend id → display name, cached briefly (all chat loads share it). */
@Volatile
private var friendNamesCache: Pair<Long, Map<String, String>>? = null

/** Invalidates the shared friend names cache on logout or account switch. */
fun clearFriendNamesCache() {
    friendNamesCache = null
}

suspend fun WhisperRepository.friendNameMap(): Map<String, String> {
    val now = System.currentTimeMillis()
    friendNamesCache?.let { (at, map) ->
        if (now - at < WhisperGroupsConfig.FRIEND_NAMES_TTL_MS) return map
    }
    val fresh = getFriends().getOrNull().orEmpty().associate { it.id to it.effectiveName }
    friendNamesCache = now to fresh
    return fresh
}

/** Requires groups; throws (fail-closed) when the flag is off. */
fun requireGroupsEnabled() {
    check(WhisperGroupsConfig.ENABLED) { "Whisper groups are not enabled in this build" }
}

/** Non-throwing gate for UI/call sites. */
fun groupsEnabled(): Boolean = WhisperGroupsConfig.ENABLED

// ── Wire models (client mirrors of the SQL group tables) ────────────────

enum class WhisperGroupEventType(val wire: String) {
    CREATE("create"),
    ADD("add"),
    REMOVE("remove"),
    LEAVE("leave"),
    RENAME("rename"),
    PROMOTE("promote"),
    DEMOTE("demote"),
    SETTINGS("settings"),
    INVITE("invite"),
    JOIN("join"),
    DECLINE("decline"),
    CANCEL("cancel"),
    PICTURE("picture"),
    /** Versioned ownership and delegated-capability state, signed by the owner. */
    POLICY("policy"),
    /**
     * Forward-compat sentinel: rows carrying a wire type this build does not
     * know (shipped after us) decode to UNKNOWN and fail closed inside
     * [applyEvents] — the tolerant path then truncates to the verified prefix
     * instead of bricking the whole sync before verification starts.
     */
    UNKNOWN("unknown"),
    ;

    companion object {
        fun of(wire: String): WhisperGroupEventType? = entries.firstOrNull { it.wire == wire }
    }
}

enum class WhisperGroupRole(val wire: String) {
    ADMIN("admin"),
    MEMBER("member"),
    ;

    companion object {
        fun of(wire: String): WhisperGroupRole? = entries.firstOrNull { it.wire == wire }
    }
}

data class WhisperGroupMember(
    val groupId: String,
    val userId: String,
    val role: WhisperGroupRole,
    val invitedBy: String? = null,
)

data class WhisperGroupEvent(
    val id: String,
    val groupId: String,
    val seq: Long,
    val epoch: Long,
    val type: WhisperGroupEventType,
    val actor: String,
    val payloadJson: String,
    val adminSig: String,
    /** 20261019 (reinstall-proof groups): the signer cert that made
     *  [adminSig], published ON the row by the actor at event time. null on
     *  pre-1.1.7 rows — those fall back to the actor's current bundle cert. */
    val signerCert: String? = null,
)

/** Current group picture: the URL is server-visible metadata; the image key
 * travels per-member sealed (see `picture` events) so bytes stay opaque. (The
 * AES-GCM nonce rides prepended inside the sealed bytes — there is no separate
 * IV field on the wire anymore.) */
data class WhisperGroupPicture(
    val url: String,
    val epoch: Long,
)

/** Membership rebuilt purely from a verified event log. */
data class WhisperGroupMembership(
    val groupId: String,
    val epoch: Long,
    val members: Map<String, WhisperGroupRole>,
    /** Canonical authorization state reconstructed from verified events. */
    val policy: GroupPolicyV1,
    val name: String,
    /** True when only admins may add members (set at creation, signed in CREATE). */
    val inviteAdminsOnly: Boolean = true,
    /**
     * Per-member visible epochs: segments of [joinEpoch, leaveEpoch) derived
     * from the same events (open-ended = Long.MAX_VALUE). A re-added member
     * keeps a gap for the epochs they missed — history they never belonged
     * to stays shut even though they can fetch the rows again.
     */
    val ranges: Map<String, List<LongRange>> = emptyMap(),
    /** Outstanding invites (invited, not yet joined/declined/canceled). */
    val pendingInvites: Set<String> = emptySet(),
    /** Latest verified picture event, null until the first one. */
    val picture: WhisperGroupPicture? = null,
    /** True when only admins may send (signed SETTINGS event, default open). */
    val adminOnlySend: Boolean = false,
    /** True when members may edit picture + description (admins always can). */
    val membersCanEdit: Boolean = false,
    /** Group description (signed SETTINGS event, "" = none). */
    val description: String = "",
    /**
     * True when the log contains an event that failed verification: the
     * membership above covers the verified PREFIX only (every event before
     * [badSeq]). The UI must banner this — history after the break is
     * unverifiable, never silently trusted.
     */
    val degraded: Boolean = false,
    /** Seq of the first unverifiable event, null when the log is fully clean. */
    val badSeq: Long? = null,
    /**
     * Verified log head (audit H6/B-1): seq + SHA-256 of the last verified
     * event's sign bytes. Senders seal this head into every frame's AEAD
     * plaintext so receivers can DETECT a forked/truncated log view.
     */
    val logHeadSeq: Long = 0,
    val logHeadHash: String = "",
) {
    val admins: Set<String> get() = members.filterValues { it == WhisperGroupRole.ADMIN }.keys
    fun isMember(userId: String): Boolean = members.containsKey(userId)
    fun isAdmin(userId: String): Boolean = members[userId] == WhisperGroupRole.ADMIN
    fun allows(userId: String, capability: WhisperGroupCapability): Boolean =
        policy.allows(userId, members, capability)
    /** Both the policy and the legacy invite mode must permit an invitation. */
    fun canInvite(userId: String): Boolean =
        allows(userId, WhisperGroupCapability.INVITE_MEMBERS) &&
            (isAdmin(userId) || !inviteAdminsOnly)
    /** Whether [userId] belonged to the group at [epoch] (read-side history gate). */
    fun isMemberAt(userId: String, epoch: Long): Boolean =
        ranges[userId]?.any { epoch in it } ?: false
}

/** Inner frame plaintext: sealed per member through the 1:1 session. */
@Serializable
data class WhisperGroupFrameBody(
    /** Wire version — REQUIRED (no default): kotlinx drops default-valued fields
     * on encode, which would make the version gate vacuous. Every frame carries it. */
    val v: Int,
    val g: String,
    val e: Long,
    val s: Long,
    val body: String,
    // Audit H6/B-1 log-head seal: sender's verified log head at send time.
    // Optional + dropped when null (encodeDefaults=false), so old clients
    // ignore these fields and new clients accept their absence.
    val lh: Long? = null,
    val hh: String? = null,
)

/** Server-row content: one v3 frame per member. */
@Serializable
data class WhisperGroupRowContent(
    /** Same required-version rule as [WhisperGroupFrameBody]. */
    val v: Int,
    val g: String,
    val e: Long,
    val s: Long,
    @SerialName("from") val senderId: String,
    val frames: Map<String, String>,
)

/** Shared codec: test-visible (same module) so tests tamper via re-encode, never string surgery. */
internal val groupJson = Json { ignoreUnknownKeys = true }

// ── Pure validators (unit-testable, no Android) ─────────────────────────

/** Canonical bytes an admin signs for an event (verifyProtocol input). */
fun groupEventSignBytes(
    groupId: String,
    seq: Long,
    epoch: Long,
    type: WhisperGroupEventType,
    actor: String,
    payloadJson: String,
): ByteArray =
    "WG-EVENT|$groupId|$seq|$epoch|${type.wire}|$actor|$payloadJson".toByteArray(Charsets.UTF_8)

/**
 * Short SHA-256 prefix of the exact sign bytes, for failure diagnostics.
 * Content-free (hash only): lets a publish-side log and a verify-side
 * failure be compared to prove whether the server round-tripped the row
 * byte-identically, without ever printing ids, names, or keys.
 */
internal fun groupSignBytesSha8(bytes: ByteArray): String = runCatching {
    java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        .take(4).joinToString("") { "%02x".format(it) }
}.getOrDefault("????????")

/** Full SHA-256 hex of an event's stored sign bytes (log-head + chain hash). */
fun groupEventHash(ev: WhisperGroupEvent): String =
    java.security.MessageDigest.getInstance("SHA-256")
        .digest(groupEventSignBytes(ev.groupId, ev.seq, ev.epoch, ev.type, ev.actor, ev.payloadJson))
        .joinToString("") { "%02x".format(it) }

/** Genesis anchor for hash-chained logs (audit H6/B-2). */
fun groupGenesisHash(groupId: String): String =
    java.security.MessageDigest.getInstance("SHA-256")
        .digest("WG-GENESIS|$groupId".toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

/**
 * Wraps a payload with its predecessor hash: `{"@ph":"<hex64>","p":"<inner>"}`.
 * The wrapper IS the stored payload, so it is covered by the event signature.
 */
fun wrapGroupPayload(payload: String, prevHash: String): String =
    groupJson.encodeToString(
        kotlinx.serialization.json.JsonObject.serializer(),
        kotlinx.serialization.json.buildJsonObject {
            put("@ph", prevHash)
            put("p", payload)
        },
    )

/**
 * Inverse of [wrapGroupPayload]: (inner payload, prevHash?) — legacy payloads
 * (no wrapper) return (stored, null). Only an exact {@ph,p} object unwraps,
 * so canonical POLICY payloads can never be mistaken for wrappers.
 */
fun unwrapGroupPayload(stored: String): Pair<String, String?> {
    if (!stored.startsWith("{")) return stored to null
    val obj = runCatching {
        groupJson.parseToJsonElement(stored) as? kotlinx.serialization.json.JsonObject
    }.getOrNull() ?: return stored to null
    if (obj.size != 2) return stored to null
    val ph = (obj["@ph"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
    val inner = (obj["p"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
    return if (ph != null && inner != null) inner to ph else stored to null
}

/**
 * Publish-side record of exact sign bytes, keyed `group|seq|type`.
 * Lets a later verify failure print BOTH hashes in one message: equal
 * hashes prove the row round-tripped and the signer/key is at fault;
 * differing hashes prove the server (or transport) mutated the row.
 * Bounded best-effort diagnostic only — never read for trust decisions.
 */
private val publishedEventSha8 = java.util.concurrent.ConcurrentHashMap<String, String>()

private fun publishedShaKey(groupId: String, seq: Long, typeWire: String) = "$groupId|$seq|$typeWire"

internal fun publishedSha8Of(groupId: String, seq: Long, typeWire: String): String? =
    publishedEventSha8[publishedShaKey(groupId, seq, typeWire)]

private fun recordPublishedSha8(groupId: String, seq: Long, typeWire: String, signBytes: ByteArray) {
    if (publishedEventSha8.size > 500) publishedEventSha8.clear()
    publishedEventSha8[publishedShaKey(groupId, seq, typeWire)] = groupSignBytesSha8(signBytes)
}

/** Audit M12 residual: diagnostics-only sha8 records are account-scoped hygiene. */
internal fun clearPublishedEventSha8() {
    publishedEventSha8.clear()
}

/** Rebuilds membership from seq-ordered events; throws fail-closed on any violation. */
fun applyEvents(
    groupId: String,
    events: List<WhisperGroupEvent>,
    verify: (payload: ByteArray, sigB64: String, signerX509B64: String) -> Boolean,
    signerCertsOf: (userId: String) -> List<String>,
): WhisperGroupMembership {
    require(events.zipWithNext { a, b -> a.seq < b.seq }.all { it }) { "events not strictly seq-ordered" }
    var epoch = 0L
    var name = ""
    var inviteAdminsOnly = true
    var picture: WhisperGroupPicture? = null
    var adminOnlySend = false
    var membersCanEdit = false
    var description = ""
    var policy: GroupPolicyV1? = null
    val members = mutableMapOf<String, WhisperGroupRole>()
    var logHeadSeq = 0L
    var logHeadHash = ""
    // Audit H6/B-2 chain state (dual-mode verifier): prevHash tracks the
    // previous event stored-sign-bytes hash once a chained event anchors.
    var chainActive = false
    var chainPrevHash = ""
    var chainPrevSeq = 0L
    val invited = mutableSetOf<String>()
    val joinEpoch = mutableMapOf<String, Long>()
    val closedRanges = mutableMapOf<String, MutableList<LongRange>>()
    fun closeSegment(userId: String, atEpoch: Long) {
        val start = joinEpoch.remove(userId) ?: return
        closedRanges.getOrPut(userId) { mutableListOf() }.add(start until atEpoch)
    }
    for (ev in events) {
        require(ev.groupId == groupId) { "event from another group" }
        require(ev.seq > 0) { "event seq must be positive" }
        require(ev.actor.isNotBlank()) { "event actor is required" }
        require(ev.payloadJson.length <= WhisperGroupsConfig.MAX_EVENT_PAYLOAD_CHARS) {
            "event payload too large"
        }
        require(ev.adminSig.length <= WhisperGroupsConfig.MAX_EVENT_SIGNATURE_CHARS) {
            "event signature too large"
        }
        require((ev.signerCert?.length ?: 0) <= WhisperGroupsConfig.MAX_EVENT_SIGNER_CERT_CHARS) {
            "event signer cert too large"
        }
        // Audit H6: epoch may advance by at most one per event (the server
        // trigger enforces the same bound for honest writes; this is the
        // operator-side check). Non-bumping types additionally pin
        // ev.epoch == epoch at their branch heads below.
        require(ev.epoch in epoch..epoch + 1) { "epoch jump ${ev.epoch} from $epoch" }
        // Audit H6/B-2 dual-mode chain check: legacy payloads pass through
        // (inner == stored, ph == null) until the first chained event anchors
        // the chain; after activation ph is REQUIRED and must equal the
        // predecessor hash with contiguous seq. Semantic parsing below uses
        // the unwrapped inner payload; signatures still cover the stored one.
        val (innerPayload, chainPh) = unwrapGroupPayload(ev.payloadJson)
        if (chainActive) {
            require(chainPh != null && chainPh == chainPrevHash) { "broken hash chain" }
            require(ev.seq == chainPrevSeq + 1) { "seq gap in chained log" }
        } else if (chainPh != null) {
            val expected = if (chainPrevSeq == 0L) groupGenesisHash(groupId) else chainPrevHash
            require(chainPh == expected) { "broken hash chain anchor" }
            chainActive = true
        }
        val type = ev.type
        if (type == WhisperGroupEventType.CREATE) {
            require(ev.epoch == 0L) { "create epoch must be 0" }
            require(members.isEmpty()) { "duplicate create" }
            val signBytes = groupEventSignBytes(ev.groupId, ev.seq, ev.epoch, type, ev.actor, ev.payloadJson)
            val published = publishedSha8Of(ev.groupId, ev.seq, type.wire)
                ?.let { ", published sha8=$it" }.orEmpty()
            // Row-cert first (20261019 account signer history): verify under
            // the cert the event itself published, which must belong to the
            // creator's published signer set. Without a row cert (legacy
            // rows) fall back to the actor's current bundle cert only.
            val verified = ev.signerCert?.let { rowCert ->
                rowCert in signerCertsOf(ev.actor) && verify(signBytes, ev.adminSig, rowCert)
            } ?: (signerCertsOf(ev.actor).firstOrNull()?.let { verify(signBytes, ev.adminSig, it) } ?: false)
            require(verified) {
                "bad create signature (bytes sha8=${groupSignBytesSha8(signBytes)}$published)"
            }
            members[ev.actor] = WhisperGroupRole.ADMIN
            joinEpoch[ev.actor] = ev.epoch
            val (parsedName, parsedInvite) = runCatching {
                val obj = groupJson.parseToJsonElement(innerPayload) as? kotlinx.serialization.json.JsonObject
                val nm = obj?.get("name")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull } ?: ""
                val inv = obj?.get("invite")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull } ?: "admins"
                nm to (inv != "all")
            }.getOrDefault("" to true)
            name = parsedName.take(WhisperGroupsConfig.MAX_GROUP_NAME_CHARS)
            inviteAdminsOnly = parsedInvite
            // Existing CREATE rows predate GroupPolicyV1.  Their signed invite
            // mode is the compatibility source for the one extra member grant.
            policy = GroupPolicyV1(
                ownerId = ev.actor,
                memberCapabilities = GroupPolicyV1.DEFAULT_MEMBER_CAPABILITIES +
                    if (parsedInvite) emptySet<WhisperGroupCapability>() else setOf(WhisperGroupCapability.INVITE_MEMBERS),
            )
            epoch = ev.epoch
            logHeadSeq = ev.seq
            logHeadHash = groupEventHash(ev)
            chainPrevHash = logHeadHash
            chainPrevSeq = ev.seq
            continue
        }
        require(members.isNotEmpty()) { "event before create" }
        when (type) {
            // Retired in the invites slice: adds now go INVITE (signed, no
            // state change) → JOIN (self-signed). A legacy `add` row fails
            // closed here — and truncates the log in the tolerant path —
            // instead of silently resurrecting a privileged direct-add.
            WhisperGroupEventType.ADD -> error("legacy add events are no longer accepted (use invite+join)")
            WhisperGroupEventType.REMOVE -> {
                require(isAdminSigned(ev, members, verify, signerCertsOf)) { "remove not admin-signed" }
                require(requireNotNull(policy).allows(ev.actor, members, WhisperGroupCapability.REMOVE_MEMBERS)) {
                    "remove not permitted by policy"
                }
                val target = targetOfPayload(innerPayload)
                require(members.containsKey(target)) { "remove of non-member" }
                require(members[target] != WhisperGroupRole.ADMIN || members.count { it.value == WhisperGroupRole.ADMIN } > 1) {
                    "cannot remove last admin"
                }
                members.remove(target)
                closeSegment(target, ev.epoch)
                epoch = ev.epoch
            }
            WhisperGroupEventType.LEAVE -> {
                require(members.containsKey(ev.actor)) { "leave by non-member" }
                require(members[ev.actor] != WhisperGroupRole.ADMIN || members.count { it.value == WhisperGroupRole.ADMIN } > 1) {
                    "last admin cannot leave"
                }
                // Audit H6: LEAVE must be self-signed like JOIN/DECLINE.
                // Publishers already sign — only verification was missing,
                // so an operator could fabricate a victim's LEAVE row.
                require(memberSignatureValid(ev, verify, signerCertsOf)) { "leave not self-signed" }
                members.remove(ev.actor)
                closeSegment(ev.actor, ev.epoch)
                epoch = ev.epoch
            }
            WhisperGroupEventType.RENAME -> {
                require(isAdminSigned(ev, members, verify, signerCertsOf)) { "rename not admin-signed" }
                require(requireNotNull(policy).allows(ev.actor, members, WhisperGroupCapability.EDIT_INFO)) {
                    "rename not permitted by policy"
                }
                name = targetOfPayload(innerPayload).take(WhisperGroupsConfig.MAX_GROUP_NAME_CHARS)
                epoch = ev.epoch
            }
            WhisperGroupEventType.PROMOTE -> {
                require(isAdminSigned(ev, members, verify, signerCertsOf)) { "promote not admin-signed" }
                require(requireNotNull(policy).allows(ev.actor, members, WhisperGroupCapability.PROMOTE_DEMOTE)) {
                    "promote not permitted by policy"
                }
                val target = targetOfPayload(innerPayload)
                require(members[target] == WhisperGroupRole.MEMBER) { "promote of non-member" }
                members[target] = WhisperGroupRole.ADMIN
                epoch = ev.epoch
            }
            WhisperGroupEventType.DEMOTE -> {
                require(isAdminSigned(ev, members, verify, signerCertsOf)) { "demote not admin-signed" }
                require(requireNotNull(policy).allows(ev.actor, members, WhisperGroupCapability.PROMOTE_DEMOTE)) {
                    "demote not permitted by policy"
                }
                val target = targetOfPayload(innerPayload)
                require(members[target] == WhisperGroupRole.ADMIN) { "demote of non-admin" }
                require(members.count { it.value == WhisperGroupRole.ADMIN } > 1) {
                    "cannot demote last admin"
                }
                members[target] = WhisperGroupRole.MEMBER
                epoch = ev.epoch
            }
            WhisperGroupEventType.SETTINGS -> {
                require(ev.epoch == epoch) { "settings must not bump epoch" }
                require(isMemberSigned(ev, members, verify, signerCertsOf)) { "settings not admin-signed" }
                require(requireNotNull(policy).allows(ev.actor, members, WhisperGroupCapability.EDIT_INFO)) {
                    "settings not admin-signed (not permitted by policy)"
                }
                val (send, desc, edit) = parseGroupSettings(innerPayload) ?: error("bad settings payload")
                if (send != null) {
                    adminOnlySend = send
                    val current = requireNotNull(policy)
                    policy = current.copy(
                        memberCapabilities = if (send) {
                            current.memberCapabilities - WhisperGroupCapability.SEND_MESSAGES
                        } else {
                            current.memberCapabilities + WhisperGroupCapability.SEND_MESSAGES
                        },
                    )
                }
                if (edit != null) {
                    membersCanEdit = edit
                    // Mirror into the policy so Group Info toggles and the
                    // Permissions screen never drift out of sync.
                    val current = requireNotNull(policy)
                    policy = current.copy(
                        memberCapabilities = if (edit) {
                            current.memberCapabilities + WhisperGroupCapability.EDIT_PICTURE + WhisperGroupCapability.EDIT_INFO
                        } else {
                            current.memberCapabilities - WhisperGroupCapability.EDIT_PICTURE - WhisperGroupCapability.EDIT_INFO
                        },
                    )
                }
                if (desc != null) description = desc.take(WhisperGroupsConfig.MAX_GROUP_DESC_CHARS)
                // No epoch bump: settings change no crypto scope, so in-flight
                // sends never go stale on a settings change.
            }
            WhisperGroupEventType.INVITE -> {
                require(ev.epoch == epoch) { "invite must not bump epoch" }
                require(isMemberSigned(ev, members, verify, signerCertsOf)) { "invite not signed by inviter" }
                require(members[ev.actor] == WhisperGroupRole.ADMIN || !inviteAdminsOnly) {
                    "invite not admin-signed"
                }
                require(requireNotNull(policy).allows(ev.actor, members, WhisperGroupCapability.INVITE_MEMBERS)) {
                    "invite not permitted by policy"
                }
                val target = targetOfPayload(innerPayload)
                require(!members.containsKey(target)) { "invite of existing member" }
                require(!invited.contains(target)) { "already invited" }
                require(members.size + invited.size < WhisperGroupsConfig.MAX_MEMBERS) { "group full" }
                invited.add(target)
            }
            WhisperGroupEventType.JOIN -> {
                require(!members.containsKey(ev.actor)) { "join by existing member" }
                require(invited.contains(ev.actor)) { "join without invite" }
                require(memberSignatureValid(ev, verify, signerCertsOf)) { "join not self-signed" }
                require(members.size < WhisperGroupsConfig.MAX_MEMBERS) { "group full" }
                members[ev.actor] = WhisperGroupRole.MEMBER
                joinEpoch[ev.actor] = ev.epoch
                invited.remove(ev.actor)
                epoch = ev.epoch
            }
            WhisperGroupEventType.DECLINE -> {
                require(ev.epoch == epoch) { "decline must not bump epoch" }
                require(invited.contains(ev.actor)) { "decline without invite" }
                require(memberSignatureValid(ev, verify, signerCertsOf)) { "decline not self-signed" }
                invited.remove(ev.actor)
            }
            WhisperGroupEventType.CANCEL -> {
                require(ev.epoch == epoch) { "cancel must not bump epoch" }
                require(isAdminSigned(ev, members, verify, signerCertsOf)) { "cancel not admin-signed" }
                require(requireNotNull(policy).allows(ev.actor, members, WhisperGroupCapability.INVITE_MEMBERS)) {
                    "cancel not permitted by policy"
                }
                val target = targetOfPayload(innerPayload)
                require(invited.contains(target)) { "cancel without invite" }
                invited.remove(target)
            }
            WhisperGroupEventType.PICTURE -> {
                require(ev.epoch == epoch) { "picture must not bump epoch" }
                require(isMemberSigned(ev, members, verify, signerCertsOf)) { "picture not admin-signed" }
                require(requireNotNull(policy).allows(ev.actor, members, WhisperGroupCapability.EDIT_PICTURE)) {
                    "picture not admin-signed (not permitted by policy)"
                }
                val picUrl = parseGroupPicture(innerPayload) ?: error("bad picture payload")
                picture = WhisperGroupPicture(url = picUrl, epoch = ev.epoch)
            }
            WhisperGroupEventType.POLICY -> {
                val current = requireNotNull(policy) { "policy missing after create" }
                require(ev.actor == current.ownerId) { "policy not signed by current owner" }
                require(isAdminSigned(ev, members, verify, signerCertsOf)) { "policy not owner-signed" }
                val next = parseGroupPolicyPayload(innerPayload) ?: error("bad or unsupported policy payload")
                require(ev.epoch == if (next.ownerId != current.ownerId) epoch + 1 else epoch) {
                    "policy epoch mismatch"
                }
                next.validateFor(members)
                policy = next
                inviteAdminsOnly = WhisperGroupCapability.INVITE_MEMBERS !in next.memberCapabilities
                adminOnlySend = WhisperGroupCapability.SEND_MESSAGES !in next.memberCapabilities
                membersCanEdit = WhisperGroupCapability.EDIT_PICTURE in next.memberCapabilities ||
                    WhisperGroupCapability.EDIT_INFO in next.memberCapabilities
                // Ownership changes are authorization-scope changes; all members
                // observe a new epoch before any later encrypted group delivery.
                if (next.ownerId != current.ownerId) epoch = ev.epoch
            }
            // Forward-compat: a type shipped after this build is never trusted,
            // never skipped — it truncates the log here in the tolerant path.
            WhisperGroupEventType.UNKNOWN -> error("unknown event type (newer build?)")
            WhisperGroupEventType.CREATE -> error("unreachable")
        }
        // Fully verified event: advance the log head (CREATE via continue above).
        logHeadSeq = ev.seq
        logHeadHash = groupEventHash(ev)
        chainPrevHash = logHeadHash
        chainPrevSeq = ev.seq
    }
    require(members.isNotEmpty()) { "empty group" }
    val ranges = (joinEpoch.keys + closedRanges.keys).associateWith { user ->
        val closed = closedRanges[user].orEmpty()
        val open = joinEpoch[user]?.let { listOf(it..Long.MAX_VALUE) }.orEmpty()
        closed + open
    }
    return WhisperGroupMembership(
        groupId, epoch, members.toMap(), requireNotNull(policy) { "missing group policy" }, name, inviteAdminsOnly, ranges,
        invited.toSet(), picture, degraded = false, badSeq = null,
        adminOnlySend = adminOnlySend, membersCanEdit = membersCanEdit,
        description = description,
        logHeadSeq = logHeadSeq, logHeadHash = logHeadHash,
    )
}

/**
 * Poison-tolerant wrapper around [applyEvents]: a single malformed or
 * hostile event (any member can publish under their own actor key — RLS only
 * checks coarse membership) must brick NEITHER the group NOR every other
 * group. On the first unverifiable event the verified prefix still yields a
 * usable membership flagged [WhisperGroupMembership.degraded]; history at and
 * after [WhisperGroupMembership.badSeq] is dropped, never trusted. A bad
 * CREATE (prefix of length 1) still fails the whole log — nothing verifiable
 * exists without it.
 */
fun applyEventsTolerant(
    groupId: String,
    events: List<WhisperGroupEvent>,
    verify: (payload: ByteArray, sigB64: String, signerX509B64: String) -> Boolean,
    signerCertsOf: (userId: String) -> List<String>,
): WhisperGroupMembership {
    if (events.isEmpty()) error("Group has no history.")
    try {
        return applyEvents(groupId, events, verify, signerCertsOf)
    } catch (first: RuntimeException) {
        // A failing prefix can never become valid by appending more events, so
        // failure is MONOTONIC in prefix length. Binary-search the first bad
        // index instead of rescanning every prefix (the old linear scan was
        // O(k²) signature verifications: a long poisoned log could freeze the
        // sync/UI for minutes). O(k log k) total.
        var low = 1
        var high = events.size
        var firstBad = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val failed = try {
                applyEvents(groupId, events.subList(0, mid), verify, signerCertsOf)
                false
            } catch (_: RuntimeException) {
                true
            }
            if (failed) {
                firstBad = mid
                high = mid - 1
            } else {
                low = mid + 1
            }
        }
        // Nothing verifiable exists without a valid CREATE (prefix of length 1).
        if (firstBad <= 1) throw first
        val good = applyEvents(groupId, events.subList(0, firstBad - 1), verify, signerCertsOf)
        android.util.Log.w(
            "WhisperGroups",
            "log truncated at seq ${events[firstBad - 1].seq}: ${first.message}",
        )
        return good.copy(degraded = true, badSeq = events[firstBad - 1].seq)
    }
}

private fun isAdminSigned(
    ev: WhisperGroupEvent,
    members: Map<String, WhisperGroupRole>,
    verify: (ByteArray, String, String) -> Boolean,
    signerCertsOf: (String) -> List<String>,
): Boolean {
    if (members[ev.actor] != WhisperGroupRole.ADMIN) return false
    return memberSignatureValid(ev, verify, signerCertsOf)
}

/** Any current member with a valid signature (used for ADD under open invites). */
private fun isMemberSigned(
    ev: WhisperGroupEvent,
    members: Map<String, WhisperGroupRole>,
    verify: (ByteArray, String, String) -> Boolean,
    signerCertsOf: (String) -> List<String>,
): Boolean {
    if (!members.containsKey(ev.actor)) return false
    return memberSignatureValid(ev, verify, signerCertsOf)
}

/**
 * Signature check under the ACCOUNT-owned signer model (20261019:
 * reinstall-proof group events).
 *
 * When the row carries [WhisperGroupEvent.signerCert] (all rows written by
 * 1.1.7+ clients), the event is verified against THAT cert — the key that
 * actually made [WhisperGroupEvent.adminSig] — and the row cert must belong
 * to the actor's published signer set (`signerCertsOf`, every signer the
 * account ever published). A reinstall keeps the old key in the set, so
 * history signed by a previous device key still verifies; a cert the
 * account never published is rejected fail-closed even if it would verify.
 * Rows without a signer cert (pre-1.1.7 dev data only — groups were not
 * publicly shipped before this release) keep the legacy current-bundle-only
 * behavior.
 */
private fun memberSignatureValid(
    ev: WhisperGroupEvent,
    verify: (ByteArray, String, String) -> Boolean,
    signerCertsOf: (String) -> List<String>,
): Boolean {
    val signBytes = groupEventSignBytes(ev.groupId, ev.seq, ev.epoch, ev.type, ev.actor, ev.payloadJson)
    ev.signerCert?.let { rowCert ->
        if (rowCert !in signerCertsOf(ev.actor)) {
            if (publishedSha8Of(ev.groupId, ev.seq, ev.type.wire) != null) {
                android.util.Log.w(
                    "WhisperGroups",
                    "row signer cert outside published set seq=${ev.seq} type=${ev.type.wire}",
                )
            }
            return false
        }
        return verify(signBytes, ev.adminSig, rowCert)
    }
    val signer = signerCertsOf(ev.actor).firstOrNull() ?: return false
    return verify(signBytes, ev.adminSig, signer)
}

/** REMOVE/PROMOTE/DEMOTE/INVITE/CANCEL carry the subject user id as the raw payload; RENAME carries the name. */
private fun targetOfPayload(payloadJson: String): String = payloadJson.trim().trim('"')

/**
 * Group-picture payload: `{"url","frames":{memberId: sealedKeyFrame}}`.
 * The URL is server-visible metadata; each frame seals the image key to one
 * member through their 1:1 session (same primitive as message fan-out).
 */
fun buildGroupPicturePayload(url: String, frames: Map<String, String>): String =
    groupJson.encodeToString(
        kotlinx.serialization.json.JsonObject.serializer(),
        buildJsonObject {
            put("url", url)
            put("frames", groupJson.encodeToJsonElement(
                kotlinx.serialization.builtins.MapSerializer(
                    kotlinx.serialization.serializer<String>(),
                    kotlinx.serialization.serializer<String>(),
                ),
                frames,
            ))
        },
    )

fun parseGroupPicturePayload(raw: String): Pair<String, Map<String, String>>? = runCatching {
    val obj = groupJson.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonObject ?: return null
    val url = (obj["url"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull ?: return null
    if (url.isBlank()) return null
    // A legacy "iv" key (always "") is tolerated and ignored when present.
    val frames = (obj["frames"] as? kotlinx.serialization.json.JsonObject)
        ?.mapNotNull { (k, v) -> (v as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.let { k to it } }
        .orEmpty().toMap()
    url to frames
}.getOrNull()

private fun parseGroupPicture(raw: String): String? =
    parseGroupPicturePayload(raw)?.first

/**
 * Group-settings payload: `{"adminSend":bool,"editMembers":bool,"desc":string}`
 * (all optional; absent keys leave the current value untouched).
 */
fun buildGroupSettingsPayload(adminSend: Boolean?, desc: String?, editMembers: Boolean? = null): String =
    groupJson.encodeToString(
        kotlinx.serialization.json.JsonObject.serializer(),
        buildJsonObject {
            if (adminSend != null) put("adminSend", adminSend)
            if (editMembers != null) put("editMembers", editMembers)
            if (desc != null) put("desc", desc.take(WhisperGroupsConfig.MAX_GROUP_DESC_CHARS))
        },
    )

fun parseGroupSettings(raw: String): Triple<Boolean?, String?, Boolean?>? = runCatching {
    val obj = groupJson.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonObject ?: return null
    val send = (obj["adminSend"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()
    val desc = (obj["desc"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
    val edit = (obj["editMembers"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()
    Triple(send, desc, edit)
}.getOrNull()

// ── Envelope helpers ────────────────────────────────────────────────────

/** Builds one member's frame plaintext (sealed next via the 1:1 session). */
fun buildGroupFrameBody(
    groupId: String,
    epoch: Long,
    seq: Long,
    plaintext: String,
    headSeq: Long? = null,
    headHash: String? = null,
): String =
    groupJson.encodeToString(
        WhisperGroupFrameBody.serializer(),
        WhisperGroupFrameBody(
            v = WhisperGroupsConfig.ENVELOPE_VERSION, g = groupId, e = epoch, s = seq,
            body = plaintext, lh = headSeq, hh = headHash,
        ),
    )

/**
 * Opens + verifies a received frame against its row. Returns the plaintext
 * body, or null (fail-closed, no mutation) on ANY mismatch: wrong group,
 * wrong epoch, bad envelope version.
 */
fun openGroupFrameBody(groupId: String, epoch: Long, framePlaintext: String): String? =
    openGroupFrameBodyFull(groupId, epoch, framePlaintext)?.body

/** Full frame parse incl. the B-1 log-head seal (lh/hh), null on any mismatch. */
fun openGroupFrameBodyFull(groupId: String, epoch: Long, framePlaintext: String): WhisperGroupFrameBody? = runCatching {
    val body = groupJson.decodeFromString(WhisperGroupFrameBody.serializer(), framePlaintext)
    if (body.v != WhisperGroupsConfig.ENVELOPE_VERSION) return null
    if (body.g != groupId || body.e != epoch) return null
    body
}.getOrNull()

fun encodeGroupRow(row: WhisperGroupRowContent): String =
    groupJson.encodeToString(WhisperGroupRowContent.serializer(), row)

fun decodeGroupRow(raw: String): WhisperGroupRowContent? = runCatching {
    groupJson.decodeFromString(WhisperGroupRowContent.serializer(), raw)
}.getOrNull()

// ── Structured frame bodies (text/image/reply/poll/vote/mentions) ───────
// A frame body is either legacy bare text (pre-parity sends) or
// `wg1:<json>` (WhisperGroupContent). The prefix makes the two
// unambiguous: old clients render the caption fallback carried in `t`,
// new clients render the full card. Everything rides INSIDE the sealed
// frame — the server never sees structure, only frame sizes.

/** Prefix marking a structured group frame body. */
const val GROUP_CONTENT_PREFIX = "wg1:"

/** Image attachment reference: bytes live on the blob host, key sealed per member. */
@Serializable
data class GroupImageRef(
    val url: String,
    /** Base64 AES-256-GCM key for THIS image (sealed per member via the frame). */
    val key: String,
    val att: String? = null,
    val mime: String = "image/jpeg",
    /** Epoch seconds after which clients render expired (null = keeps). */
    val exp: Long? = null,
)

/** Reply quote snapshot (names/text frozen at send time — no extra fetch). */
@Serializable
data class GroupReplyRef(
    /** client_id of the quoted row (best-effort scroll target). */
    val id: String,
    val sender: String,
    val text: String,
)

/** A poll card: question + up to 6 options (enforced at send time). */
@Serializable
data class GroupPoll(
    /** Stable poll id (client UUID) votes reference. */
    val id: String,
    val q: String,
    val opts: List<String>,
)

/** One vote: latest vote per sender per poll wins the tally. */
@Serializable
data class GroupVote(
    val poll: String,
    val opt: Int,
)

@Serializable
data class WhisperGroupContent(
    /** Caption / plain text (also the legacy fallback for old clients). */
    val t: String = "",
    val img: GroupImageRef? = null,
    val reply: GroupReplyRef? = null,
    val poll: GroupPoll? = null,
    val vote: GroupVote? = null,
    /** Admin poll close (poll id); freezes the tally, disables voting. */
    val pollClose: String? = null,
    val mentions: List<String> = emptyList(),
)

fun buildGroupContentBody(c: WhisperGroupContent): String =
    GROUP_CONTENT_PREFIX + groupJson.encodeToString(WhisperGroupContent.serializer(), c)

/** Parses a frame body; legacy bare text becomes `t`, corrupt JSON degrades to `t = raw`. */
fun parseGroupContentBody(raw: String): WhisperGroupContent {
    if (!raw.startsWith(GROUP_CONTENT_PREFIX)) return WhisperGroupContent(t = raw)
    return runCatching {
        groupJson.decodeFromString(WhisperGroupContent.serializer(), raw.removePrefix(GROUP_CONTENT_PREFIX))
    }.getOrDefault(WhisperGroupContent(t = raw))
}

// ── Server row DTOs (snake_case wire, mirror the SQL tables) ────────────

@Serializable
internal data class GroupRow(
    val id: String,
    val name: String,
    val epoch: Long,
    @SerialName("created_by") val createdBy: String,
)

@Serializable
internal data class GroupRowInsert(
    val id: String,
    val name: String,
    val epoch: Long,
    @SerialName("created_by") val createdBy: String,
)

@Serializable
internal data class GroupMemberRow(
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    val role: String,
    @SerialName("invited_by") val invitedBy: String? = null,
)

@Serializable
internal data class GroupInviteRow(
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("invited_by") val invitedBy: String,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
internal data class GroupInviteInsert(
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("invited_by") val invitedBy: String,
    @SerialName("client_version_code") val clientVersionCode: Int,
)

/** One outstanding invite for the invite-card UI. */
data class GroupInviteInfo(
    val groupId: String,
    val groupName: String,
    val invitedBy: String,
    val invitedByName: String,
    val createdAt: String,
)

@Serializable
internal data class GroupEventRow(
    val id: String,
    @SerialName("group_id") val groupId: String,
    val seq: Long,
    val epoch: Long,
    val type: String,
    val actor: String,
    val payload: String,
    @SerialName("admin_sig") val adminSig: String,
    @SerialName("signer_cert") val signerCert: String? = null,
)

@Serializable
internal data class GroupEventInsert(
    @SerialName("group_id") val groupId: String,
    val seq: Long,
    val epoch: Long,
    val type: String,
    val actor: String,
    val payload: String,
    @SerialName("admin_sig") val adminSig: String,
    /** The signer cert for [adminSig] — the same published key the local
     *  signer self-checks against just above; archived so a reinstall
     *  (new account device key) can still verify this signature. */
    @SerialName("signer_cert") val signerCert: String? = null,
    @SerialName("client_version_code") val clientVersionCode: Int,
)

@Serializable
internal data class GroupMessageRow(
    val id: String,
    @SerialName("group_id") val groupId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("client_id") val clientId: String,
    val content: String,
    @SerialName("content_iv") val contentIv: String,
    val epoch: Long,
    @SerialName("created_at") val createdAt: String? = null,
    /** Traffic class (chat/poll/vote/image): push + tally routing, never content. */
    @SerialName("msg_kind") val msgKind: String = "chat",
)

@Serializable
internal data class GroupMessageInsert(
    @SerialName("group_id") val groupId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("client_id") val clientId: String,
    val content: String,
    @SerialName("content_iv") val contentIv: String,
    val epoch: Long,
    @SerialName("client_version_code") val clientVersionCode: Int,
    @SerialName("msg_kind") val msgKind: String = "chat",
)

/** Slim projection for unread counting: never downloads ciphertext just to count rows. */
@Serializable
internal data class GroupUnreadRow(
    @SerialName("sender_id") val senderId: String,
    @SerialName("created_at") val createdAt: String? = null,
)

/** One decrypted group chat line for the UI. */
data class WhisperGroupChatMessage(
    val id: String,
    val groupId: String,
    /** Server row id; client_id rides separately for receipts/tombstones. */
    val clientId: String = "",
    val senderId: String,
    val senderName: String,
    val body: String,
    val createdAt: String,
    val epoch: Long,
    val mine: Boolean,
    val image: GroupImageRef? = null,
    val reply: GroupReplyRef? = null,
    val poll: GroupPoll? = null,
    val vote: GroupVote? = null,
    /** Admin poll-close marker (poll id); freezes the tally when present. */
    val pollClose: String? = null,
    val mentions: List<String> = emptyList(),
    /** Seen-by user ids for my messages (receipts lane; empty until loaded). */
    val seenBy: List<String> = emptyList(),
)

// ── Transport ops (all flag-gated, 1:1 paths untouched) ─────────────────
// Offline sends queue sealed bundles in the Room outbox (groupId legs of
// WhisperOutgoingQueue, drained by flushGroupOutbox on hub/chat loads);
// every open re-verifies the event log incrementally off the local cache;
// event verification is TOFU against current bundle signers (see file header).

private fun groupClientVersion(): Int = com.frerox.toolz.BuildConfig.VERSION_CODE

private fun WhisperRepository.requireMe(): String {
    val me = myId
    require(me.isNotBlank()) { "Not signed in." }
    return me
}

/**
 * Published-signer set for an actor (one bundle fetch per actor; pre-fetched
 * before apply). 20261019 account-owned signer history: group events verify
 * against the cert ON the row, which must belong to THIS set — every signer
 * the account ever published. A reinstall keeps the old cert published, so
 * the new device still verifies the log the previous device key signed
 * (§15.4: the group belongs to the ACCOUNT, not the install).
 *
 * SELF reads the own archive rows (RLS: self only). A failed self-read
 * degrades to current-key-only — it can never ADD a key the account did not
 * publish. Peers resolve through whisper-bundle-fetch (service role), which
 * returns `signer_history` alongside the binding.
 */
@Serializable
private data class SignerCertRow(@SerialName("signer_cert") val signerCert: String)

private suspend fun WhisperRepository.signerCertsOf(userId: String): List<String> {
    if (userId == myId) {
        val current = crypto.protocolSigningPublicKeyBase64()
        val archived = runCatching {
            db.from("whisper_group_signer_history").select {
                filter { eq("user_id", myId) }
            }.decodeList<SignerCertRow>()
        }.getOrElse {
            android.util.Log.w("WhisperGroups", "own signer-history read failed (${it.message}); current key only")
            emptyList()
        }.map { it.signerCert }.filter { it.isNotBlank() }
        return (listOfNotNull(current) + archived).distinct()
    }
    return sessionFactory.verifiedSignerCerts(userId).orEmpty()
}

private fun WhisperRepository.groupVerify(
    payload: ByteArray,
    sigB64: String,
    signerX509B64: String,
): Boolean = crypto.verifyProtocol(payload, sigB64, signerX509B64)

private fun GroupEventRow.toModel() = WhisperGroupEvent(
    id = id,
    groupId = groupId,
    seq = seq,
    epoch = epoch,
    // Unknown future wire types decode to UNKNOWN (fail-closed + truncatable
    // inside applyEvents) instead of throwing here and bricking the sync
    // before the tolerant path ever runs.
    type = WhisperGroupEventType.of(type) ?: WhisperGroupEventType.UNKNOWN,
    actor = actor,
    payloadJson = payload,
    adminSig = adminSig,
    signerCert = signerCert,
)

/** Fetches + verifies the full event log, persists the cache, returns membership. */
suspend fun WhisperRepository.syncGroup(groupId: String): Result<WhisperGroupMembership> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val membership = fetchVerifiedMembership(groupId).getOrThrow()
    if (!membership.isMember(me)) error("You are no longer a member of this group.")
    membership
}

/** Verified log without the membership requirement (join path for invitees). */
suspend fun WhisperRepository.fetchVerifiedMembership(groupId: String): Result<WhisperGroupMembership> = runCatching {
    requireGroupsEnabled()
    requireMe()
    groupIo { fetchVerifiedMembershipInner(groupId).getOrThrow() }
}

private suspend fun WhisperRepository.fetchVerifiedMembershipInner(groupId: String): Result<WhisperGroupMembership> =
    runCatching {
    requireGroupsEnabled()
    requireMe()
    val group = db.from("whisper_groups").select { filter { eq("id", groupId) } }
        .decodeSingleOrNull<GroupRow>() ?: error("Group not found.")
    // Incremental sync: the local cache holds the verified prefix, so only
    // rows past the cached watermark travel the network on a warm device.
    val cached = groupDao.events(groupId)
    val watermark = cached.maxOfOrNull { it.seq } ?: 0L
    suspend fun fetchFresh(afterSeq: Long): List<WhisperGroupEvent> {
        // PostgREST caps an unbounded select at the project's max-rows (1 000
        // on Supabase), so a fresh device used to verify only the first 1 000
        // events of a long-lived group while this file supports 5 000 — a
        // removal/rename past the cap was invisible to verification. Page
        // explicitly on seq and read one row past the cap so an oversized log
        // fails honestly instead of being treated as complete.
        val rows = mutableListOf<GroupEventRow>()
        var offset = 0L
        while (rows.size <= WhisperGroupsConfig.MAX_VERIFIED_EVENTS) {
            val batch = db.from("whisper_group_events").select {
                filter {
                    eq("group_id", groupId)
                    if (afterSeq > 0) gt("seq", afterSeq)
                }
                order("seq", Order.ASCENDING)
                range(offset, offset + WhisperGroupsConfig.EVENT_PAGE_SIZE - 1)
            }.decodeList<GroupEventRow>()
            rows += batch
            if (batch.size.toLong() < WhisperGroupsConfig.EVENT_PAGE_SIZE) break
            offset += WhisperGroupsConfig.EVENT_PAGE_SIZE
        }
        return rows.sortedBy { it.seq }.map { it.toModel() }
    }
    var events = (cached.map { it.toModel() } + fetchFresh(watermark))
        .distinctBy { it.id }.sortedBy { it.seq }
    if (events.isEmpty()) {
        val me = requireMe()
        if (group.createdBy == me) {
            val payload = groupJson.encodeToString(
                kotlinx.serialization.json.JsonObject.serializer(),
                kotlinx.serialization.json.buildJsonObject {
                    put("name", group.name.ifBlank { "Group" })
                    put("invite", "admins")
                },
            )
            runCatching {
                publishGroupEvent(
                    groupId = groupId,
                    seq = 1,
                    epoch = 0,
                    type = WhisperGroupEventType.CREATE,
                    actor = me,
                    payload = payload,
                ).getOrThrow()
            }
            events = fetchFresh(0).distinctBy { it.id }.sortedBy { it.seq }
        }
        if (events.isEmpty()) error("Group has no history.")
    }
    require(events.size <= WhisperGroupsConfig.MAX_VERIFIED_EVENTS) {
        "Group history is too large to verify safely."
    }
    suspend fun verifyAll(log: List<WhisperGroupEvent>): WhisperGroupMembership {
        // Pre-fetch every distinct actor's published signer SET (bundle fetch
        // is suspend; the verifier lambda below is a pure map read — never
        // blocks). Reinstall-proof: sets carry past certs, not just current.
        val actors = log.map { it.actor }.distinct()
        suspend fun fetchAll(): Map<String, List<String>> {
            // Actor count is bounded by group membership (≤ MAX_MEMBERS) but the
            // fetches are independent network round-trips: sequential prefetch
            // multiplied first-open latency by the member count and could blow
            // the whole-group timeout. Same bounded fan-out as group sync.
            val permits = Semaphore(WhisperGroupsConfig.GROUP_SYNC_CONCURRENCY)
            return kotlinx.coroutines.coroutineScope {
                actors.map { uid ->
                    async {
                        permits.withPermit { uid to signerCertsOf(uid) }
                    }
                }.awaitAll().toMap()
            }
        }
        val cold = runCatching {
            val keys = fetchAll()
            applyEventsTolerant(
                groupId = groupId,
                events = log,
                verify = { payload, sig, signer -> groupVerify(payload, sig, signer) },
                signerCertsOf = { uid -> keys[uid].orEmpty() },
            )
        }.getOrNull()
        if (cold != null) return cold
        // One cold-retry round on ANY verification failure: cached peer signer
        // sets can miss a signer that was rotated after the cache pin, and
        // verification must never stick on a cache window. Clear the pin,
        // refetch, retry once; a genuine failure rethrows with its original
        // shape so verifyOrDiagnose's attribution keeps working (re-runs are
        // safe — applyEventsTolerant is rerun by the bisect path already).
        actors.forEach { sessionFactory.invalidateSignerCache(it) }
        val keys = fetchAll()
        return applyEventsTolerant(
            groupId = groupId,
            events = log,
            verify = { payload, sig, signer -> groupVerify(payload, sig, signer) },
            signerCertsOf = { uid -> keys[uid].orEmpty() },
        )
    }
    // A dead CREATE never verifies (fail-closed by design): attribute it.
    // Since 20261019 (account signer history) a REINSTALL no longer lands
    // here — the new install verifies via the archived signer set. A dead
    // create now means the row genuinely does not verify: tampered/corrupt
    // log, or stale pre-update rows whose signer was never archived.
    val me = requireMe()
    suspend fun verifyOrDiagnose(log: List<WhisperGroupEvent>): WhisperGroupMembership {
        try {
            return verifyAll(log)
        } catch (e: Throwable) {
            val raw = e.message.orEmpty()
            val creator = log.firstOrNull { it.type == WhisperGroupEventType.CREATE }?.actor
            if ("bad create signature" in raw && creator != null) {
                val why = if (creator == me) {
                    "this device cannot verify your own group's creation row — the row " +
                        "does not check out against your account's published signer set " +
                        "(corrupt or tampered log, or pre-update data). Pull to re-sync; " +
                        "if it persists, create a fresh group."
                } else {
                    "the creator's event rows do not verify against their account's " +
                        "published signer history (corrupt or tampered log). Pull to " +
                        "re-sync; if it persists, ask the creator to recreate the group."
                }
                error("$raw — $why")
            }
            throw e
        }
    }
    var membership = verifyOrDiagnose(events)
    if (membership.degraded && (membership.badSeq ?: Long.MAX_VALUE) <= watermark) {
        // The poison sits AT/BELOW the watermark: the local cache itself is
        // suspect (diverged or poisoned). Drop it and refetch the full log —
        // the tolerant path then truncates at the true first-bad event.
        groupDao.clearEvents(groupId)
        events = fetchFresh(0)
        if (events.isEmpty()) error("Group has no history.")
        require(events.size <= WhisperGroupsConfig.MAX_VERIFIED_EVENTS) {
            "Group history is too large to verify safely."
        }
        membership = verifyOrDiagnose(events)
    }
    val verifiedEvents = if (membership.degraded) events.filter { it.seq < (membership.badSeq ?: Long.MAX_VALUE) } else events
    persistGroupCache(group, membership, verifiedEvents)
    membership
}

private fun WhisperGroupEventEntity.toModel() = WhisperGroupEvent(
    id = id,
    groupId = groupId,
    seq = seq,
    epoch = epoch,
    // Same forward-compat rule as the network row above (cached rows may
    // predate this build's known set after a downgrade/restore).
    type = WhisperGroupEventType.of(type) ?: WhisperGroupEventType.UNKNOWN,
    actor = actor,
    payloadJson = payload,
    adminSig = adminSig,
    signerCert = signerCert,
)

suspend fun WhisperRepository.syncGroups(): Result<List<WhisperGroupMembership>> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val myRows = groupIo {
        db.from("whisper_group_members").select { filter { eq("user_id", me) } }
            .decodeList<GroupMemberRow>()
    }
    // Per-group isolation: one poisoned or unreachable group must never hide
    // the healthy ones (a total failure still surfaces when nothing synced).
    // Authoritative removals evict the local cache: without this a kicked
    // group lingers in cachedGroups forever (sync fails, cache never clears).
    // Groups sync CONCURRENTLY: sequential syncs multiplied one hung group
    // into a hung list (the "does not load" class); each leg still isolates.
    val ok = java.util.Collections.synchronizedList(mutableListOf<WhisperGroupMembership>())
    val failures = java.util.concurrent.atomic.AtomicInteger(0)
    val firstFailure = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
    // Bounded fan-out: each leg fetches + verifies a full event log (network +
    // signature checks). Unbounded async over every group let a user in dozens
    // of groups open as many sockets/verifications at once — a request storm
    // and memory spike. 4 concurrent legs keeps the list responsive without
    // starving the pool.
    val permits = Semaphore(WhisperGroupsConfig.GROUP_SYNC_CONCURRENCY)
    kotlinx.coroutines.coroutineScope {
        myRows.map { row ->
            async {
                permits.withPermit {
                    syncGroup(row.groupId)
                        .onSuccess { ok.add(it) }
                        .onFailure {
                            failures.incrementAndGet()
                            firstFailure.compareAndSet(null, it)
                            val msg = it.message.orEmpty()
                            if ("no longer a member" in msg || "Group not found" in msg) {
                                runCatching { purgeDepartedGroup(row.groupId) }
                            }
                            android.util.Log.w("WhisperGroups", "syncGroups: skipping one group: ${it.message}")
                        }
                }
            }
        }.awaitAll()
    }
    // Total failure: with a single group the per-group reason IS the sync
    // result (a generic "couldn't sync" would bury e.g. the no-history /
    // not-member cause), so rethrow it for the mapped error text. Multiple
    // groups keep the generic message (causes may differ per group).
    if (ok.isEmpty() && failures.get() > 0) {
        val cause = firstFailure.get()
        if (myRows.size == 1 && cause != null) throw cause
        error("Couldn't sync your groups. Check your connection and retry.")
    }
    // Kicked/disbanded groups vanish from the server members list but linger
    // in the local cache (nothing else clears them): evict cached groups
    // outside the authoritative server set. Transient per-group failures stay
    // cached — only non-membership evicts.
    val myIds = myRows.map { it.groupId }.toSet()
    runCatching {
        groupDao.allGroups().filter { it.id !in myIds }.forEach { stale ->
            purgeDepartedGroup(stale.id)
        }
    }
    ok
}

/**
 * Drops all local cached state for a group that was authoritatively left,
 * disbanded, or from which the user was removed: Room cache rows (group,
 * members, signed events), the read watermark, notification preference
 * override, and mute state.
 */
internal suspend fun WhisperRepository.purgeDepartedGroup(groupId: String) {
    if (groupId.isBlank()) return
    groupDao.deleteGroup(groupId)
    groupDao.clearMembers(groupId)
    groupDao.clearEvents(groupId)
    groupReadStore.clearGroup(groupId)
    groupNotifPrefs.clearOverride(groupId)
    mutePrefs.unmuteUser("group:$groupId")
}

private suspend fun WhisperRepository.persistGroupCache(
    group: GroupRow,
    membership: WhisperGroupMembership,
    events: List<WhisperGroupEvent>,
) {
    val now = System.currentTimeMillis()
    groupDao.upsertGroup(
        WhisperGroupEntity(
            id = group.id,
            name = membership.name.ifBlank { group.name },
            epoch = membership.epoch,
            createdBy = group.createdBy,
            updatedAtMs = now,
        ),
    )
    groupDao.clearMembers(group.id)
    groupDao.upsertMembers(
        membership.members.map { (uid, role) ->
            WhisperGroupMemberEntity(
                groupId = group.id,
                memberId = uid,
                role = role.wire,
                invitedBy = null,
            )
        },
    )
    // A degraded log is persisted as the VERIFIED PREFIX only. Purge any
    // previously cached rows at/after the break so the local cache can never
    // be mistaken for a fully verified log (system-event UI, re-verification).
    membership.badSeq?.let { groupDao.deleteEventsFrom(group.id, it) }
    groupDao.insertEvents(
        events.map {
            WhisperGroupEventEntity(
                id = it.id,
                groupId = it.groupId,
                seq = it.seq,
                epoch = it.epoch,
                type = it.type.wire,
                actor = it.actor,
                payload = it.payloadJson,
                adminSig = it.adminSig,
                signerCert = it.signerCert,
                createdAtMs = now,
            )
        },
    )
}

/** Cached group list for the Chats tab (offline-safe; sync fills it). */
suspend fun WhisperRepository.cachedGroups(): List<WhisperGroupEntity> = groupDao.allGroups()

suspend fun WhisperRepository.cachedGroupMembers(groupId: String): List<WhisperGroupMemberEntity> =
    groupDao.members(groupId)

/** Creates a group: row + own admin row + persistent INVITEs (join starts membership). */
/**
 * Outcome of [createGroup]. The group exists as soon as this is returned;
 * [failedInvites] names the friends whose invite could not be delivered so the
 * creator can retry them from group info. A partial fan-out must NOT fail the
 * create: the CREATE event is already committed and reporting failure would
 * leave an invisible group behind (and tempt a duplicate retry).
 */
data class GroupCreation(
    val groupId: String,
    val failedInvites: List<String>,
)

suspend fun WhisperRepository.createGroup(
    name: String,
    memberIds: List<String>,
    inviteAdminsOnly: Boolean,
): Result<GroupCreation> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val cleanName = name.trim().take(WhisperGroupsConfig.MAX_GROUP_NAME_CHARS)
    require(cleanName.isNotBlank()) { "Group name is required." }
    val others = memberIds.filter { it.isNotBlank() && it != me }.distinct()
    // Solo groups (me only, for personal notes, drafts, or staged groups) are fully supported.
    require(1 + others.size <= WhisperGroupsConfig.MAX_MEMBERS) {
        "Groups hold ${WhisperGroupsConfig.MAX_MEMBERS} members max."
    }
    // Friends-only adds: every invitee must be an accepted friend.
    if (others.isNotEmpty()) {
        val friendIds = getFriends().getOrThrow().map { it.id }.toSet()
        val strangers = others.filter { it !in friendIds }
        require(strangers.isEmpty()) { "Only friends can be added to a group." }
    }
    val groupId = java.util.UUID.randomUUID().toString()
    db.from("whisper_groups").insert(GroupRowInsert(id = groupId, name = cleanName, epoch = 0, createdBy = me))
    try {
        db.from("whisper_group_members").insert(GroupMemberRow(groupId = groupId, userId = me, role = "admin"))
    } catch (e: Throwable) {
        // Bootstrap failed: remove the bare group row so no orphan survives.
        runCatching { db.from("whisper_groups").delete { filter { eq("id", groupId) } } }
        throw e
    }
    val payload = groupJson.encodeToString(
        kotlinx.serialization.json.JsonObject.serializer(),
        kotlinx.serialization.json.buildJsonObject {
            put("name", cleanName)
            put("invite", if (inviteAdminsOnly) "admins" else "all")
        },
    )
    try {
        publishGroupEvent(
            groupId = groupId,
            seq = 1,
            epoch = 0,
            type = WhisperGroupEventType.CREATE,
            actor = me,
            payload = payload,
        ).getOrThrow()
        // Round-trip guard: re-read the CREATE row and re-verify it against
        // the local key BEFORE fanning out invites. If the server (schema
        // cache, trigger, truncation) stored anything other than exactly what
        // was signed, fail here with the precise field diff instead of a
        // later undiagnosable "bad create signature". A denied re-read stays
        // soft — the closing sync reports the authoritative error.
        runCatching {
            val row = db.from("whisper_group_events").select {
                filter { eq("group_id", groupId); eq("seq", 1L) }
            }.decodeSingleOrNull<GroupEventRow>() ?: return@runCatching
            val selfKey = crypto.protocolSigningPublicKeyBase64()
            val backBytes = groupEventSignBytes(row.groupId, row.seq, row.epoch, WhisperGroupEventType.CREATE, row.actor, row.payload)
            val ok = selfKey != null && crypto.verifyProtocol(backBytes, row.adminSig, selfKey)
            if (!ok) {
                val diff = buildList {
                    if (row.seq != 1L) add("seq=${row.seq}")
                    if (row.epoch != 0L) add("epoch=${row.epoch}")
                    if (row.type != WhisperGroupEventType.CREATE.wire) add("type=${row.type}")
                    if (row.actor != me) add("actor?")
                    if (row.payload != payload) add("payload[${payload.length}->${row.payload.length}]")
                }.joinToString(",").ifBlank { "fields match, sigLen=${row.adminSig.length}" }
                error("Group create did not survive the server round-trip ($diff).")
            }
        }.onFailure { e ->
            if (e.message?.startsWith("Group create did not survive") == true) throw e
            android.util.Log.w("WhisperGroups", "create round-trip re-read soft-failed: ${e.javaClass.simpleName}")
        }
    } catch (e: Throwable) {
        // No history: tear the whole stub down (group row + member row).
        runCatching { db.from("whisper_groups").delete { filter { eq("id", groupId) } } }
        runCatching { db.from("whisper_group_members").delete { filter { eq("group_id", groupId); eq("user_id", me) } } }
        throw e
    }
    // Audit H6: no local seq counter — a failed invite leg used to burn its
    // seq forever, leaving a permanent gap. Each leg re-reads the head.
    val failedInvites = mutableListOf<String>()
    others.forEach { uid ->
        try {
            db.from("whisper_group_invites").insert(
                GroupInviteInsert(groupId = groupId, userId = uid, invitedBy = me, clientVersionCode = groupClientVersion()),
            )
            val (seq, epoch) = nextGroupSeqEpoch(groupId)
            publishGroupEvent(groupId, seq, epoch, WhisperGroupEventType.INVITE, me, "\"$uid\"").getOrThrow()
        } catch (e: Throwable) {
            // Best-effort per invitee: the group itself is already committed.
            // Withdraw the row this leg wrote (if any) so the friend never sees
            // a phantom invite the log did not record, and let the creator retry
            // from group info.
            failedInvites += uid
            android.util.Log.w("WhisperGroups", "createGroup: invite leg failed: ${e.javaClass.simpleName}")
            runCatching { db.from("whisper_group_invites").delete { filter { eq("group_id", groupId); eq("user_id", uid) } } }
        }
    }
    // The group is usable even if this closing sync is offline; opening the
    // chat retries the full verified sync.
    runCatching { syncGroup(groupId).getOrThrow() }
        .onFailure { android.util.Log.w("WhisperGroups", "createGroup: closing sync soft-failed: ${it.message}") }
    GroupCreation(groupId = groupId, failedInvites = failedInvites.distinct())
}

private suspend fun WhisperRepository.publishGroupEvent(
    groupId: String,
    seq: Long,
    epoch: Long,
    type: WhisperGroupEventType,
    actor: String,
    payload: String,
): Result<Unit> = runCatching {
    // Two admins acting at once race on nextGroupSeqEpoch: the loser hits the
    // unique(group_id, seq) constraint (23505). Re-read the head, re-sign
    // (seq AND epoch are inside the signed bytes) and retry — 3 attempts.
    // Epoch refresh: the event trigger accepts new.epoch >= head, so the
    // retry uses max(original, fresh head). A rival bump that landed first
    // otherwise leaves us stale (5 < 6) on an unchanged retry epoch.
    var attemptSeq = seq
    var attemptEpoch = epoch
    var lastError: Throwable? = null
    // Third-pass (review): publishedness gate, before any network attempt.
    // The in-loop self-check proves sig integrity only — the row cert must
    // additionally be a key the account PUBLISHED (identity_binding, what
    // the archive trigger records). A keystore repair or a rotation that
    // crashed between keygen and publish would otherwise let us sign with
    // an unpublished key: every verifier (the author on resync included)
    // fails it closed and the log looks poisoned. Heal: one best-effort
    // republish (ensurePublished rewrites the binding, chained by ROTv2
    // when the signer changed), then fail closed while still unpublished.
    // Content-free log.
    val gateCert = crypto.protocolSigningPublicKeyBase64()
    if (gateCert != null) {
        val publishedCert = prekeyManager.publishedSignerCert()
        if (publishedCert == null || publishedCert != gateCert) {
            runCatching { prekeyManager.ensurePublished(myId) }
            val healed = prekeyManager.publishedSignerCert() to crypto.protocolSigningPublicKeyBase64()
            if (healed.first == null || healed.second == null || healed.first != healed.second) {
                android.util.Log.e(
                    "WhisperGroups",
                    "publish blocked: signer not published (publishedLen=${healed.first?.length ?: -1} localLen=${healed.second?.length ?: -1})",
                )
                error("Signing key is not published yet — connect to the internet and reopen Whisper to republish your identity, then try again.")
            }
        }
    }
    repeat(3) { attempt ->
        // Audit H6/B-2 publisher (flag-gated, OFF this release): wrap the
        // payload with the predecessor hash so the stored row is chained.
        // Flipping CHAIN_PUBLISH_ENABLED requires the SQL group-write floor
        // raised in the same deploy (see WhisperGroupsConfig).
        val storedPayload = if (WhisperGroupsConfig.CHAIN_PUBLISH_ENABLED) {
            val prevHash = if (attemptSeq == 1L) {
                groupGenesisHash(groupId)
            } else {
                val head = db.from("whisper_group_events").select {
                    filter { eq("group_id", groupId) }
                    order("seq", Order.DESCENDING)
                    limit(1)
                }.decodeSingleOrNull<GroupEventRow>()
                if (head != null) groupEventHash(head.toModel())
                else error("Cannot chain event: group head not found.")
            }
            wrapGroupPayload(payload, prevHash)
        } else {
            payload
        }
        val signBytes = groupEventSignBytes(groupId, attemptSeq, attemptEpoch, type, actor, storedPayload)
        val sig = crypto.signProtocol(signBytes)
            ?: error("Could not sign the group event.")
        // Publish-time self-check: the bytes just signed must verify against
        // our own published key BEFORE they touch the network. A mismatch
        // means the local signing key and published key desynced — publishing
        // would poison the log with an event nobody (including us) can
        // verify. Fail fast with a truthful message instead of a later
        // "bad create signature" mystery. Content-free log (hash + lengths).
        val selfKey = crypto.protocolSigningPublicKeyBase64()
        if (selfKey == null || !crypto.verifyProtocol(signBytes, sig, selfKey)) {
            android.util.Log.e(
                "WhisperGroups",
                "publish self-check failed type=${type.wire} seq=$attemptSeq " +
                    "sha8=${groupSignBytesSha8(signBytes)} sigLen=${sig.length} " +
                    "keyLen=${selfKey?.length ?: -1}",
            )
            error("Group event failed its own signature check (local signing key mismatch).")
        }
        // The signed cert must still be the one the gate above verified as
        // published — a mid-publish signer change would create a row with an
        // unpublished cert (same silent-poison class, caught here instead).
        if (selfKey != gateCert) {
            android.util.Log.e(
                "WhisperGroups",
                "publish signer changed mid-publish type=${type.wire} seq=$attemptSeq",
            )
            error("Group event failed its own signature check (local signing key mismatch).")
        }
        val result = runCatching {
            db.from("whisper_group_events").insert(
                GroupEventInsert(
                    groupId = groupId,
                    seq = attemptSeq,
                    epoch = attemptEpoch,
                    type = type.wire,
                    actor = actor,
                    payload = storedPayload,
                    adminSig = sig,
                    signerCert = selfKey,
                    clientVersionCode = groupClientVersion(),
                ),
            )
        }
        if (result.isSuccess) {
            recordPublishedSha8(groupId, attemptSeq, type.wire, signBytes)
            return@runCatching
        }
        val err = result.exceptionOrNull()
        if (!isGroupSeqCollision(err)) throw err ?: error("Could not publish the group event.")
        lastError = err
        if (attempt < 2) {
            kotlinx.coroutines.delay(150L * (attempt + 1))
            val fresh = nextGroupSeqEpoch(groupId)
            attemptSeq = fresh.first
            if (fresh.second > attemptEpoch) attemptEpoch = fresh.second
        }
    }
    throw lastError ?: error("Could not publish the group event.")
}

/** True when the failure is the unique(group_id, seq) race (Postgres 23505). */
private fun isGroupSeqCollision(e: Throwable?): Boolean {
    var cur = e
    while (cur != null) {
        val msg = cur.message.orEmpty()
        if (msg.contains("23505") || msg.contains("duplicate key", ignoreCase = true)) return true
        cur = cur.cause
    }
    return false
}

/**
 * Maps fail-closed transport errors to string resources. Raw server/client
 * English ("stale epoch", "42501") must never reach the chat UI untranslated.
 * Returns null when no mapping applies — callers fall back to the raw message.
 */
@androidx.annotation.StringRes
fun mapGroupError(raw: String?): Int? {
    if (raw.isNullOrBlank()) return null
    val msg = raw.lowercase()
    return when {
        "group full" in msg || "12 max" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrFull
        "quota exceeded" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrQuota
        // The daily image-upload cap (edge 429) reaches the chat as a wrapped
        // host error; check it before the generic upload phrase.
        "daily upload limit" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Error_UploadLimit
        "encrypted image upload failed" in msg || "picture upload failed" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ImgUploadFail
        // Picker-side local failures (bounded read / decode). These are thrown
        // before any network call and used to reach the UI as raw English.
        "too large to send" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ImgPickTooLarge
        "could not read that image" in msg || "could not process this image" in msg ||
            "empty image" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ImgPickFailed
        "stale epoch" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrStale
        "no invite" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrNoInvite
        "no longer a member" in msg || "not a member" in msg || "not_member" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrNotMember
        // After a removal the group row itself is RLS-invisible, so every read
        // fails with "Group not found." before membership is ever checked.
        "group not found" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrGone
        "could not reach" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrUnreachable
        "signing key is not published" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrSignerUnpublished
        "could not start your secure session" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrUnreachable
        "couldn't sync your groups" in msg || "timed out" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrSync
        "group_send_queued" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrQueued
        "only admins can send" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrAdminOnly
        // POLICY-event failures: the same vocabulary the client throws and the
        // server trigger rejection bubbles through PostgREST verbatim.
        "only the group owner" in msg || "policy not signed by current owner" in msg ||
            "policy not owner-signed" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrOwnerOnly
        "not permitted by policy" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrPolicyDeny
        "bad or unsupported policy payload" in msg || "privileged capability" in msg ||
            "group policy owner" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrPolicyBad
        "last admin cannot leave" in msg || "cannot demote the last admin" in msg ||
            "cannot remove the last admin" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrLastAdmin
        "no history" in msg ->
            com.frerox.toolz.R.string.st_Whisper_Groups_ErrNoHistory
        else -> null
    }
}

/** Resolves a group error to display text (mapped string or the raw message). */
fun groupErrorText(context: android.content.Context, e: Throwable?): String {
    val raw = e?.message
    val res = mapGroupError(raw)
    return if (res != null) context.getString(res) else raw ?: context.getString(
        com.frerox.toolz.R.string.st_Whisper_Groups_ErrSync,
    )
}

private suspend fun WhisperRepository.nextGroupSeqEpoch(groupId: String): Pair<Long, Long> {
    // Only the head row matters. The old query downloaded the ENTIRE event
    // log (payloads included) on every send/invite/rename/settings op.
    val maxSeq = db.from("whisper_group_events").select {
        filter { eq("group_id", groupId) }
        order("seq", Order.DESCENDING)
        limit(1)
    }.decodeSingleOrNull<GroupEventRow>()?.seq ?: 0L
    val group = db.from("whisper_groups").select { filter { eq("id", groupId) } }
        .decodeSingleOrNull<GroupRow>()
    return (maxSeq + 1) to (group?.epoch ?: 0L)
}

suspend fun WhisperRepository.inviteGroupMember(groupId: String, userId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    require(userId.isNotBlank() && userId != me) { "Choose another user to add." }
    val m = syncGroup(groupId).getOrThrow()
    require(m.canInvite(me)) { "Only admins can invite to this group." }
    require(!m.isMember(userId)) { "Already a member." }
    require(userId !in m.pendingInvites) { "Already invited." }
    require(m.members.size + m.pendingInvites.size < WhisperGroupsConfig.MAX_MEMBERS) { "Group is full." }
    val status = getFriendshipStatus(userId).getOrNull()?.first
    require(status == FriendStatus.ACCEPTED) { "Only friends can be added to a group." }
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    db.from("whisper_group_invites").insert(
        GroupInviteInsert(groupId = groupId, userId = userId, invitedBy = me, clientVersionCode = groupClientVersion()),
    )
    try {
        publishGroupEvent(groupId, seq, epoch, WhisperGroupEventType.INVITE, me, "\"$userId\"").getOrThrow()
    } catch (e: Throwable) {
        // The row was written before the signed event. Without the event the
        // invite does not exist in the verified log, so a lingering row would
        // show a card whose Join fails with "no invite". Withdraw it.
        runCatching { db.from("whisper_group_invites").delete { filter { eq("group_id", groupId); eq("user_id", userId) } } }
        throw e
    }
    syncGroup(groupId).getOrThrow()
}

/** Accepts my invite: JOIN event first, then the member row (event-first like
 * every other op — a failed event leaves zero state behind, so a retry never
 * wedges on a member row the log doesn't know). */
suspend fun WhisperRepository.joinGroup(groupId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = fetchVerifiedMembership(groupId).getOrThrow()
    if (m.isMember(me)) {
        // Heal path: the log already carries my JOIN (a previous attempt
        // published the event but the member row never landed). Restore the
        // row idempotently — a PK conflict just means it is already there.
        runCatching {
            db.from("whisper_group_members").insert(
                GroupMemberRow(groupId = groupId, userId = me, role = "member"),
            )
        }
        syncGroup(groupId).getOrThrow()
        return@runCatching
    }
    require(me in m.pendingInvites) { "No invite for this group." }
    require(m.members.size < WhisperGroupsConfig.MAX_MEMBERS) { "Group is full." }
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    // Event first: the invite row is still live, so the require-invite
    // trigger on the member insert below is satisfied either way.
    publishGroupEvent(groupId, seq, epoch + 1, WhisperGroupEventType.JOIN, me, "\"\"").getOrThrow()
    db.from("whisper_group_members").insert(
        GroupMemberRow(groupId = groupId, userId = me, role = "member"),
    )
    syncGroup(groupId).getOrThrow()
}

/** Refuses my invite: DECLINE event for the owner's eyes + invite row delete. */
suspend fun WhisperRepository.declineGroupInvite(groupId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val invite = db.from("whisper_group_invites").select {
        filter { eq("group_id", groupId); eq("user_id", me) }
    }.decodeSingleOrNull<GroupInviteRow>() ?: error("No invite for this group.")
    check(invite.userId == me) { "No invite for this group." }
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    publishGroupEvent(groupId, seq, epoch, WhisperGroupEventType.DECLINE, me, "\"\"").getOrThrow()
    db.from("whisper_group_invites").delete { filter { eq("group_id", groupId); eq("user_id", me) } }
}

/** Owner/admin cancels someone's invite: row delete + CANCEL event for the log. */
suspend fun WhisperRepository.cancelGroupInvite(groupId: String, userId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = syncGroup(groupId).getOrThrow()
    require(m.allows(me, WhisperGroupCapability.INVITE_MEMBERS)) { "You cannot cancel invites in this group." }
    require(userId in m.pendingInvites) { "No invite to cancel." }
    // Event FIRST: a failed CANCEL leaves the invite fully intact (row + log),
    // so a retry is clean. Row-first could delete the card while the log still
    // advertises a pending invite the invitee could never accept.
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    publishGroupEvent(groupId, seq, epoch, WhisperGroupEventType.CANCEL, me, "\"$userId\"").getOrThrow()
    runCatching {
        db.from("whisper_group_invites").delete { filter { eq("group_id", groupId); eq("user_id", userId) } }
    }.onFailure {
        // Log already says canceled; a stale row is cosmetic and the invitee's
        // Join still fails closed. The next cancel/sync retry re-runs the delete.
        android.util.Log.w("WhisperGroups", "cancel invite row delete failed: ${it.message}")
    }
    syncGroup(groupId).getOrThrow()
}

/** My outstanding invites with group names (invite-card source, persistent). */
suspend fun WhisperRepository.myGroupInvites(): Result<List<GroupInviteInfo>> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    groupIo {
        val rows = db.from("whisper_group_invites").select { filter { eq("user_id", me) } }
            .decodeList<GroupInviteRow>()
        if (rows.isEmpty()) return@groupIo emptyList()
        val names = friendNameMap()
        // ONE batched group read: the old per-invite select was N+1 round trips
        // (a user with many outstanding invites paid a full RTT each).
        val groupIds = rows.map { it.groupId }.distinct()
        val groupsById = groupIds.chunked(100).flatMap { chunk ->
            db.from("whisper_groups").select { filter { isIn("id", chunk) } }
                .decodeList<GroupRow>()
        }.associateBy { it.id }
        rows.mapNotNull { row ->
            val group = groupsById[row.groupId] ?: return@mapNotNull null
            GroupInviteInfo(
                groupId = row.groupId,
                groupName = group.name.ifBlank { "Group" },
                invitedBy = row.invitedBy,
                invitedByName = names[row.invitedBy] ?: "Someone",
                createdAt = row.createdAt ?: "",
            )
        }
    }
}

suspend fun WhisperRepository.removeGroupMember(groupId: String, userId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = syncGroup(groupId).getOrThrow()
    require(m.allows(me, WhisperGroupCapability.REMOVE_MEMBERS)) { "You cannot remove members in this group." }
    if (!m.isMember(userId)) {
        // The verified log already has the REMOVE (a previous attempt got the
        // event out but the row delete failed). Finish the residual cleanup so
        // a removed member never keeps RLS read access. Idempotent.
        db.from("whisper_group_members").delete { filter { eq("group_id", groupId); eq("user_id", userId) } }
        return@runCatching
    }
    require(!(m.members[userId] == WhisperGroupRole.ADMIN && m.admins.size <= 1)) {
        "Cannot remove the last admin."
    }
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    publishGroupEvent(groupId, seq, epoch + 1, WhisperGroupEventType.REMOVE, me, "\"$userId\"").getOrThrow()
    // Delete the convenience row immediately: RLS membership checks read THIS
    // table, so a lingering row keeps the server letting the removed member
    // read group content even though the signed log says they are out.
    val removed = db.from("whisper_group_members").delete {
        count(Count.EXACT)
        filter { eq("group_id", groupId); eq("user_id", userId) }
    }.countOrNull()
    check(removed == 1L) {
        "Removal was logged, but the server did not delete the member row. Retry to finish."
    }
    syncGroup(groupId).getOrThrow()
}

suspend fun WhisperRepository.promoteGroupMember(groupId: String, userId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = syncGroup(groupId).getOrThrow()
    require(m.allows(me, WhisperGroupCapability.PROMOTE_DEMOTE)) { "You cannot change member roles in this group." }
    if (m.members[userId] == WhisperGroupRole.ADMIN) {
        // Log already promoted (previous attempt's row update was interrupted):
        // heal the convenience row idempotently instead of refusing the retry.
        db.from("whisper_group_members").update({ set("role", "admin") }) {
            filter { eq("group_id", groupId); eq("user_id", userId) }
        }
        return@runCatching
    }
    require(m.members[userId] == WhisperGroupRole.MEMBER) { "Not a promotable member." }
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    publishGroupEvent(groupId, seq, epoch + 1, WhisperGroupEventType.PROMOTE, me, "\"$userId\"").getOrThrow()
    db.from("whisper_group_members").update({ set("role", "admin") }) {
        filter { eq("group_id", groupId); eq("user_id", userId) }
    }
    syncGroup(groupId).getOrThrow()
}

suspend fun WhisperRepository.demoteGroupMember(groupId: String, userId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = syncGroup(groupId).getOrThrow()
    require(m.allows(me, WhisperGroupCapability.PROMOTE_DEMOTE)) { "You cannot change member roles in this group." }
    if (m.members[userId] == WhisperGroupRole.MEMBER) {
        db.from("whisper_group_members").update({ set("role", "member") }) {
            filter { eq("group_id", groupId); eq("user_id", userId) }
        }
        return@runCatching
    }
    require(m.members[userId] == WhisperGroupRole.ADMIN) { "Not an admin." }
    require(m.admins.size > 1) { "Cannot demote the last admin." }
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    publishGroupEvent(groupId, seq, epoch + 1, WhisperGroupEventType.DEMOTE, me, "\"$userId\"").getOrThrow()
    db.from("whisper_group_members").update({ set("role", "member") }) {
        filter { eq("group_id", groupId); eq("user_id", userId) }
    }
    syncGroup(groupId).getOrThrow()
}

/**
 * Updates group settings (admin-only send mode and/or description).
 * Event-only: no epoch bump, so in-flight sends never go stale.
 */
suspend fun WhisperRepository.updateGroupSettings(
    groupId: String,
    adminOnlySend: Boolean? = null,
    description: String? = null,
    editMembers: Boolean? = null,
): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = syncGroup(groupId).getOrThrow()
    require(m.allows(me, WhisperGroupCapability.EDIT_INFO)) { "You cannot change group settings." }
    require(adminOnlySend != null || description != null || editMembers != null) { "Nothing to change." }
    val cleanDesc = description?.trim()?.take(WhisperGroupsConfig.MAX_GROUP_DESC_CHARS)
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    publishGroupEvent(
        groupId, seq, epoch, WhisperGroupEventType.SETTINGS, me,
        buildGroupSettingsPayload(adminOnlySend, cleanDesc, editMembers),
    ).getOrThrow()
    syncGroup(groupId).getOrThrow()
}

/**
 * Publishes a complete, canonical authorization policy.  This deliberately
 * does not mutate the server's convenience role rows: replayed, signature-
 * verified event state remains the source of truth.  Ownership changes bump
 * the epoch so callers cannot continue a send under an old authority scope.
 */
suspend fun WhisperRepository.updateGroupPolicy(
    groupId: String,
    nextPolicy: GroupPolicyV1,
): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val membership = syncGroup(groupId).getOrThrow()
    require(membership.policy.ownerId == me) { "Only the group owner can change permissions." }
    nextPolicy.validateFor(membership.members)
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    val nextEpoch = if (nextPolicy.ownerId == membership.policy.ownerId) epoch else epoch + 1
    publishGroupEvent(
        groupId = groupId,
        seq = seq,
        epoch = nextEpoch,
        type = WhisperGroupEventType.POLICY,
        actor = me,
        payload = buildGroupPolicyPayload(nextPolicy),
    ).getOrThrow()
    syncGroup(groupId).getOrThrow()
}

/**
 * Hands ownership to another admin through one signed POLICY event.  The
 * server applies the matching `created_by` update only from that event;
 * direct owner mutation is intentionally rejected at the SQL boundary.
 */
suspend fun WhisperRepository.transferGroupOwnership(groupId: String, userId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = syncGroup(groupId).getOrThrow()
    require(m.policy.ownerId == me) { "Only the owner can transfer ownership." }
    require(m.isMember(userId) && userId != me) { "Choose another member." }
    if (m.members[userId] != WhisperGroupRole.ADMIN) {
        promoteGroupMember(groupId, userId).getOrThrow()
    }
    val afterPromotion = syncGroup(groupId).getOrThrow()
    updateGroupPolicy(groupId, afterPromotion.policy.copy(ownerId = userId)).getOrThrow()
}

suspend fun WhisperRepository.renameGroup(groupId: String, name: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = syncGroup(groupId).getOrThrow()
    require(m.isAdmin(me) && m.allows(me, WhisperGroupCapability.EDIT_INFO)) { "You cannot rename this group." }
    val clean = name.trim().take(WhisperGroupsConfig.MAX_GROUP_NAME_CHARS)
    require(clean.isNotBlank()) { "Group name is required." }
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    publishGroupEvent(groupId, seq, epoch + 1, WhisperGroupEventType.RENAME, me, "\"$clean\"").getOrThrow()
    db.from("whisper_groups").update({ set("name", clean) }) { filter { eq("id", groupId) } }
    syncGroup(groupId).getOrThrow()
}

suspend fun WhisperRepository.leaveGroup(groupId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    // No membership requirement here: a retry after a partially failed leave
    // (LEAVE event published, row delete interrupted) must still finish the
    // server-side row cleanup; otherwise the departed member keeps RLS read
    // access despite the log saying they are gone.
    val m = fetchVerifiedMembership(groupId).getOrThrow()
    if (!m.isMember(me)) {
        db.from("whisper_group_members").delete { filter { eq("group_id", groupId); eq("user_id", me) } }
        purgeDepartedGroup(groupId)
        return@runCatching
    }
    require(!(m.isAdmin(me) && m.admins.size <= 1)) { "The last admin cannot leave — promote someone first." }
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    publishGroupEvent(groupId, seq, epoch + 1, WhisperGroupEventType.LEAVE, me, "\"\"").getOrThrow()
    val removed = db.from("whisper_group_members").delete {
        count(Count.EXACT)
        filter { eq("group_id", groupId); eq("user_id", me) }
    }.countOrNull()
    // The log says I left; keep the local cache until the server row follows,
    // otherwise a failed delete silently restores my RLS read access while the
    // UI pretends the group is gone.
    check(removed == 1L) { "Left the group, but the server did not remove the membership row." }
    purgeDepartedGroup(groupId)
}

/**
 * Deletes the whole group. Only the LAST remaining member may do this (the
 * server policy enforces zero other members) — the escape hatch for a creator
 * whose invites all declined: the last admin cannot leave, so without disband
 * the empty group would be stranded forever. Everything cascades server-side.
 */
suspend fun WhisperRepository.disbandGroup(groupId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = syncGroup(groupId).getOrThrow()
    require(m.isMember(me)) { "You are not a member." }
    require(m.members.size <= 1) { "Only the last remaining member can disband the group." }
    // The group DELETE policy requires ZERO other member rows. Older builds
    // silently failed leaves/removals (recursive policies rejected them), so
    // the convenience table can still list users the signed log already
    // removed. Delete ONLY rows absent from the verified membership — those
    // are stale by definition — then re-check rather than claiming success on
    // a no-op delete.
    repairStaleGroupMembers(groupId, m.members.keys)
    val deleted = db.from("whisper_groups").delete {
        count(Count.EXACT)
        filter { eq("id", groupId) }
    }.countOrNull()
    check(deleted == 1L) {
        "The server did not delete the group. Another member row may still exist — retry after syncing."
    }
    purgeDepartedGroup(groupId)
}

/**
 * Removes convenience member rows whose user id is not in the verified event
 * log. Never touches a row the log still calls a member; no-op when the table
 * already matches. Admin-only in practice (the members delete policy); a
 * non-admin last member surfaces a clear error from the group delete check.
 */
private suspend fun WhisperRepository.repairStaleGroupMembers(
    groupId: String,
    verifiedMemberIds: Set<String>,
) {
    val serverIds = runCatching {
        db.from("whisper_group_members").select {
            filter { eq("group_id", groupId) }
        }.decodeList<GroupMemberRow>().map { it.userId }.toSet()
    }.getOrNull() ?: return
    val stale = serverIds - verifiedMemberIds
    if (stale.isEmpty()) return
    db.from("whisper_group_members").delete {
        filter { eq("group_id", groupId); isIn("user_id", stale.toList()) }
    }
}

/** Sends one message to every current member (fail-closed: all legs or nothing). */
suspend fun WhisperRepository.sendGroupMessage(groupId: String, plaintext: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val clean = plaintext.trim()
    require(clean.isNotBlank()) { "Message is empty." }
    require(clean.length <= WhisperRepository.MAX_MESSAGE_CHARS) { "Message is too long." }
    sendGroupContent(groupId, WhisperGroupContent(t = clean)).getOrThrow()
}

/**
 * Sends structured content (text/image/reply/poll/vote/mentions) to every
 * current member. The frame carries `wg1:<json>`; legacy bare-text readers
 * still see `t`.
 */
suspend fun WhisperRepository.sendGroupContent(
    groupId: String,
    content: WhisperGroupContent,
    clientId: String = java.util.UUID.randomUUID().toString(),
): Result<String> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = syncGroup(groupId).getOrThrow()
    require(m.isMember(me)) { "You are no longer a member of this group." }
    require(m.allows(me, WhisperGroupCapability.SEND_MESSAGES)) { "You cannot send messages in this group." }
    validateGroupContent(content)
    if (content.poll != null) {
        require(m.allows(me, WhisperGroupCapability.CREATE_POLLS)) { "You cannot create polls in this group." }
    }
    if (content.pollClose != null) {
        require(m.allows(me, WhisperGroupCapability.CLOSE_POLLS)) { "You cannot close polls in this group." }
    }
    // Traffic class for push routing (server sees the label, never content):
    // votes stay push-silent, everything else fans out normally.
    val kind = when {
        content.vote != null -> "vote"
        content.poll != null -> "poll"
        content.img != null -> "image"
        else -> "chat"
    }
    sealAndPublishContent(groupId, m, me, buildGroupContentBody(content), kind, clientId).getOrThrow()
}

/**
 * Bounds every structured frame BEFORE it is sealed N times. The UI is not a
 * trust boundary: a caller (or a future screen) could otherwise fan a
 * multi-megabyte caption, a 10k-option poll or a crafted attachment ref out
 * to all 12 members. Kept generous so every legitimate UI value passes.
 */
private fun validateGroupContent(content: WhisperGroupContent) {
    require(
        content.t.isNotBlank() || content.img != null || content.poll != null ||
            content.vote != null || content.pollClose != null,
    ) { "Message is empty." }
    require(content.t.length <= WhisperRepository.MAX_MESSAGE_CHARS) { "Message is too long." }
    require(content.mentions.size <= WhisperGroupsConfig.MAX_MEMBERS) { "Too many mentions." }
    require(content.mentions.all { it.isNotBlank() }) { "Invalid mention." }
    content.reply?.let { reply ->
        require(reply.id.isNotBlank() && reply.sender.isNotBlank()) { "Invalid reply." }
        require(reply.text.length <= WhisperRepository.MAX_MESSAGE_CHARS) { "Reply quote is too long." }
    }
    content.poll?.let { poll ->
        require(poll.id.isNotBlank() && poll.q.isNotBlank()) { "Poll question is required." }
        require(poll.q.length <= 500) { "Poll question is too long." }
        require(poll.opts.size in 2..6) { "Polls need 2 to 6 options." }
        require(poll.opts.all { it.isNotBlank() && it.length <= 200 }) { "Poll options are invalid." }
    }
    content.vote?.let { vote ->
        require(vote.poll.isNotBlank()) { "Poll id is required." }
        require(vote.opt in 0 until 6) { "Invalid poll option." }
    }
    content.pollClose?.let { pollId -> require(pollId.isNotBlank()) { "Poll id is required." } }
    content.img?.let { img ->
        require(img.url.startsWith("https://")) { "Invalid image URL." }
        require(img.key.length == 44) { "Invalid image key." }
        require(img.mime in setOf("image/jpeg", "image/png", "image/webp")) { "Unsupported image format." }
        require(img.exp == null || img.exp > 0) { "Invalid image expiry." }
        require((img.att?.length ?: 0) <= 512) { "Invalid image reference." }
    }
}

/**
 * Sends an image: compressed + AES-sealed + uploaded ONCE, then only the
 * short key reference is fanned out per member (same economics as the group
 * picture — never N copies of the bytes).
 */
suspend fun WhisperRepository.sendGroupImage(
    groupId: String,
    imageBytes: ByteArray,
    mimeType: String,
    caption: String = "",
    expiresAfterSeconds: Long? = null,
): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    require(mimeType in setOf("image/jpeg", "image/png", "image/webp")) {
        "Whisper supports JPEG, PNG, and WebP images."
    }
    require(
        expiresAfterSeconds == null ||
            expiresAfterSeconds in WhisperRepository.MIN_IMAGE_EXPIRY_SECONDS..WhisperRepository.MAX_IMAGE_EXPIRY_SECONDS,
    ) { "Disappearing images must expire between 1 minute and 180 days." }
    val m = syncGroup(groupId).getOrThrow()
    require(m.isMember(me)) { "You are no longer a member of this group." }
    // Permission check BEFORE the upload: a revoked sender must not burn a
    // hosted blob (there is no outbox row to own it afterwards).
    require(m.allows(me, WhisperGroupCapability.SEND_MESSAGES)) { "You cannot send messages in this group." }
    require(caption.trim().length <= WhisperRepository.MAX_MESSAGE_CHARS) { "Message is too long." }
    // Chat photos keep aspect ratio (the picture path square-crops for avatars).
    val (compressed, outMime) = compressGroupChatImage(imageBytes, mimeType)
    require(compressed.isNotEmpty()) { "Could not read that image." }
    val (sealed, key) = newGroupPictureSeal(compressed)
    // Pass RAW sealed bytes: the host applies the WZ1/PNG transport wrap
    // exactly once. Pre-wrapping here produced PNG(WZ1(PNG(WZ1(sealed))))
    // and the loader (openGroupImage) unwraps only once → every sent image
    // failed with "Could not decrypt the image." (V6-R7b avatar precedent.)
    val (url, att) = encryptedImageHost.upload(sealed, "gmsg-$groupId-${System.currentTimeMillis()}", null).getOrThrow()
    require(url.isNotBlank()) { "Picture upload failed." }
    val ref = GroupImageRef(
        url = url,
        key = java.util.Base64.getEncoder().encodeToString(key),
        att = att,
        mime = outMime,
        exp = expiresAfterSeconds?.let { (System.currentTimeMillis() / 1000) + it },
    )
    val sent = sendGroupContent(groupId, WhisperGroupContent(t = caption.trim(), img = ref))
    if (sent.isFailure) {
        val cause = sent.exceptionOrNull()
        // A queued send already carries this URL+key in its outbox row, so the
        // blob must stay. Any other failure means no row will reference it —
        // delete best-effort instead of leaking an unreachable upload.
        if (cause?.message?.contains("group_send_queued") != true) {
            runCatching { encryptedImageHost.delete(url, att) }
        }
        throw cause ?: error("Message not sent.")
    }
    // sendGroupContent returns the row's clientId now; image sends only need
    // the success/failure boundary, so the block still closes as Unit.
    Unit
}

/** Seals one frame per member and publishes the row (shared by text/image/poll paths). */
private suspend fun WhisperRepository.sealAndPublishContent(
    groupId: String,
    m: WhisperGroupMembership,
    me: String,
    frameBody: String,
    msgKind: String = "chat",
    clientId: String = java.util.UUID.randomUUID().toString(),
): Result<String> = runCatching {
    val targets = m.members.keys.sorted()
    // Up to 12 seals per send: each one opens/persists a ratchet session and
    // runs X25519 + AEAD (and may unwrap a Keystore-wrapped key). The send is
    // launched from the chat ViewModel, i.e. Main, so doing this inline made a
    // group send visibly janky on slower devices. Seal on Default like the
    // decode paths.
    val (frames, failed) = withContext(Dispatchers.Default) {
        val frames = mutableMapOf<String, String>()
        val failed = mutableListOf<String>()
        for (memberId in targets) {
            val frame = buildGroupFrameBody(groupId, m.epoch, System.currentTimeMillis(), frameBody, m.logHeadSeq, m.logHeadHash.ifBlank { null })
            // The self leg cannot ride the 1:1 ratchet path (the edge refuses
            // self-bundles); it seals through the per-install self-leg anchor so
            // solo-owner groups and same-device alt-account groups send at all.
            val sealed = if (memberId == me) sealGroupSelfFrame(me, frame)
            else {
                // Heal-then-recheck per member (same adjudication as 1:1 sends):
                // a stale marker healable via verified bundle must not fail the fan-out.
                val memberProfile = try { getProfile(memberId).getOrNull() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
                if (resolveSendTrust(memberId, memberProfile)) sealWithRatchet(me, memberId, frame) else null
            }
            if (sealed == null) {
                failed.add(memberId)
            } else {
                frames[memberId] = sealed.first
            }
        }
        frames to failed
    }
    if (failed.isNotEmpty()) {
        // Per-leg diagnostics (ids stay in logcat, never in UI strings):
        // a self-leg failure means MY session is broken, anything else is a
        // peer leg. Fail-closed either way — partial fan-out must never send.
        android.util.Log.w(
            "WhisperGroups",
            "sealAndPublishContent: ${failed.size}/${targets.size} legs failed (self=${me in failed}) for $groupId",
        )
        if (me in failed) error("Could not start your secure session — message not sent. Retry in a moment.")
        // Audit F9: name the unreachable member(s) — a pin-blocked member's
        // fix lives in their 1:1 (Verify there clears the shared marker).
        val failedNames = failed.mapNotNull { id ->
            friendNameMap()[id]?.takeIf { it.isNotBlank() } ?: id.take(8)
        }
        require(false) {
            "Could not reach ${failed.size} member(s) (${failedNames.joinToString(", ")}) — message not sent. " +
                "If their safety number changed, open their chat and tap Review."
        }
    }
    val content = encodeGroupRow(
        WhisperGroupRowContent(
            v = WhisperGroupsConfig.ENVELOPE_VERSION,
            g = groupId,
            e = m.epoch,
            s = System.currentTimeMillis(),
            senderId = me,
            frames = frames,
        ),
    )
    val insertResult = runCatching {
        db.from("whisper_group_messages").insert(
            GroupMessageInsert(
                groupId = groupId,
                senderId = me,
                clientId = clientId,
                content = content,
                contentIv = groupMessageIv(m.epoch),
                epoch = m.epoch,
                clientVersionCode = groupClientVersion(),
                msgKind = msgKind,
            ),
        )
    }
    if (insertResult.isSuccess) return@runCatching clientId
    val insertErr = insertResult.exceptionOrNull()
    // Permanent rejections (quota, stale epoch, full, non-member) will fail
    // the drain too — surface them, don't queue. Anything else (offline,
    // timeouts) queues the sealed bundle: frames are already sealed per
    // member, so the drain only replays the row insert (dup client_id = done).
    val mapped = mapGroupError(insertErr?.message)
    if (mapped != null) throw insertErr ?: error("Message not sent.")
    outgoingQueue.enqueue(
        WhisperQueuedMessage(
            clientId = clientId,
            senderId = me,
            receiverId = "",
            encryptedContent = content,
            contentIv = groupMessageIv(m.epoch),
            replyToId = null,
            createdAt = java.time.Instant.now().toString(),
            attempts = 0,
            groupId = groupId,
            groupMsgKind = msgKind,
        ),
    )
    deliveryScheduler.scheduleNow()
    error("group_send_queued")
}

/** Reads the chat: opens my frame of every row I belonged to at its epoch. */
suspend fun WhisperRepository.fetchGroupMessages(
    groupId: String,
    limit: Int = 50,
    /** Pagination cursor: only rows strictly older than this created_at. */
    before: String? = null,
    /** Skip the per-call membership sync when the caller just synced. */
    membership: WhisperGroupMembership? = null,
): Result<List<WhisperGroupChatMessage>> = runCatching {
    requireGroupsEnabled()
    requireMe()
    groupIo { fetchGroupMessagesInner(groupId, limit, before, membership).getOrThrow() }
}

/**
 * Bounded inner (see [groupIo]): selects + decrypt must never hang the
 * timeline. When [membership] is preset, opening reads cost ONE select —
 * callers that just synced (chat open, head refreshes) skip the lane-2 sync.
 */
private suspend fun WhisperRepository.fetchGroupMessagesInner(
    groupId: String,
    limit: Int,
    before: String?,
    membership: WhisperGroupMembership? = null,
): Result<List<WhisperGroupChatMessage>> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = membership ?: syncGroup(groupId).getOrThrow()
    require(m.isMember(me)) { "You are no longer a member of this group." }
    val rows = db.from("whisper_group_messages").select {
        filter {
            eq("group_id", groupId)
            // Strictly older: lte would return the cursor row itself every
            // page (dup hidden by distinctBy, but hasMore then never settles).
            if (before != null) lt("created_at", before)
        }
        // Newest-first at the server so the LIMIT keeps the live head, never a
        // stale arbitrary slice; the client re-sorts ascending below.
        order("created_at", Order.DESCENDING)
        limit(limit.toLong())
    }.decodeList<GroupMessageRow>()
    // Names ride the 60s TTL map: getFriends() costs two server round trips
    // and timeline refreshes fire far more often than friendships change.
    val names = friendNameMap()
    // Opening a row runs the full crypto path (decode envelope, ECDH/AEAD open,
    // content parse). A 100-row page used to do that on the CALLER's dispatcher
    // — the chat VM's viewModelScope, i.e. Main — so a busy group (or a 500-row
    // search walk) blocked the UI thread for hundreds of milliseconds. Decode
    // on Default exactly like the 1:1 timeline does.
    kotlinx.coroutines.withContext(Dispatchers.Default) {
        rows.sortedWith(compareBy({ it.createdAt ?: "" }, { it.id }))
            .distinctBy { it.id }
            .mapNotNull { row -> openGroupRowToMessage(row, groupId, m, me, names) }
    }
}

/**
 * Opens ONE encrypted group message row into a chat message — the single
 * decrypt path shared by bulk fetches, the realtime ingest and the send
 * echo swap. Returns null for tombstoned / epoch-locked / unopenable rows,
 * exactly the same filter chain the bulk reader applies.
 */
internal suspend fun WhisperRepository.openGroupRowToMessage(
    row: GroupMessageRow,
    groupId: String,
    m: WhisperGroupMembership,
    me: String,
    names: Map<String, String>,
): WhisperGroupChatMessage? {
    if (deletedStore.isMessageDeleted(groupTombstoneKey(row.clientId))) return null
    if (!m.isMemberAt(row.senderId, row.epoch) || !m.isMemberAt(me, row.epoch)) return null
    val body = decodeGroupRow(row.content) ?: return null
    if (body.g != groupId || body.e != row.epoch) return null
    val frame = body.frames[me] ?: return null
    // Own rows open through the self-leg anchor (the ratchet path has no
    // session with myself — see [WhisperSelfLegCrypto]).
    val rowCreatedMs = WhisperMessageEntity.parseSortEpoch(row.createdAt)
    // Audit M9: vault key must equal the tombstone key namespace
    // (gmsg:<clientId>) — previously keyed by row id, so delete-for-me
    // tombstones never matched the remembered plaintext.
    val vaultKey = groupTombstoneKey(row.clientId.ifBlank { row.id })
    val inner = if (row.senderId == me) {
        openGroupSelfFrame(me, frame)
    } else {
        val openedFrame = openV3Frame(frame, row.senderId, row.senderId, me, rowCreatedMs)
        if (openedFrame != null) {
            runCatching { plaintextVault.remember(me, vaultKey, openedFrame, frame) }
            openedFrame
        } else {
            runCatching { plaintextVault.recall(me, vaultKey) }.getOrNull()
        }
    } ?: return null
    val fullFrame = openGroupFrameBodyFull(groupId, row.epoch, inner) ?: return null
    val opened = fullFrame.body
    // Audit H6/B-1 log-head check: detection only (AEAD-authentic content
    // still renders). Behind -> resync; same-seq different hash -> fork.
    val headSeq = fullFrame.lh
    when {
        headSeq == null -> ProtocolDiagnostics.increment("group.headAbsent")
        headSeq > m.logHeadSeq -> {
            ProtocolDiagnostics.increment("group.headBehind")
            appScope.launch { runCatching { syncGroup(groupId) } }
        }
        headSeq == m.logHeadSeq && fullFrame.hh != m.logHeadHash -> {
            ProtocolDiagnostics.increment("group.headDivergence")
            _groupHeadDivergentIds.update { it + groupId }
            appScope.launch { runCatching { syncGroup(groupId) } }
        }
        else -> Unit
    }
    val content = parseGroupContentBody(opened)
    return WhisperGroupChatMessage(
        id = row.id,
        groupId = groupId,
        clientId = row.clientId,
        senderId = row.senderId,
        senderName = if (row.senderId == me) "You" else names[row.senderId] ?: "Member",
        body = content.t,
        createdAt = row.createdAt ?: "",
        epoch = row.epoch,
        mine = row.senderId == me,
        image = content.img,
        reply = content.reply,
        poll = content.poll,
        vote = content.vote,
        pollClose = content.pollClose,
        mentions = content.mentions,
    )
}

/**
 * One row by client id — the send-echo swap: a fresh send needs only its own
 * row back (no full reload, no membership re-sync when [membership] carries
 * the just-synced state).
 */
internal suspend fun WhisperRepository.fetchGroupMessageByClientId(
    groupId: String,
    clientId: String,
    membership: WhisperGroupMembership? = null,
): Result<WhisperGroupChatMessage?> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = membership ?: syncGroup(groupId).getOrThrow()
    require(m.isMember(me)) { "You are no longer a member of this group." }
    groupIo {
        val rows = db.from("whisper_group_messages").select {
            filter {
                eq("group_id", groupId)
                eq("client_id", clientId)
            }
            limit(1)
        }.decodeList<GroupMessageRow>()
        rows.firstOrNull()?.let { row ->
            openGroupRowToMessage(row, groupId, m, me, friendNameMap())
        }
    }
}

/**
 * Verified-log entry for the in-timeline activity feed (join/leave/rename…).
 * Read from the LOCAL verified-prefix cache — no decrypt, no network. The
 * server log is the authority; the cache only ever holds verified rows.
 */
data class GroupSystemRaw(
    val seq: Long,
    val type: String,
    val actor: String,
    val payload: String,
    val createdAtMs: Long,
)

/** Verified activity entries for one group, oldest-first (for system bubbles). */
suspend fun WhisperRepository.cachedGroupSystemEvents(groupId: String): List<GroupSystemRaw> {
    requireGroupsEnabled()
    if (groupId.isBlank()) return emptyList()
    return runCatching {
        groupDao.events(groupId).sortedBy { it.seq }
            .map { GroupSystemRaw(it.seq, it.type, it.actor, unwrapGroupPayload(it.payload).first, it.createdAtMs) }
    }.getOrDefault(emptyList())
}

/** Local tombstone key for a group message row (delete-for-me). */
fun groupTombstoneKey(clientId: String): String = "gmsg:$clientId"

/** Hides one group message on this device only (delete-for-me). */
suspend fun WhisperRepository.deleteGroupMessageForMe(clientId: String) {
    requireGroupsEnabled()
    if (clientId.isBlank()) return
    deletedStore.markMessageDeletedSuspend(groupTombstoneKey(clientId))
    // Audit M9: forget the vault copy under the aligned tombstone key.
    runCatching { plaintextVault.forget(myId, groupTombstoneKey(clientId)) }
}

/** Sender-side wipe: deletes the row for everyone (RLS is sender-only). */
suspend fun WhisperRepository.deleteGroupMessageForEveryone(groupId: String, rowId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val rows = db.from("whisper_group_messages").select { filter { eq("id", rowId) } }
        .decodeList<GroupMessageRow>()
    val row = rows.firstOrNull() ?: error("Message not found.")
    require(row.senderId == me) { "Only the sender can delete for everyone." }
    require(row.groupId == groupId) { "Message is not in this group." }
    db.from("whisper_group_messages").delete { filter { eq("id", rowId) } }
    // Audit M9: wipe this device's vault copy with the server delete.
    runCatching { plaintextVault.forget(me, groupTombstoneKey(row.clientId.ifBlank { row.id })) }
}

// ── Seen receipts ───────────────────────────────────────────────────────

@Serializable
internal data class GroupReceiptRow(
    @SerialName("group_id") val groupId: String,
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
)

@Serializable
internal data class GroupReceiptInsert(
    @SerialName("group_id") val groupId: String,
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
)

@Serializable
internal data class GroupTypingRow(
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("updated_at") val updatedAt: String? = null,
)

/** Marks client_ids as seen by me (fire-and-forget from the chat screen). */
suspend fun WhisperRepository.markGroupSeen(groupId: String, clientIds: List<String>): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    if (groupId.isBlank() || clientIds.isEmpty()) return@runCatching
    // Upserts are idempotent (PK covers group+message+user); failures are
    // best-effort — receipts are presence metadata, never load-bearing.
    // ONE batched upsert per 100 ids: the old per-id loop did up to 100
    // sequential round trips on every chat open.
    clientIds.asSequence()
        .filter { it.isNotBlank() }
        .distinct()
        .take(100)
        .chunked(50)
        .forEach { chunk ->
            runCatching {
                db.from("whisper_group_receipts").upsert(
                    chunk.map { cid -> GroupReceiptInsert(groupId = groupId, messageId = cid, userId = me) },
                )
            }
        }
}

/** Live seen receipts for one group (the "seen by n" ticks update in place). */
internal fun WhisperRepository.observeGroupReceiptEvents(groupId: String): kotlinx.coroutines.flow.Flow<GroupReceiptRow> =
    kotlinx.coroutines.flow.callbackFlow {
        requireGroupsEnabled()
        if (groupId.isBlank()) { close(); return@callbackFlow }
        val channelName = "grouppg_receipt_$groupId"
        val channel = groupChannel(channelName)
        val changes = channel.postgresChangeFlow<io.github.jan.supabase.realtime.PostgresAction>(schema = "public") {
            table = "whisper_group_receipts"
            filter("group_id", io.github.jan.supabase.postgrest.query.filter.FilterOperator.EQ, groupId)
        }
        val job = launch {
            changes.collect { action ->
                val row = when (action) {
                    is io.github.jan.supabase.realtime.PostgresAction.Insert ->
                        runCatching { action.decodeRecord<GroupReceiptRow>() }.getOrNull()
                    is io.github.jan.supabase.realtime.PostgresAction.Update ->
                        runCatching { action.decodeRecord<GroupReceiptRow>() }.getOrNull()
                    else -> null
                }
                if (row != null) trySend(row)
            }
        }
        joinGroupChannel(channelName, channel)
        awaitClose {
            job.cancel()
            // appScope, not the producer scope: this callback runs while the
            // flow scope is already cancelled, so a plain launch would never
            // execute and the channel would stay subscribed for the session.
            appScope.launch { leaveGroupChannel(channelName, channel) }
        }
    }

// ── Reactions (one emoji per user per message; upsert replaces) ──────

@Serializable
internal data class GroupReactionRow(
    @SerialName("group_id") val groupId: String,
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
    val emoji: String,
)

@Serializable
internal data class GroupReactionInsert(
    @SerialName("group_id") val groupId: String,
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
    val emoji: String,
)

/** Allowed reaction emoji (matches the picker; server caps length anyway). */
val GROUP_REACTION_EMOJI = setOf("\u2764\uFE0F", "\uD83D\uDC4D", "\uD83D\uDE02", "\uD83D\uDE2E", "\uD83D\uDE22", "\uD83D\uDE4F")

/** Toggles my reaction: same emoji removes, anything else replaces. */
suspend fun WhisperRepository.toggleGroupReaction(
    groupId: String,
    messageClientId: String,
    emoji: String,
): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    require(groupId.isNotBlank() && messageClientId.isNotBlank()) { "Nothing to react to." }
    require(emoji.isNotBlank() && emoji.length <= 16) { "That reaction isn't supported." }
    val m = syncGroup(groupId).getOrThrow()
    require(m.isMember(me)) { "You are no longer a member of this group." }
    val existing = runCatching {
        db.from("whisper_group_reactions").select {
            filter { eq("group_id", groupId); eq("message_id", messageClientId); eq("user_id", me) }
        }.decodeList<GroupReactionRow>()
    }.getOrDefault(emptyList()).firstOrNull()
    if (existing?.emoji == emoji) {
        db.from("whisper_group_reactions").delete {
            filter { eq("group_id", groupId); eq("message_id", messageClientId); eq("user_id", me) }
        }
    } else {
        db.from("whisper_group_reactions").upsert(
            GroupReactionInsert(groupId = groupId, messageId = messageClientId, userId = me, emoji = emoji),
        )
    }
}

/** Reactions by message client_id (emoji → user ids), capped like receipts. */
suspend fun WhisperRepository.fetchGroupReactions(groupId: String): Result<Map<String, Map<String, List<String>>>> =
    runCatching {
        requireGroupsEnabled()
        requireMe()
        if (groupId.isBlank()) return@runCatching emptyMap()
        groupIo {
        val rows = db.from("whisper_group_reactions").select {
            filter { eq("group_id", groupId) }
            order("at", Order.DESCENDING)
            limit(2000)
        }.decodeList<GroupReactionRow>()
        rows.groupBy({ it.messageId }, { it })
            .mapValues { (_, rs) -> rs.groupBy({ it.emoji }, { it.userId }) }
        }
    }

/**
 * One realtime reaction change for the open chat: chips merge locally with
 * zero refetch. [Removed] carries the (message,user) pair without the emoji,
 * [Refetch] is the rare unresolvable lane (delete without a decodable old
 * record — replica identity gaps) that falls back to the bulk read.
 */
internal sealed interface WhisperGroupReactionEvent {
    data class Applied(val messageId: String, val userId: String, val emoji: String) : WhisperGroupReactionEvent
    data class Removed(val messageId: String, val userId: String) : WhisperGroupReactionEvent
    data object Refetch : WhisperGroupReactionEvent
}

/** Live reaction events for one group (chat refreshes chips on this). */
internal fun WhisperRepository.observeGroupReactionEvents(groupId: String): kotlinx.coroutines.flow.Flow<WhisperGroupReactionEvent> =
    kotlinx.coroutines.flow.callbackFlow {
        requireGroupsEnabled()
        if (groupId.isBlank()) { close(); return@callbackFlow }
        val channelName = "grouppg_react_$groupId"
        val channel = groupChannel(channelName)
        val changes = channel.postgresChangeFlow<io.github.jan.supabase.realtime.PostgresAction>(schema = "public") {
            table = "whisper_group_reactions"
            filter("group_id", io.github.jan.supabase.postgrest.query.filter.FilterOperator.EQ, groupId)
        }
        val job = launch {
            changes.collect { action ->
                val record = when (action) {
                    is io.github.jan.supabase.realtime.PostgresAction.Insert ->
                        runCatching { action.decodeRecord<GroupReactionRow>() }.getOrNull()
                    is io.github.jan.supabase.realtime.PostgresAction.Update ->
                        runCatching { action.decodeRecord<GroupReactionRow>() }.getOrNull()
                    is io.github.jan.supabase.realtime.PostgresAction.Delete ->
                        runCatching { action.decodeOldRecord<GroupReactionRow>() }.getOrNull()
                    else -> null
                }
                val event = when {
                    record is GroupReactionRow && action is io.github.jan.supabase.realtime.PostgresAction.Delete ->
                        WhisperGroupReactionEvent.Removed(record.messageId, record.userId)
                    record is GroupReactionRow ->
                        WhisperGroupReactionEvent.Applied(record.messageId, record.userId, record.emoji)
                    else -> WhisperGroupReactionEvent.Refetch
                }
                trySend(event)
            }
        }
        joinGroupChannel(channelName, channel)
        awaitClose {
            job.cancel()
            // appScope, not the producer scope: this callback runs while the
            // flow scope is already cancelled, so a plain launch would never
            // execute and the channel would stay subscribed for the session.
            appScope.launch { leaveGroupChannel(channelName, channel) }
        }
    }

// ── Join requests (friends ask in; admins approve via invite) ──────────

@Serializable
internal data class GroupJoinRequestRow(
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("created_at") val createdAt: String? = null,
)

data class GroupJoinRequest(
    val groupId: String,
    val userId: String,
    val userName: String,
    val createdAt: String,
)

/** Pending requests for admins (names resolved via friends). */
suspend fun WhisperRepository.pendingGroupJoinRequests(groupId: String): Result<List<GroupJoinRequest>> = runCatching {
    requireGroupsEnabled()
    requireMe()
    if (groupId.isBlank()) return@runCatching emptyList()
    groupIo {
    val rows = db.from("whisper_group_join_requests").select {
        filter { eq("group_id", groupId) }
    }.decodeList<GroupJoinRequestRow>()
    val names = friendNameMap()
    rows.map {
        GroupJoinRequest(
            groupId = it.groupId,
            userId = it.userId,
            userName = names[it.userId] ?: "Someone",
            createdAt = it.createdAt ?: "",
        )
    }
    }
}

/** Denies (or withdraws) a join request. */
suspend fun WhisperRepository.denyGroupJoinRequest(groupId: String, userId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val membership = syncGroup(groupId).getOrThrow()
    require(membership.allows(me, WhisperGroupCapability.APPROVE_JOIN_REQUESTS)) {
        "You cannot moderate join requests in this group."
    }
    db.from("whisper_group_join_requests").delete {
        filter { eq("group_id", groupId); eq("user_id", userId) }
    }
}

/** Approves = invites (consumes the request via trigger). */
suspend fun WhisperRepository.approveGroupJoinRequest(groupId: String, userId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val membership = syncGroup(groupId).getOrThrow()
    require(membership.allows(me, WhisperGroupCapability.APPROVE_JOIN_REQUESTS)) {
        "You cannot approve join requests in this group."
    }
    inviteGroupMember(groupId, userId).getOrThrow()
}

/** Live request changes for the admin console. */
fun WhisperRepository.observeGroupJoinRequests(groupId: String): kotlinx.coroutines.flow.Flow<Unit> =
    kotlinx.coroutines.flow.callbackFlow {
        requireGroupsEnabled()
        if (groupId.isBlank()) { close(); return@callbackFlow }
        val channelName = "grouppg_reqs_$groupId"
        val channel = groupChannel(channelName)
        val changes = channel.postgresChangeFlow<io.github.jan.supabase.realtime.PostgresAction>(schema = "public") {
            table = "whisper_group_join_requests"
            filter("group_id", io.github.jan.supabase.postgrest.query.filter.FilterOperator.EQ, groupId)
        }
        val job = launch {
            changes.collect { trySend(Unit) }
        }
        joinGroupChannel(channelName, channel)
        awaitClose {
            job.cancel()
            // appScope, not the producer scope: this callback runs while the
            // flow scope is already cancelled, so a plain launch would never
            // execute and the channel would stay subscribed for the session.
            appScope.launch { leaveGroupChannel(channelName, channel) }
        }
    }

/** Seen-by map for a group (message client_id → user ids), newest-first capped. */
suspend fun WhisperRepository.fetchGroupReceipts(groupId: String): Result<Map<String, List<String>>> = runCatching {
    requireGroupsEnabled()
    requireMe()
    if (groupId.isBlank()) return@runCatching emptyMap()
    groupIo {
    val rows = db.from("whisper_group_receipts").select {
        filter { eq("group_id", groupId) }
        order("at", Order.DESCENDING)
        limit(2000)
    }.decodeList<GroupReceiptRow>()
    rows.groupBy({ it.messageId }, { it.userId })
    }
}

// ── Typing signals ──────────────────────────────────────────────────────

/** Freshness window: typing rows older than this read as gone. */
const val GROUP_TYPING_FRESH_MS = 8_000L

/** Refreshes my typing signal (call throttled from the UI, ~3s). */
suspend fun WhisperRepository.sendGroupTyping(groupId: String): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    if (groupId.isBlank()) return@runCatching
    runCatching {
        // Plain upsert: the (group_id, user_id) PK is the conflict target
        // (same idiom as the 1:1 typing lane). updated_at is set explicitly:
        // without it a conflicting upsert keeps the old timestamp and the
        // typist either vanishes instantly or sticks past the freshness window.
        db.from("whisper_group_typing").upsert(
            mapOf(
                "group_id" to groupId,
                "user_id" to me,
                "updated_at" to java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).toString(),
            ),
        )
    }
}

/** Clears my typing signal (on send, on leave, on dispose). */
suspend fun WhisperRepository.clearGroupTyping(groupId: String) {
    runCatching {
        requireGroupsEnabled()
        val me = myId
        if (groupId.isBlank() || me.isBlank()) return
        db.from("whisper_group_typing").delete {
            filter { eq("group_id", groupId); eq("user_id", me) }
        }
    }
}

/** Live typing user ids for one group (stale rows pruned client-side). */
fun WhisperRepository.observeGroupTyping(groupId: String): kotlinx.coroutines.flow.Flow<List<String>> =
    kotlinx.coroutines.flow.callbackFlow {
        requireGroupsEnabled()
        if (groupId.isBlank()) { close(); return@callbackFlow }
        val me = myId
        val channelName = "grouppg_typing_$groupId"
        val channel = groupChannel(channelName)
        suspend fun current(): List<String> {
            val cutoff = System.currentTimeMillis() - GROUP_TYPING_FRESH_MS
            return runCatching {
                db.from("whisper_group_typing").select { filter { eq("group_id", groupId) } }
                    .decodeList<GroupTypingRow>()
            }.getOrDefault(emptyList())
                .filter { it.userId != me && it.userId.isNotBlank() }
                .filter { row ->
                    val ts = row.updatedAt?.let {
                        runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
                    } ?: 0L
                    ts >= cutoff
                }
                .map { it.userId }
                .distinct()
        }
        // Emit the current set immediately so late subscribers see typists.
        launch { trySend(current()) }
        val changes = channel.postgresChangeFlow<io.github.jan.supabase.realtime.PostgresAction>(schema = "public") {
            table = "whisper_group_typing"
            filter("group_id", io.github.jan.supabase.postgrest.query.filter.FilterOperator.EQ, groupId)
        }
        val job = launch {
            changes.collect {
                // Debounce: re-read the table (one cheap select per change burst).
                kotlinx.coroutines.delay(300)
                trySend(current())
            }
        }
        joinGroupChannel(channelName, channel)
        awaitClose {
            job.cancel()
            // appScope, not the producer scope: this callback runs while the
            // flow scope is already cancelled, so a plain launch would never
            // execute and the channel would stay subscribed for the session.
            appScope.launch { leaveGroupChannel(channelName, channel) }
        }
    }

// ── Lazy group-image open (disk-cached, per-message key) ────────────────

/**
 * Downloads + decrypts one group image attachment for me (disk-cached by
 * url+key fingerprint so scrolling never re-decrypts). Null when the frame
 * isn't mine or the bytes are bad.
 */
suspend fun WhisperRepository.openGroupImage(ref: GroupImageRef, cacheId: String): Result<ByteArray?> = runCatching {
    requireGroupsEnabled()
    requireMe()
    if (ref.exp != null && ref.exp * 1000 < System.currentTimeMillis()) error("image expired")
    val fp = runCatching {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        md.update(ref.url.toByteArray())
        md.update(ref.key.toByteArray())
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault(ref.url)
    imageDiskCache.get(cacheId, fp)?.let { return@runCatching it }
    val key = runCatching { java.util.Base64.getDecoder().decode(ref.key) }.getOrNull()
        ?: error("Bad image key.")
    val png = encryptedImageHost.download(ref.url).getOrThrow()
    // PNG unwrap + AES-GCM over up to several megabytes must not run on the
    // caller's dispatcher (the chat VM collects on Main): a photo open used to
    // block the UI thread through the whole decrypt.
    withContext(Dispatchers.Default) {
        val sealed = WhisperImageCipherTransport.decode(png) ?: error("Bad image data.")
        val plain = openGroupPictureBytes(sealed, key) ?: error("Could not decrypt the image.")
        runCatching { imageDiskCache.put(cacheId, fp, plain) }
        plain
    }
}

// ── Group picture (encrypted, same stack as chat images) ────────────────
// Pipeline: EXIF-strip + 1920 + JPEG82 (shared preprocess) → fresh AES-256-GCM
// key → PNG-wrap (image-only host) → EncryptedBlobHost upload → key sealed per
// member into a signed PICTURE event. URL is server-visible metadata (like the
// member list); bytes + key stay opaque. Picture changes do NOT bump the epoch.

/** Admin sets/replaces the picture. Fail-closed: all key frames or nothing. */
suspend fun WhisperRepository.setGroupPicture(
    groupId: String,
    imageBytes: ByteArray,
    mimeType: String,
    /**
     * False when replaying a queued picture row. The drain must NOT enqueue
     * another row on failure: the old retry path enqueued a fresh row every
     * attempt, so one failure doubled the outbox on each flush (unbounded
     * growth). The original row's attempt counter is the only retry budget.
     */
    enqueueOnFailure: Boolean = true,
): Result<Unit> = runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = syncGroup(groupId).getOrThrow()
    require(m.allows(me, WhisperGroupCapability.EDIT_PICTURE)) { "You cannot change the picture." }
    val (compressed, _) = compressImageForGroupUpload(imageBytes, mimeType)
    require(compressed.isNotEmpty()) { "Could not read that image." }
    val published = runCatching {
        publishPictureFrames(groupId, me, m, compressed).getOrThrow()
    }
    if (published.isSuccess) {
        syncGroup(groupId).getOrThrow()
        return@runCatching
    }
    val cause = published.exceptionOrNull()
    // Permission/state rejections will fail identically on every replay.
    // Surface them now instead of parking an undeliverable row in the outbox.
    if (!enqueueOnFailure || isPermanentGroupPictureFailure(cause)) {
        throw cause ?: error("Picture not changed.")
    }
    // Offline/mid-flight failure: queue the ORIGINAL bytes — the drain
    // re-runs compress/seal/upload/publish from scratch.
    val b64 = java.util.Base64.getEncoder().encodeToString(imageBytes)
    outgoingQueue.enqueue(
        WhisperQueuedMessage(
            clientId = "gpic:$groupId:${System.currentTimeMillis()}",
            senderId = me,
            receiverId = "",
            encryptedContent = "$mimeType\n$b64",
            contentIv = GROUP_PICTURE_OUTBOX_IV,
            replyToId = null,
            createdAt = java.time.Instant.now().toString(),
            attempts = 0,
            groupId = groupId,
        ),
    )
    deliveryScheduler.scheduleNow()
    android.util.Log.w("WhisperGroups", "setGroupPicture queued: ${cause?.message}")
    error("group_send_queued")
}

/** Failures that a queued picture replay can never overcome. */
private fun isPermanentGroupPictureFailure(e: Throwable?): Boolean {
    val msg = e?.message.orEmpty().lowercase()
    return "not a member" in msg ||
        "no longer a member" in msg ||
        "cannot change the picture" in msg ||
        "not permitted" in msg ||
        "group not found" in msg ||
        "group full" in msg ||
        "quota exceeded" in msg ||
        "stale epoch" in msg ||
        "last admin" in msg ||
        "only the group owner" in msg
}

/** Seal-per-member + upload + signed PICTURE event (shared by set + drain). */
private suspend fun WhisperRepository.publishPictureFrames(
    groupId: String,
    me: String,
    m: WhisperGroupMembership,
    compressed: ByteArray,
): Result<Unit> = runCatching {
    val (sealed, key) = newGroupPictureSeal(compressed)
    val keyB64 = java.util.Base64.getEncoder().encodeToString(key)
    // Seal EVERY key frame BEFORE uploading. Uploading first meant an
    // unreachable member aborted the publish after the hosted blob existed —
    // an orphan with no signed event referencing it, leaked forever.
    // Same off-Main rule as the chat fan-out: up to 12 session seals.
    val (frames, failed) = withContext(Dispatchers.Default) {
        val frames = mutableMapOf<String, String>()
        val failed = mutableListOf<String>()
        for (memberId in m.members.keys.sorted()) {
            val frame = buildGroupFrameBody(groupId, m.epoch, System.currentTimeMillis(), keyB64, m.logHeadSeq, m.logHeadHash.ifBlank { null })
            // Self leg for picture-key frames too — same reason as the chat lane.
            val out = if (memberId == me) sealGroupSelfFrame(me, frame)
            else {
                // Heal-then-recheck per member (same adjudication as 1:1 sends):
                // a stale marker healable via verified bundle must not fail the fan-out.
                val memberProfile = try { getProfile(memberId).getOrNull() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
                if (resolveSendTrust(memberId, memberProfile)) sealWithRatchet(me, memberId, frame) else null
            }
            if (out == null) failed.add(memberId) else frames[memberId] = out.first
        }
        frames to failed
    }
    require(failed.isEmpty()) {
        "Could not reach ${failed.size} member(s) — picture not changed. Retry when they're reachable."
    }
    // Pass RAW sealed bytes — the host wraps WZ1/PNG exactly once; the open
    // side (openGroupPictureInner) decodes once. Double-wrapping (pre-wrap +
    // host wrap) made the hosted blob undecodable: the picture change landed
    // but no member could ever display it (V6-R7b avatar precedent).
    val (url, attachmentId) = encryptedImageHost.upload(sealed, "group-$groupId", null).getOrThrow()
    require(url.isNotBlank()) { "Picture upload failed." }
    val (seq, epoch) = nextGroupSeqEpoch(groupId)
    val published = runCatching {
        publishGroupEvent(
            groupId, seq, epoch, WhisperGroupEventType.PICTURE, me,
            buildGroupPicturePayload(url, frames),
        ).getOrThrow()
    }
    if (published.isFailure) {
        // No signed event refers to this blob: remove it best-effort rather
        // than leaving an unreachable hosted copy behind.
        runCatching { encryptedImageHost.delete(url, attachmentId) }
        throw published.exceptionOrNull() ?: error("Picture not changed.")
    }
}

/** Opens the current picture for me (null = none set / not for me). */
suspend fun WhisperRepository.openGroupPicture(
    groupId: String,
    /** Freshly synced membership: avoids re-verifying the whole event log. */
    membership: WhisperGroupMembership? = null,
): Result<ByteArray?> = runCatching {
    requireGroupsEnabled()
    requireMe()
    groupIo { openGroupPictureInner(groupId, membership).getOrThrow() }
}

private suspend fun WhisperRepository.openGroupPictureInner(
    groupId: String,
    membership: WhisperGroupMembership? = null,
): Result<ByteArray?> =
    runCatching {
    requireGroupsEnabled()
    val me = requireMe()
    val m = membership ?: syncGroup(groupId).getOrThrow()
    require(m.isMember(me)) { "You are no longer a member of this group." }
    // ONLY the verified local prefix may supply the picture event. Querying
    // the server directly used to bypass applyEvents entirely: an event past
    // a poisoned/degraded boundary (unverifiable, never persisted) could still
    // be opened and displayed. The membership's picture is the latest VERIFIED
    // PICTURE event; resolve its cached row (frames + actor) by URL+epoch.
    val verifiedPicture = m.picture ?: return@runCatching null
    val picCacheId = "gpic:$groupId"
    val picFp = "${verifiedPicture.epoch}:${verifiedPicture.url.hashCode()}"
    imageDiskCache.get(picCacheId, picFp)?.let { return@runCatching it }
    val latest = groupDao.events(groupId)
        .asSequence()
        .filter { it.type == WhisperGroupEventType.PICTURE.wire }
        .sortedByDescending { it.seq }
        .firstOrNull { row ->
            val parsed = parseGroupPicturePayload(row.payload) ?: return@firstOrNull false
            row.epoch == verifiedPicture.epoch && parsed.first == verifiedPicture.url
        }
        ?: return@runCatching null
    val (url, frames) = parseGroupPicturePayload(unwrapGroupPayload(latest.payload).first)
        ?: error("Bad picture data.")
    val frame = frames[me] ?: return@runCatching null
    val keyVaultId = "gpic_key:$groupId:${latest.id}"
    // A picture set by me opens my self-leg frame (no ratchet session with self).
    val openedInner = if (latest.actor == me) {
        openGroupSelfFrame(me, frame)
    } else {
        openV3Frame(frame, latest.actor, latest.actor, me, latest.createdAtMs)
    }
    val keyB64 = openedInner
        ?.let { openGroupFrameBody(groupId, latest.epoch, it) }
        ?.also { runCatching { plaintextVault.remember(me, keyVaultId, it, frame) } }
        ?: runCatching { plaintextVault.recall(me, keyVaultId) }.getOrNull()
        ?: error("Could not open the picture key.")
    val key = runCatching { java.util.Base64.getDecoder().decode(keyB64) }.getOrNull()
        ?: error("Bad picture key.")
    require(key.size == 32) { "Bad picture key." }
    val png = encryptedImageHost.download(url).getOrThrow()
    withContext(Dispatchers.Default) {
        val sealed = WhisperImageCipherTransport.decode(png) ?: error("Bad picture data.")
        val plain = openGroupPictureBytes(sealed, key) ?: error("Could not decrypt the picture.")
        runCatching { imageDiskCache.put(picCacheId, picFp, plain) }
        plain
    }
}

// ── Group outbox drain (offline sends + pictures) ───────────────────────
// The 1:1 lane (flushOutgoingMessages) skips groupId != null rows; this lane
// replays them. Message rows are ciphertext-only replays (frames sealed at
// enqueue time; dup client_id = already delivered). Picture rows re-run the
// full pipeline from the persisted original bytes. Drained on hub + chat
// loads (app-open driven); the worker lane stays 1:1-only by design —
// extending WhisperDeliveryWorker to group legs is deferred (drain needs the
// verified log + ratchet sessions; a blind worker replay would burn attempts
// on stale-epoch rows). Queued legs replay their persisted row kind
// (groupMsgKind) — votes stay votes, polls stay polls; only picture legs
// re-run the full upload pipeline.

private val groupFlushMutex = kotlinx.coroutines.sync.Mutex()

/** content_iv for group message rows; carries the row epoch for the drain. */
internal fun groupMessageIv(epoch: Long): String = "v3-group:$epoch"

/** Test-visible: parses the epoch back out of [groupMessageIv]. */
internal fun groupMessageIvEpoch(iv: String): Long? =
    iv.removePrefix("v3-group:").toLongOrNull()?.takeIf { iv.startsWith("v3-group:") }

/** Marker content_iv for queued group-picture retries (content = mime + \n + base64). */
internal const val GROUP_PICTURE_OUTBOX_IV = "gpic"

/**
 * Replays my queued group rows; safe to call repeatedly (dup-safe by
 * client_id, attempts-capped like the 1:1 lane). Returns delivered count.
 */
suspend fun WhisperRepository.flushGroupOutbox(): Int {
    requireGroupsEnabled()
    if (myId.isBlank()) return 0
    return groupFlushMutex.withLock {
        kotlinx.coroutines.withTimeout(WhisperGroupsConfig.OP_TIMEOUT_MS + 15_000L) {
        var delivered = 0
        outgoingQueue.entries().filter { it.senderId == myId && it.groupId != null }.forEach { queued ->
            val gid = queued.groupId ?: return@forEach
            if (queued.attempts >= 8) {
                android.util.Log.w("WhisperGroups", "Dropping undeliverable queued group row after ${queued.attempts} attempts")
                outgoingQueue.remove(queued.clientId)
                outgoingQueue.noteDropped(queued.clientId)
                return@forEach
            }
            val result = runCatching {
                if (queued.contentIv == GROUP_PICTURE_OUTBOX_IV) {
                    drainGroupPicture(gid, queued.encryptedContent).getOrThrow()
                } else {
                    val epoch = groupMessageIvEpoch(queued.contentIv)
                        ?: error("Bad queued group row.")
                    db.from("whisper_group_messages").insert(
                        GroupMessageInsert(
                            groupId = gid,
                            senderId = queued.senderId,
                            clientId = queued.clientId,
                            content = queued.encryptedContent,
                            contentIv = queued.contentIv,
                            epoch = epoch,
                            clientVersionCode = groupClientVersion(),
                            msgKind = queued.groupMsgKind ?: "chat",
                        ),
                    )
                }
            }
            if (result.isSuccess || isGroupDupKey(result.exceptionOrNull())) {
                outgoingQueue.remove(queued.clientId)
                delivered++
            } else {
                outgoingQueue.replace(queued.copy(attempts = queued.attempts + 1))
            }
        }
        delivered
        }
    }
}

/** Re-runs a queued picture set from persisted original bytes. */
private suspend fun WhisperRepository.drainGroupPicture(groupId: String, packed: String): Result<Unit> = runCatching {
    val split = packed.indexOf('\n')
    require(split > 0) { "Bad queued group picture." }
    val mime = packed.substring(0, split)
    val bytes = runCatching {
        java.util.Base64.getDecoder().decode(packed.substring(split + 1))
    }.getOrNull() ?: error("Bad queued group picture.")
    setGroupPicture(groupId, bytes, mime, enqueueOnFailure = false).getOrThrow()
}

/** True on unique(client_id) replays (a prior attempt delivered, response lost). */
private fun isGroupDupKey(e: Throwable?): Boolean {
    var cur = e
    while (cur != null) {
        val msg = cur.message.orEmpty()
        if (msg.contains("23505") || msg.contains("duplicate key", ignoreCase = true)) return true
        cur = cur.cause
    }
    return false
}

// ── Realtime (Postgres Changes, same teardown discipline as 1:1) ───────

private suspend fun WhisperRepository.groupChannel(name: String): io.github.jan.supabase.realtime.RealtimeChannel {
    channelMutex.withLock {
        broadcastChannelCache[name]?.let { runCatchingCE { realtime.removeChannel(it) } }
        broadcastChannelCache.remove(name)
    }
    return supabase.channel(name)
}

/**
 * Subscribes a group realtime channel AFTER its Postgres change filters are
 * registered — `postgresChangeFlow` refuses to register on an already-joined
 * channel. The channel is cached so account teardown can remove it.
 *
 * Previously none of the group observables ever called `subscribe()`, so
 * every live lane (messages, typing, receipts, reactions, deletes, invites,
 * join requests, group log) silently delivered nothing.
 */
private suspend fun WhisperRepository.joinGroupChannel(
    name: String,
    channel: io.github.jan.supabase.realtime.RealtimeChannel,
) {
    channel.subscribe()
    channelMutex.withLock { broadcastChannelCache[name] = channel }
}

private suspend fun WhisperRepository.leaveGroupChannel(
    name: String,
    channel: io.github.jan.supabase.realtime.RealtimeChannel,
) {
    channelMutex.withLock {
        if (broadcastChannelCache[name] === channel) broadcastChannelCache.remove(name)
    }
    runCatchingCE { realtime.removeChannel(channel) }
}

/**
 * One shared realtime subscription for a group change channel. The Chats hub
 * and an open chat both watch the same group's messages and event log; before
 * this lane existed each collector built the SAME channel name through
 * [groupChannel], which removes an existing channel of that name. Opening a
 * chat therefore tore down the hub's watcher (whose self-heal then tore down
 * the chat's), so live delivery flapped on both surfaces.
 *
 * [refs] is guarded by [WhisperRepository.groupLaneMutex].
 */
internal class GroupChangeLane(
    val channelName: String,
    val channel: io.github.jan.supabase.realtime.RealtimeChannel,
    val actions: MutableSharedFlow<io.github.jan.supabase.realtime.PostgresAction>,
    val scope: CoroutineScope,
) {
    var refs: Int = 1
}

/**
 * Acquires the shared change lane for [channelName], creating and subscribing
 * it on the first collector. All collectors of the same table+group share one
 * channel and one change flow, so the hub and a chat can coexist without
 * evicting each other. The mutex is held across subscribe() so creation happens
 * exactly once; it is dedicated to lanes (never the broadcast-channel mutex).
 */
private suspend fun WhisperRepository.acquireGroupChangeLane(
    channelName: String,
    table: String,
    groupId: String,
): GroupChangeLane = groupLaneMutex.withLock {
    groupChangeLanes[channelName]?.let {
        it.refs++
        return@withLock it
    }
    val channel = groupChannel(channelName)
    // Owned outside the try so a failed creation can cancel the collector job.
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val lane = try {
        val changes = channel.postgresChangeFlow<io.github.jan.supabase.realtime.PostgresAction>(schema = "public") {
            this.table = table
            filter("group_id", io.github.jan.supabase.postgrest.query.filter.FilterOperator.EQ, groupId)
        }
        // extraBufferCapacity keeps a slow collector from back-pressuring the
        // change flow; when full, the oldest action is dropped (a later full
        // reload reconciles anything that is missed).
        val actions = MutableSharedFlow<io.github.jan.supabase.realtime.PostgresAction>(
            extraBufferCapacity = 128,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        scope.launch { changes.collect { actions.emit(it) } }
        channel.subscribe()
        // Same silent-drop recovery as the 1:1 lanes: a socket switch/doze can
        // leave a subscribed group channel delivering nothing, and the self-heal
        // loop only restarts on an exception, not on a silent stall. The job is
        // a child of [scope], so releasing the lane cancels it before the channel
        // is removed (it must never resurrect a removed channel).
        watchChannelHealth(scope, channelName, channel)
        GroupChangeLane(channelName, channel, actions, scope)
    } catch (e: Exception) {
        scope.cancel()
        runCatchingCE { realtime.removeChannel(channel) }
        throw e
    }
    groupChangeLanes[channelName] = lane
    lane
}

/** Releases one collector; the channel is removed only when the last leaves. */
private suspend fun WhisperRepository.releaseGroupChangeLane(lane: GroupChangeLane) {
    val remove = groupLaneMutex.withLock {
        lane.refs--
        if (lane.refs > 0) {
            false
        } else {
            if (groupChangeLanes[lane.channelName] === lane) groupChangeLanes.remove(lane.channelName)
            true
        }
    }
    if (!remove) return
    lane.scope.cancel()
    // leaveGroupChannel also drops the stale broadcastChannelCache entry, so a
    // later re-acquire never removes an already-dead channel twice.
    leaveGroupChannel(lane.channelName, lane.channel)
}

/** Fires on every invite-row insert/delete visible to me (my invites only, via RLS). */
fun WhisperRepository.observeMyGroupInvites(): kotlinx.coroutines.flow.Flow<Unit> =
    kotlinx.coroutines.flow.callbackFlow {
        requireGroupsEnabled()
        val me = myId
        if (me.isBlank()) { close(); return@callbackFlow }
        val channelName = "grouppg_invites_$me"
        val channel = groupChannel(channelName)
        val changes = channel.postgresChangeFlow<io.github.jan.supabase.realtime.PostgresAction>(schema = "public") {
            table = "whisper_group_invites"
            filter("user_id", io.github.jan.supabase.postgrest.query.filter.FilterOperator.EQ, me)
        }
        val job = launch {
            changes.collect {
                trySend(Unit)
            }
        }
        joinGroupChannel(channelName, channel)
        awaitClose {
            job.cancel()
            // appScope, not the producer scope: this callback runs while the
            // flow scope is already cancelled, so a plain launch would never
            // execute and the channel would stay subscribed for the session.
            appScope.launch { leaveGroupChannel(channelName, channel) }
        }
    }

/** Fires with every new event row of one group (join/leave/decline/picture…). */
internal fun WhisperRepository.observeGroupLog(groupId: String): kotlinx.coroutines.flow.Flow<GroupEventRow> =
    kotlinx.coroutines.flow.callbackFlow {
        requireGroupsEnabled()
        if (groupId.isBlank()) { close(); return@callbackFlow }
        // Shared lane: the Chats hub and an open chat watch this same channel.
        val lane = acquireGroupChangeLane("grouppg_log_$groupId", "whisper_group_events", groupId)
        val job = launch {
            lane.actions.collect { action ->
                val row = when (action) {
                    is io.github.jan.supabase.realtime.PostgresAction.Insert ->
                        runCatching { action.decodeRecord<GroupEventRow>() }.getOrNull()
                    else -> null
                }
                if (row != null) trySend(row)
            }
        }
        awaitClose {
            job.cancel()
            appScope.launch { releaseGroupChangeLane(lane) }
        }
    }

/**
 * Ping for a new group message row: the notification lane reads the fields,
 * the open chat ingests [row] directly (local decrypt of the carried frame —
 * no refetch). No ciphertext leaves the repository boundary unencrypted.
 */
internal data class WhisperGroupMessagePing(
    val groupId: String,
    val senderId: String,
    val clientId: String,
    /** Traffic class: vote pings stay notification-silent (tally only). */
    val kind: String = "chat",
    /** The full sealed row as inserted; null only for exotic payloads. */
    val row: GroupMessageRow? = null,
)

/** Fires with every new message row of one group (foreground message pings). */
internal fun WhisperRepository.observeGroupMessagesLive(groupId: String): kotlinx.coroutines.flow.Flow<WhisperGroupMessagePing> =
    kotlinx.coroutines.flow.callbackFlow {
        requireGroupsEnabled()
        if (groupId.isBlank()) { close(); return@callbackFlow }
        // Shared lane: the Chats hub and an open chat watch this same channel.
        val lane = acquireGroupChangeLane("grouppg_msg_$groupId", "whisper_group_messages", groupId)
        val job = launch {
            lane.actions.collect { action ->
                val row = when (action) {
                    is io.github.jan.supabase.realtime.PostgresAction.Insert ->
                        runCatching { action.decodeRecord<GroupMessageRow>() }.getOrNull()
                    else -> null
                }
                if (row != null) {
                    trySend(WhisperGroupMessagePing(groupId, row.senderId, row.clientId, row.msgKind, row))
                }
            }
        }
        awaitClose {
            job.cancel()
            appScope.launch { releaseGroupChangeLane(lane) }
        }
    }

/**
 * Unread count without decrypting: rows newer than [mark] not sent by [me].
 * Capped at 101 (UI renders "99+"). Previews only decrypt the last 20, so
 * without this >20 unread would silently cap at 20.
 */
suspend fun WhisperRepository.countGroupUnread(groupId: String, mark: String, me: String): Int {
    if (groupId.isBlank() || me.isBlank()) return 0
    return runCatching {
        // Project only the two columns the count needs: selecting `*` pulled
        // up to 101 ciphertext payloads (tens of KB) per group on every hub
        // load and every preview ping, purely to throw them away.
        db.from("whisper_group_messages").select(
            io.github.jan.supabase.postgrest.query.Columns.raw("sender_id,created_at"),
        ) {
            filter {
                eq("group_id", groupId)
                if (mark.isNotBlank()) gt("created_at", mark)
            }
            order("created_at", Order.DESCENDING)
            limit(101)
        }.decodeList<GroupUnreadRow>().count { it.senderId != me && (mark.isBlank() || (it.createdAt ?: "") > mark) }
    }.getOrDefault(0)
}

/**
 * Fires with the row id of every DELETED message row of one group
 * (sender-side wipe). Chat screens reload on this; the section invite/msg
 * ping lane ignores deletes (no notification for a withdrawal).
 */
fun WhisperRepository.observeGroupMessageDeletes(groupId: String): kotlinx.coroutines.flow.Flow<String> =
    kotlinx.coroutines.flow.callbackFlow {
        requireGroupsEnabled()
        if (groupId.isBlank()) { close(); return@callbackFlow }
        val channelName = "grouppg_msgdel_$groupId"
        val channel = groupChannel(channelName)
        val changes = channel.postgresChangeFlow<io.github.jan.supabase.realtime.PostgresAction>(schema = "public") {
            table = "whisper_group_messages"
            filter("group_id", io.github.jan.supabase.postgrest.query.filter.FilterOperator.EQ, groupId)
        }
        val job = launch {
            changes.collect { action ->
                // Deletes carry the old row (replica identity full); the id is
                // all the chat needs to drop the line on its next reload.
                val id = when (action) {
                    is io.github.jan.supabase.realtime.PostgresAction.Delete ->
                        runCatching { action.decodeOldRecord<GroupMessageRow>() }.getOrNull()?.id
                    else -> null
                }
                if (id != null) trySend(id)
            }
        }
        joinGroupChannel(channelName, channel)
        awaitClose {
            job.cancel()
            // appScope, not the producer scope: this callback runs while the
            // flow scope is already cancelled, so a plain launch would never
            // execute and the channel would stay subscribed for the session.
            appScope.launch { leaveGroupChannel(channelName, channel) }
        }
    }

data class GroupMessageNotifEvent(
    val groupId: String,
    val messageId: String,
    val senderId: String,
)

/** App-scoped live listener for incoming group messages (notifications). */
fun WhisperRepository.subscribeToGroupMessageNotifications(
    userId: String,
): kotlinx.coroutines.flow.Flow<GroupMessageNotifEvent> = kotlinx.coroutines.flow.callbackFlow {
    if (!WhisperGroupsConfig.ENABLED || userId.isBlank()) {
        close()
        return@callbackFlow
    }
    val channelName = "grouppg_notif_all_$userId"
    val channel = groupChannel(channelName)
    val changes = channel.postgresChangeFlow<io.github.jan.supabase.realtime.PostgresAction>(schema = "public") {
        table = "whisper_group_messages"
    }
    val job = launch {
        changes.collect { action ->
            if (action is io.github.jan.supabase.realtime.PostgresAction.Insert) {
                val row = runCatching { action.decodeRecord<GroupMessageRow>() }.getOrNull()
                if (row != null && row.senderId != userId && row.groupId.isNotBlank()) {
                    trySend(
                        GroupMessageNotifEvent(
                            groupId = row.groupId,
                            messageId = row.clientId.ifBlank { row.id },
                            senderId = row.senderId,
                        ),
                    )
                }
            }
        }
    }
    joinGroupChannel(channelName, channel)
    awaitClose {
        job.cancel()
        appScope.launch { leaveGroupChannel(channelName, channel) }
    }
}
