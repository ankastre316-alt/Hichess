# CH3V Android

A consent-based Android device administration companion. This first milestone is a visible, local-only device dashboard. It does not install a background agent, execute remote shell commands, collect files, or transmit device data.

## Current milestone
- Kotlin + Jetpack Compose app scaffold
- Visible device model, Android version, battery and network status
- No dangerous permissions or background service
- Remote administration is intentionally disabled until a separately reviewed, authenticated, user-approved protocol is implemented

## Build
Open this directory in Android Studio (Hedgehog or newer) with JDK 17 and Android SDK 35, then run the `app` configuration.

## Security principles
- Explicit user initiation and visible session state
- Least-privilege Android permissions
- TLS for any future network transport
- No stealth, persistence, credential access, or arbitrary remote command execution
