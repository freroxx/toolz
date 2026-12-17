# Password Vault architecture

SQLCipher vault with biometric gate and autofill. Architecture notes verified from code in this repository.

Contents:
1. Overview and honesty notes
2. Unlock + list
3. Generator + breach check
4. Autofill
5. File inventory
6. Trailer audio script (~20s)
7. Demo beats
8. What not to claim

## 1. Overview and honesty notes

Local-first credential vault. Passwords and notification history live in the SQLCipher app database; clipboard attachments are AES-GCM blob files keyed from the same passphrase (`ClipboardBlobStore`). The only network call the vault makes is the HaveIBeenPwned k-anonymity check, which sends only the 5-char SHA-1 prefix. It runs on a manual Scan (paced 350ms), on a per-card check, when you save a new or changed password, and after CSV import for the distinct imported passwords. The vault itself requests no storage permission (CSV import/export use the system picker/`CreateDocument`). CSV import is deduplicated against existing rows and within the file (host-normalized); the import result reports what actually landed. Password history is stripped from `.tzbk` exports. Internal security review (December 2026) — not an independent audit or certification.

- Encryption: SQLCipher (`net.zetetic:sqlcipher-android`, `SupportOpenHelperFactory(KeyManager.getOrCreateMasterKey())`), passphrase (64-hex) in the `EncryptedSharedPreferences` store `toolz_vault_prefs` under key `vault_passphrase` (`KeyManager.kt:29-30,75-83`). It is never exported: a `.tzbk` backup holds portable JSON exports, not database files, and restore re-encrypts under the destination device's own key (legacy archives carrying `security/sqlcipher_passphrase.txt` still restore; that entry is ignored). PIN/password protection wraps the whole archive (a 6-digit PIN is only 1,000,000 offline guesses — use a real password for sensitive backups). Treat such an archive as a secret (`LocalBackupManager.kt:147-167`). Backups containing Password Vault or AI keys now **require** PIN/password protection (enforced in `LocalBackupManager` and the protection dialog), scheduled backups exclude PASSWORDS/AI_KEYS/Whisper access+history/clipboard entirely, `passwordHistory` is stripped from `passwords.json` in exports, and cross-device restore writes rows into the live databases under the destination device's own key, leaving the stored passphrase untouched (an earlier build swapped/rekeyed to the backup passphrase, which broke cross-device restore). App/Whisper databases run with `PRAGMA secure_delete=ON`; backup rules exclude `toolz_vault_prefs.xml`. The gate is a UI lock (the database opens eagerly under the stored key regardless of authentication) — documented, not cryptographic. Tracked future work (needs a schema/crypto project, not yet shipped): user-passphrase-bound key, vault notes/categories/favourites/TOTP columns (Room v76+), history table with expiry.
- Table `passwords`: `id,name,url,username,password,strength 0-4,pwnedCount,isToken,createdAt,lastUsedAt,passwordHistory (max 5)`.
- Auto-lock on `Lifecycle.ON_STOP`. The lock state and the per-card reveal state are deliberately not saved-state-restorable, so a process-death restore always starts locked with passwords hidden; a revealed password also auto-hides after 30 seconds. The vault screen sets `FLAG_SECURE`, so screenshots and the recents thumbnail cannot capture its contents while it is composed. Every autofill dataset is authentication-gated: tapping one opens `AutofillActivity`, which prompts with `BIOMETRIC_STRONG or DEVICE_CREDENTIAL` (the `BiometricPromptUtils` default), so a device credential can stand in for a fingerprint. No secret is filled before that prompt succeeds.

## 2. Unlock + list

`ui/screens/password/PasswordVaultScreen.kt` starts locked in `BiometricGate` (fingerprint tile 116dp + `ExpressivePulseIndicator`, suppressed under reduced motion; the gate checks `canAuthenticateVault` first and shows an enrolment/error message instead of a dead-end pulse). Unlock via `BiometricPromptUtils.showBiometricPrompt(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)`. Relocking on `ON_STOP` also dismisses add/edit/delete/generator surfaces. Web entries render a local monogram avatar only — no remote favicon fetch (that previously leaked every vault domain to a third party on each list render).

- Unlocked: 3 `VaultStatCard`s (`total/breached/weak`) + `TierDistributionBar(5)` + search + `ScanButton` + grouped list.
- `PasswordVaultViewModel`: single `passwordDao.getAllPasswords()` flow. Search debounced 250ms on `name/username/url/normalizeHost`.
- `categorize()`: `INCOMPLETE (empty pass)`, `CRITICAL (breached>0 or strength 0)`, `WEAK (1)`, `MID (2)`, `STRONG (3)`, `ELITE (4)`.
- `CredentialCard`: collapsed header (app icon avatar + smart name + quick-copy + strength badge), expand reveals user/pass with reveal toggle (auto-hides after 30s), `VaultClipboard.copySecret()` (sensitive clip on API 33+, auto-clear in 30s; the clear worker stores only the secret's SHA-256 hash, never the secret), HIBP count, history. Copying records `lastUsedAt` for autofill ranking. Swipe right (StartToEnd) = Edit, left (EndToStart) = Delete. `Whisper E2EE` badge when the name starts with "Whisper" or the URL contains `whisper.toolz.app`; it reads `Whisper Token` instead when the name contains "Anon" or the password itself is 64-hex.
- Reuse detection: entries sharing a non-empty password get a `Reused` badge, and a warning banner under the search field counts them while any exist. Adding an account that exactly duplicates an existing name+username+URL is refused with a message.
- Unlock gate: the fingerprint tile is the one liquid-glass surface in the vault when the global liquid-glass option is on (solid primary tile otherwise); the surrounding pulse affordance is suppressed when the system reduced-motion preference is on.

## 3. Generator + breach check

- `util/password/VaultPasswordEngine.kt PasswordSpec(length,includeLowercase/includeUppercase/includeNumbers/includeSymbols,customSymbols,excludeAmbiguous,pinMode)`, `MIN_LENGTH 4 / MAX_LENGTH 128` (the UI and `GeneratorSpecStore` clamp to that range; `generate()` itself accepts 1..128 but now fails when length < enabled class count instead of silently dropping the per-class guarantee), `generate() + generateMemorable()`, persisted via `GeneratorSpecStore`. Custom symbols are deduplicated in the pool. Memorable passphrases use enlarged 48×48 wordlists and the sheet reports their true wordlist entropy (`memorableEntropyBits`, ~71 bits at 4 segments) instead of the inflated character-based score. UI: `GeneratorBottomSheet / GeneratorCard` (length changes regenerate on slider release, not every tick). Strength assessment (`assess`) is pattern-aware: a string repeating a short block (`aaaa…`, `abcdabcd…`) scores by the block's entropy, repetitive strings scale down with distinct-ratio, and the length bonus requires effective (non-repeated) length — repeated-block passwords no longer certify as STRONG/ELITE.
- `util/password/PwnedCheck.kt`: `https://api.pwnedpasswords.com/range/$prefix` k-anonymity (only the 5-char prefix leaves the device; the suffix is matched locally; failures log class-name only). Full-vault `scanVault()` is manual only (350ms pacing per **distinct** password, no auto-scan on launch); single-card `checkPwned(card)` is available. Add/update also computes `PasswordGenerator.calculateStrength 0-4` (a facade over `VaultPasswordEngine.tierOf`) **and** runs a HaveIBeenPwned (HIBP) check on add when the password is non-empty, on update only when the secret changed (a failed check on a changed secret stores unknown/null, never the old secret's count).
- `util/password/CsvEngine.kt`: header-tolerant import (caps at 5,000 rows, skips empty/over-1024-char passwords, caps name/url/username lengths) and RFC-4180-style export with formula-injection guarding. Deduplication is **not** in `CsvEngine`: `PasswordVaultViewModel.importCsv` drops rows whose host-normalized `Triple(name,username,host)` already exists in the vault or earlier in the same file, reports the actually-inserted count, then breach-checks distinct imported passwords. Export is wired in the vault top bar (`CreateDocument`) behind a plaintext-CSV warning dialog.

## 4. Autofill

`service/ToolzAutofillService.kt` (API 26+, `BIND_AUTOFILL_SERVICE`) + `AutofillActivity` picker.

- `AssistStructureParser` finds `passwordId` (variation `PASSWORD/WEB_PASSWORD/NUMBER_PASSWORD` or hint/class/id contains `password`) + `usernameId` (hints/idEntry containing `username/email/login`, contentDescription containing `username/email`, or, for a bare text field, a password field already seen or `user/account` hints) + web domains.
- `findMatches(domains,targetPkg)`: candidate fetch by host/package substring, then a strict filter — a credential is offered only on a dot-boundary host relationship (exact host or parent/child subdomain) or an exact `android://<package>` binding, never on a substring hit alone (look-alike hosts such as `bank.com.evil.example` cannot surface a real credential). `distinctBy id`, relevance-sorted, `take(5)`. Every `Dataset` (matches and the master picker row) sets `setAuthentication(pendingIntent)` → `AutofillActivity`, which requires biometric-or-device-credential before any secret is returned. Master dataset titles are exactly `Search more in Vault` (when matches exist) / `Open Toolz Vault`. `onSaveRequest()` is a no-op success.

## 5. File inventory

- `ui/screens/password/PasswordVaultScreen.kt`, `PasswordVaultViewModel.kt`, `components/GeneratorCard.kt`
- `service/ToolzAutofillService.kt`, `service/AutofillActivity.kt` (the authentication-gated picker)
- `data/password/PasswordEntity.kt`, `PasswordDao.kt`, `di/DatabaseModule.kt`
- `util/security/BiometricPromptUtils.kt`, `util/security/KeyManager.kt`
- `util/password/VaultPasswordEngine.kt`, `PasswordGenerator.kt`, `PwnedCheck.kt`, `VaultClipboard.kt`, `PasswordUtils.kt`, `CsvEngine.kt`, `GeneratorSpecStore.kt`
- `worker/VaultClipboardClearWorker.kt` (hash-only clipboard clearing), `util/SensitiveClipboard.kt`, `data/backup/LocalBackupManager.kt` (protected-backup enforcement; restore keeps the destination key)

Permissions: `USE_BIOMETRIC`; the autofill service is protected by `BIND_AUTOFILL_SERVICE` (a service permission, not a `uses-permission`); `INTERNET` is used by the vault only for HIBP prefix checks (Scan / per-card / save). Supabase is not involved. There are no vault tables or edge functions in `supabase/` (that tree is Whisper-only).

## 6. Trailer audio script (~20s)

Public demo note: this script is for recording the short demo. It describes what the recording shows and says. It is not a separate feature list, and the limits in sections 1 to 5 apply to the demo as written.

> [0:00 SFX: fingerprint *blip*. Pulsing fingerprint fills screen, vault springs open]
> "One touch. Every password."
> [0:06 UI: tier bar fills, tap bank card, reveal + copy toast]
> "Encrypted on your phone. Breach-checked by hash prefix. Passwords never uploaded."
> [0:13 Cut to Chrome login. Toolz autofill row slides up → biometric → fields fill]
> "And it types for you, anywhere. Toolz Vault."

Alt 6s cutdown: "Fingerprint in. Passwords out, only for you."

## 7. Demo beats

Public demo notes: these beats are filming steps for the demo recording, in order. They show the screens named in sections 2 to 4. They do not add features beyond those sections.

1. Fingerprint pulse → vault opens with tier bar.
2. Tap card → reveal + one-tap copy toast.
3. Chrome login → Toolz autofill row → biometric → fields fill.
4. Tap Scan → breached card flashes red `CRITICAL`.
5. Swipe card → Edit / Delete; show Whisper token badge.

## 8. What not to claim

- Do not say "unhackable / military-grade": it is SQLCipher + an EncryptedSharedPreferences/Keystore-backed passphrase + a biometric-or-device-credential gate; say "encrypted on-device".
- Do not say "auto breach monitoring": there is no background full-vault monitoring. HIBP runs only on manual Scan (350ms pacing), per-card check, or when you save a new/changed password, and only the 5-char hash prefix leaves the device.
- Do not say "cloud sync": there is none. Backup is via local `.tzbk` export, which never contains the SQLCipher passphrase (an unprotected archive exposes the exported rows directly; PIN/password protection wraps the whole archive, and a PIN is weak). Do not say scheduled backups include the vault: they exclude Password Vault, AI keys, Whisper access/history, and clipboard entirely.
- Do not say the biometric gate cryptographically locks the database: it is a UI lock over an eagerly-opened SQLCipher database keyed from EncryptedSharedPreferences.
- Do not say autofill saves passwords from apps: `onSaveRequest()` is a no-op; creation happens in the vault.

## UI refinement (December 2026)

The vault list is built on the shared expressive kit. The stats row, tier distribution, and reused-password warning now scroll away with the list instead of staying pinned, while search and the active-filter chip stay reachable. Stat cards and tier legend chips are working filters (total clears, breached/weak/reused and per-tier chips toggle), the breach scan button shows live progress and cancels on tap, and a skeleton covers the first database emission so an empty vault never flashes before load finishes. Credential cards use the compact liquid-glass tile dose when the global liquid-glass option is on (full glass stays reserved for the biometric hero tile), carry an expand chevron with screen-reader state, expose copy-username and open-site actions, and wrap long secrets to three lines when revealed. The biometric gate prompts automatically on entry and the add/edit form scrolls with the keyboard, shows inline required-field errors, and keeps non-secret fields across process death (the password field intentionally does not).
