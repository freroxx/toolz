/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.whisper

/**
 * P4a: PURE wire-protocol decision core, extracted verbatim from
 * [WhisperRepository] so the negotiation / handshake-gating / key-change rules are
 * unit-testable on the JVM without Android or network dependencies.
 *
 * CONTRACT: every function here is side-effect-free and total (no throwing, no I/O).
 * The repository owns the mutable maps and session lookups and feeds plain values
 * in; the decisions come back out. Behavior was moved, not changed — the original
 * expressions are quoted in each KDoc so a future reader can diff against git.
 */
object WireProtocol {

    // ───────────────────────── protocol versions ─────────────────────────

    /** Version we must address a peer with. Never above what this build can speak.
     *  (Repository original: negotiatedVersionFor) */
    fun negotiatedVersion(
        ourVersion: Int,
        ourMaxSpeakable: Int,
        recordedPeerFloor: Int?,
    ): Int = maxOf(ourVersion, recordedPeerFloor ?: 0).coerceAtMost(ourMaxSpeakable)

    /**
     * Per-peer floor merge = LOWEST version that peer has ever sent us (they proved
     * they can't parse below it). Non-positive values are ignored entirely.
     * (Repository original: recordPeerProtocolFloor + map.merge)
     * Retained for negotiatedVersion; the send gate uses proven-version below.
     */
    fun mergePeerFloor(currentFloor: Int?, incomingVersion: Int): Int {
        if (incomingVersion <= 0) return currentFloor ?: 0
        val cur = currentFloor ?: return incomingVersion
        return minOf(cur, incomingVersion)
    }

    /** How long a proven envelope-only (v2) peer suppresses v3 attempts. */
    const val PROVEN_V2_TTL_MS: Long = 7L * 24 * 60 * 60 * 1_000

    /**
     * Proven-version merge (audit A-5): the HIGHEST version the peer has
     * actually proved it can parse. Incoming 3 always wins; incoming 2 is
     * ignored once 3 is proven (an old envelope in history must never
     * demote a v3-capable peer — the FIX-1 deadlock). Returns
     * (version to store, timestamp to store).
     */
    fun mergeProven(current: Int?, currentAtMs: Long?, incoming: Int, nowMs: Long): Pair<Int, Long> {
        if (incoming <= 0) return (current ?: 0) to (currentAtMs ?: 0L)
        if (incoming >= 3) return 3 to nowMs
        // incoming == 2
        return if (current != null && current >= 3) {
            current to (currentAtMs ?: nowMs)
        } else {
            2 to nowMs
        }
    }

    // ───────────────────────── v3 gating ─────────────────────────

    /** P7b: short suppression after a FAILED establish so per-send keystrokes never
     *  hammer the prekey-bundle endpoint. Delivery during suppression rides the
     *  proven envelope fallback — nothing is ever blocked. */
    const val DEFAULT_V3_RETRY_SUPPRESSION_MS = 30_000L

    /**
     * P7b RATCHET-FIRST send rule (user-approved policy):
     *  - ratchet disabled ⇒ false (legacy config escape hatch);
     *  - live session ⇒ true;
     *  - peer proved it can't parse v3 (floor below ratchet version) ⇒ false;
     *  - otherwise TRUE — fresh contacts ALWAYS attempt X3DH+ratchet first.
     *
     * The V5 envelope ladder stays intact as the unconditional fallback inside
     * sendMessage: ANY seal failure degrades to envelopes, so "a message can never
     * be blocked by session problems" is structurally preserved. What changed vs
     * the old envelope-first rule is only WHICH path new conversations try first
     * (forward secrecy by default) and that failures suppress retries briefly
     * instead of suppressing the protocol itself for a full minute.
     *
     * @param lastFailedOrRecentAttemptAtMs timestamp of the last establish ATTEMPT
     *   (successes move the peer into hasLiveSession=true territory anyway).
     */
    fun shouldUseV3(
        ratchetEnabled: Boolean,
        hasLiveSession: Boolean,
        provenVersion: Int? = null,
        provenAtMs: Long? = null,
        ratchetProtocolVersion: Int,
        lastEstablishAttemptAtMs: Long?,
        nowMs: Long,
        retrySuppressionMs: Long = DEFAULT_V3_RETRY_SUPPRESSION_MS,
    ): Boolean {
        if (!ratchetEnabled) return false
        if (hasLiveSession) return true
        val proven = provenVersion
        if (proven != null && proven < ratchetProtocolVersion) {
            // Proven envelope-only (2): suppress only while the proof is
            // fresh (TTL-bounded) — an expired proof re-arms v3 attempts so
            // a peer that upgraded clients is rediscovered. Older proven
            // versions (<=1) suppress unconditionally (legacy floor).
            if (proven == 2) {
                if (provenAtMs != null && nowMs - provenAtMs < PROVEN_V2_TTL_MS) return false
            } else {
                return false
            }
        }
        val last = lastEstablishAttemptAtMs ?: return true
        return nowMs - last > retrySuppressionMs
    }

    // ───────────────────────── residual-downgrade N-block ─────────────────────────

    /**
     * Residual-downgrade block: after [DOWNGRADE_BLOCK_AFTER_N_FAILS] consecutive
     * X3DH establish failures with no live/proven session, the envelope fallback
     * must NOT silently drop to static-ECDH (no forward secrecy) under persistent
     * failure — the send blocks with a retry-later warning instead. Pure rule so
     * the repository's send path stays unit-testable.
     */
    const val DOWNGRADE_BLOCK_AFTER_N_FAILS = 3

    /** Persisted establish failures older than this no longer block the envelope fallback. */
    const val DOWNGRADE_FAIL_STALE_MS = 60 * 60_000L

    fun shouldBlockDowngradeAfterFails(
        hasLiveSession: Boolean,
        sessionProven: Boolean,
        failedEstablishCount: Int,
        threshold: Int = DOWNGRADE_BLOCK_AFTER_N_FAILS,
        lastFailureAtMs: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
        staleAfterMs: Long = DOWNGRADE_FAIL_STALE_MS,
    ): Boolean {
        if (hasLiveSession || sessionProven) return false
        if (failedEstablishCount < threshold) return false
        // Persisted failures decay: a burst of transient establish failures
        // (server redeploy, brief outage) must not wedge the envelope
        // fallback for this peer forever. Stale failures count as zero.
        if (lastFailureAtMs != null && nowMs - lastFailureAtMs > staleAfterMs) return false
        return true
    }

    // ───────────────────────── C1 peer-identity pinning ─────────────────────────

    /** Decision for an incoming X3DH identity (IK + protocol signer) vs pins. */
    enum class PinDecision { MATCH, TOFU_PIN, SAME_INSTALL, REJECT }

    /**
     * Pure C1 pin decision (December 2026 audit). Rules:
     *  - [isSameInstall] (incoming IK AND signer are this install's own) →
     *    SAME_INSTALL: pins refresh to current own values; identity is
     *    self-evident, the §3.9 same-install case.
     *  - any pinned component present and differing → REJECT (fail closed;
     *    there is no cert-chained auto-accept for IK/signer — manual
     *    accept/verify re-pins).
     *  - no pins at all → TOFU_PIN (first contact / post-upgrade soft-migrate).
     *  - a component not yet pinned (null pin, non-blank incoming) may be
     *    TOFU-filled component-wise alongside a MATCH on the pinned parts:
     *    reported as TOFU_PIN only when nothing is pinned; when one part
     *    matches and the other is unpinned the caller treats it as
     *    fill-the-gap (see MATCH_WITH_GAPS handling in callers via
     *    [decidePeerPin] returning MATCH and pins being completed by the
     *    caller whenever incoming is non-blank and unpinned).
     */
    fun decidePeerPin(
        pinnedIk: String?,
        pinnedSigner: String?,
        incomingIk: String,
        incomingSigner: String,
        isSameInstall: Boolean,
        pinnedSignerHistory: Set<String> = emptySet(),
    ): PinDecision {
        if (isSameInstall) return PinDecision.SAME_INSTALL
        if (incomingIk.isBlank() || incomingSigner.isBlank()) return PinDecision.REJECT
        val ikDiffers = pinnedIk != null && pinnedIk != incomingIk
        // Audit R6: a signer already in the pinned history is a known prior
        // signer of this peer (rotation/reinstall churn) — not a substitution.
        // The IK pin still anchors identity; an IK change always REJECTs.
        val signerDiffers = pinnedSigner != null && pinnedSigner != incomingSigner &&
            incomingSigner !in pinnedSignerHistory
        if (ikDiffers || signerDiffers) return PinDecision.REJECT
        if (pinnedIk == null && pinnedSigner == null) return PinDecision.TOFU_PIN
        return PinDecision.MATCH
    }

    /**
     * Pure group signer-cert pin filter (audit §4): keep returned certs that
     * are pinned (history ∪ current). No pin → returned set unchanged (TOFU
     * snapshot). Server-added certs after pinning are dropped, so fabricated
     * admin events signed by an unpinned signer fail verification.
     */
    fun filterPinnedSignerCerts(
        pinnedHistory: Set<String>,
        pinnedCurrent: String?,
        returnedCurrent: String?,
        returnedHistory: List<String>,
    ): List<String> {
        val returnedAll = (listOfNotNull(returnedCurrent) + returnedHistory)
            .filter { it.isNotBlank() }.distinct()
        if (pinnedCurrent == null && pinnedHistory.isEmpty()) return returnedAll
        val allowed = pinnedHistory + listOfNotNull(pinnedCurrent)
        return returnedAll.filter { it in allowed }
    }

    // ───────────────────────── key-change classification ─────────────────────────

    /**
     * Strict key-change decision.
     *
     *  - known == current (or no prior key / blank current) → MATCH
     *  - verified peer whose key differs (even with a valid cert) → CHANGED:
     *    QR-verified safety numbers never auto-rotate; the user must re-verify
     *    in person (manual re-verify required).
     *  - valid ROTv2 rotation cert (signed by the peer's pinned protocol
     *    signer over prev/new/counter/ts) → ROTATED_AUTO
     *  - anything else → CHANGED (warn + block send until review).
     *
     * The legacy v1 cert path was DELETED in the Dec 2026 hardening: no valid
     * v1 cert could ever have existed (the ECDH key is agree-only and cannot
     * sign; signer-minted certs verified against ECDH pubs always failed).
     */

    /**
     * ROTv2 strict key-change decision with rotation anti-replay.
     *
     * Same fail-closed shape as [classifyKeyChangeStrict], but the rotation cert
     * must be a ROTv2 cert (see [rotationPayloadV2]) whose counter is strictly
     * greater than [lastCounter] and whose timestamp is within
     * [ROTATION_CERT_MAX_AGE_MS] of [nowMs]. Verified peers still always need
     * manual re-verify. The legacy 4-arg overload above is kept for compat with
     * v1 certs (no replay binding).
     */
    fun classifyKeyChangeStrict(
        knownKey: String?,
        currentKey: String?,
        isVerified: Boolean = false,
        rotationCert: String? = null,
        counter: Long,
        tsMs: Long,
        lastCounter: Long,
        signerPub: String,
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = ROTATION_CERT_MAX_AGE_MS,
        allowStalePast: Boolean = false,
    ): KeyTrustStatus {
        if (knownKey == null || knownKey == currentKey || currentKey.isNullOrBlank()) {
            return KeyTrustStatus.MATCH
        }
        if (isVerified) return KeyTrustStatus.CHANGED
        if (signerPub.isBlank()) return KeyTrustStatus.CHANGED
        if (!rotationCert.isNullOrBlank() &&
            verifyRotationCert(knownKey, currentKey, rotationCert, counter, tsMs, lastCounter, signerPub, nowMs, maxAgeMs, allowStalePast)
        ) {
            return KeyTrustStatus.ROTATED_AUTO
        }
        return KeyTrustStatus.CHANGED
    }

    /**
     * ROTv2 rotation-certificate payload with anti-replay binding:
     * `"ROTv2:<prev>:<new>:<counter>:<ts>"`. The monotonic [counter] (strictly
     * greater than the peer's last accepted counter) defeats cert replay; [tsMs]
     * bounds cert age to [ROTATION_CERT_MAX_AGE_MS]. Single source of truth —
     * signers ([WhisperCrypto.signRotationCert]) and verifiers
     * ([verifyRotationCert]) must build byte-identical material here.
     */
    fun rotationPayloadV2(
        prevKeyB64: String,
        newKeyB64: String,
        counter: Long,
        tsMs: Long,
    ): ByteArray =
        "ROTv2:$prevKeyB64:$newKeyB64:$counter:$tsMs".toByteArray(Charsets.UTF_8)

    /** Maximum age of a ROTv2 rotation cert (24h clock-skew-tolerant window). */
    const val ROTATION_CERT_MAX_AGE_MS: Long = 24L * 60 * 60 * 1_000

    /**
     * Age bound for PERSISTED ECDH rotation certs: ECDH rotates manually and
     * peers may be offline for weeks, so 24h is unusable there — the monotonic
     * counter remains the replay defense. Signer-intent certs keep 24h.
     */
    const val ECDH_ROTATION_MAX_AGE_MS: Long = 90L * 24 * 60 * 60 * 1_000

    /**
     * One peer's published rotation-certificate transport record, as
     * read from their profile row (`rotation_cert` + `rotation_counter` +
     * `rotation_ts`). All fields are public material.
     */
    data class RotationCertRecord(
        val certB64: String,
        val counter: Long,
        val tsMs: Long,
    )

    /**
     * Fail-closed decoder for a peer's published rotation record:
     * a blank cert, non-positive counter, or missing/non-positive ts
     * decodes to `null` ("no usable cert published") — pre-fix rows have
     * null ts and correctly read as absent. Pure and total — never throws.
     */
    fun rotationCertRecordOf(certB64: String?, counter: Long?, tsMs: Long?): RotationCertRecord? =
        if (certB64.isNullOrBlank() || counter == null || counter <= 0L || tsMs == null || tsMs <= 0L) {
            null
        } else {
            RotationCertRecord(certB64.trim(), counter, tsMs)
        }

    /**
     * ROTv2 rotation-cert verification with anti-replay: requires
     * `counter > lastCounter` (monotonic per peer, stored in
     * [WhisperKeyTrustStore.rotationCounter]) and `|now - ts| <= maxAgeMs`,
     * then ECDSA/SHA256-verifies the [rotationPayloadV2] signature with the
     * REQUIRED pinned protocol signer ([signerPubB64] — no default; the ECDH
     * key is agree-only and can never be the cert signer). Pure and total:
     * any malformed input or replayed/stale cert is simply false.
     */
    fun verifyRotationCert(
        prevKeyB64: String,
        newKeyB64: String,
        certB64: String?,
        counter: Long,
        tsMs: Long,
        lastCounter: Long,
        signerPubB64: String,
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = ROTATION_CERT_MAX_AGE_MS,
        allowStalePast: Boolean = false,
    ): Boolean {
        if (certB64.isNullOrBlank() || prevKeyB64.isBlank() || newKeyB64.isBlank() || signerPubB64.isBlank()) return false
        if (counter <= lastCounter) return false
        // Audit R6/§6: persisted certs rely on counter monotonicity + pinned
        // signer as the replay defense, so age is one-sided — future-dated
        // beyond small clock slack always rejects, past age rejects only
        // when freshness is required (signer-intent certs). Dormant contacts
        // must not permanently CHANGED-block on a >90d-old rotation.
        if (tsMs - nowMs > ROTATION_CERT_MAX_AGE_MS) return false
        if (!allowStalePast && nowMs - tsMs > maxAgeMs) return false
        return try {
            val keyBytes = java.util.Base64.getDecoder().decode(signerPubB64.trim())
            val pub = java.security.KeyFactory.getInstance("EC")
                .generatePublic(java.security.spec.X509EncodedKeySpec(keyBytes))
            val sig = java.security.Signature.getInstance("SHA256withECDSA")
            sig.initVerify(pub)
            sig.update(rotationPayloadV2(prevKeyB64, newKeyB64, counter, tsMs))
            sig.verify(java.util.Base64.getDecoder().decode(certB64.trim()))
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Fail-closed recipient filter: only the pinned key, plus candidates that
     * chain to it via a valid rotation cert, may receive ciphertext.
     *
     *  - pinned == null (first contact, TOFU) → candidates unchanged.
     *  - otherwise → keep exactly: candidate == pinned, or
     *    verifyRotationCert(pinned, candidate, certs[candidate]) == true.
     * A server "fresh" key without a cert chaining to the pin is DROPPED here;
     * callers must then block the send and surface the key-change warning
     * instead of fan-out sealing to an unproven key.
     */
    fun filterKeysChainedToPinned(
        pinnedKeyB64: String?,
        candidates: Map<String, String>,
        records: Map<String, RotationCertRecord?> = emptyMap(),
        pinnedSignerB64: String? = null,
        lastCounter: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        signerCandidates: List<String> = emptyList(),
    ): Map<String, String> {
        if (pinnedKeyB64.isNullOrBlank()) return candidates
        val signers = (signerCandidates + listOfNotNull(pinnedSignerB64.takeIf { !it.isNullOrBlank() }))
            .distinct()
        if (signers.isEmpty()) {
            return candidates.filterValues { it == pinnedKeyB64 }
        }
        return candidates.filterValues { pub ->
            if (pub == pinnedKeyB64) {
                true
            } else {
                val record = records[pub]
                record != null && signers.any { signer ->
                    verifyRotationCert(
                        pinnedKeyB64, pub, record.certB64,
                        record.counter, record.tsMs, lastCounter,
                        signer, nowMs, ECDH_ROTATION_MAX_AGE_MS,
                        allowStalePast = true,
                    )
                }
            }
        }
    }

    /**
     * Story-descriptor recipient decision (audit M11): a story leg must be
     * readable by the recipient's CURRENT key. Returns the single key to seal
     * to, or null when sealing would produce an unreadable descriptor:
     *  - pinned==null (TOFU) → {fresh}
     *  - fresh==pinned → {pinned}
     *  - fresh!=pinned && chained (valid ROTv2 to pinned signer) → {fresh}
     *  - fresh!=pinned && !chained → null (fail closed; publish nothing)
     *  - fresh==null with a pin → null (cannot prove the pin is still live)
     */
    fun storyRecipientKey(pinnedKeyB64: String?, freshKeyB64: String?, chained: Boolean): String? {
        if (pinnedKeyB64.isNullOrBlank()) return freshKeyB64?.takeIf { it.isNotBlank() }
        if (freshKeyB64.isNullOrBlank()) return null
        if (freshKeyB64 == pinnedKeyB64) return pinnedKeyB64
        return if (chained) freshKeyB64 else null
    }

    /**
     * True when a partner key mismatch is a routine fresh rotation and messaging may
     * continue without manual review. (Repository original: isFreshServerRotation)
     *
     * Phase-1A: DEPRECATED — time-window auto-accept is removed. Kept for compat;
     * new code must use [classifyKeyChangeStrict] + [verifyRotationCert].
     */
    @Deprecated("Fail-closed: use classifyKeyChangeStrict with a rotation cert.")
    fun isFreshServerRotation(serverRowUpdateAgeMs: Long?, freshRotationWindowMs: Long): Boolean {
        val ageMs = serverRowUpdateAgeMs ?: return false
        return ageMs in 0..freshRotationWindowMs
    }

    // ───────────────────────── session self-heal freshness ─────────────────────────

    /**
     * V6 self-heal gate: decide whether a row timestamp proves the PEER lost their
     * session (fresh non-v3 text ⇒ drop ours). Rows predating session creation or
     * future-dated beyond skew tolerance never tear down state.
     *
     * @return true when the caller SHOULD delete the stored session.
     * (Repository original: maybeTeardownStaleSession's two guard lines)
     */
    fun shouldTeardownStaleSession(
        rowEpochMs: Long,
        sessionCreatedAtMs: Long,
        nowMs: Long,
        clockSkewSlackMs: Long,
    ): Boolean {
        if (rowEpochMs + clockSkewSlackMs < sessionCreatedAtMs) return false // pre-session row
        if (rowEpochMs - clockSkewSlackMs > nowMs) return false              // future-dated row
        return true
    }

    // ───────────────────────── ratchet-gap fresh handshake ─────────────────────────

    /** Cooldown between gap-triggered fresh handshakes per peer (fire-and-forget, rate-limited). */
    const val GAP_HANDSHAKE_COOLDOWN_MS = 30_000L

    /**
     * True when a [WhisperRatchetLostMessage] was caused by a skipped-key gap
     * overflow (> MAX_SKIPPED) rather than ordinary bounded loss (retired-chain
     * straggler, bad AEAD). Only gap overflow triggers a fresh handshake — the
     * session can never catch up, while other losses may still resolve via
     * server catch-up. Pure and total: null/foreign messages are false.
     */
    fun isGapLoss(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        return message.contains("skipped-key limit") ||
            message.contains("beyond window") ||
            message.contains("window full")
    }

    /**
     * Rate-limit gate for gap-triggered handshakes: first gap always refreshes,
     * later ones only after [cooldownMs]. Pure rule so the repository's
     * fire-and-forget helper stays unit-testable.
     */
    fun shouldRefreshOnGap(
        lastGapHandshakeAtMs: Long?,
        nowMs: Long,
        cooldownMs: Long = GAP_HANDSHAKE_COOLDOWN_MS,
    ): Boolean {
        val last = lastGapHandshakeAtMs ?: return true
        return nowMs - last > cooldownMs
    }
}
