# Security Policy

Toolz stores private data on the device (vault passwords, notes, and notifications). For Whisper messages, the server stores ciphertext rather than readable message text. Encryption limits differ by message version. Whisper uses a custom E2EE protocol that received an internal code audit in December 2026 — that is not an independent audit or certification, and only v3 ratchet messages are designed for forward secrecy. [PRIVACY.md](PRIVACY.md) states those limits in the Whisper section.

If you find a security problem, report it by email using the steps below. Do not open a public issue first.

## Supported Versions

Only the current active release line receives updates:

| Version | Status |
|---|---|
| Latest Release (1.1.8) | Supported |
| Older builds | Unsupported. Please update to the latest release. |

## Reporting a Security Issue

Do not open a public GitHub issue for a vulnerability. Do not discuss it on Discord. This applies in particular to Whisper reports.

Send an email to:
- **Email**: `frerox.toolz@gmail.com`
- **Subject**: `[SECURITY] Toolz vulnerability report`

Include:
- What the issue is and where it is in the code.
- Steps to reproduce the problem. If you have a minimal example that shows the problem (a proof of concept), include it.
- The device model and Android version you tested on.

I will reply after I read your report and will work on a fix. I cannot promise a reply time. Please give me time to investigate and publish an update before you make the report public.

## What's in Scope

- Flaws in SQLCipher vault encryption or in how the database key is handled. SQLCipher is the encrypted database library the app uses for local storage.
- Bypasses in Whisper encryption or leaks of its keys. This includes X3DH (the protocol that establishes the first shared secret between two users), the Double Ratchet (the protocol that updates sending and receiving keys as a conversation continues), AES-GCM (the encryption mode used for message payloads), the legacy v2 envelope fallback (an older format based on static ECDH), and the package and certificate attestation headers (headers that carry the app package name and signing certificate fingerprint).
- Code execution flaws in media or document parsing (FFmpeg, PDF handling, and ONNX model loading), including flaws that run code inside the app when a crafted file or model is opened.
- Bypasses of fingerprint, face, or other biometric unlock (including the device-credential fallback), or leaks of stored credentials.
- Leaks of sensitive data into system logs (logcat) or into storage that is not encrypted.
- Bypasses of caller certificate verification, pairing, or origin isolation in Web-to-App Remote Control and the `WebViewCompat` JavaScript bridge. Origin isolation means checking which website sent the message.

## What's NOT in Scope

- Issues that require physical access to an unlocked device, or to a rooted device (rooted means the user has full system control).
- Local denial of service (the app stops working on this device) caused by user actions, such as creating local files that use gigabytes of storage.
- Bugs that appear only in third-party Android builds (custom ROMs) or in unpatched kernels from the device manufacturer (OEM kernels). A kernel is the core part of the operating system.
- Automated scanner reports with no working example that shows the problem.

## Safe Harbor

If you report a vulnerability in good faith and follow this policy, I will not pursue legal action for that testing. Do not access, change, or copy other people's data. Give me time to investigate and publish a fix before public disclosure.
