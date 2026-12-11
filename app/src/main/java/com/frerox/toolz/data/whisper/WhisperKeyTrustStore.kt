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

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remembers which public key each conversation partner last used, plus which
 * keys the user has explicitly verified in person. Lets Whisper detect a
 * changed key (possible MITM) and surface it without blocking messaging.
 *
 * All writes are suspend + fsync'd commit on IO: key-trust data is security-
 * critical, so it must be durable before the caller proceeds — but it must
 * never block the main thread (the old runBlocking-on-Main workaround caused jank).
 *
 * V3-FIX (H-11): TOFU anchors + verified flags moved from the plaintext
 * whisper_key_trust.xml to EncryptedSharedPreferences (new file
 * whisper_key_trust_enc.xml, Keystore-backed MasterKey alias "whisper_kt_master")
 * so they are no longer readable at rest. A one-time idempotent migration copies
 * any legacy plaintext entries into the encrypted store, then clears + deletes
 * the old file.
 */
@Singleton
class WhisperKeyTrustStore @Inject constructor(
    @ApplicationContext private val appContext: Context,
) {
    // Lazy (thread-safe) init so Keystore/ESP setup — and the one-time migration —
    // run exactly once, on first use, not during Hilt graph construction on Main.
    private val prefs: SharedPreferences by lazy { createEncryptedPrefs() }

    /** The last accepted public key for a user (base64), or null if never seen. */
    fun knownKey(userId: String): String? = prefs.getString("known_$userId", null)

    /** The public key the user explicitly verified for a user (base64), or null. */
    fun verifiedKey(userId: String): String? = prefs.getString("verified_$userId", null)

    /**
     * Phase-1A: true when this peer was QR-verified in person. Verified safety
     * numbers never auto-rotate — any key difference (even with a valid rotation
     * cert) stays CHANGED until the user manually re-verifies.
     *
     * Composite (audit C1): ECDH verified flag AND the currently pinned
     * X3DH IK + signer both match the values covered at verification time.
     * Legacy peers pinned before C1 have no verified_x3dh_* values, so they
     * read unverified until re-verification — deliberate soft-migrate.
     */
    fun isVerified(userId: String): Boolean {
        // Audit R3: verified ECDH must BE the current pin — accepting a rotated
        // key unverified must not leave the peer reading "verified".
        if (verifiedKey(userId) == null || verifiedKey(userId) != knownKey(userId)) return false
        val pinnedIk = pinnedIk(userId)
        if (pinnedIk != null && prefs.getString("verified_x3dh_ik_$userId", null) != pinnedIk) return false
        val pinnedSigner = pinnedSigner(userId)
        if (pinnedSigner != null && prefs.getString("verified_x3dh_signer_$userId", null) != pinnedSigner) return false
        // No IK/signer pin yet: ECDH verification predates C1; not composite.
        return pinnedIk != null && pinnedSigner != null
    }

    // ── C1: X3DH identity pinning ──────────────────────────────────────────
    // The ECDH pin above only ever covered the P-256 envelope identity.
    // The ratchet identity actually negotiating sessions (X25519 IK) and
    // the group signer cert are pinned here per peer, TOFU on first use.
    // Any pinned component differing on a later handshake = REJECT (see
    // WireProtocol.decidePeerPin); manual accept/verify re-pins.

    fun pinnedIk(userId: String): String? = prefs.getString("x3dh_ik_$userId", null)

    fun pinnedSigner(userId: String): String? = prefs.getString("x3dh_signer_$userId", null)

    /** Pinned signer-history set (newline-joined; single-key atomic replace). */
    fun pinnedSignerHistory(userId: String): Set<String> =
        prefs.getString("x3dh_signer_hist_$userId", null)
            ?.split("\n")?.filter { it.isNotBlank() }?.toSet().orEmpty()

    /** Offending IK fingerprint kid when a pin mismatch was recorded, else null. */
    fun pinBlocked(userId: String): String? = prefs.getString("x3dh_blocked_$userId", null)

    suspend fun markPinBlocked(userId: String, offendingKid: String) {
        withContext(Dispatchers.IO) {
            val ok = prefs.edit().putString("x3dh_blocked_$userId", offendingKid).commit()
            if (!ok) Log.w(TAG, "markPinBlocked commit failed")
        }
    }

    /**
     * One atomic commit pinning whichever components are supplied (null =
     * leave unchanged). Returns the commit result — callers making trust
     * decisions MUST NOT proceed as if pinned when this is false.
     *
     * [verified]=true records the supplied components as QR-covered.
     * [clearBlocked]=true (manual Accept/Verify only — never passive fills)
     * removes the pin-blocked marker. Unverified re-pins that CHANGE a
     * component drop its stale verified flag (audit R3). Signer history
     * UNIONS with the stored set (audit R5: a truncated fetch must never
     * shrink the pinned set). Always refreshes known_ts_.
     */
    suspend fun pinPeerIdentity(
        userId: String,
        ecdh: String? = null,
        ik: String? = null,
        signer: String? = null,
        signerHistory: Collection<String>? = null,
        ecdhRotationCounter: Long? = null,
        verified: Boolean = false,
        clearBlocked: Boolean = false,
        // Manual re-anchor (audit R8): drop stale IK/signer pins + their
        // verified flags in the same commit (bundle-less Accept path).
        clearIdentityPins: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        val editor = prefs.edit()
            .putLong("known_ts_$userId", System.currentTimeMillis())
        if (ecdh != null) {
            editor.putString("known_$userId", ecdh)
            if (verified) {
                editor.putString("verified_$userId", ecdh)
            } else if (verifiedKey(userId) != null && verifiedKey(userId) != ecdh) {
                editor.remove("verified_$userId")
                    .remove("verified_x3dh_ik_$userId")
                    .remove("verified_x3dh_signer_$userId")
            }
        }
        if (ik != null) {
            editor.putString("x3dh_ik_$userId", ik)
            if (verified) {
                editor.putString("verified_x3dh_ik_$userId", ik)
            } else if (prefs.getString("verified_x3dh_ik_$userId", null) != null &&
                prefs.getString("verified_x3dh_ik_$userId", null) != ik
            ) {
                editor.remove("verified_x3dh_ik_$userId")
            }
        }
        if (signer != null) {
            editor.putString("x3dh_signer_$userId", signer)
            if (verified) {
                editor.putString("verified_x3dh_signer_$userId", signer)
            } else if (prefs.getString("verified_x3dh_signer_$userId", null) != null &&
                prefs.getString("verified_x3dh_signer_$userId", null) != signer
            ) {
                editor.remove("verified_x3dh_signer_$userId")
            }
        }
        if (signerHistory != null) {
            val union = (pinnedSignerHistory(userId) + signerHistory)
                .filter { it.isNotBlank() }.distinct()
            editor.putString("x3dh_signer_hist_$userId", union.joinToString("\n"))
        }
        if (ecdhRotationCounter != null) {
            editor.putLong("rotation_counter_$userId", ecdhRotationCounter)
        }
        if (clearIdentityPins) {
            editor.remove("x3dh_ik_$userId").remove("x3dh_signer_$userId")
                .remove("x3dh_signer_hist_$userId")
                .remove("verified_x3dh_ik_$userId").remove("verified_x3dh_signer_$userId")
        }
        // Audit R3/F3: a verified=true pin that does not re-cover a component
        // must not leave its stale verified flag behind.
        if (verified && ik == null) editor.remove("verified_x3dh_ik_$userId")
        if (verified && signer == null) editor.remove("verified_x3dh_signer_$userId")
        if (verified || clearBlocked) editor.remove("x3dh_blocked_$userId")
        val ok = editor.commit()
        if (!ok) Log.w(TAG, "pinPeerIdentity commit failed")
        ok
    }

    /** Atomic ECDH rotation accept: known key + anti-replay counter together. */
    suspend fun rememberRotatedKey(userId: String, ecdh: String, counter: Long) {
        withContext(Dispatchers.IO) {
            val ok = prefs.edit()
                .putString("known_$userId", ecdh)
                .putLong("rotation_counter_$userId", counter)
                .putLong("known_ts_$userId", System.currentTimeMillis())
                .commit()
            if (!ok) Log.w(TAG, "rememberRotatedKey commit failed")
        }
    }

    /** Timestamp of when known key was last stored — for 7-day polished rotation. */
    fun knownKeyTimestamp(userId: String): Long = prefs.getLong("known_ts_$userId", 0L)

    // ── A-5: proven peer protocol version + establish failure persistence ──
    // Install-wide peer facts (like ECdh pins): a peer proved envelope-only
    // (proven=2) must not be re-probed for v3 on every process start, and the
    // residual-downgrade N-block must survive process death. Wiped by
    // clearAll() on account deletion; retained across sign-out by design.

    fun provenVersion(userId: String): Int? =
        prefs.getInt("proven_$userId", -1).takeIf { it >= 0 }

    fun provenTimestamp(userId: String): Long? =
        prefs.getLong("proven_ts_$userId", 0L).takeIf { it > 0L }

    suspend fun recordProvenVersion(userId: String, version: Int, atMs: Long) {
        withContext(Dispatchers.IO) {
            val ok = prefs.edit()
                .putInt("proven_$userId", version)
                .putLong("proven_ts_$userId", atMs)
                .commit()
            if (!ok) Log.w(TAG, "recordProvenVersion commit failed")
        }
    }

    fun establishFailCount(userId: String): Int = prefs.getInt("x3dh_fails_$userId", 0)

    suspend fun recordEstablishFailure(userId: String): Int {
        val next = establishFailCount(userId) + 1
        withContext(Dispatchers.IO) {
            val ok = prefs.edit()
                .putInt("x3dh_fails_$userId", next)
                .putLong("x3dh_fail_at_$userId", System.currentTimeMillis())
                .commit()
            if (!ok) Log.w(TAG, "recordEstablishFailure commit failed")
        }
        return next
    }

    /** When the persisted establish-failure streak last grew (null = none recorded). */
    fun establishLastFailureAt(userId: String): Long? =
        prefs.getLong("x3dh_fail_at_$userId", 0L).takeIf { it > 0L }

    suspend fun recordEstablishSuccess(userId: String) {
        withContext(Dispatchers.IO) {
            prefs.edit().remove("x3dh_fails_$userId").remove("x3dh_fail_at_$userId").commit()
        }
    }

    fun lastEstablishAttempt(userId: String): Long? =
        prefs.getLong("x3dh_attempt_$userId", 0L).takeIf { it > 0L }

    suspend fun recordEstablishAttempt(userId: String, atMs: Long) {
        withContext(Dispatchers.IO) {
            val ok = prefs.edit().putLong("x3dh_attempt_$userId", atMs).commit()
            if (!ok) Log.w(TAG, "recordEstablishAttempt commit failed")
        }
    }

    /**
     * ROTv2 anti-replay: last accepted rotation counter for a peer (0 = no
     * rotation accepted yet). A rotation cert is only valid when its counter is
     * strictly greater than this value (see
     * `WireProtocol.verifyRotationCert` ROTv2 overload); the repository persists
     * the new counter whenever a ROTv2 cert chains successfully.
     */
    fun rotationCounter(userId: String): Long = prefs.getLong("rotation_counter_$userId", 0L)

    /** Persists the accepted ROTv2 rotation counter. Durable, off-main. */
    suspend fun rememberRotationCounter(userId: String, counter: Long) {
        withContext(Dispatchers.IO) {
            val ok = prefs.edit()
                .putLong("rotation_counter_$userId", counter)
                .commit()
            if (!ok) Log.w(TAG, "rememberRotationCounter commit failed")
        }
    }

    /** Accept a key as "known" without marking it verified. Durable, off-main. */
    suspend fun rememberKey(userId: String, publicKey: String) {
        val now = System.currentTimeMillis()
        // V2-FIX (reviewwhisper.md): commit result checked, failure logged once — a
        // silently dropped trust record would re-trigger MITM warnings on next send.
        withContext(Dispatchers.IO) {
            val ok = prefs.edit()
                .putString("known_$userId", publicKey)
                .putLong("known_ts_$userId", now)
                .commit()
            if (!ok) Log.w(TAG, "rememberKey commit failed")
        }
    }

    /** Accept a key as known AND verified (fingerprint compared in person). Durable, off-main. */
    suspend fun markVerified(userId: String, publicKey: String) {
        val now = System.currentTimeMillis()
        // V2-FIX (reviewwhisper.md): commit result checked, failure logged once.
        withContext(Dispatchers.IO) {
            val ok = prefs.edit()
                .putString("known_$userId", publicKey)
                .putString("verified_$userId", publicKey)
                .putLong("known_ts_$userId", now)
                .commit()
            if (!ok) Log.w(TAG, "markVerified commit failed")
        }
    }

    /** Drop all trust records for a user (e.g. when blocking or unfriending). */
    suspend fun forgetUser(userId: String) {
        // known_ts_ is removed too — a stale timestamp could otherwise skew the
        // expected-rotation heuristic if the user is re-added later.
        // M-7 FIX (reviewwhisper.md): commit() is fsync'd — must never run on Main.
        // V2-FIX (reviewwhisper.md): commit result checked, failure logged once.
        withContext(Dispatchers.IO) {
            val ok = prefs.edit()
            .remove("known_$userId").remove("verified_$userId").remove("known_ts_$userId")
            .remove("rotation_counter_$userId")
            .remove("x3dh_ik_$userId").remove("x3dh_signer_$userId")
            .remove("x3dh_signer_hist_$userId").remove("x3dh_blocked_$userId")
            .remove("verified_x3dh_ik_$userId").remove("verified_x3dh_signer_$userId")
            .remove("proven_$userId").remove("proven_ts_$userId")
            .remove("x3dh_fails_$userId").remove("x3dh_fail_at_$userId").remove("x3dh_attempt_$userId")
            .commit()
            if (!ok) Log.w(TAG, "forgetUser commit failed")
        }
    }

    /** Wipe every trust record on this device (account deletion). */
    suspend fun clearAll() {
        // M-7 FIX: same as forgetUser — durable write off the calling thread.
        // V2-FIX (reviewwhisper.md): commit result checked, failure logged once.
        withContext(Dispatchers.IO) {
            val ok = prefs.edit().clear().commit()
            if (!ok) Log.w(TAG, "clearAll commit failed")
        }
    }

    /**
     * V3-FIX (H-11): creates the EncryptedSharedPreferences-backed store and performs
     * the one-time legacy plaintext migration. Idempotent — skipped whenever the old
     * file is missing or already empty (e.g. fresh install or migration completed on a
     * previous launch).
     *
     * Ordering guarantee: the copy into ESP is fsync'd via commit() BEFORE the legacy
     * file is cleared + deleted, so a crash in between can lose neither anchor set.
     * If the encrypted-side commit fails, the legacy file is deliberately kept intact
     * for a retry on next launch.
     */
    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(appContext, MASTER_KEY_ALIAS)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val encrypted = EncryptedSharedPreferences.create(
            appContext,
            PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        migrateLegacyPlaintextInto(encrypted)
        return encrypted
    }

    private fun migrateLegacyPlaintextInto(target: SharedPreferences) {
        val legacy = appContext.getSharedPreferences(LEGACY_PREFS_FILE, Context.MODE_PRIVATE)
        val entries = legacy.all
        if (entries.isEmpty()) return
        val editor = target.edit()
        for ((key, value) in entries) {
            when (value) {
                is String -> editor.putString(key, value)
                is Long -> editor.putLong(key, value)
                is Int -> editor.putInt(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        val ok = editor.commit()
        if (!ok) {
            Log.w(TAG, "key-trust ESP migration commit failed; legacy file kept for retry")
            return
        }
        // Clear first so the in-memory legacy prefs snapshot cannot rewrite the file
        // behind our back, then remove the plaintext file from disk entirely.
        legacy.edit().clear().commit()
        File(appContext.applicationInfo.dataDir, "shared_prefs/$LEGACY_PREFS_FILE.xml").delete()
        Log.i(TAG, "Migrated ${entries.size} key-trust entries into encrypted prefs")
    }

    private companion object {
        const val TAG = "WhisperKeyTrust"
        // V3-FIX (H-11): new encrypted store file + Keystore master key alias.
        const val PREFS_FILE = "whisper_key_trust_enc"
        const val MASTER_KEY_ALIAS = "whisper_kt_master"

        /** Legacy plaintext file migrated once into [PREFS_FILE]; deleted after the copy. */
        const val LEGACY_PREFS_FILE = "whisper_key_trust"
    }
}