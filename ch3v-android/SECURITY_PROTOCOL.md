# Secure remote-management protocol requirements

This document is a design checklist, not an implemented network protocol. The Android app currently has no Internet permission and sends no device data.

## Enrollment
1. The device owner opens the app and explicitly starts enrollment.
2. The app displays a short-lived, single-use pairing code or QR payload.
3. The administrator authenticates to the service using an independently provisioned account.
4. Both endpoints confirm the same pairing request. Expire unused requests quickly and rate-limit attempts.
5. Store only revocable device credentials using Android Keystore-backed key material. Never embed shared administrator secrets in the APK.

## Transport and authorization
- Require TLS with normal certificate validation; do not accept cleartext or user-installed arbitrary trust roots.
- Bind each device to an authenticated account and a narrowly scoped role.
- Require visible, per-action user approval for sensitive operations.
- Expose only a fixed allowlist of management operations. Do not provide a general-purpose shell, arbitrary code execution, hidden screen capture, or covert file access.
- Show a persistent session indicator and provide an immediate disconnect/revoke control.
- Record security-relevant actions in an inspectable audit log.
- Support credential rotation, device unlinking, and server-side revocation.

## Implementation gate
Do not add Android network permissions, a background service, or remote command handlers until the server API, authentication model, threat model, data retention policy, and user-consent UX have been reviewed and tested.
