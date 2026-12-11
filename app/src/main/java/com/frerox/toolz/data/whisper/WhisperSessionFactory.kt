/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.whisper

import android.util.Base64
import android.util.Log
import com.frerox.toolz.crypto.SessionCrypto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PHASE 2 (roadmap §2.4): X3DH-adapted session establishment.
 *
 * INITIATOR: fetch+verify peer bundle → verify SPK signature against the peer's
 * published P-256 signer → 3-DH (+optional OPK) → SK → store → return the `x3dh`
 * header that must ride on the next outgoing envelope.
 *
 * RESPONDER: read the header, recover own SPK/OPK private halves by kid, recompute
 * SK identically, store.
 *
 * The 32-byte secret is stored per-peer (Keystore-AES wrapped) and used as an extra
 * envelope candidate key. Phase 3's Double Ratchet replaces the static key without
 * changing the transport shape.
 */
@Singleton
class WhisperSessionFactory @Inject constructor(
    private val supabase: SupabaseClient,
    private val crypto: WhisperCrypto,
    private val prekeyManager: WhisperPrekeyManager,
    // P2: shared hardened transport (replaces the hand-rolled connection here).
    private val edgeFunctions: EdgeFunctionClient,
    // C1: per-peer IK/signer pinning (fail-closed identity gate).
    private val keyTrustStore: WhisperKeyTrustStore,
    private val accountStore: WhisperAccountStore,
) {
    /** Thrown when a fetched bundle's IK/signer contradicts the C1 pin. */
    class PeerIdentityChangedException(message: String) : Exception(message)
    @Serializable
    data class X3dhHeader(
        @SerialName("ik") val ikPubB64: String,
        @SerialName("ek") val ekPubB64: String,
        @SerialName("spk") val spkKid: String,
        @SerialName("opk") val opkKid: String? = null,
        /**
         * Session creation time (epoch ms), set by the initiator. Same-install
         * peers share one clock, so it gives a total order over the sessions two
         * accounts on one device can independently create ("newer wins").
         * 0 = legacy header written before the field existed.
         */
        @SerialName("ts") val createdMs: Long = 0L,
    )

    data class InitiatedSession(
        val sessionKey: ByteArray,
        val header: X3dhHeader,
        // V6 (planwhisper.md §3.2): seeds ratchet.initiator() and the store's
        // peer-identity pin used for deterministic handshake acceptance.
        val remoteRatchetPubB64: String,
        val remoteIdentityIkB64: String,
        // C1: the bundle signer the pin decision was made against.
        val remoteSignerX509B64: String,
        val remoteSignerHistoryB64: List<String>,
    )

    // ------------------------------------------------------------------ state

    private data class Stored(
        val sessionId: String,
        val keyWrapped: String,
        val establishedAtMs: Long,
    )

    private val sessions = java.util.concurrent.ConcurrentHashMap<String, Stored>()
    private val json = Json { ignoreUnknownKeys = true }

    // ------------------------------------------------------------------ API

    /**
     * Drops every in-memory session key and signer-cert cache entry.
     * The [sessions] map is peer-keyed only, so without this a sign-out
     * would leak the previous account's unwrappable session keys to the
     * next account on the same install (the §3.9 class of bug, in RAM).
     * Persisted per-account session files are untouched (session store).
     */
    fun clearMemoryCaches() {
        sessions.clear()
        signerCache.clear()
    }

    fun hasSession(peerId: String): Boolean = sessions.containsKey(peerId)

    fun sessionKeyFor(peerId: String): ByteArray? =
        sessions[peerId]?.let {
            runCatching { crypto.unwrapWithKeystoreAes(it.keyWrapped) }.getOrNull()
        }

    fun sealWithSession(key: ByteArray, plaintext: ByteArray, aad: ByteArray): ByteArray =
        SessionCrypto.aesGcmSeal(key, plaintext, aad)

    fun openWithSession(key: ByteArray, packed: ByteArray, aad: ByteArray): ByteArray? =
        SessionCrypto.aesGcmOpen(key, packed, aad)

    /**
     * C1 pin gate for a fetched bundle, BEFORE any DH runs: REJECT (pinned
     * IK/signer differs) throws [PeerIdentityChangedException] and records
     * the blocked marker; TOFU/MATCH/SAME_INSTALL pins (idempotently fills
     * unpinned components) and proceeds. The store's own same-install
     * newest-wins session rule is untouched — this only decides whether
     * the *identity* may negotiate at all.
     */
    private suspend fun enforcePeerPin(peerId: String, bundle: VerifiedBundle) {
        val ownIk = prekeyManager.ownIdentityPublicKeyB64()
        val ownSigner = crypto.protocolSigningPublicKeyBase64()
        // Audit R10: same-install exemption only for KNOWN LOCAL account ids —
        // an operator serving our own bundle under a victim's id must not
        // pass as "self" and overwrite that victim's pin.
        val isLocalAccount = peerId == supabase.auth.currentUserOrNull()?.id ||
            peerId in accountStore.localAccountIds()
        val sameInstall = isLocalAccount && ownIk != null && ownSigner != null &&
            bundle.identityIkB64 == ownIk && bundle.signerX509B64 == ownSigner
        val decision = WireProtocol.decidePeerPin(
            pinnedIk = keyTrustStore.pinnedIk(peerId),
            pinnedSigner = keyTrustStore.pinnedSigner(peerId),
            incomingIk = bundle.identityIkB64,
            incomingSigner = bundle.signerX509B64,
            isSameInstall = sameInstall,
            pinnedSignerHistory = keyTrustStore.pinnedSignerHistory(peerId),
        )
        when (decision) {
            WireProtocol.PinDecision.REJECT -> {
                ProtocolDiagnostics.increment("x3dh.pinMismatch")
                val kid = runCatching {
                    SessionCrypto.sha256(Base64.decode(bundle.identityIkB64, Base64.NO_WRAP))
                        .joinToString("") { "%02x".format(it) }.take(12)
                }.getOrDefault(bundle.identityIkB64.take(12))
                keyTrustStore.markPinBlocked(peerId, kid)
                throw PeerIdentityChangedException("peer identity changed for ${peerId.take(6)}…")
            }
            WireProtocol.PinDecision.SAME_INSTALL ->
                ProtocolDiagnostics.increment("x3dh.pinSameInstall")
            WireProtocol.PinDecision.TOFU_PIN ->
                ProtocolDiagnostics.increment("x3dh.pinTofu")
            WireProtocol.PinDecision.MATCH -> Unit
        }
        // Audit R4: NO pin write here. Pins are written by the repository
        // only after DH + session save succeed (establishOutboundLocked),
        // so a transient bad bundle/low-order failure cannot poison pins.
    }

    /** Initiator side. Header MUST ride on the next envelope to this peer. */
    suspend fun initiateSession(peerId: String): Result<InitiatedSession> = runCatching {
        // V6 (planwhisper.md §3.3): single fetch+verify source shared with the
        // repository's establishOutbound — signature failure is a HARD error.
        val bundle = fetchAndVerifyBundle(peerId).getOrThrow()
        // C1: pinned-identity gate before any DH (audit C1). The OPK was
        // already consumed by the fetch above; a REJECT here wastes one OPK
        // but never derives a key with an impostor identity.
        enforcePeerPin(peerId, bundle)

        val spkPub = Base64.decode(bundle.spkPubB64, Base64.NO_WRAP)
        val ikB = Base64.decode(bundle.identityIkB64, Base64.NO_WRAP)

        val ekPriv = SessionCrypto.generatePrivateKey()
        val ekPub = SessionCrypto.publicFromPrivate(ekPriv)
        val ikPriv = prekeyManager.identityPrivateKey()

        val opkPubBytes = bundle.opkPubB64?.let { Base64.decode(it, Base64.NO_WRAP) }

        val sk = if (opkPubBytes != null) {
            kdf(
                SessionCrypto.sharedSecret(ikPriv, spkPub),
                SessionCrypto.sharedSecret(ekPriv, ikB),
                SessionCrypto.sharedSecret(ekPriv, spkPub),
                requireNotNull(SessionCrypto.sharedSecret(ekPriv, opkPubBytes)) {
                    "null OPK DH result (low-order peer key)"
                },
            )
        } else {
            kdf(
                SessionCrypto.sharedSecret(ikPriv, spkPub),
                SessionCrypto.sharedSecret(ekPriv, ikB),
                SessionCrypto.sharedSecret(ekPriv, spkPub),
                null,
            )
        }

        val sessionId = sessionIdFrom(sk)
        storeSession(peerId, sessionId, sk)

        val header = X3dhHeader(
            ikPubB64 = Base64.encodeToString(SessionCrypto.publicFromPrivate(ikPriv), Base64.NO_WRAP),
            ekPubB64 = Base64.encodeToString(ekPub, Base64.NO_WRAP),
            spkKid = bundle.spkKid,
            opkKid = bundle.opkKid,
            createdMs = System.currentTimeMillis(),
        )
        ProtocolDiagnostics.log("x3dh: initiated $sessionId with ${peerId.take(6)}…")
        InitiatedSession(
            sk, header, bundle.spkPubB64, bundle.identityIkB64,
            bundle.signerX509B64, bundle.signerCertsB64,
        )
    }.onFailure {
        Log.w(TAG, "initiateSession failed: ${it.javaClass.simpleName}")
        ProtocolDiagnostics.increment("x3dh.initiateFail")
    }

    /** V6: deterministic session id both X3DH parties derive identically (sha256(SK) prefix). */
    fun sessionIdFor(sk: ByteArray): String = sessionIdFrom(sk)

    /** Responder side: returns true when the session key is now stored for [peerId]. */
    fun respondToHeader(peerId: String, header: X3dhHeader): Boolean = runCatching {
        val ikAPub = Base64.decode(header.ikPubB64, Base64.NO_WRAP)
        val ekAPub = Base64.decode(header.ekPubB64, Base64.NO_WRAP)
        val spkPriv = prekeyManager.privateKeyForKid(header.spkKid)
            ?: error("SPK private no longer held")
        // V6-R3 FIX: a missing OPK private used to fall back SILENTLY to 3-DH while
        // the initiator had sealed 4-DH — both sides then derived DIFFERENT session
        // keys (session ids diverge) and every subsequent frame locked forever with
        // no diagnostic trail. A consumed/lost OPK must hard-fail instead; callers
        // recover via the envelope fallback + re-handshake heal loop.
        val opkPriv = header.opkKid?.takeIf { it.isNotBlank() }?.let { prekeyManager.privateKeyForKid(it) }
        if (header.opkKid != null && header.opkKid.isNotBlank() && opkPriv == null) {
            ProtocolDiagnostics.increment("x3dh.opkMissing")
            error("OPK private for kid ${header.opkKid.take(6)}… no longer held")
        }
        val ikMe = prekeyManager.identityPrivateKey()

        val sk = if (opkPriv != null) {
            kdf(
                SessionCrypto.sharedSecret(spkPriv, ikAPub),
                SessionCrypto.sharedSecret(ikMe, ekAPub),
                SessionCrypto.sharedSecret(spkPriv, ekAPub),
                requireNotNull(SessionCrypto.sharedSecret(opkPriv, ekAPub)) {
                    "null OPK DH result (low-order peer key)"
                },
            )
        } else {
            kdf(
                SessionCrypto.sharedSecret(spkPriv, ikAPub),
                SessionCrypto.sharedSecret(ikMe, ekAPub),
                SessionCrypto.sharedSecret(spkPriv, ekAPub),
                null,
            )
        }

        storeSession(peerId, sessionIdFrom(sk), sk)
        ProtocolDiagnostics.log("x3dh: accepted session from ${peerId.take(6)}…")
        true
    }.getOrElse {
        Log.w(TAG, "respondToHeader failed: ${it.javaClass.simpleName}")
        ProtocolDiagnostics.increment("x3dh.respondFail")
        false
    }

    /** PHASE 2 §2.4 verification half exposed for trust surfaces. */
    fun verifyBundleSignature(spkPublicKeyB64: String, spkKid: String, signatureB64: String, signerX509: String): Boolean =
        crypto.verifyProtocol(
            payload = WhisperCrypto.spkSignedPayload(spkKid, spkPublicKeyB64),
            signatureBase64 = signatureB64,
            signerPublicX509Base64 = signerX509,
        )

    /**
     * Single verification body for a raw [BundleDto]: binding present, SPK
     * signed, signature valid against the binding's signer. Signed
     * verification failure is a HARD error — surfaced as key-change UI
     * (the MITM window this protocol exists to close).
     */
    private fun BundleDto.verified(): VerifiedBundle {
        val binding = requireNotNull(identity_binding) {
            "Peer has no identity binding (pre-Phase-2 client)"
        }
        // spk is null for a signers-only bundle (deleted account): X3DH cannot
        // start, but verifiedSignerCerts handles that shape without calling us.
        val signedPrekey = requireNotNull(spk) {
            "Peer has no prekey bundle (account may be deleted)"
        }
        val spkSignature = requireNotNull(signedPrekey.signature) { "Unsigned SPK rejected" }
        check(
            verifyBundleSignature(signedPrekey.public_key, signedPrekey.kid, spkSignature, binding.signer)
        ) { "Prekey bundle signature invalid for this contact." }
        return VerifiedBundle(
            spkKid = signedPrekey.kid,
            spkPubB64 = signedPrekey.public_key,
            opkKid = opk?.kid,
            opkPubB64 = opk?.public_key,
            identityIkB64 = binding.ik,
            signerX509B64 = binding.signer,
            extraSignerHistoryB64 = signer_history,
        )
    }

    // ------------------------------------------------------------------ network

    /**
     * P2: fetch the peer's prekey bundle and verify the SPK carries their
     * hardware-signed seal. An invalid signature is a HARD error — callers must
     * surface it as key-change UI, never silently proceed (that is the exact MITM
     * window this protocol exists to close).
     */
    // Audit F2: short-TTL cache for READ-ONLY bundle fetches so chat/profile
    // opens do not burn the 200/hr bundle-fetch quota the Verify tap needs.
    private data class CachedBundle(val atMs: Long, val bundle: VerifiedBundle)
    private val readOnlyBundleCache = java.util.concurrent.ConcurrentHashMap<String, CachedBundle>()

    suspend fun fetchAndVerifyBundle(peerId: String, consumeOpk: Boolean = true): Result<VerifiedBundle> {
        if (!consumeOpk) {
            val cached = readOnlyBundleCache[peerId]
            if (cached != null && System.currentTimeMillis() - cached.atMs < READ_ONLY_BUNDLE_TTL_MS) {
                return Result.success(cached.bundle)
            }
        }
        return runCatching {
            val verified = fetchBundle(peerId, consumeOpk = consumeOpk).verified()
            if (!consumeOpk) {
                readOnlyBundleCache[peerId] = CachedBundle(System.currentTimeMillis(), verified)
            }
            verified
        }.onFailure { cause ->
            ProtocolDiagnostics.increment("x3dh.bundleVerifyFail")
            val msg = cause.message.orEmpty()
            val reason = when {
                msg.contains("signature", ignoreCase = true) -> "sig"
                msg.contains("identity binding", ignoreCase = true) ||
                    msg.contains("prekey bundle", ignoreCase = true) -> "absent"
                msg.contains("429") || msg.contains("rate", ignoreCase = true) -> "quota"
                msg.contains("428") || msg.contains("Unofficial", ignoreCase = true) -> "attest"
                else -> "transport"
            }
            ProtocolDiagnostics.increment("x3dh.bundleFail.$reason")
        }
    }

    /**
     * Reason-classified read-only bundle fetch (audit F1): distinguishes
     * deterministically-absent bundles (ECDH-only re-pin is acceptable on
     * manual review) from SPK-signature failures (hard fail) and transport
     * failures (retryable — never pin on these).
     */
    sealed interface BundleFetchOutcome {
        data class Verified(val bundle: VerifiedBundle) : BundleFetchOutcome
        data object Absent : BundleFetchOutcome
        data object SigFail : BundleFetchOutcome
        data object Transport : BundleFetchOutcome
    }

    suspend fun fetchBundleOutcome(peerId: String): BundleFetchOutcome {
        readOnlyBundleCache[peerId]?.takeIf {
            System.currentTimeMillis() - it.atMs < READ_ONLY_BUNDLE_TTL_MS
        }?.let { return BundleFetchOutcome.Verified(it.bundle) }
        val raw = try {
            fetchBundle(peerId, consumeOpk = false)
        } catch (e: Throwable) {
            // Audit F1: edge 404 ("No prekey bundle published") is a
            // DETERMINISTICALLY ABSENT bundle, not a transport failure —
            // misclassifying it made Verify retry-then-fail forever for
            // bundle-less peers (43/112 accounts).
            val msg = e.message.orEmpty()
            if (msg.contains("404") || msg.contains("prekey bundle", ignoreCase = true)) {
                ProtocolDiagnostics.increment("x3dh.bundleFail.absent")
                return BundleFetchOutcome.Absent
            }
            ProtocolDiagnostics.increment("x3dh.bundleFail.transport")
            return BundleFetchOutcome.Transport
        }
        return try {
            val verified = raw.verified()
            readOnlyBundleCache[peerId] = CachedBundle(System.currentTimeMillis(), verified)
            BundleFetchOutcome.Verified(verified)
        } catch (e: Throwable) {
            val msg = e.message.orEmpty()
            when {
                msg.contains("signature", ignoreCase = true) -> {
                    ProtocolDiagnostics.increment("x3dh.bundleFail.sig")
                    BundleFetchOutcome.SigFail
                }
                msg.contains("identity binding", ignoreCase = true) ||
                    msg.contains("prekey bundle", ignoreCase = true) -> {
                    ProtocolDiagnostics.increment("x3dh.bundleFail.absent")
                    BundleFetchOutcome.Absent
                }
                else -> {
                    ProtocolDiagnostics.increment("x3dh.bundleFail.transport")
                    BundleFetchOutcome.Transport
                }
            }
        }
    }

    /** Verified, X3DH-ready parts of a peer bundle. All fields are public material. */
    data class VerifiedBundle(
        val spkKid: String,
        val spkPubB64: String,
        val opkKid: String?,
        val opkPubB64: String?,
        val identityIkB64: String,
        /** Phase-2 groups: the peer's protocol signer (verifies group admin_sig). */
        val signerX509B64: String,
        /** Phase-2 (reinstall-proof groups): every signer the peer's account has
         *  ever published (archive trigger on identity_binding). Group events
         *  carry the signer cert ON the row and must belong to THIS set —
         *  current cert first. A reinstall keeps old certs here, so a new
         *  install still verifies the group's full history (the account, not
         *  the device, owns the log). Null bundle field ⇒ current only. */
        val extraSignerHistoryB64: List<String>? = null,
    ) {
        /** Current signer first, archived signers after; blank dropped, deduped. */
        val signerCertsB64: List<String> =
            (listOf(signerX509B64) + (extraSignerHistoryB64 ?: emptyList()))
                .filter { it.isNotBlank() }
                .distinct()
    }

    @Serializable
    internal data class BundleDto(
        @SerialName("identity_binding") val identity_binding: BindingDto? = null,
        // Null in a SIGNERS-ONLY response: the account was deleted (prekeys
        // purged) but its public signer archive survives so surviving groups
        // can still verify events it authored.
        @SerialName("spk") val spk: SpkDto? = null,
        @SerialName("opk") val opk: OpkDto? = null,
        // ROTv2 rotation-cert transport: the peer's published
        // certificate + counter (null until their first signer
        // rotation). Carried for callers that need to chain a
        // fresh bundle signer to a pinned one.
        @SerialName("rotation_cert") val rotation_cert: String? = null,
        @SerialName("rotation_counter") val rotation_counter: Long? = null,
        // ROTv2 binds (prev,new,counter,ts); pre-fix rows have null ts and
        // read as "no cert" fail-closed.
        @SerialName("rotation_ts") val rotation_ts: Long? = null,
        // 20261019 account signer history (reinstall-proof group events):
        // every signer the ACCOUNT ever published — see VerifiedBundle.
        @SerialName("signer_history") val signer_history: List<String>? = null,
    )

    @Serializable
    internal data class BindingDto(val ik: String, val signer: String)

    @Serializable
    internal data class SpkDto(
        val kid: String,
        @SerialName("public_key") val public_key: String,
        val signature: String? = null,
    )

    @Serializable
    internal data class OpkDto(val kid: String, @SerialName("public_key") val public_key: String)

    /** P2: transport moved to [EdgeFunctionClient]; behavior (URL, headers, error
     *  strings, timeouts) preserved verbatim. Suspend now — both callers were already
     *  suspend-context. The old @Synchronized serialization is preserved via a mutex
     *  (@Synchronized is not applicable to suspend functions) — PER PEER now: the
     *  original GLOBAL lock queued every peer behind one gate, so a group sync's
     *  N peer-cert fetches ran strictly sequentially (each up to 25s) and every
     *  group open/send felt like a slow roundtrip. The lock's only real job —
     *  keeping same-peer fetches coherent — is preserved, one lock per peer. */
    private val fetchMutexes = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.sync.Mutex>()

    internal suspend fun fetchBundle(peerId: String, consumeOpk: Boolean = true): BundleDto = fetchMutexes
        .getOrPut(peerId) { kotlinx.coroutines.sync.Mutex() }
        .withLock {
            val response = edgeFunctions.execute(
                EdgeFunctionClient.Request(
                    function = "whisper-bundle-fetch",
                    jsonBody = """{"account":"$peerId","consume_opk":$consumeOpk}""",
                    // USER (signed-in) JWT: the edge verifies caller identity
                    // for quotas + OPK consumption (audit M5). Old edges
                    // accepted any bearer, so this is upgrade-safe.
                    authMode = EdgeFunctionClient.AuthMode.USER,
                    connectTimeoutMs = 10_000,
                    readTimeoutMs = 15_000,
                ),
            )
            if (!response.is2xx) {
                error("Bundle fetch failed (${response.code}): ${response.body.take(160)}")
            }
            json.decodeFromString(BundleDto.serializer(), response.body)
        }
    // [fetchBundle] throws TRANSPORT-flavored failures only (offline edge, HTTP,
    // decode). Binding/signature alarms live exclusively in [BundleDto.verified]
    // — that split is load-bearing for [verifiedSignerCerts] below.

    // ------------------------------------------------------------------ signer cache

    /**
     * Verified peer signer sets, used ONLY for group-event signature checks —
     * never for X3DH initiation (an initiation consumes the bundle's OPK, so
     * it must always fetch fresh). The published signer set only ever GROWS
     * (archived certs stay valid, §15.4), so a cached set never invalidates a
     * previously-verified cert; its only blind spot is a NEW cert (rotation)
     * signed after the cache pin — the group verify path answers a miss by
     * calling [invalidateSignerCache] and refetching once.
     */
    private data class SignerCacheEntry(val fetchedAtMs: Long, val certs: List<String>)

    private val signerCache = java.util.concurrent.ConcurrentHashMap<String, SignerCacheEntry>()

    /**
     * Peer signer certs for verification, with a short TTL so a warm group
     * open costs zero roundtrips. Failure classification is STRUCTURAL:
     * transport failures throw inside [fetchBundle] and MAY serve the stale
     * but previously-verified pin (offline reads keep working); binding or
     * signature alarms throw inside [BundleDto.verified] and NEVER serve old
     * material — key-change semantics stay hard.
     */
    suspend fun verifiedSignerCerts(peerId: String): List<String>? {
        val now = System.currentTimeMillis()
        signerCache[peerId]?.takeIf { now - it.fetchedAtMs < SIGNER_CACHE_TTL_MS }?.let { return it.certs }
        val raw = try {
            fetchBundle(peerId, consumeOpk = false)
        } catch (_: Throwable) {
            // Transport — the pin was verified against the trusted edge before.
            return signerCache[peerId]?.certs
        }
        // C1 pin filter (§4): intersect the returned signer set with the
        // pinned set once pinned — server-added certs (fabricated admin
        // events under a fresh signer) are dropped. No pin → TOFU snapshot
        // pins the returned set. Deleted-account signers-only bundles are
        // filtered the same way (their archive certs were pinned while the
        // account lived; a first-seen departed member TOFU-pins here).
        suspend fun pinFiltered(current: String?, all: List<String>): List<String> {
            val pinnedCurrent = keyTrustStore.pinnedSigner(peerId)
            val pinnedHistory = keyTrustStore.pinnedSignerHistory(peerId)
            val filtered = WireProtocol.filterPinnedSignerCerts(
                pinnedHistory, pinnedCurrent, current, all,
            )
            if (pinnedCurrent == null && pinnedHistory.isEmpty()) {
                if (current != null || all.isNotEmpty()) {
                    keyTrustStore.pinPeerIdentity(
                        userId = peerId,
                        signer = current,
                        signerHistory = all,
                    )
                }
            } else if (current != null && current != pinnedCurrent && current !in pinnedHistory) {
                ProtocolDiagnostics.increment("signer.pinMismatch")
            }
            return filtered
        }
        // Signers-only bundle (deleted account): there is no SPK to verify, but
        // the service-role archive is exactly the material group verification
        // needs. Without this branch the fetch would fail on the missing SPK
        // and any fresh peer would truncate the departed member's events.
        if (raw.spk == null) {
            val certs = pinFiltered(
                raw.identity_binding?.signer,
                (listOfNotNull(raw.identity_binding?.signer) + (raw.signer_history ?: emptyList()))
                    .filter { it.isNotBlank() }
                    .distinct(),
            )
            if (certs.isEmpty()) return null
            signerCache[peerId] = SignerCacheEntry(System.currentTimeMillis(), certs)
            return certs
        }
        val verified = runCatching { raw.verified() }.getOrNull() ?: return null
        val certs = pinFiltered(verified.signerX509B64, verified.signerCertsB64)
        if (certs.isEmpty()) return null
        signerCache[peerId] = SignerCacheEntry(System.currentTimeMillis(), certs)
        return certs
    }

    /** Drops the cached signer set for [peerId] (rotation suspect) — next read refetches. */
    fun invalidateSignerCache(peerId: String) {
        signerCache.remove(peerId)
    }

    // ------------------------------------------------------------------ internals

    /** Signal-spec framing: 0xFF pad ‖ concat(DHs) → HKDF-SHA256(32). */
    private fun kdf(vararg dh: ByteArray?): ByteArray {
        require(dh.isNotEmpty()) { "no DH inputs" }
        // A null DH result means a low-order/invalid peer public key was
        // rejected by SessionCrypto. Only the trailing slot may be null
        // (absent OPK); a null anywhere else is a crafted bundle/header
        // and must hard-fail — silently dropping a DH factor would derive
        // a divergent, weakened session key.
        val slots = dh.toList()
        require(slots.dropLast(1).none { it == null }) { "null DH result (low-order peer key)" }
        val parts = slots.filterNotNull()
        require(parts.isNotEmpty()) { "no DH inputs" }
        val ikm = ByteArray(32) { 0xFF.toByte() } + parts.reduce { acc, b -> acc + b }
        return SessionCrypto.hkdfSha256(ikm, ByteArray(32), "WhisperX3DH-v1".toByteArray(), 32)
    }

    private fun sessionIdFrom(sk: ByteArray): String =
        "s" + SessionCrypto.sha256(sk).joinToString("") { "%02x".format(it) }.take(12)

    private fun storeSession(peerId: String, sessionId: String, sk: ByteArray) {
        val wrapped = crypto.wrapWithKeystoreAes(sk) ?: error("Could not protect session key")
        sessions[peerId] = Stored(sessionId, wrapped, System.currentTimeMillis())
    }

    private companion object {
        const val TAG = "WhisperX3DH"
        const val SIGNER_CACHE_TTL_MS = 10 * 60_000L
        const val READ_ONLY_BUNDLE_TTL_MS = 60_000L
    }
}
