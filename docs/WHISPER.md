# Whisper: Architecture and Design Guide

Whisper is the private messenger module inside Toolz. It is a friends-only
chat with end-to-end encryption, groups, and 24-hour photo stories (Daily
Ups). It runs on its own Supabase backend and is decoupled from the rest of
the app. This document describes the cryptography, the server, the client,
and the user experience in enough detail for a reader who has not seen the
codebase to reason about the system.

**How to read this document.** It describes the codebase as of the 1.1.8
release line including the December 2026 internal-audit follow-up pass
(§3.6, §3.8, §6.2, §8, §11, §14.5). It also records an October 2026 field
report in which 1:1 messages could render the locked placeholder for every
row (§3.9). Section 14 lists the limits that remain.

The working tree is the source of truth. This document is not
machine-checked against the code, so treat any specific constant or file
name as a pointer to verify. Sections about cryptography name exact
primitives and constants on purpose. In this document, "server" means the
Supabase project Whisper operates: its database, Row Level Security (RLS)
policies, trigger functions, and hosted edge functions.

Contents:

1. What Whisper is
2. The privacy model: what the server can and cannot see
3. Cryptography
4. The life of a message (end-to-end walkthrough)
5. Images and avatars
6. The client architecture
7. Accounts and authentication
8. The backend
9. Push notifications
10. Background work and app wiring
11. Groups
12. Daily Ups
13. How it is verified
14. Limits, trade-offs, and the honest security statement

Appendix A: file map
Appendix B: glossary

---

## 1. What Whisper is

### 1.1 The product

Whisper is invite-only in the strict sense: you can only talk to people who
have accepted a friend request. There is no public directory, no phone-number
lookup, and no pre-existing identity to import. An account is either a
**username + password** or an opaque **whisper token** (a random 64-hex string
that *is* the credential — lose it without the access-file or vault backup
and the account cannot be logged into again).

Feature surface at 1.1.8:

- **1:1 chat:** text, images with disappearing timers from one minute to
  180 days, replies, reactions, read receipts, typing and presence, in-chat
  search, clear chat with undo, per-chat muting, and blocking. Every message
  uses end-to-end encryption on a Signal-style session protocol (§3).
- **Groups (shipped in 1.1.8):** up to 12 members with owner, admin, and
  member roles. Group history is an admin-signed event log that each client
  verifies. Membership changes, polls, mentions, invites, and permission
  changes are events in that log. Messages fan out pairwise: each member
  copy is sealed through that member's own 1:1 session with the sender (§11).
- **Daily Ups (shipped in 1.1.8):** 24-hour photo stories posted to up to
  96 friends at once, capped at 5 per UTC day per poster, with optional view
  receipts and a six-emoji reaction set. Photos are stripped of GPS (Global
  Positioning System) and Exchangeable Image File Format (EXIF) metadata
  before they leave the device (§12).
- **Cross-cutting:** offline-first history from a local encrypted store, with
  queued sends. Push notification payloads never carry message content.
  Screenshot protection has a server-gated bypass for accessibility cases.
  The app also provides QR and safety-number key verification, account
  deletion that wipes server and device data, and an access-file backup for
  credentials (never key material).

### 1.2 Design principles

These principles explain most specific decisions later in the document.

1. **The server is untrusted for confidentiality. The design assumes two
   adversaries.** A malicious client is fenced by Row Level Security (RLS)
   and triggers. These are server-enforced invariants that a foreign user or
   a modified app cannot bypass. A malicious operator bypasses RLS by
   definition because they run the database. The defense against an operator
   is cryptography alone: sealed payloads and client-verified signatures the
   operator cannot forge (§2.1). Postgres may store ciphertext, user IDs,
   timestamps, and rows in `friends`. It must not store anything else that
   could reveal content. A rule or client bug can leak presence and
   topology. It cannot leak plaintext.
2. **Fail closed.** When verification is ambiguous (a bad signature, an
   unknown key, an unparseable event, a missing one-time prekey), the design
   refuses the action instead of downgrading. The one deliberate escape
   hatch is the legacy v2 envelope fallback for chats where a ratchet
   session cannot be established. Section 3.2 describes it precisely and
   notes that repeated failures block it.
3. **Report degradation instead of losing messages silently.** When a
   ratchet loses part of its history because a peer was offline longer than
   the out-of-order window allows, the message renders as an explicit locked
   placeholder. It does not render as garbage and it does not crash. A group
   whose event log cannot be fully verified is flagged "degraded" in the
   chat and in its info screen.
4. **Ciphertext on disk.** `whisper_messages`/`whisper_outbox` hold ciphertext
   only; opened incoming messages additionally keep a Keystore-sealed local
   copy (the plaintext vault, §6.2) that is never uploaded. Decryption happens
   per render or on demand. Ratchet snapshots on disk are wrapped with a
   Keystore AES key.
5. **The server sees topology, not content.** Notifications are wake pings.
   Name keys are stripped on third-party hops. Image hosts receive opaque
   PNGs. Section 2 lists the metadata that remains visible.

---

## 2. The privacy model: what the server can and cannot see

This is the section to internalize first. Everything else in the design
follows from this split.

### 2.1 The adversaries the design assumes

| Adversary | What the design denies them |
|---|---|
| **The backend operator** | Message/poll/story content and keys. The operator can always bypass RLS (they run the database), so the defense against them is cryptography, not policies — sealed payloads and client-verified signatures they cannot forge (§11.1). Honest residuals the operator *can* do (December 2026 internal audit, finding C1): (a) they serve profiles and key bundles; the X3DH identity key (IK) and group signer are **pinned per peer** since the Dec 2026 follow-up (TOFU at first handshake/bundle, fail-closed REJECT on any later change, safety numbers/QR composite over ECDH+IK+signer) — so a re-handshake substitution is detected and blocked. The residual window is first contact (including first bundle after upgrading): pins learned then are TOFU, i.e. pinned to whatever the operator served at that moment; only having verified in person before that moment removes the operator from that path. (b) they can withhold, delete, or truncate server rows undetectably — e.g. hide the tail (or a middle entry) of a group event log so a sender keeps sealing to a removed member. Censoring is a residual, not a confidentiality break (§14.4). |
| **A network adversary** | Everything on every hop: DB connections run over TLS, edge calls over HTTPS, and push payloads are either Web-Push-encrypted or name-scrubbed to IDs (§9). |
| **A malicious friend or group member** | A legitimate protocol participant who can read their own copies, screenshot them, and forward them — that is inherent and this design does not pretend otherwise (screenshots are a product surface, §11.7, not a security boundary). What they cannot do is open anyone else's legs (per-member keys), forge group events (signatures), or resurrect content the poster deleted. |
| **A thief with the device** | Nothing, if the device is unlocked and the app open — the app state *is* the plaintext window. Honest consequence: the ratchet's forward secrecy does not undo already-received traffic from a device compromise, because out-of-order tolerance deliberately persists consumed message keys (§3.4). Keystore-held keys are generated in the TEE and never exportable in plaintext — but the wrapping key has no user-authentication gate, so code running in the app's context while the device is unlocked can unwrap session state. The protection is against *keystore extraction*, not against local app compromise; the latter is the same residual the forward-secrecy honesty above covers. |
| **A repackager** | Not anymore than the build gate makes them (§8.3) — that gate is an availability speed bump, not a trust boundary. |

**Non-goals, stated as non-goals:** Whisper does not defend against metadata
analysis. Who talks to whom, when, how often, who is online, and who read what
are all visible to the operator by design — they are the feature model
(presence, receipts) and the routing model (§2.2). There is no cover traffic,
no batching to obscure timing. A friends-only messenger that hid its social
graph from its own operator could not deliver envelopes at all.

### 2.2 What the server can and cannot see

**Never visible to the server (and therefore to anyone but the endpoints):**

- Message and image content. All of it is ciphertext until the recipient's
  device opens it.
- Private keys. Keystore-bound hardware keys never leave the device. Software
  private halves (session keys, prekey halves, ratchet snapshots) never reach
  the server in any form either — the server stores only their *public*
  halves, while the private halves sit on-device wrapped with a Keystore AES
  key.
- Group message text, poll votes, mention targets — group payloads are the
  same wire frames as 1:1 messages, sealed per member.
- Story photo bytes and their AES keys — stories carry one sealed descriptor
  per friend; the database sees opaque descriptor buckets.

**Visible to the server by design:**

| Data | Why it must be visible |
|---|---|
| User IDs, timestamps, ciphertext, its marker column | Delivery requires routing and ordering |
| Usernames, display names, avatars, bios | Profiles are the address book |
| The friend and block graph | Friendship is the access-control primitive ("friends-only messenger") |
| Who talks to whom (1:1 chat rows; group membership rows) | You cannot route encrypted envelopes without a recipient list |
| Read receipts, typing signals, last-seen presence | Features, explicitly unconditional |
| Reaction rows (emoji + user) | Features |
| Prekey public halves and signatures | Session establishment |
| Push targets (endpoint + Web Push binding keys) | Delivery of wake pings |
| Group event log with admin signatures | It is by definition a public-in-group list of membership facts |
| Story state machine, quota counters, receipt/reaction presence rows | Enforcement and features |

The consequence, stated plainly: the operator of the backend knows the social
graph — who is friends with whom, who is in which group, who is online and
when. What the operator cannot do is read, forge, or reorder message content:
ciphertexts are sealed with keys the server never sees, and every
membership/permission fact that content cryptography relies on is
independently signed by device keys the server does not control.

Three nuances worth calling out:

- **Usernames reveal pairs.** A 1:1 chat row identifies both participants and
  their row timestamps; an observer with database access can infer
  conversation patterns. This is inherent to a friends-only model and is
  documented rather than hidden.
- **Push pings split by carrier.** The embedded FCM fallback receives
  wake pings whose entire payload is RFC 8291-encrypted Web Push (ciphertext
  only). An external distributor's server (ntfy, NextPush) must see *some*
  routing body; for those targets, the edge function strips every
  human-readable field — names of senders, groups, inviters, story posters —
  and sends IDs and event kinds only. The receiving device rebuilds the
  human parts from its own local caches. So a third-party distribution server
  learns "device X was pinged because of event kind Y in entity Z", and
  nothing about humans or content.
- **Image hosts see opaque PNGs.** Sealed containers (chat images, group
  pictures, stories) re-encode ciphertext into lossless PNG pixels, so the
  hosting service sees noise, not a picture. The one deliberate exception is
  avatars, which are real pictures under key-derived obfuscation (§5).

---

## 3. Cryptography

### 3.1 Keys on a device

Whisper has a deliberately split key hierarchy. Two long-term identities live
in AndroidKeyStore (generated there and never exportable in plaintext;
hardware-backed where the device offers a TEE/StrongBox — key generation does
not require a security level, so on devices without secure hardware these keys
can be software-backed; the December 2026 audit finding M8 tracks requesting
StrongBox with fallback and recording `KeyInfo.isInsideSecureHardware`):

- An **ECDH identity** on the P-256 curve — the long-term "envelope identity"
  used to seal and open v2 static envelopes. Rotated on a 30-day schedule
  (with up to 6 hours of jitter, so all devices on an account do not rotate in
  the same minute), through a staged procedure: a new key is generated, its
  public half is published, the alias pointer is atomically committed, and
  only then is the old key destroyed. A startup "canary" self-check verifies
  that the identity is still usable, so a keystore repair or a restore that
  damaged it is detected, never silently reset.
- A **signing identity** (P-256, ECDSA) — the device certificate used to sign
  prekey material in 1:1 and, in groups, to sign the group event log. This key
  is per-install: it is regenerated when the app is reinstalled. Groups take
  that into account with a signer-history mechanism (§11.1) that preserves the
  validity of history signed by earlier installs of the same account.

Software keys (stored encrypted with the Keystore AES wrapper, and therefore
disk-resident but hardware-gated) sit on top:

- An **X25519 identity key** — the modern, constant-time curve used by the
  session protocol.
- A **signed prekey (SPK)**, rotated weekly, whose public half is signed by
  the P-256 signing key so nobody can substitute it.
- A pool of up to **50 one-time prekeys (OPKs)** — freshly generated, signed,
  published, and consumed one per session setup.

This division is intentional. Keystore keys guard trust and long-term
identity; software session-level keys cost milliseconds per handshake and gain
forward secrecy; the wrapper key ensures that nothing on disk is usable
without the device's Keystore (hardware-backed where the device provides it —
but the wrapper key has no user-authentication gate, see §2.1).

### 3.2 Two generations of the protocol

1:1 content travels in one of two shapes, negotiated per chat:

- **v2 static envelopes** — one JSON object carrying AES-256-GCM ciphertext
  under a key derived from the sender's *static* ECDH identity and the
  recipient's pinned identity key (multi-key envelopes allow several
  candidate keys for rotation tolerance). It is self-healing across key
  rotation and device reinstall. Its weakness: **no forward secrecy** — the
  compromise of either identity key exposes all v2 traffic ever sent between
  the pair; the 30-day rotation cycle bounds that window.
- **v3 ratchet frames** — Signal-style Double Ratchet messages, with an X3DH
  handshake on the first frame. Every frame is sealed under its own advancing
  symmetric chain. Honest scope of its forward secrecy: it defeats a *later*
  compromise of long-term identity keys and, once an attacker loses device
  access, frames derived after that point. It does **not** offer
  snapshot-resistance on a live device, because out-of-order tolerance
  deliberately persists consumed message keys (§3.4) — a full snapshot of the
  running app can decrypt already-received traffic.

The negotiation policy lives in a pure, fully-tested decision module
(`WireProtocol`): new contacts and live ratchet sessions use v3; an
establishment failure cools down v3 attempts for 30 seconds (so a transiently
unreachable prekey pool does not loop); a peer **proven** envelope-only
(proven-version 2, recorded durably with a 7-day TTL — envelope receipt alone
never proves it, only a pre-v3 bundle shape does, the FIX-1 rule) skips v3
attempts until that proof expires. Three consecutive handshake failures with
no working session block the fallback outright ("Handshake repeatedly failed
(3x) — blocked insecure fallback"), because a persistent failure is
indistinguishable from an attack; the failure count and last-attempt stamp are
persisted install-wide so the block survives process death (Dec 2026 audit
A-5). Proven-v3 peers never silently degrade to v2; a broken ratchet session
surfaces as an error, and the user is told rather than downgraded through a
weaker protection state.

A historical "insurance copy" (a v2 backup riding inside a v3 frame for
unsent-queue robustness) existed in older builds. It is decode-only: modern
frames never carry it, and rows past a setup cutoff (2026-12-01) that still do
are rejected rather than interpreted, since a post-cutoff insurance copy can
only be a replay or forgery.

### 3.3 Establishing a session: X3DH

Session setup follows the X3DH pattern from the Signal specification. The
initiator fetches the peer's **bundle** (identity binding, signed SPK, and one
OPK) from the `whisper-bundle-fetch` edge function and verifies it locally: the
identity binding must match the pinned trust state, and a bad SPK signature is
a hard, loud failure surfaced as key-change UI — never a silent acceptance. It
then computes three Diffie-Hellman
shared secrets (identity→SPK, ephemeral→identity, ephemeral→SPK), plus a
fourth through the consumed OPK when one is available.

KDF framing: one 32-byte `0xFF` pad is **prefixed once** to the concatenation
of the DH shared secrets (Signal-spec framing: `0xFF‖DH₁‖DH₂‖DH₃‖DH₄?`), run
through HKDF-SHA256 with a zero salt and info string
`WhisperX3DH-v1`, yielding a 32-byte root session key and a session ID that
both sides derive identically (the ID is what binds every later frame to the
session). The handshake header `{ik, ek, spkKid, opkKid}` rides on the first
outgoing frame.

The responder recovers its SPK and OPK private halves by key ID and recomputes
the same key. A missing OPK private half is a hard error — this exact path,
when mishandled silently in an earlier build, produced divergent keys and
permanently locked chats, which is why the rule is fail-closed today.

### 3.4 Forward secrecy: the Double Ratchet

After the handshake, every frame advances a Double Ratchet:

- **Root chain** (HKDF, info `WhisperRatchetRoot`) turns a new DH agreement —
  re-established whenever the peer rotates its ratchet identity — into the
  next chain root.
- **Message chain** (HMAC) turns a chain key into a per-message key with
  separating domain tags (`0x01` for the message key, `0x02` for the next
  chain key).
- Headers carry `{dhPub, pn, n}` and the AEAD rules bind the header bytes plus
  participant IDs (sender|receiver — the session id itself is NOT in the AAD;
  widening it is deferred to a v4 wire version, audit M13) — a forged or
  misrouted header is detected as an authentication failure before any key
  state moves.
- Decryption is **copy-commit**: state is advanced on a trial copy and only
  committed after AEAD verification succeeds. A forged header or tampered
  ciphertext therefore advances no chain and triggers no DH step — the state
  is snapshot-identical before and after the attempt, and this property is
  guarded by the security-test suite.
- **Out-of-order and replay tolerance:** up to 400 skipped (unused) message
  keys are held per chain with *no eviction* — a message further away than
  that window fails loudly instead of discarding honest keys under pressure from
  a flood. Consumed message keys are **retained, not erased**, so that a
  duplicate delivery re-opens the same frame — within a bounded FIFO of 400
  keys per session (same constant as the skipped window). Both collections
  persist with the session snapshot, so offline catch-up and duplicate
  deliveries survive process death.
- **What is on disk:** the entire session snapshot (X3DH secret, ratchet
  state, all skipped and consumed keys) is serialized and wrapped with the
  Keystore AES wrapper before being written. The honest framing of forward
  secrecy here, given that choice:
  - A full device compromise *can* decrypt already-received traffic (the
    snapshot plus the ciphertext-only Room cache is enough), and an attacker
    who has stolen the chain state keeps decrypting captured traffic until
    the next DH ratchet step brings in a fresh secret they lack.
  - A later leak of long-term identity keys never retroactively opens
    ratchet traffic.
  - "FS protects future traffic" is post-compromise protection, not snapshot
    resistance.
  Retention is bounded (the 400-key consumed window above), so that window is
  also how far back a re-open can reach; beyond it the honest locked
  placeholder applies. The render path memoizes decrypted text in memory, so
  ordinary scrolling does not depend on key retention. That memo covers
  *received* frames only. A device's own sent frames are re-rendered from the
  persistent self-read store described in §3.9, not from the ratchet: the
  sender never keeps the receive keys that would open its own ciphertext.

Unrecoverable gaps raise `WhisperRatchetLostMessage`, rendered as an honest
locked placeholder: "this message could not be opened because part of the
session history is missing." If the gap is the one kind that cannot catch up
(far-future counter beyond the window), the client additionally fires a fresh
handshake at most once per 30 seconds per peer and tells the user to ask the
peer to resend; other losses wait for the server to deliver the missing
frames, and the placeholder survives until then.

### 3.5 Wire formats

| Generation | Stored in | Shape |
|---|---|---|
| v3 ratchet frame | `messages.content`, marker `content_iv = "v3"` | `{"v":3,"sid","dh","pn","n","ct", "x3dh"?}` — one JSON per frame; `x3dh` rides only on the handshake frame |
| v2 envelope | `messages.content`, marker `content_iv = NULL` | `{"v":2,"k":[{"kid","iv","ct"}], "ik"?, "x3dh"?}` — the sealed body is a multi-key envelope over the static identities |
| v1 (legacy, decode-only) | `messages.content` + a separate `content_iv` column | raw base64 ciphertext with a standalone IV |

Notes that matter for interop reasoning:

- A **key ID** is the first 8 hex characters of SHA-256 over the base64 public
  key — no registry, purely derived.
- The sender's public key rides **inside** the envelope as `ik` so delivery
  never depends on the freshness of a profile row; receiving tries every
  candidate key, plus the in-band key on a probation basis (it is never
  adopted as trust on its own).
- Senders seal only to the pinned key plus keys provably chained to it by a
  rotation certificate — an "unproven new server key" gets dropped, and the
  send fails loudly with a key-change warning rather than sealing to a key
  nobody verified.
- AEAD association data is direction-sensitive: `whisper-message-v1` plus
  sender ID and receiver ID is bound into v2 ciphertext, so a message stolen
  from chat A cannot be replayed into chat B. Attachments use
  `whisper-attachment-v1`. Message size cap is 8,192 characters; clients whose
  rows predate the AAD era decrypt through a legacy fallback only for rows
  created before a cutoff date (2026-09-01), and the fallback itself has an
  administration-controlled retirement timeline.

### 3.6 Key trust: fingerprints, safety numbers, rotation certificates

Key verification is the piece a user actually interacts with, so the rules
matter more than the hashes they live in:

- **Trust anchors (composite, Dec 2026 C1):** three identities are pinned
  per peer on first use — the P-256 ECDH envelope key, the X25519 X3DH
  identity key (IK), and the protocol signer cert (plus its history set). Any
  pinned component differing on a later handshake is a hard REJECT (blocked
  marker, key-change UI, sends blocked across all transports) until the user
  manually accepts/re-verifies. Manual re-pin clears the blocked marker;
  bundle-less peers (no binding/SPK ever published) accept ECDH-only.
  A signer already in the pinned history is not a substitution (the IK pin
  still anchors), and ROTv2 certs verify against current OR historical
  pinned signers with stale-past tolerance (monotonic counter is the replay
  defense). Verify/Accept pins the exact reviewed snapshot (zero network at
  tap time); bundle classification is reason-aware (404 = absent, SPK
  signature failure = hard fail for Verify, transport = retryable), and
  manual re-pin atomically clears stale component pins, the blocked marker,
  the failure streak, and the peer's ratchet session. ensurePublished
  self-detects an incoherent own bundle (binding/SPK signer mismatch) and
  forces SPK rotation in the same run. Sends heal-then-recheck in the same
  call (`resolveSendTrust`: same-install, cert-chain with one lookup retry,
  stale marker vs verified bundle) so healable states never toast-and-drop;
  genuine failures surface as a failed bubble with inline Retry (text kept in
  VM memory only), trust refreshes before anything is shown, the CHANGED
  banner carries a one-tap Update (reviewed-snapshot pin), cert-chained
  rotations adopt silently with no chat banner, and hub/chat first paint is
  skeleton-gated from the first frame with parallelized loads. Pins land only after proof: responder IK after successful frame
  AEAD, initiator bundle after DH + session save. The SPK is not pinned
  (weekly rotation); its authenticity is transitive through the pinned
  signer. Same-install peers (own IK+signer, known local account ids only)
  refresh pins by definition (§3.9 rule unchanged).
- **Safety numbers / fingerprints:** the COMPOSITE identity fingerprint —
  SHA-256 over domain-separated ECDH+IK+signer public keys (`WHISPER-ID-v2`,
  length-prefixed) — rendered as eight groups of four hex chars, surfaced in
  the profile tab, verifiable via QR v2 codes (`whisper-verify-v2:`; v1
  ECDH-only codes are parsed and distinctly rejected). Verification state is
  composite: ECDH verified flag AND verified IK/signer matching the pins.
- **Key change is fail-closed.** If the pinned identity and the current
  published key differ, the chat is read-only with an explicit key-change
  banner until the user takes action. Automatic re-acceptance uses a
  **rotation certificate** — `ROTv2:<prev>:<new>:<counter>:<timestamp>`
  signed by the peer's stable protocol signer (the ECDH key itself is
  agree-only and cannot sign), verified against the signer pinned with the
  peer's ECDH pin, with a monotonic anti-replay counter and a 90-day
  persisted-cert window. Peers the user explicitly verified always
  re-verify manually even with a valid cert. (History: the pre-Dec-2026
  wiring minted signer-domain certs signed by the new signer, never
  threaded counter/ts, and kept a dead v1 path — all deleted/fixed in the
  Dec 2026 follow-up; ECDH rotation now mints before switching and
  publishes key+cert+counter+ts atomically, §3.7.)
- The same trust store maintains the counters used for anti-replay, so a
  spoofed cert replayed weeks later neither verifies nor advances the counter.

### 3.7 Key management: prekeys and rotation

The prekey manager publishes the identity binding to the server, rotates the
signed prekey weekly, tops the OPK pool up to 50, and keeps every private half
Keystore-wrapped on disk, so process death cannot strand half-prepared
handshakes. Static-identity rotation publishes a ROTv2 rotation
certificate (signed by the protocol signer BEFORE the switch, published
atomically with the new key) consumed by every peer's policy engine —
see §3.6 for the verifier contract. A process-local
diagnostics buffer (last 60 protocol events, IDs and key material scrubbed)
aids support diagnostics without logging secrets, and its Logcat mirror is
debug-builds only. Release-build log hygiene: `WhisperErrorMapper` logs only
the exception class, HTTP status and a sanitized error token (debug builds
keep the full stack trace), and Whisper logging sites were swept in
December 2026 to stop passing throwables/raw exception messages to Logcat
in release (finding H7) — any new `Log.*(…, throwable)` in `data/whisper`
is a regression.

### 3.8 The self-leg: how you receive your own group messages

One gap the 1:1 machinery cannot solve on its own: in group fan-out the
*sender is always one of the recipients* (their own copy is what renders their
history on this device, from the server rows, without a plaintext cache).
That leg cannot ride the normal ratchet path, because session establishment
fetches the peer's prekey bundle from the edge — and the edge refuses
self-bundles by contract (`WhisperSelfLegCrypto` exists to close exactly this
gap; without it every group send would fail on its own leg first).

Design, deliberately degenerate — one fresh session per frame:

- A **per-install X25519 anchor keypair** is generated once. To be precise
  about what "Keystore" means here (the same nuance as every wrapped secret
  in §3.1/§3.4): the anchor private is an ordinary *software* X25519 key; its
  wrapped form lives in this module's own preferences, wrapped by the shared
  Keystore AES key of §3.1, and it is unwrapped into memory whenever a
  seal/open runs. A dedicated anchor (rather than the live signed prekey)
  means weekly SPK rotation and OPK consumption can never orphan an
  already-sent self frame.
- Each frame gets a **fresh random 32-byte session key**, anchored through
  the standard ratchet initiator (DH'd against the sender's own anchor
  public key) and opened by rebuilding the responder from the same raw
  session key plus the anchor private — X25519 symmetry makes both halves
  derive identical chains, so the frame opens on the first receive key. No
  ratchet state advances or persists on open, so re-rendering cached history
  reopens the row deterministically forever. Honest note on the
  construction: since the per-frame key is persisted anyway (the point is
  permanent re-openability), the DH-to-anchor adds no extra secrecy property
  beyond what the wrap provides — the ratchet framing is reused for its
  AEAD/AAD machinery and key symmetry, which are already correct and tested.
  An equivalent design (a Keystore-wrapped per-install AES key with
  groupId/seq bound into its AAD) would work equally well; that is a
  simplification candidate, not a security gap.
- Each per-frame key is persisted **Keystore-wrapped** in the module prefs
  (`sk:<uid>:<sid>`, one small blob per frame), bounded by pruning at
  **2,000 keys per user** (oldest first; pruned frames' self copies become
  unreadable, matching the accepted local-history trade-off). The account
  wipe (§7) clears the deleted account's `sk:` keys via `clearForUser`; the
  per-install anchor private intentionally survives (deleting it would
  orphan every other account's self frames on the install, and without the
  deleted account's sk keys the anchor alone opens nothing of theirs).
- Session IDs carry the `sg1-` prefix and the open path refuses anything
  else, so a genuine peer frame can never be demoted into this path.

Honest properties: there is **no forward-secrecy chain across self frames**
(each frame's key is independent — that is the point, it buys permanent
re-renderability), and reinstall or data wipe locks past self frames with no
server fallback, same parity as the 1:1 "reinstall loses old sealed frames"
posture.

### 3.9 The locked-message field report and its fix (October 2026)

The October 2026 field report was that 1:1 history could render the locked
placeholder — the localized `st_Whisper_Locked_Message` ("This message can no
longer be decrypted on this device") — for every row, that the user's own
messages flickered locked and then showed their text, and that switching
accounts locked everything. Those were three independent failures collapsing
into one user-visible line, and all three are now fixed in the working tree.
The distinction still matters in the rest of this document: "locked" is only
honest for genuinely unrecoverable history (§3.4), never for "not read yet".

**Failure 1: own sent v3 text had no persistent self-read path.** The Double
Ratchet is send-only on the sender's side: the device keeps the chain that
*produced* the frame, never the receive keys that would open it. Re-rendering
a sent text row depended entirely on `WhisperRepository.sentV3PlaintextMemo`,
an in-process 1,000-entry LRU written at send time and never persisted, while
Room stays ciphertext-only (§6.2). After process death or LRU eviction a sent
v3 row had no re-read path and rendered locked permanently.

*Fix: the persistent self-read store (`WhisperSelfReadStore`).* At send time
the plaintext is sealed with the hardware-backed Keystore AES key
(`WhisperCrypto.wrapWithKeystoreAes`) and written to the Room table
`whisper_self_read` (introduced in AppDatabase schema v66; since the v69 split it
lives in `toolz_whisper_db`, WhisperDatabase schema v4 since Dec 2026), which itself lives inside the
SQLCipher-encrypted database — double-protected at rest, and never the
peer-facing ciphertext. The sealed payload is `SR1|messageId|plaintext`, so a
blob cannot be swapped onto another message; rows are keyed by
`(ownerId, messageId)` with a SHA-256 `contentHash` of the wire
ciphertext, which is how conversation previews (the `get_conversations` RPC
carries no message id) resolve their own last message. Retention is bounded at
1,500 copies per owner. The read paths preload the conversation's own rows in
one indexed query (`getMessagesFlow`, `getMessages`) and consult the in-process
memo first; realtime echoes and previews use a single targeted lookup.
Deleting a message, clearing a history, or a tombstone also forgets its copy;
sign-out keeps copies (the account must still render its history when it signs
back in) and account deletion wipes them.

**Failure 2: the locked placeholder was also the first paint.** The Room flow
emits ciphertext rows and decrypts on read, so an own row whose memo was
written a beat after the emission landed painted the locked marker first;
`ChatMessageMerger` then healed locked → plaintext on the next emission, which
is exactly the reported flicker. The realtime echo of an own row took the
normal decrypt path, which can never open the sender's own frame.

*Fix: write before the network insert, resolve own rows first.* `sendMessage`
now writes the memo and the sealed self-read copy **before** the network insert
(and before the queued/offline path's Room insert), so neither the echo nor the
first Room emission can beat it. `decryptRealtimeMessage` and the conversation
preview paths resolve an own row from the memo/self-read copy before any
ratchet work. The merger's locked → plaintext healing rule stays as a safety
net for old rows, but new own sends no longer reach the locked state at all.

**Failure 3: stores were install-scoped, not account-scoped.** Room rows, the
`whisper_sessions/` snapshots and the key trust store were keyed by peer, never
by the signed-in account. Sign-out clears only in-memory caches (§7) and
deliberately leaves those stores in place, so two accounts on one device
shared one session snapshot per peer: whichever account advanced the session
last owned the file, and the other account's cached rows then failed AEAD and
rendered locked. The session store's recovery rule ("a corrupt file is treated
as absent") could not help — the file was valid, it simply belonged to the
other account.

*Fix: account-scoped session state.* Session files now live at
`whisper_sessions/<sha256(accountId)>/<sha256(peerId)>.json`; the in-memory
maps and the per-peer mutex are keyed by `(accountId, peerId)`; and each loaded
`Live` pins the account it came from, so a save that spans a sign-out can never
land in the next account's file. Sign-out calls
`WhisperSessionStore.clearMemory()`, which drops live ratchets, read-only
superseded sessions, the last-written cache, establish-failure counters and
desync markers while leaving the per-account files on disk.

Upgrading cannot lose existing sessions, and it cannot hand them to the wrong
account either. Pre-scoping builds wrote `<sha256(peerId)>.json` directly under
`whisper_sessions/` with no owner in the name, so adoption is **per peer and
lazy**: the first time an account opens a conversation with peer P, the file
for P is moved into that account's directory. Two accounts A and B on one
device chatting with *each other* own different files (`<sha256(B)>` for A,
`<sha256(A)>` for B), so both keep their own ratchet — the case a whole-
directory sweep broke, because it dumped every file, including B's session with
A, into whichever account happened to run first. A file for peer P found
inside account P's own directory is also reclaimed: that location can never be
legitimate (an account has no session whose peer is itself), so it can only be
the counterpart account's session for P. Already-mis-swept installs repair
themselves on the next open of the affected conversation.

One honest limit: if two accounts on one install have both chatted with the
same third peer P, the pre-scoping layout kept only one snapshot for P, so it
can be attributed to only one of them. The account that claims it keeps its
history; the other one has no session for P and re-handshakes on its next send.
That ambiguity is inherent to the old file name (it records the peer, never the
owner) — it is not introduced by the fix, and unlike the same-install pair it
cannot be resolved from the layout alone.

The other half of the same-install case is handshake acceptance. Two accounts
on one install share the device's **software X25519 identity** (the X3DH IK),
so the usual "peer identity changed ⇒ reinstall ⇒ accept the fresh session"
signal never fires between them. The first attempt at this fix compared the
wrong key — `WhisperCrypto.isCurrentPublicKey`, which is the hardware P-256
envelope identity, not the software X3DH key — so that branch was dead code and
the defect survived. The check is now
`WhisperPrekeyManager.isOwnIdentityPublicKey(header.ikPubB64)`.

Acceptance is **newest-session-wins**, not unconditional acceptance. The X3DH
header carries `ts`, the initiator's session-creation time. Accounts on one
install are sequential (only one is signed in) and share one clock, so there is
no genuine race: the session created later is authoritative on both sides. The
side holding the older session adopts the newer one; the newer side keeps it.
Equal timestamps fall back to the deterministic lower-session-id rule, and a
legacy header without `ts` uses that tie-break only. Unconditional acceptance
was wrong: each side ended up holding the *other's* session (A on S_B, B on
S_A), so both could read only their own outgoing messages.

Convergence must not destroy history. A rejected handshake is therefore
retained as a **read-only secondary session** under
`whisper_sessions/<sha256(accountId)>/alt/<sha256(peerId)>_<sha256(sessionId)>.json`
(at most three superseded sessions per peer), and every displaced primary is
demoted the same way. The receive path looks up the frame's `sid` in the
primary first and in these secondaries second, so a message the peer sent under
the losing session still opens — including the message that was already sent
before convergence. Secondaries are never used for sending and never cross
accounts. Sign-out drops them from RAM only — their per-account files stay on
disk so history still opens when that account signs back in — while account
deletion and a peer reset delete them.

If a frame arrives on a session the device cannot derive at all (a pure frame
on a session whose handshake never reached it), the store marks a per-account
**desync** for that peer. The next outbound send starts a fresh (strictly
newer) session, clears the marker, and the peer accepts it as above. The
marker is only set for rows at least as new as the live session, so
re-rendering old history can never churn sessions. Cross-device traffic keeps
the identity/tie-break rule unchanged.

The key trust store stays install-wide on purpose: a peer's identity key is a
property of the peer, not of the local account, so a TOFU pin recorded while
signed in as A remains valid and useful for B on the same device. What *must*
not cross accounts — the ratchet chains and the sent plaintext — is scoped.

**Honest residuals.** (a) Rows sent before this build have no self-read copy;
if their ratchet state is already gone they stay locked, and no update can
recover them. (b) Sign-out clears the sent-plaintext memo and every live
ratchet from RAM (§7), but the sealed copies remain on disk scoped to their
owner, by design. (c) The chat still does not render a separate "decrypting"
state, so a *received* row whose session has not hydrated yet can briefly show
the locked marker before its first successful decrypt; the merger heals it and
the pipeline now hydrates keys before emitting history, but the tri-state
render remains a future polish item. (d) A pure frame (no handshake) on a
session the device never derived stays locked: there is no key material to
recover, and re-encrypting history server-side is out of scope. The desync
reset heals *future* traffic only; the same-install retention above covers the
case where the handshake did reach the device.

---

## 4. The life of a message (end-to-end walkthrough)

This section ties the earlier pieces together. Follow one text message from
Alice's keyboard to Bob's screen.

**On Alice's device:**

1. **Compose.** Alice types. The composer carries a reply target, optional
   mentions, and message-length safeguards. Nothing has left the device yet.
2. **Seal.** On send, the repository asks the session module for Bob's
   session:
   - If a live v3 session exists, the message is sealed with the Double
     Ratchet under a mutex (one writer at a time per peer). The ratchet state
     is *persisted before the frame is released* — an on-send crash can cost
     delivery, never a usable chain.
   - If no session exists, the X3DH handshake runs first (fetching Bob's
     bundle, consuming one OPK if available) and the frame goes out with the
     handshake header.
   - If both fail after the block threshold, the send **fails loudly and
     nothing is queued — there is no ciphertext to queue.** The send error is
     explicit (v3-downgrade blocked / no key / repeated-handshake), shown to
     the user as a key-state problem, and retried by hand once the session or
     key state heals. The outbox never holds plaintext, and never pretends a
     send happened.
3. **Queue and deliver.** The sealed row enters the local outbox (FIFO,
   capped) with a client-generated UUID used for idempotent delivery: a
   retried send cannot double-post. A network-constrained scheduler with
   exponential backoff drains the queue; the database `INSERT` carries the
   sender ID, receiver ID, timestamps, and the formatted ciphertext. If the
   INSERT itself fails (offline, server error), the already-sealed ciphertext
   row goes to the outbox and is retried by the delivery scheduler — that is
   the queue-and-retry path, and it only ever applies after sealing
   succeeded. Once the server acknowledges the insert, the outbox row is
   settled — no further round-trip is needed for delivery.

**On the server:**

4. The row lands in `messages`. RLS ensures the sender owns the row and Bob
   (a friend) may select it. A content-hash replay guard refuses identical
   duplicate rows, and a block check refuses rows between blocked pairs.
5. An INSERT **database webhook** wakes `whisper-push-send`, which checks
   Bob's last-seen and his registered push targets. If Bob was seen in the
   last 60 seconds, it does nothing (the app is already alive); otherwise it
   sends a wake ping shaped by Bob's target type (§9). The ping carries IDs
   and event kinds; on FCM-fallback targets the whole ping is additionally
   RFC 8291-encrypted so even the carrier sees only ciphertext.

**On Bob's device:**

6. **Realtime lane.** If the app is open, a Supabase realtime subscription on
   the pair's postgres channel delivers the row in milliseconds; the row is
   decrypted through the unified pipeline (v3 frame → envelope → legacy) and
   appended to the bubble list. In-band sender keys can heal a rotated trust
   pin; a fresh non-v3 row from a session peer tears down the stale session.
7. **Or via wake ping.** If the app was closed, the ping contains nothing
   displayable — the client renders a generic content-free notification, and
   the human-readable content only ever appears once the app has opened,
   synced, and decrypted locally.
8. **Render.** The Bubble UI displays the decrypted content — or a locked
   placeholder if the history genuinely cannot catch up (§3.4). Own sent rows
   are resolved from the persistent self-read copy before any ratchet work
   (§3.9), so they no longer render locked after a restart or on an account
   switch. A *received* row whose session has not hydrated yet can still show
   the placeholder for one emission; `ChatMessageMerger` heals locked →
   plaintext on the next emission and never the reverse, so "locked" on screen
   is not proof of history loss. Read receipts, typing, and presence flow back
   over their own channels; reactions and deletes travel as their own protocol
   objects.

---

## 5. Images and avatars

All binary media share one philosophy: **seal on-device, host untrusted,
transport opaque containers.**

**The sealed-image container.** AES-256-GCM ciphertext is not stored as raw
bytes; it is *re-encoded* into a lossless PNG whose pixels carry the
ciphertext, with a `WZ1` magic header, version byte, and CRC32 (the pixel
shape defeats image-compressing hosts that re-encode "real" pictures; forced
sRGB defeats desktop/mobile premultiplication quirks). Caps: 5 MiB of cipher
bytes; decode capped at 8 megapixels (4 on low-RAM devices) with a
pre-decode bounds check against dimension-bomb images. Download side has an
https-only allowlist (the ImgBB image domains and
the project's own Storage folder), accepts a single redirect, and maps a
403/404 to an "expired/unavailable" state rather than treating it as a fault.

**Chat photos.** Compress on-device to a 1920-px long edge at JPEG quality 82
before sealing. Every recipient — plus a **self-addressed copy** — receives
their own sealed frame, so the sender keeps access to the photo even after
the peer rotates keys. Disappearing timers (60 seconds to 180 days) live
inside the reference payload; the local loader honors expiry and renders the
expired state without ever decrypting late bytes.

**Group pictures (avatars) and story photos** use a *fresh AES key per
image*; the key rides inside the admin-signed group event that publishes the
new picture URL, and inside the sealed Daily-Ups descriptor. Group pictures do
not use the ratchet at all, so they cannot perturb live sessions.

**Avatars.** Avatars are one deliberate exception, marked honestly: they are
**obfuscated, not end-to-end encrypted.** The obfuscation key is derived
from the owner's public identity, so *anyone with the public key* could
derive it; its job is to hide image bytes from the hosting provider and
casual third parties, not from holders of the (public) key. On-disk caches
(either for avatar or chat images) remain encrypted containers with
generation-scoped guards so a signed-out state cannot keep population artifacts.
The avatar loader also keeps a **bounded negative cache** (per URL, ten-minute
re-eligibility, wiped on sign-out): a permanently dead remote avatar (its
hosted image was deleted) is remembered as failed instead of re-hitting the
network on every re-render — the honest consequence is a silent
rendered-initials fallback for at most ten minutes after a transient outage
or reconnect. The sealed-bytes cache is bounded on both axes (32 entries /
8 MB in memory, 64 entries / 16 MB on disk), all disk I/O runs on
`Dispatchers.IO`, writes are atomic temp+rename, and the AES-open/bitmap-decode
step runs on `Dispatchers.Default` so a cold avatar can never stall a frame.
A `prime()` that races a sign-out is discarded instead of re-seeding the cache.

---

## 6. The client architecture

### 6.1 The repository layer

`WhisperRepository` is the load-bearing orchestrator: one singleton-facing API
for send, receive, realtime, friends, profiles, reactions, and deletes. It
defines the protocol constants (8,192-char cap, image expirations from 60
seconds to 180 days, a 30-second/1024-ID dedupe window for realtime events,
up to 6 realtime resubscribes at least 2.5 seconds apart, 8-second typing
freshness, 256-px avatars, 5-minute profile cache) and delegates:

| File | Role |
|---|---|
| `WhisperRepository.kt` | core orchestration: health, send, receive, realtime, deletes, images |
| `WhisperRepositorySocial.kt` | friend requests, blocks, discover (paged + quota), hide/mute |
| `WhisperRepositoryProfile.kt` | profile CRUD, avatar hosting, username availability |
| `WhisperRepositoryGroups.kt` | the entire group plane: event log, sealing, receipts/reactions, offline outbox |
| `WhisperRepositoryStories.kt` | the Daily Ups plane: publish, sync, receipts, local expiry (§12) |
| `WireProtocol.kt` | pure negotiation + key-change decisions, no I/O — fully unit-tested |

Send/receive are the heart of §4 and do not need repetition here. Two pieces
of the *health* machinery are worth naming:

- **Identity republish:** startup verifies that the local identity matches
  what the server has, repairing a divergent row before anything else writes.
- **Prekey health:** failed prekey publishes retry later. An **exhausted
  peer OPK pool does not block anything**: establishment proceeds with the
  three DHs and no OPK factor (§3.3 is explicit that the OPK slot is
  optional), and a received handshake that *names* a consumed or
  no-longer-held OPK hard-fails (§3.3's missing-OPK rule). There is never a
  silent acceptance on either branch — but "empty OPK pool → envelope
  fallback" is *not* what happens, and this document no longer claims it.

### 6.2 What lives on the device

Local state is split across purpose-built stores, all read in full by the app
(so the picture below is the complete on-device footprint):

| Store | Holds | Notably does NOT hold |
|---|---|---|
| Whisper Room (`toolz_whisper_db`, schema v4 since Dec 2026; split out of `toolz_db` in AppDatabase v69) | ciphertext-only messages (latest 500; conversation reads are served by the `(senderId, receiverId, sortEpoch)` index added in schema v68), delete-for-me tombstones, FIFO outbox (cap 100, 200-entry drop ledger), group/story caches, self-read copies and the incoming plaintext vault | plaintext before render; no key material; the whole database is excluded from cloud backup and device transfer |
| `whisper_sessions/` | one wrapped session snapshot per peer+account under `<sha256(accountId)>/`, plus read-only superseded sessions under `<sha256(accountId)>/alt/` (also the per-peer in-memory factory caches) | anything that cannot be Keystore-wrapped |
| Self-read store (`whisper_self_read`, Room v4) | the user's OWN sent plaintext, sealed with the Keystore AES key as `SR1\|messageId\|plaintext`, keyed by `(ownerId, messageId)`, with a SHA-256 hash of the wire ciphertext for previews; capped at 1,500 rows per owner | peer-facing ciphertext; incoming messages; anything readable by another account |
| Incoming plaintext vault (`whisper_plaintext_vault`, Room v4 since Dec 2026) | plaintext of messages this device has already opened, sealed with the same Keystore AES key as `PV1\|messageId\|plaintext`, keyed by `(ownerId, messageId)`, with a SHA-256 ciphertext hash for previews; capped at 20,000 rows per owner | ciphertext it never opened; peer-facing ciphertext; anything readable by another account |
| Key trust store | pinned/verified ECDH+IK+signer identities, verified flags, rotation counters, proven-version + establish failure/attempt state | private halves |
| Mute/hidden-chats/delete-for-me/undo/preferences stores | UX state with expiries (24h eviction for delete-for-me, 30s undo window, hidden chat auto-return) | — |
| Daily Ups seen store (`whisper_story_seen`) | opaque `storyId → expiresAtMs` pairs for device-local ring state, capped at 512, expired entries filtered on load and pruned on refresh/write | who viewed what; account id; media or keys |
| Daily Ups preferences (`whisper_daily_ups_prefs`) | account-keyed close-friends id set (device-local, never uploaded) + two toggles (show viewers, save to device); one key prefix per account so a sign-out cannot hand the list to the next user | names, avatars, descriptors, or any server-synced copy |
| Access-file backup (`WhisperAubupManager`) | credential-only payload (username, auth type, credential, display name). New files are a versioned `TOOLZ-AUBUP/2` envelope (PBKDF2-HMAC-SHA256 + AES-256-GCM, app-bound); legacy raw-Base64 files remain readable. Public Downloads via MediaStore is replaced idempotently per display name (no `name (1).enc` accretion), superseded pre-existing duplicates are swept on save and daily, atomic scoped mirror | session/ratchet state, key material — never |
| Sealed image disk caches | encrypted containers keyed by URL hash, generation-guarded | plaintext pixels |

**Backup boundary.** Android Auto Backup is file-level, so Whisper tables were
moved out of `toolz_db` into the dedicated SQLCipher database
`toolz_whisper_db` (`WhisperDatabase`). That file (and its `-wal`/`-shm`) is
explicitly excluded in `backup_rules.xml` and in both the cloud-backup and
device-transfer sections of `data_extraction_rules.xml`. The manifest currently
sets `android:allowBackup="false"`, so backup is disabled app-wide; the split
keeps Whisper out even if backup is re-enabled or an OEM migration path honors
the extraction rules. The same rule files also exclude
`toolz_vault_prefs.xml` (SQLCipher passphrase store) and the remaining
Whisper prefs (`whisper_saved_accounts`, `whisper_daily_ups_prefs`,
`whisper_device_identity`, `whisper_notified_msg_ids`) — completing the set
the Dec 2026 audit (M7) found missing; safety still rests on
`allowBackup="false"` while that holds. Upgrading installs are
handled once by `WhisperLegacyImporter`: it copies every row into the new
database in one committed transaction, then deletes the legacy rows with
`PRAGMA secure_delete = ON`, drops the now-unmanaged legacy tables and
checkpoints `toolz_db` so freed pages (and old `-wal` frames) cannot carry
metadata into a backup. The importer is idempotent and retries on the next
launch if anything fails, so no history is lost. The copy/delete/drop and
checkpoint are synchronous because they gate correctness; only the
space-reclaiming `VACUUM` (a full-file rewrite that can take seconds) is
handed to an IO coroutine a few seconds after startup, since the split runs
during Hilt injection on the main thread. A debug build logs the row count and
elapsed milliseconds of the one-time split, which is the device-verifiable
cost signal.

A scoping note on that table, because the row titles hide it. Whisper state is
split by *what it is*, not uniformly by account. Room message rows are filtered
by `senderId`/`receiverId`; session files are namespaced by
`sha256(accountId)`; the self-read store is keyed by `ownerId`; the key trust
store stays *install-scoped* on purpose, because a peer's identity key is a
property of the peer rather than of the local account (§3.9). The in-process
`sentV3PlaintextMemo` remains a 1,000-entry LRU keyed by message ID and is
cleared on sign-out; it is only a hot-path cache in front of the sealed
self-read rows, not the durable copy.

The Room outbox and delivery scheduler work together: FIFO delivery of
ciphertext-only rows, duplicate-delivery detection (a server replay guard),
exhausted attempts into the drop ledger, and WorkManager-side 15-second
exponential backoff. The network-constrained immediate scheduler covers the
common "send while online" path in one step.

### 6.3 Access files, protected backups, and cross-device history

**Access files (`TOOLZ-AUBUP/2`).** The credential-only access file is now a
versioned, self-describing envelope rather than raw Base64. The text format is
`TOOLZ-AUBUP/2` + base64url(nonce) + base64url(ciphertext), and the payload is
encrypted with AES-256-GCM under a PBKDF2-HMAC-SHA256 key. The work factor is
recorded per file, starts at **600,000 iterations**, is bounded to
100,000–2,000,000, and is never silently downgraded on re-save. The KDF also
mixes an app-namespace binding (package name + signing-certificate SHA-256 +
fixed pepper); that binding is ownership/namespace scoping, **not** a secret.
Users may protect a file with a 6-digit Whisper code or a real password; the
create dialog warns when a PIN is weak. Old files remain fully compatible: the
legacy raw-Base64 path (hardened marker `V` at 310,000 iterations, or the
original 65,536) still decrypts through `decodeAccessPayload`, and a v2 file
never falls back to the weaker path. `SecureContainer` uses explicit
AES-GCM `update`/`doFinal` so a wrong code or a tampered tag produces one
deterministic failure, and it clears the `PBEKeySpec` password buffer.

**Toolz backups (`.tzbk`).** A backup can be unprotected, PIN-protected, or
password-protected. Protection wraps the whole verified zip in the streaming
`TOOLZ-BACKUP/2` container (PBKDF2-HMAC-SHA256 + AES-256-GCM, same bounds and
work factor as access files). Encrypted archives are detected by their magic
prefix **before** `ZipFile` is opened, so a password-protected backup can never
be partially parsed as plaintext. A wrong password and a tampered tag map to
distinct, honest errors; the password is never stored or recoverable.

**Cross-device history.** Forward secrecy means a new install cannot re-open
frames addressed to the old device, so history transfer is deliberately not a
protocol change. The incoming plaintext vault and the self-read store can
export the plaintext this account **already opened** as
`whisper/history.jsonl` inside a Toolz backup. Two rules keep that safe:

1. The history entry is written only inside a **password**-protected backup;
   a PIN (1,000,000 offline guesses) is refused with
   `BackupHistoryRequiresPasswordException`, and an unprotected zip never
   contains readable message text.
2. Restore re-seals every line with the **new** install's Keystore key and
   imports only into the signed-in account. The archive's first line records
   the source account id, and a restore into a different account is refused
   (nothing is imported), so one account's readable history can never be
   mixed into another. If the user restores before signing in — the normal
   device-switch order — the archive is sealed with the Keystore into
   `noBackupFilesDir/whisper_pending_history.sealed` and replayed by
   `WhisperHistoryArchive.importPending()` right after the next successful
   sign-in. The staged file is deleted after replay and on account deletion.

This recovers messages the old device had already decrypted; it cannot
recover messages that were never opened there, and it creates no server-side
plaintext copy. The vault only captures messages opened after this build, so
history that was already locked before the upgrade remains unrecoverable —
the honest limit of forward secrecy.

**Connected devices.** Each install generates a stable UUID and registers it
through owner-scoped RPCs into `whisper_devices`
(`register`/`heartbeat`/`revoke`/`list`). The table is inventory and a soft
revocation marker, never an authentication factor: the session JWT remains the
only authentication, and every RPC derives `user_id` from `auth.uid()` rather
than a caller parameter. The profile tab lists every install with a
"This device" badge and last-seen time. Disconnecting another device requires
re-proving the account secret first (password sign-in, or the token for token
accounts); the current device cannot be disconnected from this list (sign out
instead). Revocation is soft (`revoked_at`) so other installs can show what
happened, and a later sign-in from that device re-registers it as active.
Heartbeats keep `last_seen_at` fresh; a failed heartbeat makes the client
re-register instead of writing forever.

### 6.4 Realtime connectivity

Postgres-changes lanes are per chat (`chatpg_<sortedPair>`), plus an inbox
broadcast lane per user, a per-pair broadcast lane, typing and presence lanes.
Channels are cached, health-watched, and resubscribed with a backoff ladder;
the app-scoped notification monitor adds a per-lane exponential reconnect
policy (3 s → 6 s → 12 s → 24 s → 48 s, ≤1 s jitter, 60 s hard cap) so a
revoked session or backend outage no longer retries every 3 seconds forever,
and one unhealthy lane (messages vs. friend requests) can no longer cancel
its sibling. An event dedupe window (30 s, max 1024 IDs) neutralizes replays. The realtime
channel's last-seen pings map presence to online (≤2 min), recent (≤1 h), and
offline. The per-user inbox lane scopes itself to the owner's rows via RLS
plus single-column filters, and deliberately does not consume its message
broadcasts — the Postgres-change lane ordering is authoritative.

---

## 7. Accounts and authentication

Whisper accounts live in the Supabase GoTrue identity service behind two
facade paths (`WhisperAuthManager`):

**Username + password.** 3–20 lowercase alphanumeric/underscore username,
10+-character password, display name 1–60. Internally this maps to a virtual
email `user@u.whisper.local`, so the user-facing concept stays a username even
though GoTrue requires an email.

**Whisper tokens.** A token is 64 hex characters of freshly generated entropy;
the GoTrue "email" is SHA-256 of it and the password another hash of it. A
login is a **single** attempt with the current full-hash derivation. If that
misses with a credential error (detected structurally, never by bare status
code), the manager probes each of the three legacy derivations once — before
failing loudly — and, on a legacy hit, **does not log the legacy session
in.** It surfaces a "Legacy account found — tap Migrate" banner with a
30-day window; the migration edge function re-keys the SAME GoTrue user
(same UUID) to the modern derivation in place via the Auth admin API —
profile, friends, messages and keys stay attached — and records the legacy
identity in the legacy-disable registry so legacy login is permanently
refused afterward. (The pre-Dec-2026 flow created a fresh empty account
and orphaned all of it; audit H1.) Without a token (and without the access-file
or vault backup) an account cannot be logged into again — that is the
documented trade-off of token-style identities.

Support features: restore from the Toolz password vault or an encrypted
access file plus whisper code; automatic clipboard expiry for displayed
tokens (copied as `EXTRA_IS_SENSITIVE`, and the durable clear is scheduled
*before* the copy so a Keystore/WorkManager failure copies nothing);
username availability checks; signed-out and full-wipe account deletion.
Deletion asks the edge function to remove the GoTrue user, proving possession
with a password grant for password accounts and with a fresh JWT plus a
mandatory 5-minute confirmation timestamp for token accounts (they have no
password by construction). The local wipe runs **after** the server confirms
and **before** sign-out, while `auth.uid()` can still clear the avatar, push
target and profile. It now covers sessions, Room, the trust store, outbox,
key-rotation bookkeeping, the undo buffer, group read/notification state,
prekey/protocol state, self-leg group keys, the hardware signing key,
notifications and any pending clipboard clear.

**Sign-out is not a wipe, and that difference matters.** Deleting an account
runs `clearAllLocalData()` — everything above, including the ratchet session
store, the self-read copies, the incoming plaintext vault, any staged history
archive and the key trust store. A plain sign-out runs
`clearSessionScopedCaches()`: it drops in-memory state only (profile / peer-key
/ block caches, the decrypt memo, the sent-plaintext memo, live ratchet
sessions, avatars, realtime channels) and deliberately leaves Room,
`whisper_sessions/`, the self-read store, the incoming vault, the key trust
store and the outbox on disk, because they are classed as account data rather
than session data. That is safe because the durable state that could poison
another account is scoped: session files and live ratchets are namespaced by
account id, and self-read/vault rows are keyed by owner id, so a second account
on the same device cannot read or overwrite the first account's chains (§3.9).
The key trust store stays install-wide by design — peer identity keys are not
account state.

---

## 8. The backend

### 8.1 The database

`supabase/migrations/main-whisper-sql.sql` is the single canonical,
idempotent baseline (safe to re-run; previous migrations are squashed into
it). The shape:

| Domain | Tables / constructs |
|---|---|
| Messaging | `messages` (`content_hash` replay guard, block-aware insert guard, sender-authorized tombstone exception), `message_reactions` |
| People | `profiles` (identity binding, keys, presence, discoverability), `friends` (friend requests and friendships; see `WhisperRepositorySocial.kt`), `whisper_blocks` |
| Keying | `whisper_prekeys` (signed SPK + OPKs), rotation cert columns, identity archive triggers |
| Presence/signals | `whisper_typing_signals` (8-second freshness), presence stamps on profiles (opt-out switches deliberately removed — these features are unconditional and uniform) |
| Push | `whisper_push_targets` (endpoint + provider + Web Push binding keys) |
| Devices | `whisper_devices` (owner-only per-install registry; soft `revoked_at`; register/heartbeat/revoke/list RPCs derive the owner from `auth.uid()`) |
| Abuse control | upload / discover / bypass / destructive / username-check / signup (5/day/IP) quotas |
| Lifecycle | delete tombstones, image ownership ledger (unique delete URL per upload), account-purge RPC, legacy-sunset registry |
| Groups | §11.6 |
| Stories | §12.3 |
| Views/RPCs | `whisper_public_profiles` (opt-in visibility only), discover paging, username-availability, signup gate, purge |

All of it is wrapped in **owner-scoped RLS**: a row's owner (and their
accepted friends, where applicable) is the only identity the policy admits;
the service role bypasses RLS only for the sweeper/migration/webhook edges.
Realtime publication exists for exactly the tables the app subscribes to,
with full replica identity so deletes carry their old rows.

Group membership is the one place where a naive policy would recurse: a
policy on `whisper_group_members` that subqueries `whisper_group_members`
makes PostgreSQL reject every add/leave/remove with `42P17 infinite recursion
detected in policy`. The baseline therefore authorizes those policies through
`SECURITY DEFINER` helpers (`is_group_member`, `is_group_admin`) that read the
table with RLS bypassed, and the final replay drops the earlier subquery
versions. Group disband verifies affected row counts and repairs stale member
rows before deleting exactly one group row; Daily Ups authorize reads through
`whisper_story_can_read` and treat the recipient snapshot as the audience, not
the display label.

Two server-side behaviors deserve explicit notice:

- **Presence and typing are unconditional.** Earlier opt-out switches were
  removed deliberately: last-seen stamps and typing signals are now uniform
  for every account — the same information, visible the same way, with no
  per-user asymmetries. This is a feature data model, not a hidden switch
  matrix; if a user is uncomfortable with presence being visible, that is a
  documented product trade-off (§14).
- **Signup is budgeted at 5 signups per day per IP address.** The
  `whisper-signup-gate` edge function checks a hashed IP address (rightmost,
  proxy-appended `X-Forwarded-For` entry) before account creation. The SQL
  function `whisper_check_signup_allowed` is **service-role only** since the
  Dec 2026 audit (H4) — the edge calls it with the service key; anon/auth
  EXECUTE (which let anyone burn a victim IP's budget) is revoked. The
  client is fail-closed: transport errors, unexpected codes and the
  unofficial-build 428 all block signup with a retryable message (login is
  never gated). Residual, stated plainly: a modified client can still call
  GoTrue sign-up directly with the shipped anon key — true enforcement
  needs a platform auth hook, tracked separately (§14).

### 8.2 Edge functions

Each function lives in `supabase/functions/whisper-*/index.ts`. The
functions are TypeScript for Deno, one file per function. Shared
verification code is inlined into each deployable file. A shared source
copy also exists at `supabase/functions/_shared/attest.ts`. The deployed
functions carry inlined copies because dashboard deploys are single-file
(see the comments at the top of `whisper-attest/index.ts`). There are
10 `whisper-*` functions in the repository.

| Function | Role |
|---|---|
| `whisper-attest` | Returns the caller's build-integrity verdict (`{ok, mode: "cert"\|"integrity"}`); 428 for unofficial builds; optional, env-gated Play Integrity strong path |
| `whisper-bundle-fetch` | Returns a peer's identity binding, latest signed SPK, consumes one OPK atomically (delete-RETURNING), serves rotation cert/counter/ts and the signer history archive (§11.1). Verifies the caller's USER JWT (role-checked); anon bearers get a transitional read-only mode (no OPK, IP-quota'd); per-user quotas (200 fetches / 60 OPK per hour); rejects self-bundles with consumption |
| `whisper-bypass-verify` | Screenshot-bypass password check. Candidate and expected secret are SHA-256 hashed, then compared with `timingSafeEqual`. The `whisper_bypass_attempt` RPC records each attempt and counts failures in a 15-minute window. At 5 failures, later attempts for that identity return HTTP 429 |
| `whisper-delete-account` | Verifies JWT + password header + confirmation timestamp, wipes all rows, then deletes the GoTrue user |
| `whisper-image-upload` | Stores a sealed PNG on ImgBB, binds the ownership ledger entry that later resolves deletes; returns URL + opaque ID |
| `whisper-image-delete` | Deletes an ImgBB blob by ID (ownership-ledger-gated; ledger-less legacy deletes denied since Dec 2026) |
| `whisper-push-send` | The wake-ping fan-out (§9). Database-webhook triggered; scrub path external-distributor targets |
| `whisper-signup-gate` | Pre-authentication IP-budget gate (5 signups per day per IP address) |
| `whisper-story-sweep` | Service-role cleanup of expired/deleted story images, lease-based (SKIP LOCKED), no scheduled-cron dependency; opportunistic client pings are attest-gated and budgeted per user (30/15 min) |
| `whisper-legacy-migrate` | One-shot legacy-account migration (re-keys the same GoTrue user in place to the full-hash identity, records the sunset) |

`EdgeFunctionClient.kt` is the app's single hardened HTTP lane (Ktor over
OkHttp; mandatory timeouts; bearer selection per lane; no response-body
logging). When a build carries no Supabase credentials at all (open-source
variants self-hosting elsewhere), the DI module plugs in an invalid URL so
Whisper sits cleanly offline with one log line instead of crashing.

### 8.3 The build-integrity gate (and what it is *not*)

Every `whisper-*` edge call carries `X-App-Package` / `X-App-Cert-Sha256` /
`X-App-VersionCode` headers, checked server-side against pinned constants
(official package name, the SHA-256 of the release signing certificate, and a
minimum version code). Unofficial builds get HTTP 428. On-device, a runtime
gate re-checks the release cert pin, refuses debuggable non-debug builds, and
enforces a version floor — a blocked build shows a full-screen card with the
reason and the official download URL, so no chat UI is reachable.

Say this twice: **this gate is an availability/abuse speed bump, not a trust
boundary.** The header values are readable from any official APK, so a
determined repackager can replay them; nothing in the cryptography treats
this as an authentication factor, and no security claim in this document
depends on it. The cryptographically meaningful variant — remote Play
Integrity attestation — exists but is disabled by default since it would
make the FOSS baseline dependent on Google services.

---

## 9. Push notifications

Wake logic is coordinated over **UnifiedPush** with an embedded FCM fallback:

- The default **distributor** is auto-picked (no user setup): an installed
  external one (ntfy, NextPush) wins; otherwise the embedded FCM fallback,
  which requires Play Services or microG on-device. With neither, the app
  simply runs without pings — chat still works synchronously, you just do not
  get poked on a background device.
- Registers itself into `whisper_push_targets` (endpoint, provider, and — for
  Web Push targets — the RFC 8291 binding keys). A registration arriving
  before login is parked locally and flushed on the next launch.
- The edge function fans out **one wake ping per registered target** —
  skipping anyone seen within the last 60 seconds — with the following parts:
  - FCM fallback targets: RFC 8291-**encrypted** payload (binding keys pinned
    at registration), so the FCM hop itself is opaque.
  - External distributors: a plaintext but **name-scrubbed** JSON containing
    only IDs and event kinds. Any human-readable field — senderName,
    groupName, inviterName, actorName, subjectName, posterName — is stripped
    server-side. The client reassembles the human bits from its friends and
    groups caches *before* rendering, so what a user sees is normal full
    copy but what a third-party distributor sees is structure only.
- Dead endpoints (404/410) are pruned so a stale phone does not generate push
  noise forever. The push function never logs tokens or payloads.

One deployment dependency stated openly: the encryption and the name-scrub
live in the *deployed* edge function, not in the client. An outdated
`whisper-push-send` deploy silently reverts both to payload behavior this
document doesn't describe; the post-deploy smoke runbook
(`supabase/POST_DEPLOY_SMOKE.md`) exists to catch exactly that.

Incoming pings show a generic, content-free notification keyed by sender and
message ID for dedupe. Tapping opens the relevant surface; combined with the
master mute switch and per-chat mutes, the user controls exactly which
surfaces can wake the phone.

Group events ride the same discipline, verified line-by-line during the
October 2026 hardening: group message and event notifications honor the
per-group notification toggle and the master mute inside the notification
manager, are suppressed while the app is in the foreground *with the relevant
surface already open*, carry their own dedupe keys (never two pings for one
group event), post at `VISIBILITY_PRIVATE` so lock screens see "Whisper
message" rather than content, and every inward tap is deep-linked through
validated actions — a malformed or foreign payload routes to an honest
dead-end screen, never a crash or a wrong surface.

---

## 10. Background work and app wiring

`ToolzApplication` schedules the two periodic workers:

- **Local cleanup** every 24 hours (device-side tombstone expiry and expired
  local-media pruning).
- **Outbox delivery** every 15 minutes (plus immediate on-send), with up to
  five WorkManager attempts per row; permanent rejections end their retry
  life in the drop ledger, which is the only place "we gave up" is recorded —
  again, ciphertext-side, never as a leaked message.

`MainActivity` re-flushes parked push registrations, injects the avatar
loader, owns the `whisper-auth://login` deep link (the access-file restore
path), and wires generic share intents. The manifest declares the deep link
and the UnifiedPush service entry point.

**Developer Mode sandbox.** Whisper also runs under Developer Mode as
`DevToolId.WHISPER` (see [DEVELOPER-MODE.md](DEVELOPER-MODE.md)). While that
sandbox is active, the hub and chat ViewModels render `FakeWhisperSandbox`
fixtures. The group, Daily Ups, auth, and profile ViewModels check the same
gate (`gate.sandboxed(DevToolId.WHISPER)`) and refuse the real writes they
guard. In `WhisperRepository`, `sendMessage` and `sendEncryptedImage` throw
`SpoofSandboxException` before any network call.

---

## 11. Groups

> [!NOTE]
> **Update Status:** Whisper Groups ship in v1.1.8 (`WhisperGroupsConfig.ENABLED = true`). The flag remains as a one-line emergency kill switch; backend infrastructure, database tables, edge functions, crypto fan-out routines, and UI screens are live. The deleted-signer launch blocker is resolved (see §11.1).

Groups are the most intricate subsystem: a cryptographically authenticated
membership log, pairwise message fan-out, and a permission model, all inside
the existing 1:1 trust machinery. Up to 12 members, three roles
(**owner / admin / member**), and one event log that is the single source of
membership truth.

### 11.1 The event log: membership is signed, not stored

The server tables reflect membership, but the client *never trusts them*
directly. Instead, every structural change is an event in
`whisper_group_events`: create, invite, join, leave, remove, promote, demote,
make-owner, rename, picture, settings. Each event carries:

- a **sequence number** (total order, monotonic per group),
- an **epoch number** (bumped when membership changes, so every message is
  pinned to the exact membership it was sealed for),
- the actor's ID, the payload, and an **admin signature** over the full
  payload.

A client applies events only after verifying the signature AND a certificate
history. That history is the piece that survives reinstallation: each event
row publishes the exact signer certificate that made its signature, and the
database separately archives **every signer cert the account has ever
published** (an archive trigger on the identity binding). Verification accepts
a row only when (a) its signature verifies under the row's cert and (b) that
cert belongs to the actor's published set. So if the group creator reinstalls
— new device key, same account — the new device can still replay and accept
the old log its predecessor signed, because both devices' certs are in the
published set. Never-published certs fail, no matter how well-formed the
signature.

The same deployment caveat as §9 applies: the archive trigger is the canonical
SQL baseline and the history serving lives in the deployed
`whisper-bundle-fetch`; a stale edge deploy silently drops reinstall-proofing.
The post-deploy smoke runbook verifies this pairing.

A sync reads the log in explicit `seq`-ordered pages rather than one unbounded
select: PostgREST caps a select at the project's `max-rows` (1 000 on
Supabase), so a fresh device would otherwise verify only the first 1 000 events
of a long-lived group. The walk reads one row past the 5 000-row verification
cap, so an oversized log fails honestly instead of being treated as complete.

**Account deletion (resolved for the v1.1.8 launch).** The signer archive
deliberately has **no FK to `auth.users`**, is retained by
`whisper_purge_account_data`, and `whisper-bundle-fetch` serves a **signers-only
bundle** (`spk: null`, `opk: null`, `signer_history`) once an account's prekeys
are gone. A fresh peer can therefore still verify events authored by a deleted
member, so the group log is never silently truncated. The archive holds
public-key material only — never content, media or private keys — and the purge
still removes the departed member's messages, membership rows and reactions.
Check 8 of `supabase/tests/main-whisper-smoke.sql` asserts the archive survives
the `auth.users` delete (including `CERT-U3`), and check 9 asserts the table has
no foreign key at all. X3DH callers fail on the null SPK with an explicit
"account may be deleted" error; group verification uses the archive directly.
Rotating the archive is bounded at 100 certs per bundle response.

Applying is **tolerant**: a bad event does not brick the group — the client
truncates to the verified prefix and flags the membership "degraded"
(surfaced by a banner in the chat and info screens; history at or after the
bad sequence is dropped, never trusted). A bad *create* event fails the whole
log, so the log opens with certainty. Unknown event types still arrive as
decode markers that fail closed inside the apply loop, rather than throwing
before the verification even starts — future clients can extend the log and
old clients will not be corrupted by it.

**Integrity hardening (Dec 2026, audit H6).** LEAVE events must be
self-signed like JOIN/DECLINE; epochs advance by at most one per event with
non-bumping types pinned to the current epoch; every group frame seals the
sender's verified log head (seq + SHA-256 of sign bytes) inside its AEAD
plaintext, and receivers detect divergence (behind → resync; same-seq
different hash → degraded banner + resync). The event log also carries a
hash chain (`@ph` predecessor hash inside the signed stored payload,
contiguous seq enforced after activation): the verifier is dual-mode today
(legacy logs verify unchanged) and chain PUBLISHING is flag-gated
(`CHAIN_PUBLISH_ENABLED`) until the next release flips it together with the
SQL group-write version floor — see §14.4.

### 11.2 Sealing: pairwise fan-out and epochs

The sender fans out one inner frame **per member, including self**, sealing
through the 1:1 machinery: the sender→peer Double Ratchet for peers, and the
dedicated self-leg anchor for the sender's own frame (§3.8 — the self leg
cannot use the standard path because the edge refuses self-bundles, so
`WhisperSelfLegCrypto` seals it with a per-install anchor and a fresh
per-frame session key). Group ID and epoch ride *inside* the AEAD plaintext,
so a frame cannot be retargeted from one group to another.

Opening is equally strict: a member opens only the frame addressed to them
(their own session), and a row only when the reader's membership range covers
that epoch (`isMemberAt` ranges). Someone who left and rejoined keeps a gap
for messages in missing epochs and is locked out of them, honestly. Per-leg
seal failure is fail-closed over the whole fan-out — a partially sealed group
message is never sent.

Offline messages queue their sealed bundles in the local outbox with a
per-group marker; group pictures queue differently (they re-run from
persisted original bytes) — both drained by the group flush on hub/chat open,
while the periodic worker stays 1:1-only (a blind worker replay would burn
attempts on stale-epoch rows).

### 11.3 Membership, invites, and join requests

Creating a group sends **persistent invites** (there are no auto-adds). An
invite row can only be removed by joining (the row is trigger-consumed),
declining (the recipient), or being explicitly canceled (any admin).
Recipients see the invite card pinned on the Chats tab and can also *read*
the group's event log while pending (necessary: otherwise joining would
arrive with no context). Separately, **join requests** live in
`whisper_group_join_requests`: a friend who knows the group's ID (or scanned
its QR) can ask to join; the request lands in the admins' join-request inbox,
where it is approved into a real invite or denied.

Group joining follows an event-first rule with a heal path: if the log says
"joined" but the member row is missing, the row is recreated rather than
locked out. Reported members are blocked globally and leave the group, and
the report path pre-checks last-admin boundaries so no one can strand a group
without an owner.

### 11.4 Content: messages, polls, mentions, replies

Structured content rides inside the sealed frames as `wg1:` JSON — text,
image references (with optional expiries), reply quotes, poll cards and votes,
poll closes, and mention lists. Everything stays client-side:

- **Polls** tally on the client (latest vote per sender wins; admin close
  freezes the tally) — no server table, no server semantics. An admin close
  is confirmed in an `AlertDialog` first; the sealed close marker carries the
  poll id (which, not its human text, drives the frozen state) and takes that
  text from a string resource.
- **@mentions** render as highlighted chips with an on-device picker; the
  server cannot read them, so they ride message payloads. Badge chips ("you
  were mentioned") are computed locally from recent decrypted rows.
- **Replies** freeze a quote snapshot at send time.
- **Images** follow the same sealed-container pipeline as 1:1 chat (§5),
  hosted and expiring per the owned reference.
- **Receipts, reactions, typing, join requests** are member-RLS "presence"
  tables on the realtime publication — small, high-frequency, absolutely
  content-free.

### 11.5 Live updates

Realtime rides the same publication as everything else, but the open chat
does something smarter than "refetch on ping":

- **A message INSERT carries its sealed row.** The open chat decrypts that
  one row locally (one ratchet open through the exact same helper the bulk
  reads use) and merges it into the timeline. No outbox flush, no re-sync, no
  full-history scan — a live relay rather than a reload.
- **Reaction changes** arrive as typed events (applied / removed) and are
  merged into the chip map in place, with replace semantics matching the
  server's one-emoji-per-user rule; a rare unresolvable delete falls back to
  a bulk refetch. Receipt events ("seen by") merge in place as they arrive.
- **Fallbacks are bounded.** The belt-and-suspenders lane for send/vote echo
  misses is a 16-row head refresh, never a full reload. Membership/log
  changes and wipes still full-reload, because those *are* structural.
- **Name resolution rides a TTL cache** (60 s) so the message path never pays
  two server round trips to relearn what has not changed.
- **Reloads are coalesced, and watchers self-heal.** Bursty triggers (open,
  join, realtime pings, quiet resyncs) collapse into one in-flight pass plus
  at most one queued re-run — concurrent full-load passes whose state writes
  interleave were a real interleaving bug class, now structurally impossible.
  The six realtime collectors in the group chat (log, messages, deletes,
  typing, reactions, receipts) resubscribe in a capped-backoff loop after any
  error instead of going silently dead after the first throw.
- **The hub and an open chat share one subscription.** The Chats-tab hub keeps
  one log lane and one message lane per joined group while a chat opened on top
  of it keeps the same two. Those channels are reference-counted
  (`GroupChangeLane`) and shared, so opening or closing a chat can no longer
  evict the hub's watcher (or be evicted by it) — the previous code built the
  same channel name from both surfaces and each build removed the other's
  channel. The channel count for a user in N groups is therefore bounded by
  2N group lanes plus the invite lane, not 2N per surface, which keeps a
  heavy user under Supabase's default `max_channels_per_client`.
- **Seen/read state follows the screen, not the socket.** The open chat keeps
  receiving rows while the app is backgrounded, but receipts and the read
  watermark only advance while the screen is STARTED (the same V-1 boundary
  as the 1:1 chat) and catch up on resume. Own rows are never given a seen
  receipt — the UI excludes the sender from "seen by", so those rows were
  only a DB write and a realtime broadcast per message. Each pass marks the
  newest 100 other-sender rows (the timeline is oldest-first, so capping the
  head marked ancient history and left the on-screen messages unmarked).
- **Crypto and media decoding never run on Main.** A group timeline page opens
  up to 100 sealed rows (envelope decode, AEAD open, content parse) and a group
  photo/story opens a multi-megabyte PNG plus AES-GCM; both ran on the caller's
  dispatcher, i.e. the view-model's Main. They now run on
  `Dispatchers.Default`, matching the 1:1 decode and avatar-loader discipline.
  The same applies to sends: one seal per member (up to 12, each opening and
  persisting a ratchet session) runs on Default instead of janking the frame.
- **Removal exits the surface.** RLS hides a group row from a removed member
  before membership is checked, so reads fail as "Group not found." instead of
  "not a member". Both map to `st_Whisper_Groups_ErrGone`; an open chat says
  so and returns to the hub (where the row is already absent) instead of
  leaving a dead timeline that errors on every send.

### 11.6 Server rules

`whisper_groups`, `whisper_group_members`, `whisper_group_events`,
`whisper_group_messages`, `whisper_group_invites`, plus presence tables…
guarded by triggers that make the client's rules server-enforced:

- the 12-member cap (on both members and members+pending invites),
- a chained epoch rule (you cannot renumber membership history),
- message guard: sender must be a current member of the current epoch, and
  admin-only-send mirrored faithfully from the signed log (trigger + backfill
  — a modified client cannot bypass what it *cannot sign*),
- fan-out **quota: 600 sealed envelopes per UTC day per sender** (about
  50 messages per day in a full 12-member group, and more in smaller
  groups; see §14, item 2),
- invite-gated member inserts with consume-on-join,
- last-member disband protection (a live group can never be deleted by
  accident),
- cleanup of receipts/reactions when a message is wiped,
- direct-add events accepted only in historic rows (legacy degrade, never
  resurrect).

Server-side group writes additionally require rows to declare a minimum
client version code (a SQL `CHECK` on `client_version_code`). Being honest
about what that is worth: the value is client-supplied, so it is the same
tier as the build gate (§8.3) — it fences honest-but-outdated clients, nothing
stronger. The integrity guarantee against a *modified* client is not this
column; it is that honest clients reject events whose signatures or signer
certificates fail verification (§11.1), so an injected row never enters a
verified log.

### 11.7 In the app

**Entry.** The Chats tab's Groups section lists rows with picture,
time-stamped last-message preview, unread badge, an "@You" mention chip, and
pinned invite cards. Row pictures are keyed by the verified PICTURE event's
URL (uploads are immutable), so an unchanged avatar is never re-downloaded on
hub open — only a genuinely new picture refetches. A stories bar above it
shows my "Daily Ups" bubble with
a bottom-right `+`, then one bubble per live friend poster — unseen rings
bright, ≥2-unseen count badge — horizontally scrollable (§12.4). Both Daily
Ups rails expose each friend bubble as one merged TalkBack node labelled
"name, N live ups, seen/unseen", with the ring and count badge treated as
decorative. Tapping a friend bubble routes to the hub already aimed at that
poster; the `+` opens the composer directly. That bar is deliberately
Room-only — no story-server round trip at render — so a throttled reconcile
(90 s, skipped when `WhisperDailyUpsConfig.ENABLED` is false) rides the
Groups load and, while the Chats tab is on screen, a 2-minute ticker: the
strip converges after a friend posts without the Daily Ups hub ever being
opened, and the ticker stops with the section's composition. On a live own
bubble, where the tap opens my ring, the
merged node additionally exposes a "Create Daily Up" custom action, since the
`+` badge is cleared from semantics. Creation offers friend picking,
an optional picture, and an invite-mode choice that is fixed at creation (see
the permissions edge note below).

**Hub controls and states.** The groups header keeps the title/count to one
ellipsized line and puts exactly two actions at the end: a tonal Add icon
button ("New group") and a More overflow whose only item is Join with ID (the
paste sheet and its validation are unchanged). With six or more groups, an
inline search field appears under the header and filters rows live on group
name or latest preview text, case-insensitively and after trimming; invites
stay visible and unfiltered, and clearing restores the list. The empty hub
offers a New group button inside its panel; a query with no matches shows a
search-specific empty panel with no action. The fullscreen group image viewer
distinguishes loading, ready, and decode failure: loading is a centered
indicator on `surfaceContainerHigh`, corrupt bytes land on BrokenImage +
"Couldn't load this photo" with Retry and Close, the top chrome respects
status-bar insets, and Save is offered only after decoded pixels exist.
Avatars keep their initials fallback through the same loading/failure path.

**Chat screen.** Mirrors the 1:1 experience deliberately — same composer
shape, send-button anatomy, and bubble geometry (fixed per-side corner
shapes, uniform padding, width-capped bubbles with sender names), because the
model here is "a 1:1 you can multi-party". On top of that sit
group-exclusive pieces: in-timeline **system bubbles** generated from verified
log events, the unread separator with jump-to-latest FAB, reaction chips with
an emoji picker, long-press actions (quote, react, poll vote, close for
admins), full-history search (decrypts page-by-page; the server never sees a
plaintext lookup), draft persistence, and a degraded-history banner when the
log could not be fully verified. Seen-by info is available per message. An
empty conversation lands on a centered "No messages yet — say hello." panel
while the composer stays visible and usable; a search with no hits says "No
messages match your search." instead of leaving a blank list. Copy is a
text-only action: it is absent for image-only messages, poll cards, votes, and
close markers, and the "Copied" notice appears only after the clipboard write.
Admins close a poll through a confirmation dialog; a closed card keeps the
"Closed" label, disables every option, and exposes selected state to TalkBack
through `selectable` rows with 48 dp targets.

**Info screen.** The power surface: picture header with permission-gated
edit, description, rename (admin; enforced server-side too), add/invite with
multi-select and search, pending-invite management, join-request inbox
(approve → real invite), promote/demote/make-owner/remove/block/report, mute
with durations, per-group notification toggle, the settings card
(admin-only-send, member-edit, description), share sheet with QR of the group
ID, a shared-photos gallery, leave, and owner-flow disband. Actions are
admin-gated client-side AND server-side where the server can see the rule
(which is nearly everywhere structural). Names fall back through the shared
`You` / `Member` / `Group` / `Someone` strings; the hero picture and
description edits carry explicit action labels, the member-count and invite
chips wrap instead of overflowing at 200% font scale, and decorative avatars
are removed from the accessibility tree so the adjacent title is not
duplicated.

**Permissions v1 edge accepted:** invite mode is fixed at creation; QR/ID
join makes a *request*, not a token-link auto-join; message editing does not
exist (in 1:1 either); voice/video/documents require pipelines that neither
surface has yet. The group outbox drains on open rather than by worker, and
search decrypts up to 500 rows per query — documented costs, not hidden
ones.

**1.1.7 hardening (client surfaces).** The post-release review hardened
every group screen without touching the server plane:

- **Screenshot protection now covers the group surfaces.** Group chat and
  group info set `FLAG_SECURE`; the chat shares the 1:1's *server-gated*
  accessibility bypass (the same password-approved override, verified
  server-side by the 5-per-15-minutes edge check), while info reads plain
  (no override lane there — same choice as Daily Ups).
- **Save-to-gallery requires the same explicit confirm (S-3) the 1:1 viewer
  has.** A group image that leaves the E2EE boundary — chat-bubble
  fullscreen, hub picture, or shared-photos gallery — is confirmed by the
  user before any MediaStore write, reusing the 1:1 dialog.
- **Every structural write is same-frame double-tap-proof in the ViewModel**
  — group-card navigation, poll votes/closes and poll/photo send
  confirmations, reactions, creation, join-by-id requests, story deletion,
  permission saves, and every info-screen action
  (invite, promote, demote, transfer, remove, report, picture set, leave,
  disband, request approve/deny) hold a one-write-at-a-time guard, so two
  taps in one frame can never fire two signed events. Sheeted confirmations
  debounce on payload identity inside a short window instead of a shared
  busy flag, so a genuinely different send made while an upload is still in
  flight is never silently dropped. The stories-bar poster/compose lanes use
  the same ViewModel-owned navigation gate.
- **Media that fails stays honest:** a failed chat bubble or gallery thumb
  renders an explicit broken-image state (the gallery thumb is tap-to-retry);
  a failed gallery *list* shows an honest retry state instead of looking like
  "no shared photos"; a failed viewer story shows an inline retry instead of
  an eternal spinner. Decoded bitmaps hold bounded windows (8 in chat, 6 in
  the viewer) instead of growing unbounded across a session, and the
  shared-photos gallery keeps at most 12 decrypted thumbs (8 MB) in a true
  access-order LRU — the grid lists up to 100 photos, so an unbounded map
  could hold every one of them resident. Evicted thumbs re-open from the disk
  cache, and closing the grid frees the whole window. The Daily Ups viewer
  also frees its image window on close (a decode still in flight is dropped
  unless that story is in the open snapshot), and its per-story receipt and
  reaction maps are pruned to stories the hub still lists — so a day of
  openings cannot accumulate them. A view receipt is idempotent on the server
  and gets exactly one bounded retry, because a single transient failure
  used to lose it for the rest of the open.
- **Notification taps route through validated actions** — including a
  "removed-from-group" tap landing on an explicit dead-end card — and group
  cards/coalesced loads/realtime merges were re-verified against the
  cross-screen races they opened.

---

## 12. Daily Ups

> [!NOTE]
> **Update Status:** Daily Ups ship in v1.1.8 (`WhisperDailyUpsConfig.ENABLED = true`). The flag remains as a one-line emergency kill switch; the hub, composer, stories bar, routes, deep links and backend are live.

Daily Ups are 24-hour **photo stories** posted to up to 96 friends at once — never
addressed to one person, capped at 5 per poster per UTC day, and bound to the
friend graph **at publish time** (friends added later literally have no row to
read; the server validates the audience against the live friend graph and the
block ledger). The composer defaults to the whole friend list when it fits and
otherwise to a deterministic 96-person slice with an explicit note; the server
rejects more than 96 recipients.

### 12.1 What a story is

One photo + one fresh AES-256-GCM key. The photo is:
preprocessed, sealed (`nonce‖ciphertext` framing), and uploaded once to the
media host; the host returns a URL. The **descriptor**
`whisper:story:{v,u,k,x,r,a}` — version, host URL, base64 AES key, server
expiry, receipts-on flag, and the delete capability — is then sealed **per
friend** with the static-envelope machinery (the same v2 envelope from §3.2,
but statelessly: stories must never consume or perturb ratchet state, which is
precisely why they do not use frames). The poster's own copy is self-sealed
through the same machinery and carries the `a` capability, since a story's
owner retains delete rights no one else does.

Ids are deliberately absent from the descriptor: identifiers always come from
server rows, which are the source of truth (a client cannot fabricate an
identifier and have the server trust it).

### 12.2 The photo pipeline

Strictly fail-closed, rejecting rather than degrading:

- jpeg/png/webp sources up to 12 MiB;
- decode capped at 8 MP (4 MP on low-RAM devices), long edge scaled down to
  1920 px (aspect preserved, never upscaled);
- re-encoded to JPEG q82 (alpha sources become lossless PNG), with a plain
  byte cap before sealing;
- **EXIF/GPS stripping is verified, not assumed.** After re-encode, the output
  is *reopened and audited* for a fixed list of tags (make, model, dates,
  GPS latitude/longitude/altitude/timestamps). Any surviving tag fails the
  publish (`METADATA_REMAINS`). An instrumented test proves this on the exact
  publish bytes with a geotagged, device-labeled source photo.

### 12.3 The server plane

Rows: `whisper_stories` (poster, per-poster-unique `client_id`, host URL, an
opaque ledger key, receipts flag, an `audience_kind` label
(`everyone`/`close`/`custom`) used only to render the green close-friends ring,
state machine.published → delete_pending →
deleted / cleanup_failed, a trigger rewriting `expires_at` on insert so the
24-hour lifetime cannot be bent by any caller), `whisper_story_recipients`
(story + recipient, opaque sealed descriptor), `whisper_story_views`,
`whisper_story_reactions` (story + user, one toggleable emoji from a fixed
six-emoji whitelist rendered verbatim by the client), `whisper_story_cleanup`
(leases), and `whisper_story_publish_quota` (poster + UTC day, ≤5, enforced
on the row update itself).

Actions are all **version-gated** to the release floor (see §11.6 for what
that caveat is honestly worth — the value is client-supplied):
`whisper_story_publish` (atomic: story + audience + quota in one transaction;
idempotent on `client_id`, so a retry neither re-charges quota nor reshapes
the audience; bounded housekeeping in-transaction); `whisper_story_view`
(receipts-gated, idempotent); `whisper_story_react`
(receipts-**independent** — deliberately, so the poster's reaction wall works
even when their own viewing receipts are off; whitelist- and audience-checked);
`whisper_story_delete` (poster-only; state flip; RLS hides the instant flip);
read helpers + RLS mirrors. There is deliberately **no raw delete URL** on
story rows: the ledger key resolves through the image-ownership ledger, so
even a forged story row can only point at a hosting capability Supabase
itself recorded. The recipient-row policy is **self-only** (`recipient_id =
auth.uid()` *and* the story still readable): an audience member can read the
sealed descriptor addressed to them, never the rest of the audience, so a
story cannot be used to enumerate a poster's friend list. The sealed
descriptor for the poster's own copy exists **only on the device** (it is
sealed before the publish RPC so a self-seal failure publishes nothing).

### 12.4 Viewing, receipts, reactions

The **hub** opens with a **Your day** hero card — my avatar, a live-up count
("`N` live today") or a one-line share prompt, `View` only when I have a live
up, and a `Create`/`Add` action, with the day's allowance shown exactly once as
a five-segment meter plus localized "`N` of 5 left" text. Below it is a single
scannable **card list** — one card per live friend **poster** (not per story),
carrying the poster's picture behind the same ring language (`unseen` bright, a
count badge at two or more) and a one-line `N new` / `N stories` subtitle. The
duplicated ring rail is gone: one surface, not two. Each card is one merged
TalkBack tap target; the ring and badge are decorative. A successful empty day
still shows the hero card and a no-friend panel, while a failed sync with no
cache is an explicit dead-end panel with Retry; a failed refresh over cached
content keeps the hub and shows an inline banner. Opening a card
launches the in-place **viewer overlay**: a flat horizontal pager over an
immutable poster order, one progress segment per story of the current poster,
5-second ready-gated auto-advance, decrypt-on-demand images with next-story
preload, and one failure snackbar across hub + viewer. **View receipts
(optional per poster)**, reactions, and who deleted/expired what are all
resolved server-side (RLS-visible only for rows the viewer genuinely may see —
the poster sees reaction counts and names resolved on-device on demand).

**Bounded composition.** The hub body is a keyed `LazyColumn`
(hero/header/banner + one keyed item per poster) and the Chats stories strip is
a `LazyRow`; with a long friend list only the visible cards and avatars are
composed and decoded, and keyed items keep scroll position across a sync. The
avatar itself is the same decrypting `WhisperAvatar` used by chat rows (real
picture when available, stable initials otherwise), so Daily Ups no longer
falls back to initials-only circles. The
loading and dead-end branches are list items too, so pull-to-refresh always has
a scrollable child. The quota meter is advisory but **never fabricates a fresh
day**: a failed quota read returns "unknown" and both the hub and the composer
keep their last known count instead of resetting to 0/5 (the server remains the
real ceiling).

**Poster-grouped viewing.** The viewer is ordered per open gesture: my card
opens only my own ups; a friend's ring starts with that friend and then the
other friends in rail order (never crossing into my stories); an owner-less
open (no UI entry today) keeps mine-first rail order. The selected poster
starts at its first unseen story, or at `startStoryId` when that story is
still live in the poster, else its first story. Each open is a snapshot; a
story that disappears underneath the reader closes the overlay instead of
letting them react into the void. "Seen" here is **device-local only** — an
opaque `storyId → expiresAtMs` entry capped at 512, filtered on load, pruned
from disk on every hub refresh and write, and cleared on account deletion. It
holds no names, account ids, media, or view receipts — only ids and expiry
timestamps (§6.2). It is ring state, not a synced read receipt: another device
may still show the ring bright, and the server learns nothing from it. A
friend's story is marked seen only once its decoded pixels are ready, the
pager has settled on it, and it is still current; failed/loading pages and my
own ups never write. The same moment sends at most one view receipt per open
(when the poster enabled receipts), which is separate from the local seen set.

**Viewer mechanics.** The overlay is a flat pager over the immutable order
built at open, with functional top (132dp) and bottom (240dp) black gradient
scrims under the chrome so white progress/name/expiry/reactions stay legible on
a bright sky without dimming the photo's centre. The top progress row has one
segment per story of the CURRENT
poster only: past solid, current animated, future a 25% track; its
accessibility state reads "Story x of y" over the whole open order. The header
carries the poster's decrypted picture (falling back to stable initials), name
(or "Your day" for my own), relative expiry
("3h left"), and a 48dp top-right X; status and navigation insets are
respected. A story's 5-second clock starts only when its image is decoded AND
the pager has settled; a spinner shows until then, and a failed image shows
honest inline copy + Retry with no timer. Holding anywhere on the image pauses
at the exact fraction and shows a `Paused` pill; release resumes with only the
remaining time, never from zero. Scrolling, swipe-down, and the delete-confirm
dialog also hold the clock. At the end of the last story the overlay closes —
no loop and no long delay. Next-story preload warms one frame inside the same
immutable order (segment boundary included), still inside the six-frame
decoded window.
**Gestures, stats, and accessibility.** Tap right two-thirds = next (closes
after the last story), left third = previous (clamps at the very first); taps
land on loading and failed pages too, while the header and bottom chrome
swallow their own taps. Next/Previous are exposed as custom accessibility
actions; each segment cross and every explicit close path (X, back, swipe,
end) ticks haptics. Swipe down
translates the content with damping past 280dp while the scrim fades; release
past 120dp or at >1000px/s closes, otherwise a spring returns it. The
horizontal pager keeps horizontal drags. On my own up, the bottom bar is inset
for navigation bars and reserves 56dp side gutters: the stats block is truly
centred while delete stays pinned to the end, so neither a large font nor a
wide gesture bar can push them into each other. Receipts on → "N views" plus a
reaction count ("No
reactions yet." at zero); receipts off → `View receipts are off for this up.`
and never a fabricated "0 views"; delete always keeps its confirm dialog. On a
friend's story, the reaction palette appears only after that image is ready
(never while loading or failed, so a reaction cannot claim a view that never
appeared), with six 48dp targets, `selected` semantics, and "React with
<emoji>" descriptions. The emoji glyphs themselves keep a 26dp physical size
at any font scale, so the six targets still fit at 200%. The `Paused` pill uses
`surfaceContainerHigh`/`labelSmall` as a fixed overlay, so pausing never shifts
the chrome.

**1.1.7 hardening (viewing surfaces).** The hub pulls to refresh — one
gesture, coalesced with the open-time sync and the re-open resync through a
single in-flight guard, so the indicator, the top-bar spinner and the gesture
share one truth (the hub content scrolls, which the pull also requires). A
stories-bar tap carries the owner into the hub route and opens that poster
exactly once after the first reconcile; a cold frame can never consume the
hand-off before Room has the rows, and a failed cold sync leaves it pending
for Retry. A story image that fails to open renders an inline "Couldn't load
this up." + Retry instead of a silent eternal spinner, with the failure
snackbar drawn *above* the fullscreen overlay so it is actually visible while
viewing. Reactions are double-tap-guarded (the second tap of one frame can no
longer toggle the reaction right back off), decoded viewer images hold a
bounded six-frame window (paging back re-decodes), and the hub's own/compose
lanes plus the Chats-bar poster/compose lanes use the same ViewModel-owned
navigation gate as the group cards.

### 12.5 Publishing

The composer is an **in-place overlay owned by the hub** (the old separate
`whisper_daily_ups_compose` destination is gone), so the hub's reconcile, quota
and viewer state survive the round trip and there is only one Daily Ups surface
to learn. It opens from the hub's Add / Your-day actions, the Chats stories
strip and the Chats "+" bubble (a `compose=true` route arg that is consumed
exactly once, so dismissing cannot immediately reopen it).

**Step 1 — photo.** A live in-app camera (CameraX preview, shutter, back/front
flip, flash, gallery shortcut) fills a 9:16 canvas that mirrors the viewer's
Fit framing; there is no crop promise the viewer does not keep. Capture writes
a real JPEG into the app cache and is read back (never an `ImageProxy` plane),
so EXIF orientation survives into the same EXIF-aware preview and publish
pipeline. Camera permission is re-checked on `ON_RESUME`, a permanently denied
grant sends the CTA to the app's settings screen instead of re-prompting into
nothing, and a failed/unavailable camera always keeps "Choose from gallery".
The gallery pick is read with a bounded 12-MiB stream (mirroring the pipeline),
decoded into an in-memory oriented preview, and never written to disk before
the publish pipeline; a failed decode cancels the previous decode so the last
pick always wins. A small "1 of 2" pill makes the step explicit; Back returns
to step 1 instead of closing.

**Step 2 — audience and settings.** Three cards express the audience as an
explicit recipient snapshot: **Everyone** (all current friends, minus an
explicit exclusion set and capped at the server's 96 with an honest note),
**Close friends** (device-local ids intersected with the live friend list), and
**Custom** (a searchable, checkbox picker with Select all). The close-friends
list is editable in place and also from the friend's profile (badge + toggle);
it is never uploaded, and the server only ever sees the resulting recipient
rows. A settings sheet (also reachable from the top bar) owns the two
composer-wide toggles: **Show who viewed** (ON by default) and **Save Daily Ups
to my device** (OFF by default). The save toggle burns a small bottom-left
"Whisper" badge into a copy written to `Pictures/Whisper` after a successful
publish — strictly best effort, so a gallery failure never turns a successful
publish into an error.

Loading is a small inline indicator, a failed load is an honest retry row, and
zero friends is distinct from either; a background refresh keeps the list the
user can already see. At 200% font scale friend names wrap and the sheets keep
Done reachable. The primary action stays pinned with the quota label, keeps a
52dp minimum height and grows with the text; its label is `Share`, publishing
swaps in a spinner + `Sharing…`, and a short reason line appears only for the
first blocker in Busy → NoPhoto → NoAudience → NoQuota order.

Back (system or top bar) on a picked draft opens Discard / Keep editing instead
of silently dropping it; a successful publish clears the guard and hands off
through `onPublished`, which closes the overlay, refreshes the hub and shows an
in-app confirmation (no raw Toast). Upload chain: partition audience →
preprocess → seal → host → one sealed leg per reachable friend → publish RPC
(carrying the audience label) → self-sealed own row → opportunistic sweep
kick. Any failure up-chain maps to a fixed vocabulary of errors; a failure
*before* the publish RPC leaves zero server truth (nothing partial ever
exists). Retries keep the draft.

**Audience partition (post-lockup fix).** Sealing is fail-closed *per leg*,
not per publish: a friend whose ECDH key rotated without a chainable ROTv2
cert is skipped for that publish (never sealed to the untrusted fresh key
alone) and counted in the post-publish notice ("N skipped — their secure
session needs re-verifying"), while reachable friends still receive the up.
Any skip downgrades the stored audience label to `custom`, so the label
always describes the published snapshot. Only when *no* selected friend is
reachable does the publish fail closed before upload (no host blob, no quota
spend). This replaced the all-or-nothing M11 preflight, which locked every
poster out whenever any one friend had rotated without a cert — with 30-day
rotations and most of the fleet holding no cert yet, that was effectively
everyone.

### 12.6 Cleanup and honest notes

Expiry/deletion goes through two paths that reinforce each other: the state
flip hides the story instantly (RLS), and the **sweep worker** (service role,
lease-based with SKIP LOCKED, 10-minute leases, ≤20 attempts with backoff)
converges the hosted copy to deletion through the ownership ledger — no
database cron dependency. Deleted/expired stories prune locally even when the
sweep is unreachable.

Honesty notes: the `a` capability travels inside the descriptor and Room rows;
a viewer who somehow acquired it still cannot delete (poster-only RPC +
ledger-only sweep), so capability possession is not authority. Quota is
server-enforced; a stale local counter can neither permit nor deny a publish.
And: received ups keep their sealed bytes for the 24 hours, and there is no
"keep forever" tier — 24 hours is the whole contract, for everyone. W6's
accessibility and font-scale pass changed no wire format, RLS policy, or server
endpoint: the seen index stays device-local, and view receipts remain the
optional per-poster server row described above.

Story push pings carry poster ID and story ID; the poster's name rides only inside
encrypted Web Push payloads on the FCM-fallback path (external distributors
get IDs and resolve the name locally) — content-free either way.

The shade card for a Daily Up is per poster, not per story (a newer up
replaces it), and it is dismissed as soon as that poster's ring is on screen
in-app — opening from the hub or the stories bar used to leave a card behind
that only the next post from that person could replace. A push that lands
while that same ring is open is suppressed outright (the `currentChatId`
pattern, applied per poster), because the card would be cancelled a frame
later and only flash. The tap target carries the poster ID for a validated
route that falls back to the hub when the story has expired or been deleted
underneath it.

---

## 13. How it is verified

Whisper's cryptography is pinned with a deliberately paranoid test stack:

- **External reference vectors** — every expected value in the core crypto
  tests comes from a specification or an independent implementation (RFC
  7748 curve vectors in the X3DH arrangement, RFC 5869 Appendix A HKDF cases,
  cross-checked Double-Ratchet KATs, wire-cutoff boundaries). Nothing is
  verified against this repo's own output.
- **Security-matrix tests** for the ratchet (out-of-order, replay,
  reinstall desync, key-change strictness, skipped-limit behavior, and the
  forged-header-no-mutation property from §3.4), plus a chaos suite that
  asserts zero wrong-plaintext openings.
- **Pure-decision pins** for version negotiation, rotation certs
  (counter/timestamp anti-replay), and the handshake-failure block.
- **Self-interop honesty:** the interop suite only proves *this codebase*
  talks to *itself*; a systematic framing bug shared by both ends would pass
  there unnoticed — that gap is why the external-vector suite exists, and why
  broader signal-compat review remains on the roadmap (§14.5).
- **Model invariants & UI plumbing** — serialization round-trips, ordering,
  tombstone behavior, chat reactions, error vocabularies.
- **December 2026 audit pins.** `WireProtocolTest` gained the C1 pin-decision
  matrix, ROTv2 signer-domain cases (protocol-signer-signed passes, ECDH-signed
  fails, blank signer CHANGED), the 90-day ECDH window, proven-version
  merge/TTL, signer-cert pin filtering, and the story recipient decision.
  `WhisperCryptoStaticTest` pins the composite identity fingerprint (any
  component swap flips it; legacy ECDH-only values unchanged).
  `WhisperVerifyPayloadTest` pins QR v2 round-trip and v1 tagging.
  `WhisperGroupsTest` pins self-signed LEAVE, epoch bounds, log-head frame
  sealing, and hash-chain verification incl. middle-deletion degradation.
  `WhisperEncryptedImageHostTest` pins the download allowlist predicate.
  Cross-owner same-id coexistence is pinned in both store suites, and
  `WhisperCompositePkMigrationTest` (instrumented) proves the v3-to-v4 rebuild.
  The SQL smoke suite gained privilege/quota/endpoint/story-host checks
  (sections 11-12 of `main-whisper-smoke.sql`).
- **UI navigation and honest-state pins.** `WhisperUiGuardsTest` fixes the
  1.2 s `ElapsedTapGate` window (first accept, same-frame reject, exact
  boundary accept, boundary-minus-one reject, reset re-arm). The gate is owned
  by the Groups and Daily Ups view models, so a double tap cannot push the same
  destination twice across recompositions, and neither screen carries a
  composition-locked timer anymore. Hub sync failures render inline (failure
  panel with no cache, banner over stale content with a cache); only
  viewer-scoped failures reach the snackbar.
- **Stories-strip freshness pin.** `WhisperDailyUpsSyncThrottleTest` fixes the
  pure `dailyUpsSyncDue` window behind the Chats-tab rail's reconcile: the
  first pass in a process, inside/exact/one-millisecond-early boundaries, and
  a clock reading behind the anchor. The throttle can therefore neither spam
  the story plane nor wedge itself shut.
- **Compose share-block pins.** `WhisperComposeCtaTest` fixes the pinned
  CTA precedence — Busy (publishing or published) wins over NoPhoto, which wins
  over NoAudience, which wins over NoQuota; only a ready draft returns None.
  This is pure state math, no ViewModel or device required.
- **Groups hub search pins.** `WhisperGroupSearchTest` fixes the pure predicate:
  blank/whitespace always passes, name matches ignore case and surrounding
  space, the latest preview matches, and an unrelated query rejects.
- **Group chat copy pins.** `WhisperGroupChatCopyTest` fixes the text-only
  clipboard predicate: a non-blank body is copyable; blank or whitespace-only
  bodies are not. The screen combines that predicate with poll/vote/close
  exclusion, and the action sheet takes the resulting flag rather than
  re-deriving it.
- **W6 accessibility, font-scale, and recomposition review.** Both Daily Ups
  rails merge each ring into one node whose action label carries the name,
  live-story count and seen state; composer previews announce the "Tap to
  change" chip as part of the canvas; group avatars are decorative beside their
  titles; and the info hero actions carry explicit labels. At 200% font scale
  the share CTA grows from a 52dp minimum, audience names wrap, the info chips
  wrap, and the six reaction emoji keep a 26dp physical size. The hub's
  own/friend split is remembered per `posterGroups` emission, and the viewer's
  progress fill lives in its own row, so the pager and chrome do not recompose
  on every animation frame. This is a static code/constraint audit, not a
  device frame-rate measurement; the six-frame decoded viewer window and
  one-frame preload are unchanged, and no performance numbers are promised
  from it.
- **Instrumented media test** for Daily Ups: a fully geotagged, device-labeled
  test photo must publish with *zero* surviving EXIF/GPS tags on the exact
  publish bytes — device-only, like all Bitmap work.
- **An enforced per-commit gate for UI work.** The October 2026 hardening
  cycle (six rounds over the group/Daily-Ups screens and their shared
  loaders) runs on a fixed invariant: every round compiles with
  `:app:compileDebugKotlin` and finishes with the same seven pre-existing
  failures (all in unrelated engine suites, none Whisper-related). The frozen
  starting point was 530 tests; each wave records its exact total in its gate
  log, and no new name may fail. That cycle's gate log recorded 561 tests at
  W5/W6 with the same frozen seven (W6 added no tests). That is a historical
  baseline, not today's total. A grep counts ~1050 `@Test` annotations under
  `app/src/test` (Dec 2026). Nothing
  behavioral lands outside that gate. That UI cycle deliberately left the
  SQL/edge surfaces untouched; a later, separate Groups/Daily-Ups audit
  hardened them (next bullet) and they still belong to the ship-day runbook
  (`supabase/POST_DEPLOY_SMOKE.md`).
- **Groups / Daily-Ups hardening, then enablement (v1.1.8).** The
  client planes gained the missing realtime `subscribe()`, bounded event
  verification, verified-cache group pictures, outbox/blob cleanup, bounded
  fan-out, audience-before-upload story publishing with one ambiguous-retry,
  multi-page envelope reconcile, absolute story expiry and atomic viewer state. The SQL plane gained a
  membership requirement on typing writes, invitee events limited to
  `join`/`decline`, a `+1` epoch-jump cap, receipt/reaction message-reference
  triggers, the newest-first story-recipient index, identity-keyed reaction
  removal, the recipient-row policy narrowed to self-only (an audience member
  could previously enumerate a poster's whole audience), and complete
  account-purge coverage of the FK-less group tables.
  v1.1.8 then flipped both compile flags on and resolved the deleted-signer
  blocker: the signer archive no longer cascades with `auth.users`, the purge
  keeps it, and `whisper-bundle-fetch` returns a signers-only bundle for
  deleted accounts. The Daily Ups composer also caps its default audience
  deterministically, explains the 96-person ceiling, blocks adding past it,
  and refuses to upload for an over-cap audience; the poster's self copy is
  sealed before the publish RPC (a self-seal failure publishes nothing) and a
  local self-row write failure can no longer turn an already-published story
  into a "retry" that double-posts. Group/story push fan-out now runs with
  bounded concurrency instead of one sequential round-trip chain per member.
  Quotas are unchanged: group fan-out is 600 envelopes per day per sender,
  story publishing is 5 per day per poster, and signup is 5 per day per IP
  address. Signed-log verification and descriptor shapes are unchanged, and
  no cryptography changed in that cycle.
- **The SQL baseline is now executed, not just reviewed.**
  `supabase/tests/run-local-smoke.sh` boots a disposable
  `postgres:16-alpine`, installs a shim for the hosted baseline the repo does
  not vendor (auth/storage schemas, API roles, pgcrypto in `extensions`, base
  tables, realtime publication), applies `main-whisper-sql.sql` twice (fresh
  build + idempotent re-run), and runs the behaviour suite. That run found and
  fixed four replay defects that a fresh project would have hit:
  `whisper_blocks` was policied before it was created,
  `whisper_discover_profiles`/`whisper_bypass_attempt`/
  `whisper_purge_account_data` had grants before their (pruned) definitions,
  and `gen_random_bytes` was not schema-qualified. The smoke suite also runs
  the data-present replay and a legacy cascade-FK upgrade simulation, and now
  asserts the *intended* post-fix behavior: the public signer archive survives
  account deletion (check 8) and the table carries no FK (check 9), so the
  Groups launch blocker is pinned as a regression test. The hosted runbook
  (`supabase/POST_DEPLOY_SMOKE.md`) still owns checks that need real keys and
  edge deployments.
- **Regression cover from the October 2026 locked-message defect (§3.9).** The
  existing suite pins copy-commit ratchet behavior and the merger's
  locked → plaintext rule. The fix added `WhisperSelfReadStoreTest`, which
  exercises the durable self-read path through its sealing seam: a copy written
  at send time is recalled by message id after a cold start, is unreadable by
  another owner account, resolves conversation previews by wire-ciphertext
  hash, rejects (and prunes) a sealed blob moved onto another message id, is
  forgotten on delete, and is bounded by `MAX_PER_OWNER`. The account-scoping
  side is covered by `WhisperSessionFilesTest`, which pins the on-disk layout
  and the upgrade rules with real files: two accounts on one install each adopt
  the legacy snapshot whose peer they are, a file mis-swept into the peer's own
  directory is reclaimed by the counterpart account, an existing scoped file is
  never overwritten, and nothing is adopted for a self-peer. The store itself
  still needs an Android context and a Supabase client, so its wiring is
  covered by the compile plus the Whisper suites; the file-attribution rules
  that caused the account-switch regression are now tested directly instead of
  passing by omission.
- **Container, vault, and recovery cover.** `SecureContainerTest` pins the
  binary/text envelope: round-trip, wrong secret, wrong app binding, tamper
  detection, version/work-factor bounds, and truncation. The Android-only
  `SecureContainerInstrumentedTest` adds the `TOOLZ-AUBUP/2` text path,
  legacy decrypt compatibility, wrong-code/non-six-digit rejection, and the
  recorded-work-factor rules. `WhisperPlaintextVaultTest` pins the incoming
  vault: an opened message survives a lost session, rows are account-isolated,
  previews resolve by wire-ciphertext hash, a sealed blob moved onto another
  id is rejected and pruned, retention keeps the newest `MAX_PER_OWNER`, and
  export/import re-seals entries for a new install under the new owner id.
  Room migration 2→3 (adding `whisper_plaintext_vault`) is covered by the
  generated schema `3.json` and the instrumented migration suite; it still
  needs a device to execute, like the other Room instrumentation.

---

## 14. Limits, trade-offs, and the honest security statement

A few design constraints documented as *decisions*, not surprises:

1. **Ratchet gap-loss residual.** Forged headers and far-future counters
   fail closed *before* any state mutation, so an attacker cannot spend
   honest keys. A residual remains: a malicious server can force a
   gap-handshake re-connection attempt at most once per 30 s per peer — a
   bounded availability annoyance, not a confidentiality or loss path.
2. **Group fan-out budget (600 envelopes per day per sender).** This is a
   working calibration, not a hard technical limit. A full 12-member group
   allows about 50 messages per day. Smaller groups allow more. The limit
   curbs scripted one-to-many spam. One SQL value plus a mirrored client
   constant controls it (`DAILY_ENVELOPE_BUDGET` in
   `WhisperRepositoryGroups.kt`). The operator owns the value. Users who hit
   it get a daily-limit message, not a generic error.
3. **Signup gate (5 signups per day per IP address).** This is a speed
   bump, not the only server-side brake it was once described as
   (December 2026 audit, finding H4): the client check fails open on
   transport errors, the counting RPC was callable by `anon`, and a modified
   client can call GoTrue sign-up directly. The edge now keys the budget on
   the rightmost (proxy-appended) `X-Forwarded-For` entry instead of the
   client-spoofable leftmost one. Caveat: carrier-grade NAT (CGNAT) can put
   many genuine users behind one IP address. If logs show that problem, the
   fix is a function-side allow-list for that carrier range.
4. **Group signing keys and reinstalls** were resolved in 1.1.7 by the
   account-owned signer history (§11.1). Residual: the trust boundary of that
   set is served by the *bundle endpoint*, same as 1:1 — the operator is the
   boundary of last resort. Honest qualification (December 2026 audit, C1):
   peer signer sets are pinned per peer since the Dec 2026 follow-up
   (TOFU snapshot, then intersected — server-added certs are dropped), so a
   fresh-signer substitution fails closed. Pre-1.1.7 dev groups may keep
   unresolvable histories from before the archive trigger existed
   (accepted: groups were not public before this release). Log-head sealing
   shipped in Dec 2026: every group frame seals the sender's verified head
   (seq + SHA-256 of sign bytes) in its AEAD plaintext, and receivers
   detect divergence (same-seq different hash -> degraded banner + resync;
   behind -> resync). The December 2026 audit (H6) additionally found and
   the follow-up fixed: unsigned LEAVE (now self-signed verified), epoch
   jumps (now bounded to +1 with non-bumping types pinned), createGroup
   seq burns (now head re-read per invite), and missing hash chaining —
   the dual-mode chain verifier (`@ph` predecessor hash, contiguous seq
   after activation) is shipped with PUBLISHING flag-gated off
   (`CHAIN_PUBLISH_ENABLED`) until the next release flips it together with
   the SQL group-write version floor, so §11.1's "never trusts the server"
   holds with that one staged exception.
5. **Audit status (December 2026) and what it does not mean.** Whisper uses
   a custom end-to-end construction and received an **internal code audit
   in December 2026** covering 1:1 v2/v3 crypto and session storage,
   group/Daily Ups sealing, local persistence, and the Supabase SQL/edge
   surfaces (plus a Password Vault security review in the app repo). That
   audit is **not** an independent/third-party audit or certification, and
   Whisper must not be described as "independently audited" or guaranteed
   "secure" on its basis; no libsignal production-parity review has been
   done. The audit's headline findings were then FIXED in the December 2026
   follow-up pass: X3DH IK + protocol signer are now pinned per peer (TOFU
   at first handshake/bundle, fail-closed on change, manual accept re-pins)
   and safety numbers/QR are composite over ECDH+IK+signer (C1, §2.1/§3.6);
   ECDH rotation mints a real ROTv2 cert signed by the protocol signer and
   published atomically with the new key, v1 cert path deleted (H2, §3.6);
   group LEAVE is self-signed, epoch jumps bounded, seq burns fixed, frames
   seal the verified log head, and the chain verifier is dual-mode with
   publishing flag-gated for the next release (H6, §11/§14.4); signup RPC is
   service-role-only with a fail-closed client, username checks quota anon
   callers by IP hash, bundle-fetch verifies user JWTs with atomic OPK
   claims and quotas, push endpoints are shape-constrained, story publish
   requires an ImgBB host + ownership-ledger match, image-delete legacy
   capability path is denied, and story-sweep pings are budgeted (H4/H5,
   M4/M5/M6/M11/L4/L9). Earlier cheap fixes also shipped: null/low-order DH
   hard-fails X3DH (H3), release Logcat throwable hygiene (H7), rightmost-XFF
   signup budgeting (H4), in-place legacy-token migration (H1), fail-closed
   X25519 seed handling (M3), composite-PK vault/self-read tables (M9),
   persisted proven-version/failure state (M2/A-5), and cumulative
   legacy-AAD counters (A-7, flag NOT yet flipped). Remaining tracked
   residuals: first-use-after-upgrade pins are TOFU (inherent);
   safety-number false-positive fixes (Dec 2026 follow-up): manual Accept
   now clears the pin-block marker and resets the failure streak, bundle-less
   peers accept ECDH-only instead of deadlocking, ROTATED_AUTO adopts
   key+counter atomically everywhere, IK pins land only after frame AEAD,
   signer rotation via pinned history is accepted, persisted certs ignore
   past age (counter+signer are the replay defense), and send-path proven
   checks hydrate sessions from disk; chain
   PUBLISHING flips next release with the SQL write floor (B-2 phase 2);
   sid widening + AAD binding awaits a v4 wire version (M13); legacy-AAD
   flag flip awaits fleet counter evidence (M1); profiles presence gating
   beyond realtime removal is a product decision (M10 Step B); GoTrue
   signup-hook enforcement and bundle-fetch Phase-2 JWT contract are
   operator/deploy steps (H4/M5). The plaintext vault + consumed-key
   retention still bound the forward-secrecy claim (§3.4). Honest copy
   everywhere else: "custom E2EE protocol, internally code-audited Dec 2026
   — not independently audited or certified; only v3 messages are designed
   for forward secrecy, subject to the documented limits."
6. **Unconditional presence and typing is the design's most debatable
   product stance.** Last-seen, typing, and read receipts are deliberately
   uniform — no per-user opt-out (§8.1). Every serious reviewer will cite
   this first against a privacy messenger, and that is acknowledged rather
   than buried here: the reversal path exists (the opt-out columns were once
   in the schema and can be re-introduced without touching the crypto),
   nothing in §2.1's "never visible" list depends on these signals being
   unconditional. It is a product calibration call, owned by the operator,
   not an architectural constraint.
7. **Locked-message field report (October 2026): fixed, with residuals.**
   The report was that 1:1 history could render "This message can no longer be
   decrypted on this device" for every row, that own messages flickered, and
   that switching accounts locked everything. Three independent causes stacked
   (§3.9) and all three were fixed in the same cycle: a persistent, per-owner,
   Keystore-sealed self-read copy for the user's own sends (written before the
   network insert, so no echo can race it); own-row resolution ahead of any
   ratchet attempt on the history, realtime and conversation-preview paths; and
   account-scoped session files and in-memory ratchets with a pinned scope on
   every live session, lazy per-peer adoption of the pre-scoping files (a
   whole-directory sweep is what handed one account the other's sessions), and
   same-install handshake convergence that keeps the account-switch pair in
   step: the software X3DH identity (not the hardware envelope key) marks the
   peer as the same install, the session with the newer initiator timestamp
   wins on both sides, the losing session is retained read-only so the
   already-sent messages still open, and a frame whose session cannot be
   derived at all flags a desync that makes the next send start a fresh
   session. Sign-out clears those in-memory chains, the superseded-session
   memory (files stay per account), the desync flags and the sent-plaintext
   memo. The key trust store
   intentionally remains install-wide, because peer identity keys are not
   account state. Residuals are stated honestly rather than hidden: rows sent
   before this build have no self-read copy and cannot be recovered if their
   ratchet state is already gone; a pure frame on a session whose handshake
   never reached the device has no key material to recover; and the chat still
   has no explicit "decrypting" state, so a received row can briefly show the
   locked marker before its first successful decrypt (the merger heals it).

Deployment/operational runbooks (rollout, smoke tests, edge redeploys) live
outside this document, on purpose: `supabase/POST_DEPLOY_SMOKE.md` and the
release checklist cover them.

---

## Appendix A: file map

Paths relative to `app/src/main/java/com/frerox/toolz/`.

**Core data — `data/whisper/`:**

`WhisperRepository.kt` (orchestrator) + `WhisperRepositoryGroups.kt`,
`WhisperRepositoryStories.kt`, `WhisperRepositorySocial.kt`,
`WhisperRepositoryProfile.kt` · `WhisperCrypto.kt` (hardware identity),
`WhisperSelfLegCrypto.kt` (self-leg anchor), `session/` (`WhisperRatchet`,
`WhisperSessionFactory`, `WhisperSessionStore`, `WhisperSessionFiles`
(account-scoped on-disk layout + legacy adoption + read-only `alt/`
superseded-session layout),
`WhisperSessionSecretProtector`, `WhisperV3Codec` in `data/whisper/session/`),
`WhisperEnvelope.kt` (wire codecs), `WireProtocol.kt` (pure decisions),
`WhisperPrekeyManager.kt`, `WhisperKeyTrustStore.kt`,
`WhisperKeyRotationStore.kt`, `WhisperProtocolConfig.kt`,
`WhisperAuthManager.kt`, `WhisperModels.kt` (shared data models),
`WhisperGroupEntities.kt`, `WhisperGroupPolicy.kt`,
`WhisperGroupNotifications.kt`, `WhisperGroupReadStore.kt`,
`WhisperStorySeenStore.kt` (device-local Daily Ups seen set + pure codec),
`WhisperStoryLocalEntity.kt`, `WhisperDailyUpPhotoPreprocessor.kt`,
`WhisperOutgoingQueue.kt` (Room outbox + delivery), `WhisperDeliveryScheduler.kt`,
`WhisperMessageDao.kt`/`WhisperMessageEntity.kt`/
`WhisperLocalTombstoneEntity.kt`,
`WhisperSelfReadStore.kt` (device-sealed self-read copies for own sends +
`WhisperSelfReadSealer` seam), `WhisperEncryptedImageHost.kt`,
`WhisperImageCipherTransport.kt` (WZ1 container), `WhisperImagePreprocess.kt`,
`WhisperAvatarCodec.kt`, `WhisperAvatarLoader.kt`,
`WhisperImageDiskCache.kt`, `WhisperDeletedMessagesStore.kt`,
`WhisperHiddenChatsStore.kt`, `WhisperMutePreferences.kt`,
`WhisperUndoBufferStore.kt`, `WhisperAubupManager.kt` (access-file backup),
`WhisperNotificationManager.kt`, `WhisperErrorMapper.kt`,
`WhisperPinConfig.kt` (identity constants), `PlayIntegrityAttestor.kt`,
`EdgeFunctionClient.kt`, `EncryptedBlobHost.kt`, `ProtocolDiagnostics.kt`.

**UI — `ui/screens/whisper/`:** `WhisperMainScreen.kt` (hub: chats/friends/
requests/discover/profile tabs) + `WhisperMainScreenComponents.kt` (row
cards), `ChatMessageMerger.kt`; `WhisperChatScreen.kt` +
`WhisperChatViewModel.kt` (1:1 chat), `WhisperGroupChatScreen.kt` +
`WhisperGroupChatViewModel.kt` + `WhisperGroupChatParts.kt` (group chat),
`WhisperGroupInfoScreen.kt` + `WhisperGroupInfoViewModel.kt` +
`WhisperGroupInfoParts.kt`, `WhisperGroupPermissionsScreen.kt` +
`WhisperGroupPermissionsViewModel.kt`, `WhisperGroupUiKit.kt`,
`WhisperGroupsSection.kt` + `WhisperGroupsViewModel.kt` (Chats-tab section),
`WhisperDailyUpsScreen.kt` + `WhisperDailyUpsViewModel.kt`,
`WhisperDailyUpsComposeScreen.kt` + `WhisperDailyUpsComposeViewModel.kt`,
`WhisperDailyUpsStoriesBar.kt`, `WhisperStoryGrouping.kt` (pure poster
grouping, rail order, viewer order), `WhisperProfileTab.kt`,
`WhisperUserProfileScreen.kt` + `WhisperUserProfileViewModel.kt`,
`WhisperVerifyQrDialog.kt`, `WhisperAuthScreen.kt` +
`WhisperAuthViewModel.kt`, `WhisperOnboardingScreen.kt`,
`WhisperBuildGate.kt`, `WhisperBypassValidator.kt`,
`BypassScreenshotHandler.kt`, `SecureWindow.kt`, `WhisperToast.kt`,
`WhisperPermissionBanner.kt`.

**Push — `push/`:** `WhisperPushService.kt`, `WhisperPushRegistrar.kt`,
`WhisperPushNotifier.kt`.

**Backend — `supabase/`:** `migrations/main-whisper-sql.sql` (canonical
baseline), `functions/` (see §8.2), `migrations/whisper-sql-info.md`,
`POST_DEPLOY_SMOKE.md` (ops runbook).

**Workers:** `WhisperDeliveryWorker.kt`, `WhisperLocalCleanupWorker.kt`,
`WhisperClipboardClearWorker.kt`.

---

## Appendix B: glossary

| Term | Meaning here |
|---|---|
| **AAD** | Additional authenticated data — extra bytes bound into AEAD ciphertext so a valid ciphertext cannot be replayed into a different context |
| **Bundle** | A peer's published key package: identity binding, signed SPK, an OPK |
| **Descriptor** | The sealed, self-contained story reference: photo URL + key + expiry + receipts flag (+ poster's delete capability) |
| **Envelope (v2)** | The static-identity multi-key sealed body; self-healing, no forward secrecy |
| **Epoch** | A group's membership version; every message is sealed for exactly one |
| **Event log** | The admin-signed sequence that defines group membership and permissions |
| **Fan-out** | Sealing one group message once per recipient (≤12 members) |
| **Frame (v3)** | A Double Ratchet message; forward-secretive |
| **GoTrue** | Supabase's auth service, here fronted by username/token facades |
| **OPK / SPK** | One-time prekey / signed prekey in a peer's bundle |
| **RLS** | Row-level security — Postgres policies that decide which rows a database identity may touch |
| **Realtime publication** | The set of tables whose changes stream to subscribed clients |
| **Remote wake ping** | A push notification carrying no content — only IDs + event kinds (encrypted on FCM-fallback hops) |
| **ratchet lost / placeholder** | The honest UI state for a message that cannot open because part of the session history is unrecoverable |
| **Self-read store** | `whisper_self_read` (WhisperDatabase/Room v4 in `toolz_whisper_db`; composite (ownerId,messageId) PK since v4; table introduced at AppDatabase v66) + `WhisperSelfReadStore` — the durable, Keystore-sealed copy of this device's own sent plaintext, keyed by `(ownerId, messageId)` and bound to the message id; the in-process `sentV3PlaintextMemo` is only its hot-path cache (§3.9) |
| **Static envelope** | §3.2's v2 sealed body; called "static" because it uses pinned long-term identities |
| **TOFU** | Trust-on-first-use — pin the first key seen; subsequent changes are fail-closed |
| **Web Push (RFC 8291/8292)** | Standard browser-push encryption/auth; used on the FCM-fallback hop |
| **Whisper code (access file)** | The credential-only backup artifact for account moves, restored via deep link or vault |
