# CH3V Android

A consent-based Android device administration companion. The current app is a visible, local-only device dashboard with an explicit local enrollment-consent control.

## Current milestone
- Kotlin + Jetpack Compose app scaffold
- Visible device model, Android version, battery and network status
- Explicit enable/revoke control for local enrollment consent
- No network permission, remote connection, background service, remote shell, file collection, or hidden monitoring
- The consent control is local UI state only; it does not claim to pair or connect to a server

## Build
Open this directory in Android Studio with JDK 17 and Android SDK 35, then run the `app` configuration.

## Next secure milestone
A real remote-management service requires a separately deployed server and a reviewed protocol. See [SECURITY_PROTOCOL.md](SECURITY_PROTOCOL.md) for the required design before enabling network access.

## Security principles
- Explicit user initiation and visible session state
- Least-privilege Android permissions
- Authenticated TLS transport and short-lived, one-time pairing
- Per-action approval, an audit trail, and immediate revocation
- No stealth, persistence, credential access, arbitrary remote command execution, or unauthorized control
