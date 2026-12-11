/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */
package com.frerox.toolz.data.whisper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4a/P8: characterization tests for the pure wire-protocol decision core.
 * These pin the EXACT behavior that lived (untested) inside WhisperRepository —
 * including the P7b ratchet-first policy — so future refactors cannot silently
 * change negotiation, handshake gating, key-change classification or the
 * session self-heal freshness rule.
 */
class WireProtocolTest {

    // ───────────────────────── version negotiation ─────────────────────────

    @Test
    fun `negotiated version never exceeds our max speakable`() {
        assertEquals(3, WireProtocol.negotiatedVersion(ourVersion = 3, ourMaxSpeakable = 3, recordedPeerFloor = 99))
        assertEquals(2, WireProtocol.negotiatedVersion(ourVersion = 2, ourMaxSpeakable = 2, recordedPeerFloor = 3))
    }

    @Test
    fun `floor raises our minimum but never lowers it (v3 avoidance lives in shouldUseV3)`() {
        // PINNED ORIGINAL BEHAVIOR: negotiatedVersion only RAISES the floor toward
        // peers and clamps to OUR max; avoiding v3 to an envelope-only peer is the
        // job of shouldUseV3's floor gate, not this clamp.
        assertEquals(3, WireProtocol.negotiatedVersion(ourVersion = 3, ourMaxSpeakable = 3, recordedPeerFloor = 2))
        // Floor ABOVE what we speak must clamp back to our max.
        assertEquals(2, WireProtocol.negotiatedVersion(ourVersion = 2, ourMaxSpeakable = 2, recordedPeerFloor = 3))
        // No floor recorded: we speak our own version.
        assertEquals(3, WireProtocol.negotiatedVersion(ourVersion = 3, ourMaxSpeakable = 3, recordedPeerFloor = null))
    }

    @Test
    fun `floor merge keeps the lowest proven version and ignores non-positive`() {
        assertEquals(2, WireProtocol.mergePeerFloor(currentFloor = 3, incomingVersion = 2))
        assertEquals(2, WireProtocol.mergePeerFloor(currentFloor = 2, incomingVersion = 3))
        assertEquals(3, WireProtocol.mergePeerFloor(currentFloor = null, incomingVersion = 3))
        assertEquals(null.takeIf { false } ?: 0, WireProtocol.mergePeerFloor(currentFloor = null, incomingVersion = 0).takeIf { it == 0 } ?: -1)
    }

    // ───────────────────────── v3 gating (P7b ratchet-first) ─────────────────────────

    private val now = 1_000_000_000L

    @Test
    fun `ratchet disabled always falls back to envelopes`() {
        assertFalse(
            WireProtocol.shouldUseV3(
                ratchetEnabled = false, hasLiveSession = true, provenVersion = 3,
                ratchetProtocolVersion = 3, lastEstablishAttemptAtMs = null,
                nowMs = now,
            ),
        )
    }

    @Test
    fun `live session always speaks v3 regardless of suppression`() {
        assertTrue(
            WireProtocol.shouldUseV3(
                ratchetEnabled = true, hasLiveSession = true, provenVersion = 3,
                ratchetProtocolVersion = 3, lastEstablishAttemptAtMs = now - 1,
                nowMs = now,
            ),
        )
    }

    @Test
    fun `envelope-only peer is never re-attempted`() {
        assertFalse(
            WireProtocol.shouldUseV3(
                ratchetEnabled = true, hasLiveSession = false, provenVersion = 2, provenAtMs = now,
                ratchetProtocolVersion = 3, lastEstablishAttemptAtMs = null,
                nowMs = now,
            ),
        )
    }

    @Test
    fun `P7b fresh contact attempts v3 immediately (ratchet-first)`() {
        // The old envelope-first rule returned false without a cooldown window;
        // the new policy ALWAYS attempts establish for unproven peers.
        assertTrue(
            WireProtocol.shouldUseV3(
                ratchetEnabled = true, hasLiveSession = false, provenVersion = null,
                ratchetProtocolVersion = 3, lastEstablishAttemptAtMs = null,
                nowMs = now,
            ),
        )
    }

    @Test
    fun `P7b recent failed attempt suppresses retries briefly then re-arms`() {
        val lastFailed = now - (WireProtocol.DEFAULT_V3_RETRY_SUPPRESSION_MS / 2)
        assertFalse(
            WireProtocol.shouldUseV3(
                ratchetEnabled = true, hasLiveSession = false, provenVersion = null,
                ratchetProtocolVersion = 3, lastEstablishAttemptAtMs = lastFailed,
                nowMs = now,
            ),
        )
        val longAgo = now - WireProtocol.DEFAULT_V3_RETRY_SUPPRESSION_MS - 1
        assertTrue(
            WireProtocol.shouldUseV3(
                ratchetEnabled = true, hasLiveSession = false, provenVersion = null,
                ratchetProtocolVersion = 3, lastEstablishAttemptAtMs = longAgo,
                nowMs = now,
            ),
        )
    }

    // ───────────────────────── key-change classification ─────────────────────────

    private val freshWindow = 30L * 60 * 1000          // FRESH_ROTATION_WINDOW_MS
    private val interval = 30L * 24 * 60 * 60 * 1000   // ROTATE_INTERVAL_MS

    // ROTv2-only strict classification with no cert proof (signer blank =>
    // CHANGED on any difference); ROTv2 cert cases pass signerPub explicitly.
    private fun strict(
        known: String?,
        current: String?,
        isVerified: Boolean = false,
        cert: String? = null,
    ): KeyTrustStatus = WireProtocol.classifyKeyChangeStrict(
        knownKey = known, currentKey = current, isVerified = isVerified,
        rotationCert = cert, counter = 0L, tsMs = 0L, lastCounter = 0L, signerPub = "",
    )

    @Test
    fun `same or first-contact keys are MATCH`() {
        assertEquals(
            KeyTrustStatus.MATCH,
            strict("K1", "K1"),
        )
        assertEquals(
            KeyTrustStatus.MATCH,
            strict(null, "K1"),
        )
        assertEquals(
            KeyTrustStatus.MATCH,
            strict("K1", ""),
        )
    }

    @Test
    fun `no cert means CHANGED regardless of freshness windows (v1 deleted)`() {
        // The time-window overload was deleted with v1 (Dec 2026): freshness
        // of the server row proves nothing. No cert => CHANGED, always.
        assertEquals(KeyTrustStatus.CHANGED, strict("OLD", "NEW"))
    }

    @Test
    fun `fresh server rotation without cert is CHANGED not ROTATED_AUTO`() {
        assertEquals(
            KeyTrustStatus.CHANGED,
            strict("OLD", "NEW"),
        )
    }

    @Test
    fun `aged-out pinned key without cert is CHANGED not ROTATED_AUTO`() {
        assertEquals(
            KeyTrustStatus.CHANGED,
            strict("OLD", "NEW"),
        )
    }

    @Test
    fun `verified peer never auto-rotates even with valid-shaped input`() {
        // Verified safety numbers require manual re-verify: CHANGED even though
        // an unverified peer with a valid cert would read ROTATED_AUTO.
        assertEquals(
            KeyTrustStatus.CHANGED,
            strict("OLD", "NEW", isVerified = true, cert = "bogus"),
        )
    }

    @Test
    fun `rotation cert with garbage never auto-accepts`() {
        assertEquals(
            KeyTrustStatus.CHANGED,
            strict("OLD", "NEW", cert = "not-a-signature"),
        )
        assertFalse(WireProtocol.verifyRotationCert("OLD", "NEW", null, counter = 1L, tsMs = 1L, lastCounter = 0L, signerPubB64 = "S", nowMs = 1L))
        assertFalse(WireProtocol.verifyRotationCert("OLD", "NEW", "", counter = 1L, tsMs = 1L, lastCounter = 0L, signerPubB64 = "S", nowMs = 1L))
        assertFalse(WireProtocol.verifyRotationCert("", "NEW", "x", counter = 1L, tsMs = 1L, lastCounter = 0L, signerPubB64 = "S", nowMs = 1L))
    }

    @Test
    fun `filterKeysChainedToPinned drops unproven server keys`() {
        val pinned = "PINNED"
        val candidates = mapOf("a" to "PINNED", "b" to "ROGUE")
        assertEquals(
            mapOf("a" to "PINNED"),
            WireProtocol.filterKeysChainedToPinned(pinned, candidates),
        )
        // First contact (no pin): TOFU bootstrap passes everything through.
        assertEquals(candidates, WireProtocol.filterKeysChainedToPinned(null, candidates))
    }

    @Test
    fun `unexpected early change with stale row is CHANGED (MITM warn)`() {
        assertEquals(
            KeyTrustStatus.CHANGED,
            strict("OLD", "NEW"),
        )
    }

    @Test
    @Suppress("DEPRECATION")
    fun `isFreshServerRotation mirrors the window bounds (deprecated compat)`() {
        assertTrue(WireProtocol.isFreshServerRotation(0L, freshWindow))
        assertTrue(WireProtocol.isFreshServerRotation(freshWindow, freshWindow))
        assertFalse(WireProtocol.isFreshServerRotation(freshWindow + 1, freshWindow))
        assertFalse(WireProtocol.isFreshServerRotation(null, freshWindow))
        // Negative ages (clock skew far in the future) are not "fresh".
        assertFalse(WireProtocol.isFreshServerRotation(-1L, freshWindow))
    }

    // ───────────────────────── session self-heal freshness ─────────────────────────

    // Realistic production value: 5 minutes of clock-skew tolerance.
    private val skew = 5 * 60_000L

    @Test
    fun `rows older than session creation beyond skew never tear down state`() {
        // Row predates the session by far more than the slack ⇒ cached history.
        assertFalse(WireProtocol.shouldTeardownStaleSession(rowEpochMs = 0, sessionCreatedAtMs = 5_000_000, nowMs = 6_000_000, clockSkewSlackMs = skew))
    }

    @Test
    fun `rows future-dated beyond skew never tear down state`() {
        assertFalse(WireProtocol.shouldTeardownStaleSession(rowEpochMs = 9_000_000 + skew, sessionCreatedAtMs = 5_000_000, nowMs = 6_000_000, clockSkewSlackMs = skew))
    }

    @Test
    fun `fresh peer traffic tears down state`() {
        assertTrue(WireProtocol.shouldTeardownStaleSession(rowEpochMs = 5_500_000, sessionCreatedAtMs = 5_000_000, nowMs = 6_000_000, clockSkewSlackMs = skew))
    }

    @Test
    fun `boundaries are strict inequalities exactly as the repository had them`() {
        // row + skew == createdAt ⇒ NOT filtered as pre-session (falls through).
        assertTrue(WireProtocol.shouldTeardownStaleSession(rowEpochMs = 5_000_000 - skew, sessionCreatedAtMs = 5_000_000, nowMs = 6_000_000, clockSkewSlackMs = skew))
        // row - skew == now ⇒ NOT filtered as future-dated (falls through).
        assertTrue(WireProtocol.shouldTeardownStaleSession(rowEpochMs = 6_000_000 + skew, sessionCreatedAtMs = 5_000_000, nowMs = 6_000_000, clockSkewSlackMs = skew))
    }

    // ───────────────────────── residual-downgrade N-block ─────────────────────────

    @Test
    fun `downgrade blocked after N consecutive establish failures without live proven session`() {
        assertTrue(WireProtocol.shouldBlockDowngradeAfterFails(hasLiveSession = false, sessionProven = false, failedEstablishCount = 3))
        assertTrue(WireProtocol.shouldBlockDowngradeAfterFails(hasLiveSession = false, sessionProven = false, failedEstablishCount = 10))
        // Below threshold: fallback still allowed.
        assertFalse(WireProtocol.shouldBlockDowngradeAfterFails(hasLiveSession = false, sessionProven = false, failedEstablishCount = 2))
        assertFalse(WireProtocol.shouldBlockDowngradeAfterFails(hasLiveSession = false, sessionProven = false, failedEstablishCount = 0))
        // Live or proven session: never blocked by this rule (other rules own those).
        assertFalse(WireProtocol.shouldBlockDowngradeAfterFails(hasLiveSession = true, sessionProven = false, failedEstablishCount = 99))
        assertFalse(WireProtocol.shouldBlockDowngradeAfterFails(hasLiveSession = false, sessionProven = true, failedEstablishCount = 99))
        // Threshold override honored.
        assertTrue(WireProtocol.shouldBlockDowngradeAfterFails(hasLiveSession = false, sessionProven = false, failedEstablishCount = 1, threshold = 1))
        assertEquals(3, WireProtocol.DOWNGRADE_BLOCK_AFTER_N_FAILS)
    }

    @Test
    fun `downgrade block decays after stale window so transient failures cannot wedge a peer`() {
        val now = 10_000_000_000L
        // Fresh failures still block.
        assertTrue(
            WireProtocol.shouldBlockDowngradeAfterFails(
                hasLiveSession = false, sessionProven = false, failedEstablishCount = 5,
                lastFailureAtMs = now - 1_000L, nowMs = now,
            )
        )
        // Failures older than the stale window no longer block.
        assertFalse(
            WireProtocol.shouldBlockDowngradeAfterFails(
                hasLiveSession = false, sessionProven = false, failedEstablishCount = 5,
                lastFailureAtMs = now - WireProtocol.DOWNGRADE_FAIL_STALE_MS - 1L, nowMs = now,
            )
        )
        // Exactly at the boundary: still blocking (decay is strictly greater-than).
        assertTrue(
            WireProtocol.shouldBlockDowngradeAfterFails(
                hasLiveSession = false, sessionProven = false, failedEstablishCount = 5,
                lastFailureAtMs = now - WireProtocol.DOWNGRADE_FAIL_STALE_MS, nowMs = now,
            )
        )
        // No recorded timestamp: legacy behavior preserved (count decides).
        assertTrue(
            WireProtocol.shouldBlockDowngradeAfterFails(
                hasLiveSession = false, sessionProven = false, failedEstablishCount = 5,
                lastFailureAtMs = null, nowMs = now,
            )
        )
    }

    // ───────────────────────── ROTv2 rotation anti-replay ─────────────────────────

    private fun genP256Signer(): Triple<String, java.security.PrivateKey, String> {
        val kpg = java.security.KeyPairGenerator.getInstance("EC")
        kpg.initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
        val kp = kpg.generateKeyPair()
        val pubB64 = java.util.Base64.getEncoder().encodeToString(kp.public.encoded)
        return Triple(pubB64, kp.private, pubB64)
    }

    private fun signEc(priv: java.security.PrivateKey, payload: ByteArray): String {
        val s = java.security.Signature.getInstance("SHA256withECDSA")
        s.initSign(priv)
        s.update(payload)
        return java.util.Base64.getEncoder().encodeToString(s.sign())
    }

    @Test
    fun `ROT v2 payload binds counter and timestamp`() {
        assertEquals(
            "ROTv2:A:B:7:123",
            String(WireProtocol.rotationPayloadV2("A", "B", 7L, 123L)),
        )
        assertEquals(24L * 60 * 60 * 1_000, WireProtocol.ROTATION_CERT_MAX_AGE_MS)
    }

    @Test
    fun `ROT v2 verify accepts fresh monotonic cert`() {
        val (prev, priv, _) = genP256Signer()
        val now = 1_700_000_000_000L
        val cert = signEc(priv, WireProtocol.rotationPayloadV2(prev, "NEW", 1L, now))
        assertTrue(WireProtocol.verifyRotationCert(prev, "NEW", cert, counter = 1L, tsMs = now, lastCounter = 0L, signerPubB64 = prev, nowMs = now))
    }

    @Test
    fun `ROT v2 verify rejects replayed counter`() {
        val (prev, priv, _) = genP256Signer()
        val now = 1_700_000_000_000L
        val cert = signEc(priv, WireProtocol.rotationPayloadV2(prev, "NEW", 1L, now))
        // Same counter as already accepted → replay, even with a valid signature.
        assertFalse(WireProtocol.verifyRotationCert(prev, "NEW", cert, counter = 1L, tsMs = now, lastCounter = 1L, signerPubB64 = prev, nowMs = now))
        assertFalse(WireProtocol.verifyRotationCert(prev, "NEW", cert, counter = 1L, tsMs = now, lastCounter = 5L, nowMs = now, signerPubB64 = prev))
    }

    @Test
    fun `ROT v2 verify rejects stale timestamp`() {
        val (prev, priv, _) = genP256Signer()
        val now = 1_700_000_000_000L
        val stale = now - WireProtocol.ROTATION_CERT_MAX_AGE_MS - 1
        val cert = signEc(priv, WireProtocol.rotationPayloadV2(prev, "NEW", 2L, stale))
        assertFalse(WireProtocol.verifyRotationCert(prev, "NEW", cert, counter = 2L, tsMs = stale, lastCounter = 0L, nowMs = now, signerPubB64 = prev))
        // Future-dated beyond the window is equally rejected (clock-skew tolerance is symmetric).
        val future = now + WireProtocol.ROTATION_CERT_MAX_AGE_MS + 1
        val certFuture = signEc(priv, WireProtocol.rotationPayloadV2(prev, "NEW", 2L, future))
        assertFalse(WireProtocol.verifyRotationCert(prev, "NEW", certFuture, counter = 2L, tsMs = future, lastCounter = 0L, nowMs = now, signerPubB64 = prev))
    }

    @Test
    fun `ROT v2 verify rejects tampered keys and garbage`() {
        val (prev, priv, _) = genP256Signer()
        val now = 1_700_000_000_000L
        val cert = signEc(priv, WireProtocol.rotationPayloadV2(prev, "NEW", 1L, now))
        assertFalse(WireProtocol.verifyRotationCert(prev, "OTHER", cert, counter = 1L, tsMs = now, lastCounter = 0L, signerPubB64 = prev, nowMs = now))
        assertFalse(WireProtocol.verifyRotationCert(prev, "NEW", "not-a-signature", counter = 1L, tsMs = now, lastCounter = 0L, signerPubB64 = prev, nowMs = now))
        assertFalse(WireProtocol.verifyRotationCert(prev, "NEW", null, counter = 1L, tsMs = now, lastCounter = 0L, signerPubB64 = prev, nowMs = now))
    }

    @Test
    fun `ROT v2 strict classification auto-rotates only with fresh monotonic cert`() {
        val (prev, priv, _) = genP256Signer()
        val now = 1_700_000_000_000L
        val cert = signEc(priv, WireProtocol.rotationPayloadV2(prev, "NEW", 1L, now))
        assertEquals(
            KeyTrustStatus.ROTATED_AUTO,
            WireProtocol.classifyKeyChangeStrict(prev, "NEW", isVerified = false, rotationCert = cert, counter = 1L, tsMs = now, lastCounter = 0L, signerPub = prev, nowMs = now),
        )
        // Verified safety numbers still need manual re-verify, even with a valid ROTv2 cert.
        assertEquals(
            KeyTrustStatus.CHANGED,
            WireProtocol.classifyKeyChangeStrict(prev, "NEW", isVerified = true, rotationCert = cert, counter = 1L, tsMs = now, lastCounter = 0L, signerPub = prev, nowMs = now),
        )
        // Replayed counter degrades to CHANGED.
        assertEquals(
            KeyTrustStatus.CHANGED,
            WireProtocol.classifyKeyChangeStrict(prev, "NEW", rotationCert = cert, counter = 1L, tsMs = now, lastCounter = 1L, signerPub = prev, nowMs = now),
        )
        // Legacy v1 overload untouched: no cert still means CHANGED.
        assertEquals(KeyTrustStatus.CHANGED, strict(prev, "NEW"))
    }

    // ───────────────────────── rotation-cert transport record ─────────────────────────

    @Test
    fun `rotation cert record round-trips and fails closed`() {
        // Round-trip: a published record survives the transport decode.
        val record = WireProtocol.rotationCertRecordOf("cert-b64", 3L, 1000L)
        assertEquals("cert-b64", record?.certB64)
        assertEquals(3L, record?.counter)
        assertEquals(1000L, record?.tsMs)
        // Missing/non-positive ts (pre-fix rows) decodes to no-cert.
        assertNull(WireProtocol.rotationCertRecordOf("cert-b64", 3L, null))
        assertNull(WireProtocol.rotationCertRecordOf("cert-b64", 3L, 0L))
        // Fail-closed: blank cert, missing or non-positive counter
        // are all "no cert published" — never a trusted rotation.
        assertNull(WireProtocol.rotationCertRecordOf("", 3L, 1000L))
        assertNull(WireProtocol.rotationCertRecordOf("   ", 3L, 1000L))
        assertNull(WireProtocol.rotationCertRecordOf(null, 3L, 1000L))
        assertNull(WireProtocol.rotationCertRecordOf("cert-b64", null, 1000L))
        assertNull(WireProtocol.rotationCertRecordOf("cert-b64", 0L, 1000L))
        assertNull(WireProtocol.rotationCertRecordOf("cert-b64", -1L, 1000L))
    }

    @Test
    fun `rotation cert record carries a verifiable ROTv2 cert`() {
        val (prev, priv, _) = genP256Signer()
        val now = 1_700_000_000_000L
        val cert = signEc(priv, WireProtocol.rotationPayloadV2(prev, "NEW", 1L, now))
        // Transport decode → verification: the record read from a peer
        // profile row feeds the ROTv2 verifier unchanged.
        val record = WireProtocol.rotationCertRecordOf(cert, 1L, now)
        assertNotNull(record)
        assertTrue(
            WireProtocol.verifyRotationCert(
                prev, "NEW", record!!.certB64,
                counter = record.counter, tsMs = now, lastCounter = 0L, nowMs = now, signerPubB64 = prev,
            ),
        )
        // A replayed counter (already accepted) fails verification
        // even though the record itself decoded fine.
        assertFalse(
            WireProtocol.verifyRotationCert(
                prev, "NEW", record.certB64,
                counter = record.counter, tsMs = now, lastCounter = 1L, nowMs = now, signerPubB64 = prev,
            ),
        )
    }

    // ───────────────────────── ratchet-gap fresh handshake ─────────────────────────

    @Test
    fun `gap loss detected only for skipped-key window overflows`() {
        assertTrue(WireProtocol.isGapLoss("skipped-key limit exceeded: gap 401 beyond window 400 (nr=0 until=401)"))
        assertTrue(WireProtocol.isGapLoss("skipped-key limit exceeded: n=500 beyond window 400"))
        assertTrue(WireProtocol.isGapLoss("skipped-key window full: 400 stored + 5 new beyond 400"))
        assertFalse(WireProtocol.isGapLoss("message sealed to retired ratchet key"))
        assertFalse(WireProtocol.isGapLoss("AES-GCM authentication failed"))
        assertFalse(WireProtocol.isGapLoss(null))
        assertFalse(WireProtocol.isGapLoss(""))
    }

    @Test
    fun `gap refresh fires immediately then rate-limits to thirty seconds`() {
        val now = 2_000_000_000L
        assertTrue(WireProtocol.shouldRefreshOnGap(lastGapHandshakeAtMs = null, nowMs = now))
        assertFalse(WireProtocol.shouldRefreshOnGap(lastGapHandshakeAtMs = now - 1_000, nowMs = now))
        assertFalse(WireProtocol.shouldRefreshOnGap(lastGapHandshakeAtMs = now - WireProtocol.GAP_HANDSHAKE_COOLDOWN_MS, nowMs = now))
        assertTrue(WireProtocol.shouldRefreshOnGap(lastGapHandshakeAtMs = now - WireProtocol.GAP_HANDSHAKE_COOLDOWN_MS - 1, nowMs = now))
        assertEquals(30_000L, WireProtocol.GAP_HANDSHAKE_COOLDOWN_MS)
    }

    // ───────────────────────── C1 peer pinning (Dec 2026) ─────────────────────────

    @Test
    fun `decidePeerPin matrix`() {
        // No pins -> TOFU
        assertEquals(
            WireProtocol.PinDecision.TOFU_PIN,
            WireProtocol.decidePeerPin(null, null, "IK1", "S1", isSameInstall = false),
        )
        // Both pinned and equal -> MATCH
        assertEquals(
            WireProtocol.PinDecision.MATCH,
            WireProtocol.decidePeerPin("IK1", "S1", "IK1", "S1", isSameInstall = false),
        )
        // IK differs -> REJECT (even with matching signer)
        assertEquals(
            WireProtocol.PinDecision.REJECT,
            WireProtocol.decidePeerPin("IK1", "S1", "IK2", "S1", isSameInstall = false),
        )
        // Signer-only swap -> REJECT
        assertEquals(
            WireProtocol.PinDecision.REJECT,
            WireProtocol.decidePeerPin("IK1", "S1", "IK1", "S2", isSameInstall = false),
        )
        // IK pinned+matching, signer unpinned -> MATCH (caller fills the gap)
        assertEquals(
            WireProtocol.PinDecision.MATCH,
            WireProtocol.decidePeerPin("IK1", null, "IK1", "S1", isSameInstall = false),
        )
        // Same install short-circuits everything
        assertEquals(
            WireProtocol.PinDecision.SAME_INSTALL,
            WireProtocol.decidePeerPin("IK0", "S0", "IK1", "S1", isSameInstall = true),
        )
        // Blank incoming identity -> REJECT
        assertEquals(
            WireProtocol.PinDecision.REJECT,
            WireProtocol.decidePeerPin(null, null, "", "S1", isSameInstall = false),
        )
    }

    @Test
    fun `decidePeerPin signer in pinned history is not a substitution (R6)`() {
        // Same IK, signer rotated to a previously-pinned historical cert.
        assertEquals(
            WireProtocol.PinDecision.MATCH,
            WireProtocol.decidePeerPin(
                "IK1", "S1", "IK1", "S0",
                isSameInstall = false, pinnedSignerHistory = setOf("S0"),
            ),
        )
        // Signer never seen before: still REJECT.
        assertEquals(
            WireProtocol.PinDecision.REJECT,
            WireProtocol.decidePeerPin(
                "IK1", "S1", "IK1", "S9",
                isSameInstall = false, pinnedSignerHistory = setOf("S0"),
            ),
        )
    }

    @Test
    fun `ROT v2 persisted cert ignores past age but rejects far-future`() {
        val (prev, _, _) = genP256Signer()
        val (signerPub, signerPriv, _) = genP256Signer()
        val now = 1_700_000_000_000L
        // 400-day-old cert: stale under the old symmetric window...
        val oldTs = now - 400L * 24 * 60 * 60 * 1_000
        val oldCert = signEc(signerPriv, WireProtocol.rotationPayloadV2(prev, "NEW", 1L, oldTs))
        assertFalse(
            WireProtocol.verifyRotationCert(
                prev, "NEW", oldCert, counter = 1L, tsMs = oldTs, lastCounter = 0L,
                signerPubB64 = signerPub, nowMs = now,
                maxAgeMs = WireProtocol.ECDH_ROTATION_MAX_AGE_MS,
            ),
        )
        // ...accepted with allowStalePast (counter+signer are the defense).
        assertTrue(
            WireProtocol.verifyRotationCert(
                prev, "NEW", oldCert, counter = 1L, tsMs = oldTs, lastCounter = 0L,
                signerPubB64 = signerPub, nowMs = now,
                maxAgeMs = WireProtocol.ECDH_ROTATION_MAX_AGE_MS,
                allowStalePast = true,
            ),
        )
        // Far-future ts still rejects even with allowStalePast.
        val futureTs = now + 2L * WireProtocol.ROTATION_CERT_MAX_AGE_MS
        val futureCert = signEc(signerPriv, WireProtocol.rotationPayloadV2(prev, "NEW", 1L, futureTs))
        assertFalse(
            WireProtocol.verifyRotationCert(
                prev, "NEW", futureCert, counter = 1L, tsMs = futureTs, lastCounter = 0L,
                signerPubB64 = signerPub, nowMs = now,
                maxAgeMs = WireProtocol.ECDH_ROTATION_MAX_AGE_MS,
                allowStalePast = true,
            ),
        )
    }

    @Test
    fun `filterKeysChainedToPinned accepts cert signed by historical signer`() {
        val (pinned, _, _) = genP256Signer()
        val (histSignerPub, histSignerPriv, _) = genP256Signer()
        val now = 1_700_000_000_000L
        val cert = signEc(histSignerPriv, WireProtocol.rotationPayloadV2(pinned, "NEWK", 1L, now))
        val record = WireProtocol.RotationCertRecord(cert, 1L, now)
        val candidates = mapOf("a" to pinned, "b" to "NEWK")
        // Current pinned signer is a DIFFERENT key; historical signer chains.
        val (currentSignerPub, _, _) = genP256Signer()
        assertEquals(
            mapOf("a" to pinned, "b" to "NEWK"),
            WireProtocol.filterKeysChainedToPinned(
                pinned, candidates,
                records = mapOf("NEWK" to record),
                pinnedSignerB64 = currentSignerPub,
                lastCounter = 0L, nowMs = now,
                signerCandidates = listOf(histSignerPub),
            ),
        )
        // Without the historical candidate: fresh key dropped.
        assertEquals(
            mapOf("a" to pinned),
            WireProtocol.filterKeysChainedToPinned(
                pinned, candidates,
                records = mapOf("NEWK" to record),
                pinnedSignerB64 = currentSignerPub,
                lastCounter = 0L, nowMs = now,
            ),
        )
    }

    @Test
    fun `ROT v2 cert signs with protocol signer not the ECDH key (H2 domain)`() {
        val (prevEcdh, prevPriv, _) = genP256Signer()
        val (signerPub, signerPriv, _) = genP256Signer()
        val now = 1_700_000_000_000L
        // Minted by the protocol signer: verifies under the pinned signer.
        val cert = signEc(signerPriv, WireProtocol.rotationPayloadV2(prevEcdh, "NEW", 1L, now))
        assertTrue(
            WireProtocol.verifyRotationCert(
                prevEcdh, "NEW", cert, counter = 1L, tsMs = now, lastCounter = 0L,
                signerPubB64 = signerPub, nowMs = now,
            ),
        )
        // ...and NOT under the ECDH key as signer (the old broken wiring).
        assertFalse(
            WireProtocol.verifyRotationCert(
                prevEcdh, "NEW", cert, counter = 1L, tsMs = now, lastCounter = 0L,
                signerPubB64 = prevEcdh, nowMs = now,
            ),
        )
        // Signed by the ECDH keypair: must NOT verify under the protocol signer.
        val ecdhSigned = signEc(prevPriv, WireProtocol.rotationPayloadV2(prevEcdh, "NEW", 1L, now))
        assertFalse(
            WireProtocol.verifyRotationCert(
                prevEcdh, "NEW", ecdhSigned, counter = 1L, tsMs = now, lastCounter = 0L,
                signerPubB64 = signerPub, nowMs = now,
            ),
        )
        // Blank signer -> classify CHANGED.
        assertEquals(
            KeyTrustStatus.CHANGED,
            WireProtocol.classifyKeyChangeStrict(
                prevEcdh, "NEW", rotationCert = cert, counter = 1L, tsMs = now,
                lastCounter = 0L, signerPub = "", nowMs = now,
            ),
        )
    }

    @Test
    fun `ROT v2 ECDH window accepts 30-day cert, rejects 91-day`() {
        val (prev, _, _) = genP256Signer()
        val (signerPub, signerPriv, _) = genP256Signer()
        val now = 1_700_000_000_000L
        val ts30d = now - 30L * 24 * 60 * 60 * 1_000
        val cert30 = signEc(signerPriv, WireProtocol.rotationPayloadV2(prev, "NEW", 1L, ts30d))
        assertTrue(
            WireProtocol.verifyRotationCert(
                prev, "NEW", cert30, counter = 1L, tsMs = ts30d, lastCounter = 0L,
                signerPubB64 = signerPub, nowMs = now,
                maxAgeMs = WireProtocol.ECDH_ROTATION_MAX_AGE_MS,
            ),
        )
        assertFalse(
            WireProtocol.verifyRotationCert(
                prev, "NEW", cert30, counter = 1L, tsMs = ts30d, lastCounter = 0L,
                signerPubB64 = signerPub, nowMs = now,
            ),
        )
        val ts91d = now - 91L * 24 * 60 * 60 * 1_000
        val cert91 = signEc(signerPriv, WireProtocol.rotationPayloadV2(prev, "NEW", 1L, ts91d))
        assertFalse(
            WireProtocol.verifyRotationCert(
                prev, "NEW", cert91, counter = 1L, tsMs = ts91d, lastCounter = 0L,
                signerPubB64 = signerPub, nowMs = now,
                maxAgeMs = WireProtocol.ECDH_ROTATION_MAX_AGE_MS,
            ),
        )
    }

    @Test
    fun `filterPinnedSignerCerts drops server-added certs after pinning`() {
        // TOFU: everything passes through.
        assertEquals(
            listOf("S1", "S0"),
            WireProtocol.filterPinnedSignerCerts(emptySet(), null, "S1", listOf("S1", "S0")),
        )
        // Pinned current S1 + history {S0}: rogue S9 dropped, S0 survives.
        assertEquals(
            listOf("S1", "S0"),
            WireProtocol.filterPinnedSignerCerts(setOf("S0"), "S1", "S1", listOf("S1", "S0", "S9")),
        )
        // Attacker current S9 (not pinned) with pinned history only: current dropped.
        assertEquals(
            listOf("S0"),
            WireProtocol.filterPinnedSignerCerts(setOf("S0"), "S1", "S9", listOf("S9", "S0")),
        )
    }

    @Test
    fun `proven version gates v3 only while fresh`() {
        val now = 2_000_000_000L
        // Unexpired proven-2 suppresses v3 attempts.
        assertFalse(
            WireProtocol.shouldUseV3(
                ratchetEnabled = true, hasLiveSession = false,
                provenVersion = 2, provenAtMs = now - 1_000,
                ratchetProtocolVersion = 3, lastEstablishAttemptAtMs = null, nowMs = now,
            ),
        )
        // Expired proven-2 re-arms: a peer that upgraded gets rediscovered.
        assertTrue(
            WireProtocol.shouldUseV3(
                ratchetEnabled = true, hasLiveSession = false,
                provenVersion = 2, provenAtMs = now - WireProtocol.PROVEN_V2_TTL_MS - 1,
                ratchetProtocolVersion = 3, lastEstablishAttemptAtMs = null, nowMs = now,
            ),
        )
        // Proven 3 never suppresses.
        assertTrue(
            WireProtocol.shouldUseV3(
                ratchetEnabled = true, hasLiveSession = false,
                provenVersion = 3, provenAtMs = now - 1_000,
                ratchetProtocolVersion = 3, lastEstablishAttemptAtMs = null, nowMs = now,
            ),
        )
    }

    @Test
    fun `mergeProven never demotes v3 on old envelope proof`() {
        val now = 5_000L
        assertEquals(3 to now, WireProtocol.mergeProven(null, null, 3, now))
        assertEquals(2 to now, WireProtocol.mergeProven(null, null, 2, now))
        // Envelope arriving after v3 proof: stays 3 (FIX-1).
        assertEquals(3 to 4_000L, WireProtocol.mergeProven(3, 4_000L, 2, now))
        assertEquals(3 to now, WireProtocol.mergeProven(2, 4_000L, 3, now))
        assertEquals(0 to 0L, WireProtocol.mergeProven(null, null, 0, now))
    }

    @Test
    fun `storyRecipientKey fails closed on dead pin`() {
        assertEquals("FRESH", WireProtocol.storyRecipientKey(null, "FRESH", chained = false))
        assertEquals("PIN", WireProtocol.storyRecipientKey("PIN", "PIN", chained = false))
        assertEquals("FRESH", WireProtocol.storyRecipientKey("PIN", "FRESH", chained = true))
        assertNull(WireProtocol.storyRecipientKey("PIN", "FRESH", chained = false))
        assertNull(WireProtocol.storyRecipientKey("PIN", null, chained = false))
        assertNull(WireProtocol.storyRecipientKey(null, null, chained = false))
    }
}
