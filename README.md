# Stillness

Stillness is an Android digital-wellness app for reducing unplanned screen time. It monitors the apps you choose, tracks continuous use, returns you to the Home screen when a limit is reached, and guides you through an eye-rest break.

Stillness is designed as a personal self-management aid. It is not tamper-proof parental control, enterprise device management, or a security boundary.

## What it does

- Monitor only the apps you select.
- Enforce a continuous-use session limit with a configurable grace-period reset.
- Start a timed eye-rest break when a session ends.
- Set a daily open limit for selected apps.
- Optional grayscale mode for selected apps (requires ADB-granted `WRITE_SECURE_SETTINGS`).
- Show an optional live timer notification.
- Customize the break message, sound, vibration, eye-care tips, theme, and accent color.
- View local usage and break analytics.
- Persist settings and usage history locally on the device.
- Optionally filter configured whole website domains with Web Shield.

## Web Shield

Web Shield is an optional, on-device DNS filtering feature. It uses Android's `VpnService` to inspect DNS queries and can:

- Always block configured domains.
- Allow a configured domain for a timed session, followed by a break.
- Block several common encrypted-DNS discovery and bootstrap domains.

Web Shield is domain-based, not a full content filter. DNS cannot reliably distinguish URL paths such as `/shorts`, `/reels`, or individual pages. A domain rule may therefore affect the whole domain.

Web Shield forwards DNS queries to the device's available DNS servers and public fallback resolvers when necessary. It does not provide an account, cloud storage, cloud analytics, or a remote backend. Android allows only one active VPN connection at a time, so Web Shield may conflict with another VPN application.

## Privacy model

Stillness is local-first:

- Settings are stored in app-private Android DataStore (`stillness_prefs`, unencrypted).
- Usage sessions, break history, and website rules are stored in app-private Room (`stillness_local.db`, unencrypted).
- There is no account or cloud synchronization.
- There is no visible advertising or analytics service.
- Break screens use secure-window flags to discourage screenshots.

The core app does not need network access to monitor selected apps. Web Shield is different: it requires network access so it can forward DNS queries while its local VPN filter is active. Review the source and install only builds from sources you trust.

## Permissions and special access

Stillness may request the following access:

| Access | Why it is needed |
| --- | --- |
| Usage Access | Detect the foreground app and calculate monitored sessions |
| Display over other apps | Display a break overlay when a limit is reached |
| Notifications | Show the live timer and break reminders on Android 13+ |
| Vibration | Provide optional break feedback |
| Internet and network state | Forward DNS queries when Web Shield is enabled |
| VPN consent | Establish the local Web Shield VPN |
| Battery optimization exemption | Improve monitoring reliability on some devices |
| Exact alarms | Support watchdog recovery where Android allows it |
| Optional Device Administrator | Adds a confirmation step before deactivation in Settings |
| `WRITE_SECURE_SETTINGS` (ADB-only, optional) | Enables global system color-correction (grayscale) mode while inside selected apps |

Stillness does not request Accessibility Service permission and does not read screen contents.

Optional Grayscale Mode toggles Android's global system color-correction setting (`accessibility_display_daltonizer`) when a selected app is open. Because `WRITE_SECURE_SETTINGS` is a protected system permission that cannot be granted through a standard Android dialog, users must grant it manually over ADB. If Stillness is force-stopped while grayscale is active, colors restore on the next launch (or immediately once permission is re-granted). Apps requesting or relying on `WRITE_SECURE_SETTINGS` may face Play Store policy review risks for public distribution.

Device Administrator declares no device-lock or wipe policies. It only adds a confirmation step before deactivation and can be deactivated at any time via Android Settings. It cannot prevent force-stop or uninstall. Stillness should not be used where tamper resistance is required.

## First-time setup

1. Install and open Stillness.
2. Grant Usage Access.
3. Allow display over other apps.
4. Allow notifications if you want timer and break reminders.
5. Open Apps and select the apps to monitor.
6. Choose a continuous-use limit and break duration.
7. Enable monitoring.
8. If monitoring stops on your device, follow the manufacturer-specific battery guidance shown in the app.

Web Shield is optional. To use it, open Web Shield, add one or more domain rules, grant VPN consent, and enable the shield.

Aggressive background-management settings vary between manufacturers. Test the app on the devices and Android versions you intend to use.

## Platform support

- Android only.
- Minimum Android version: Android 7.0, API 24.
- No iOS version is currently available.

## Build from source

### Requirements

- Android Studio with an Android SDK 36 installation.
- A JDK compatible with the Android Gradle Plugin and Kotlin versions declared in `gradle/libs.versions.toml`.
- An Android device or emulator running API 24 or newer.

Clone the repository and open it in Android Studio:

```bash
git clone https://github.com/aghilanchandrasekaran-creator/Stillness.git
cd Stillness
```

From a Unix-like shell, build a debug APK with:

```bash
./gradlew assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Run the unit tests with:

```bash
./gradlew test
```

Run Android lint with:

```bash
./gradlew lintDebug
```

A release build requires your own signing keystore. Do not commit keystores, passwords, or signing keys.

## Architecture

Stillness is a native Kotlin Android application using:

- Jetpack Compose and Material 3 for the interface.
- `UsageStatsManager` for foreground-app detection.
- Foreground services for continuous monitoring and Web Shield.
- Room for usage, break, monitored-app, and website-rule data.
- DataStore for settings and active-session recovery.
- `VpnService` for DNS-only Web Shield filtering.
- Coroutines and StateFlow for background work and UI state.

The repository includes unit tests for foreground-event tracking, DNS packet handling, Web Shield rule parsing, and manufacturer-specific guidance.

## Known limitations

Stillness currently does not:

- Guarantee identical behavior on every Android manufacturer.
- Prevent force-stop, uninstall, permission revocation, or all other bypasses.
- Provide a parent-controlled PIN or managed-device enforcement.
- Provide reliable URL-path, page-content, or in-app-content filtering.
- Guarantee that all encrypted-DNS or hard-coded-IP bypasses are blocked.
- Support multiple simultaneous VPN applications.
- Provide cloud sync, an account system, or multi-device synchronization.
- Provide an iOS version.

Use the app as a personal focus aid, not as a security or safety control.

## Contributing

Bug reports and improvement suggestions are welcome through GitHub Issues. Please include:

1. Device manufacturer and model.
2. Android version.
3. Whether Usage Access, overlay, notifications, battery exemption, and VPN consent were enabled.
4. Reproduction steps and relevant logs or screenshots.

Changes involving Usage Access, overlays, VPN behavior, notifications, or background services should be tested on a physical Android device.

Before opening a pull request, avoid committing secrets, signing material, generated build output, or personal device data.

## License

No open-source license has been specified yet. Until a `LICENSE` file is added, reuse and redistribution rights are not clearly granted.


