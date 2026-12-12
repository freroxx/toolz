/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.whisper

import android.content.Context
import android.util.Log
import com.frerox.toolz.crypto.SessionCrypto
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PHASE 2 (docs/WHISPER_ROADMAP.md §2.2/§2.3): publishes and maintains this
 * device's signed prekey bundle.
 *
 * Trust chain: a hardware-bound P-256 key (WhisperCrypto.signProtocol) signs each
 * Signed PreKey. A malicious server can hide or withhold bundles, but every bundle
 * it *serves* must carry a valid signature over (kind|kid|pub) — substituting keys
 * becomes cryptographically detectable instead of merely suspicious.
 *
 * One-time prekeys are consumed server-side on fetch; [ensurePublished] tops the
 * OPK pool back up whenever it runs low.
 */
@Singleton
class WhisperPrekeyManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val supabase: SupabaseClient,
    private val crypto: WhisperCrypto,
) {
    @Serializable
    private data class OwnBindingRow(
        @SerialName("identity_binding") val identityBinding: JsonObject? = null,
    )

    @Serializable
    private data class PrekeyRow(
        @SerialName("account") val account: String,
        @SerialName("kid") val kid: String,
        @SerialName("kind") val kind: String,
        @SerialName("public_key") val publicKey: String,
        @SerialName("signature") val signature: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val publishMutex = Mutex()

    /** Local record of unpublished/consumed state so we top up idempotently. */
    private var lastPublishedAtMs: Long = 0L

    /** FIX-5: outcome of last ensurePublished attempt, for heartbeat retry. */
    @Volatile var lastPublishOk: Boolean? = null
        private set
    @Volatile var lastPublishAttemptAtMs: Long = 0L
        private set

    /**
     * The X509 of the protocol signer last SUCCESSFULLY published to
     * identity_binding — the prefs write happens only after the profiles
     * UPDATE returns (§ ensurePublished). Null when no binding publish has
     * completed on this install yet.
     *
     * Group-event publishers must refuse to sign until this matches the
     * local signer: an event row would otherwise carry an UNPUBLISHED cert
     * that every verifier (the author on resync included) fails closed —
     * a self-inflicted log poison the local signature self-check cannot see.
     */
    fun publishedSignerCert(): String? = prefs.getString(KEY_PUBLISHED_SIGNER, null)

    /**
     * Account-deletion wipe: destroys the software X25519 identity seed, every
     * persisted SPK/OPK private half, the published-signer anchor and the
     * rotation counter. Without this a new account on the same install would
     * inherit the deleted identity's protocol state and could complete
     * handshakes addressed to the old account.
     */
    @Synchronized
    internal fun clear() {
        cachedIdentitySeed?.fill(0)
        cachedIdentitySeed = null
        cachedIdentityPublicB64 = null
        privateKeysWrapped.clear()
        currentSpkKid = null
        lastPublishedAtMs = 0L
        lastPublishOk = null
        lastPublishAttemptAtMs = 0L
        synchronized(opkLock) { opkOrder = emptyList() }
        prefs.edit().clear().apply()
    }

    // V6-R3 FIX (field report "must rotate keys on both devices after restart"):
    // this map used to be RAM-ONLY — every process death lost every SPK/OPK private
    // half, so peers holding an earlier bundle could never complete handshakes (and a
    // missing OPK silently downgraded the responder to 3-DH, deriving a DIFFERENT
    // session key than the initiator's 4-DH: permanent lock, zero errors). Private
    // halves are now Keystore-wrapped AND persisted here, restored on demand.
    private val privateKeysWrapped = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Insertion order of persisted OPK kids so the local pool stays bounded. */
    @Volatile private var opkOrder: List<String> = emptyList()

    /**
     * Locks every opkOrder read-modify-write. It must be a STABLE object:
     * `synchronized(opkOrder)` locked whichever list instance happened to be
     * current, and the assignment inside the block swaps that instance, so two
     * concurrent generators could enter the critical section together and lose
     * an eviction (or persist an order that no longer matches the prefs).
     */
    private val opkLock = Any()

    private fun persistPrivate(kid: String, kind: String, wrapped: String) {
        privateKeysWrapped[kid] = wrapped
        prefs.edit().putString(KEY_PRIV_PREFIX + kid, wrapped).apply()
        if (kind == "OPK") {
            synchronized(opkLock) {
                opkOrder = opkOrder + kid
                while (opkOrder.size > OPK_PERSIST_CAP) {
                    val oldest = opkOrder.first()
                    opkOrder = opkOrder.drop(1)
                    prefs.edit().remove(KEY_PRIV_PREFIX + oldest).apply()
                    privateKeysWrapped.remove(oldest)
                }
                prefs.edit().putString(KEY_OPK_ORDER, opkOrder.joinToString(",")).apply()
            }
        }
    }

    /**
     * PHASE 3 bridge: the private half for a prekey this device published. Returns
     * null for unknown/consumed kids — callers treat that as "cannot complete".
     * L1 memory map first, persisted wrapped value second (survives process death).
     */
    fun privateKeyForKid(kid: String): ByteArray? {
        privateKeysWrapped[kid]?.let { return crypto.unwrapWithKeystoreAes(it) }
        val stored = prefs.getString(KEY_PRIV_PREFIX + kid, null) ?: return null
        privateKeysWrapped[kid] = stored // promote to L1
        return crypto.unwrapWithKeystoreAes(stored)
    }

    /** Current Signed PreKey kid, if one was published (persisted across restarts). */
    var currentSpkKid: String? = null
        private set

    /**
     * Called at app start (auth-gated). Idempotent:
     *  1. ensure identity binding row exists (software X25519 Ik + P-256 signer pub),
     *  2. ensure a valid SPK exists (rotate weekly),
     *  3. top OPK pool up to [OPK_TARGET].
     */
    suspend fun ensurePublished(currentUserId: String): Result<Unit> = publishMutex.withLock {
        runCatching {
            if (currentUserId.isBlank()) return@runCatching Unit

        // V6-R3: restore publication state from disk so a restart neither republishes
        // a redundant SPK nor forgets how fresh the current one is.
        if (currentSpkKid == null) {
            currentSpkKid = prefs.getString(KEY_CURRENT_SPK, null)
            lastPublishedAtMs = prefs.getLong(KEY_SPK_PUBLISHED_AT, 0L)
            synchronized(opkLock) {
                opkOrder = prefs.getString(KEY_OPK_ORDER, null)
                    ?.split(',')?.filter { it.isNotBlank() }.orEmpty()
            }
        }

        // -- 1. Identity binding + rotation certificate -------------------
        val ikPriv = getOrCreateIdentitySeed()
        val ikPub = SessionCrypto.publicFromPrivate(ikPriv)
        val ownIkB64 = android.util.Base64.encodeToString(ikPub, android.util.Base64.NO_WRAP)
        val signerX509 = crypto.protocolSigningPublicKeyBase64()
            ?: error("Protocol signing key unavailable")

        // Audit F1 (Frankenstein self-detect): read own server binding +
        // newest SPK BEFORE overwriting anything. A binding signed by a
        // previous install (signer/ik mismatch) or an SPK whose signature
        // does not verify under the CURRENT signer (aborted mid-migration
        // on a previous sign-in) forces SPK rotation in this same run —
        // previously due-ness was only the global 7d clock / zero-SPK count,
        // leaving the account sig-invalid until then.
        fun authStillCurrent() =
            supabase.auth.currentUserOrNull()?.id == currentUserId
        if (!authStillCurrent()) error("account switched during publish")
        val ownBinding = runCatching {
            supabase.postgrest.from("profiles").select {
                filter { eq("id", currentUserId) }
            }.decodeSingleOrNull<OwnBindingRow>()
        }.getOrNull()?.identityBinding
        val ownSigner = ownBinding?.get("signer")
            ?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
        val ownIk = ownBinding?.get("ik")
            ?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
        val newestOwnSpk = runCatching {
            supabase.postgrest.from("whisper_prekeys").select {
                filter { eq("account", currentUserId); eq("kind", "SPK") }
                order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                limit(1)
            }.decodeList<PrekeyRow>().firstOrNull()
        }.getOrNull()
        val migrationNeeded = ownBinding == null || ownSigner != signerX509 ||
            ownIk != ownIkB64 || newestOwnSpk == null ||
            newestOwnSpk.signature.isNullOrBlank() ||
            !verifyBundleSignature(
                newestOwnSpk.publicKey, newestOwnSpk.kid,
                newestOwnSpk.signature ?: "", signerX509,
            )
        if (migrationNeeded) {
            ProtocolDiagnostics.increment("prekeys.migrationDetected")
            ProtocolDiagnostics.log("prekeys: own bundle inconsistent — forcing SPK rotation")
        }

        // Signer-cert minting DELETED (audit H2, Dec 2026): the old block
        // claimed "old-signer-signs-new" but signed with the single live
        // (new) signer alias over signer pubs — unverifiable by construction,
        // and post-hoc old-signing is impossible once the old key is gone.
        // rotation_cert/rotation_counter/rotation_ts on the profile row now
        // mean exactly one thing: the ECDH ROTv2 cert minted by
        // WhisperRepository.rotateEcdhKey. An accidental signer change
        // (keystore loss) surfaces as a C1 pin REJECT → manual accept.
        if (!authStillCurrent()) error("account switched during publish")
        val binding = buildJsonObject {
            put("ik", ownIkB64)
            put("signer", signerX509)
            put("v", 1)
        }
        supabase.postgrest.from("profiles").update(
            buildJsonObject {
                put("identity_binding", binding)
            },
        ) { filter { eq("id", currentUserId) } }
        // Published-signer record deferred until after the SPK step below
        // (audit F1): writing it here made a half-migrated publish look
        // complete to the groups publish-gate.

        // -- 2. Signed prekey (weekly rotation) ----------------------------------
        pruneOrphanedServerPrekeys(currentUserId, "SPK")
        val spkDue = migrationNeeded ||
            System.currentTimeMillis() - lastPublishedAtMs > SPK_ROTATE_MS ||
            countKind(currentUserId, "SPK") == 0
        if (!authStillCurrent()) error("account switched during publish")
        if (spkDue) {
            val spkPriv = SessionCrypto.generatePrivateKey()
            val spkPub = SessionCrypto.publicFromPrivate(spkPriv)
            val kid = kidOf(spkPub)
            val spkPubB64 = android.util.Base64.encodeToString(spkPub, android.util.Base64.NO_WRAP)
            // P1: payload built through the shared helper so signer and verifiers can
            // never drift apart.
            val signPayload = WhisperCrypto.spkSignedPayload(kid, spkPubB64)
            val signature = crypto.signProtocol(signPayload)
                ?: error("Prekey signing failed — refusing to publish unsigned bundle")
            persistPrivate(kid, "SPK", crypto.wrapWithKeystoreAes(spkPriv)
                ?: error("Could not protect SPK private half"))
            // kid = hash(publicKey), so a conflict means this exact key is
            // already published: ignore it (prekeys are immutable — rotation
            // is a new kid) instead of taking the DO UPDATE path.
            supabase.postgrest.from("whisper_prekeys").upsert(
                PrekeyRow(
                    account = currentUserId, kid = kid, kind = "SPK",
                    publicKey = spkPubB64,
                    signature = signature,
                ),
            ) { ignoreDuplicates = true }
            currentSpkKid = kid
            lastPublishedAtMs = System.currentTimeMillis()
            prefs.edit()
                .putString(KEY_CURRENT_SPK, kid)
                .putLong(KEY_SPK_PUBLISHED_AT, lastPublishedAtMs)
                .apply()
            ProtocolDiagnostics.log("prekeys: SPK published ($kid)")
        }

        // Published-signer record (groups publish-gate depends on it): only
        // now that binding+SPK are coherent on the server.
        prefs.edit()
            .putString(KEY_PUBLISHED_SIGNER, signerX509)
            .apply()

        // -- 3. One-time prekey pool ---------------------------------------------
        // Remove any server OPKs whose private half is no longer held on this
        // device (e.g. after reinstall, data clear, or Keystore heal) so peers
        // never fetch a dead OPK that fails respondToHeader.
        pruneOrphanedServerPrekeys(currentUserId, "OPK")
        val currentOpks = countKind(currentUserId, "OPK")
        if (currentOpks < OPK_TARGET) {
            repeat(OPK_TARGET - currentOpks) {
                val priv = SessionCrypto.generatePrivateKey()
                val pub = SessionCrypto.publicFromPrivate(priv)
                val kid = kidOf(pub)
                persistPrivate(kid, "OPK", crypto.wrapWithKeystoreAes(priv)
                    ?: error("Could not protect OPK private half"))
                supabase.postgrest.from("whisper_prekeys").insert(
                    PrekeyRow(
                        account = currentUserId, kid = kid, kind = "OPK",
                        publicKey = android.util.Base64.encodeToString(pub, android.util.Base64.NO_WRAP),
                    ),
                )
            }
            ProtocolDiagnostics.log("prekeys: topped OPK pool to $OPK_TARGET")
        }
        lastPublishOk = true
        lastPublishAttemptAtMs = System.currentTimeMillis()
        Unit
    }.onFailure {
        lastPublishOk = false
        lastPublishAttemptAtMs = System.currentTimeMillis()
        Log.e("WhisperPrekeys", "ensurePublished failed" + ": ${it.javaClass.simpleName}")
        ProtocolDiagnostics.increment("prekeys.publishFail")
    }
    }

    /**
     * PHASE 2 §2.4 verification half: validate that a fetched bundle's SPK is signed
     * by the peer's published P-256 signer. Returns true only on a valid chain.
     * P1: delegates payload construction to the shared helper (kept local because
     * injecting WhisperSessionFactory here would create a construction cycle —
     * the factory already depends on this manager for responder bootstrapping).
     */
    fun verifyBundleSignature(
        spkPublicKeyB64: String,
        spkKid: String,
        signatureB64: String,
        signerPublicX509Base64: String,
    ): Boolean = crypto.verifyProtocol(
        payload = WhisperCrypto.spkSignedPayload(spkKid, spkPublicKeyB64),
        signatureBase64 = signatureB64,
        signerPublicX509Base64 = signerPublicX509Base64,
    )

    /**
     * ROTv2 transport half: reads the rotation certificate (and its
     * monotonic counter) a peer published to their profile row,
     * keyed by their current public key. Used by
     * [com.frerox.toolz.data.whisper.WhisperRepository] to look up
     * whether a candidate key chains to the pinned one.
     *
     * Fail-closed: null unless the row publishes a non-blank cert
     * AND a positive counter AND a positive ts (see
     * [WireProtocol.rotationCertRecordOf]) — a malformed, missing, or
     * pre-fix record is "no cert", never a trusted rotation. Transport
     * errors also read as null (callers then fail closed on the key
     * change itself).
     */
    suspend fun fetchRotationStateForPublicKey(
        candidatePubB64: String,
    ): WireProtocol.RotationCertRecord? = runCatching {
        if (candidatePubB64.isBlank()) return@runCatching null
        val rows = supabase.postgrest.from("profiles")
            .select { filter { eq("public_key", candidatePubB64) } }
            .decodeList<RotationRow>()
        val row = rows.firstOrNull() ?: return@runCatching null
        WireProtocol.rotationCertRecordOf(row.rotation_cert, row.rotation_counter, row.rotation_ts)
    }.getOrNull()

    @Serializable
    private data class RotationRow(
        @SerialName("rotation_cert") val rotation_cert: String? = null,
        @SerialName("rotation_counter") val rotation_counter: Long? = null,
        @SerialName("rotation_ts") val rotation_ts: Long? = null,
    )

    /** Last ECDH rotation counter this device published (0 = none yet). */
    fun ecdhRotationCounter(): Long =
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_ECDH_ROTATION_COUNTER, 0L)

    /** Durably records a published ECDH rotation counter (IO commit). */
    suspend fun rememberEcdhRotationCounter(counter: Long) {
        withContext(Dispatchers.IO) {
            appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putLong(KEY_ECDH_ROTATION_COUNTER, counter).commit()
        }
    }

    // ------------------------------------------------------------------ internals

    private suspend fun pruneOrphanedServerPrekeys(userId: String, kind: String) {
        runCatching {
            val rows = supabase.postgrest.from("whisper_prekeys").select {
                filter { eq("account", userId); eq("kind", kind) }
            }.decodeList<CountRow>()
            val orphaned = rows.map { it.kid }.filter { privateKeyForKid(it) == null }
            for (kid in orphaned) {
                runCatching {
                    supabase.postgrest.from("whisper_prekeys").delete {
                        filter { eq("account", userId); eq("kid", kid); eq("kind", kind) }
                    }
                }
            }
            if (orphaned.isNotEmpty()) {
                ProtocolDiagnostics.log("prekeys: pruned ${orphaned.size} orphaned $kind(s) from server")
            }
        }
    }

    private suspend fun countKind(userId: String, kind: String): Int =
        runCatching {
            supabase.postgrest.from("whisper_prekeys").select {
                filter { eq("account", userId); eq("kind", kind) }
            }.decodeList<CountRow>().size
        }.getOrDefault(0)

    @Serializable
    private data class CountRow(@SerialName("kid") val kid: String)

    private fun kidOf(publicKey: ByteArray): String =
        WhisperEnvelope.keyId(android.util.Base64.encodeToString(publicKey, android.util.Base64.NO_WRAP))

    /**
     * Software X25519 identity seed, encrypted at rest under the Keystore AES-GCM
     * key (same pattern as KeystoreSessionManager). Generated once per install.
     */
    @Volatile
    private var cachedIdentitySeed: ByteArray? = null

    /**
     * Fail-closed (audit M3): a stored seed that cannot unwrap is NEVER
     * silently regenerated — a fresh identity would be accepted by peers
     * unconditionally (pre-C1) and corrupt sibling SPK/OPK state. The stored
     * value is preserved for retry/forensics; recovery is explicit only
     * (account deletion wipes prefs via [clear]; same-account recovery =
     * reinstall, peers then see CHANGED and use manual accept).
     * Fresh installs must persist the wrapped seed successfully or throw —
     * a memory-only seed would churn identity every process death.
     */
    @Synchronized
    private fun getOrCreateIdentitySeed(): ByteArray {
        cachedIdentitySeed?.let { return it }
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_IK_SEED, null)
        if (existing != null) {
            val unwrapped = crypto.unwrapWithKeystoreAes(existing)
            if (unwrapped != null) {
                return unwrapped.also { cachedIdentitySeed = it }
            }
            Log.w("WhisperPrekey", "Identity seed unwrapping failed — refusing to regenerate (fail-closed)")
            ProtocolDiagnostics.increment("identity.seedUnwrapFailed")
            throw IllegalStateException("identity seed unwrap failed")
        }
        val seed = SessionCrypto.generatePrivateKey()
        val wrapped = crypto.wrapWithKeystoreAes(seed)
        val committed = wrapped != null &&
            prefs.edit().putString(KEY_IK_SEED, wrapped).commit()
        if (!committed) {
            seed.fill(0)
            Log.e("WhisperPrekey", "Could not persist identity seed wrapped — refusing memory-only identity")
            ProtocolDiagnostics.increment("identity.seedWrapFailed")
            throw IllegalStateException("identity seed persist failed")
        }
        return seed.also { cachedIdentitySeed = it }
    }

    /** Own X25519 identity public key (b64), or null when the seed is unusable. */
    @Synchronized
    fun ownIdentityPublicKeyB64(): String? = runCatching {
        cachedIdentityPublicB64 ?: SessionCrypto.publicFromPrivate(identityPrivateKey())
            .let { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) }
            .also { cachedIdentityPublicB64 = it }
    }.getOrNull()

    /** PHASE 2 §2.4: this device's software X25519 identity private (for DH1). */
    @Synchronized
    fun identityPrivateKey(): ByteArray = getOrCreateIdentitySeed()

    @Volatile
    private var cachedIdentityPublicB64: String? = null

    /**
     * True when [publicKeyB64] is THIS install's software X25519 identity public
     * key — i.e. the peer's X3DH identity is the same install as ours.
     *
     * This is deliberately NOT [WhisperCrypto.isCurrentPublicKey]: that helper
     * compares the hardware-bound P-256 envelope key, a different key entirely.
     * Using it here made every same-install handshake look like a peer reinstall,
     * so two accounts on one device never recognised each other (October 2026
     * account-switch defect).
     */
    @Synchronized
    fun isOwnIdentityPublicKey(publicKeyB64: String?): Boolean {
        if (publicKeyB64.isNullOrBlank()) return false
        // Broken seed = "not own" (never throws on the render path); the
        // responder then fails closed inside respondToHeader.
        val mine = ownIdentityPublicKeyB64() ?: return false
        return mine == publicKeyB64
    }

    companion object {
        private const val PREFS = "whisper_protocol_state"
        private const val KEY_IK_SEED = "identity_seed_wrapped"
        private const val SPK_ROTATE_MS = 7L * 24 * 60 * 60 * 1000
        private const val OPK_TARGET = 50

        // V6-R3 persistence keys (private halves stored keystore-wrapped, never plain).
        private const val KEY_PRIV_PREFIX = "priv:"
        private const val KEY_CURRENT_SPK = "current_spk_kid"
        private const val KEY_SPK_PUBLISHED_AT = "spk_published_at_ms"
        private const val KEY_OPK_ORDER = "opk_order"
        private const val OPK_PERSIST_CAP = 120

        // ROTv2 rotation-cert transport: the signer X509 recorded at the
        // last publish and the monotonic counter of the last published
        // rotation cert (0 = no rotation published yet).
        private const val KEY_PUBLISHED_SIGNER = "published_signer_x509"
        private const val KEY_ROTATION_COUNTER = "rotation_counter"
        // ECDH rotation sequence (separate from the retired signer-cert
        // counter): one monotonic sequence per publisher, mirrored peer-side
        // in rotation_counter_<peerId> anti-replay state.
        private const val KEY_ECDH_ROTATION_COUNTER = "ecdh_rotation_counter"
    }

    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }
}
