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

Local-first credential vault. Passwords and notification history live in the SQLCipher app database; clipboard attachments are AES-GCM blob files keyed from the same passphrase (`ClipboardBlobStore`). The only network call the vault makes is the HaveIBeenPwned k-anonymity check, which sends only the 5-char SHA-1 prefix. It runs on a manual Scan (paced 350ms), on a per-card check, and when you save a new or changed password. The vault itself requests no storage permission (CSV import uses the system `GetContent` picker). CSV import is deduplicated against existing rows; export is a plain in-memory CSV string.

- Encryption: SQLCipher (`net.zetetic:sqlcipher-android`, `SupportOpenHelperFactory(KeyManager.getOrCreateMasterKey())`), passphrase (64-hex) in the `EncryptedSharedPreferences` store `toolz_vault_prefs` under key `vault_passphrase` (`KeyManager.kt:29-30,75-83`). It is bundled as plaintext `security/sqlcipher_passphrase.txt` only when a `.tzbk` backup actually includes database items. Treat such an archive as a secret (`LocalBackupManager.kt:147-167`).
- Table `passwords`: `id,name,url,username,password,strength 0-4,pwnedCount,isToken,createdAt,lastUsedAt,passwordHistory (max 5)`.
- Auto-lock on `Lifecycle.ON_STOP`. Every autofill dataset is authentication-gated: tapping one opens `AutofillActivity`, which prompts with `BIOMETRIC_STRONG or DEVICE_CREDENTIAL` (the `BiometricPromptUtils` default), so a device credential can stand in for a fingerprint. No secret is filled before that prompt succeeds.

## 2. Unlock + list

`ui/screens/password/PasswordVaultScreen.kt` starts locked in `BiometricGate` (pulsing fingerprint 116dp + `ExpressivePulseIndicator`). Unlock via `BiometricPromptUtils.showBiometricPrompt(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)`.

- Unlocked: 3 `VaultStatCard`s (`total/breached/weak`) + `TierDistributionBar(5)` + search + `ScanButton` + grouped list.
- `PasswordVaultViewModel`: single `passwordDao.getAllPasswords()` flow. Search debounced 250ms on `name/username/url/normalizeHost`.
- `categorize()`: `INCOMPLETE (empty pass)`, `CRITICAL (breached>0 or strength 0)`, `WEAK (1)`, `MID (2)`, `STRONG (3)`, `ELITE (4)`.
- `CredentialCard`: collapsed header (app icon avatar + smart name + quick-copy + strength badge), expand reveals user/pass with reveal toggle, `VaultClipboard.copySecret()`, HIBP count, history. Swipe right (StartToEnd) = Edit, left (EndToStart) = Delete. `Whisper E2EE` badge when the name starts with "Whisper" or the URL contains `whisper.toolz.app`; it reads `Whisper Token` instead when the name contains "Anon" or the password itself is 64-hex.

## 3. Generator + breach check

- `util/password/VaultPasswordEngine.kt PasswordSpec(length,includeLowercase/includeUppercase/includeNumbers/includeSymbols,customSymbols,excludeAmbiguous,pinMode)`, `MIN_LENGTH 4 / MAX_LENGTH 128` (the UI and `GeneratorSpecStore` clamp to that range; `generate()` itself accepts 1..128), `generate() + generateMemorable()`, persisted via `GeneratorSpecStore`. UI: `GeneratorBottomSheet / GeneratorCard`.
- `util/password/PwnedCheck.kt`: `https://api.pwnedpasswords.com/range/$prefix` k-anonymity (only the 5-char prefix leaves the device; the suffix is matched locally). Full-vault `scanVault()` is manual only (350ms pacing, no auto-scan on launch); single-card `checkPwned(card)` is available. Add/update also computes `PasswordGenerator.calculateStrength 0-4` (a facade over `VaultPasswordEngine.tierOf`) **and** runs a HaveIBeenPwned (HIBP) check on add when the password is non-empty, on update only when the secret changed.
- `util/password/CsvEngine.kt`: header-tolerant import (caps at 5,000 rows, skips empty passwords) and RFC-4180-style export with formula-injection guarding. Deduplication is **not** in `CsvEngine`: `PasswordVaultViewModel.importCsv` drops rows whose trimmed/lowercased `Triple(name,username,url)` already exists in the vault.

## 4. Autofill

`service/ToolzAutofillService.kt` (API 26+, `BIND_AUTOFILL_SERVICE`) + `AutofillActivity` picker.

- `AssistStructureParser` finds `passwordId` (variation `PASSWORD/WEB_PASSWORD/NUMBER_PASSWORD` or hint/class/id contains `password`) + `usernameId` (hints/idEntry containing `username/email/login`, contentDescription containing `username/email`, or, for a bare text field, a password field already seen or `user/account` hints) + web domains.
- `findMatches(domains,targetPkg)`: exact-host / registrable-domain / search, `distinctBy id`, relevance-sorted, `take(5)`. Every `Dataset` (matches and the master picker row) sets `setAuthentication(pendingIntent)` → `AutofillActivity`, which requires biometric-or-device-credential before any secret is returned. Master dataset titles are exactly `Search more in Vault` (when matches exist) / `Open Toolz Vault`. `onSaveRequest()` is a no-op success.

## 5. File inventory

- `ui/screens/password/PasswordVaultScreen.kt`, `PasswordVaultViewModel.kt`, `components/GeneratorCard.kt`
- `service/ToolzAutofillService.kt`, `service/AutofillActivity.kt` (the authentication-gated picker)
- `data/password/PasswordEntity.kt`, `PasswordDao.kt`, `di/DatabaseModule.kt`
- `util/security/BiometricPromptUtils.kt`, `util/security/KeyManager.kt`
- `util/password/VaultPasswordEngine.kt`, `PasswordGenerator.kt`, `PwnedCheck.kt`, `VaultClipboard.kt`, `PasswordUtils.kt`, `CsvEngine.kt`, `GeneratorSpecStore.kt`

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
- Do not say "cloud sync": there is none. Backup is via local `.tzbk` export, which contains the plaintext SQLCipher passphrase whenever database items are included.
- Do not say autofill saves passwords from apps: `onSaveRequest()` is a no-op; creation happens in the vault.
