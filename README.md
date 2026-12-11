# Stillness

Stillness is a local-only Android digital-wellness app that helps you step away from distracting apps, rest your eyes, and use your screen time more intentionally.

It monitors selected apps, enforces continuous-use limits, and shows a break screen when a limit is reached.

> Stillness is an early-stage project and is not a tamper-proof parental-control or device-management solution.

## Features

- Monitor only the apps you choose.
- Set a continuous-use session limit.
- Enforce an eye-rest break after a session ends.
- Set a daily open limit for selected apps.
- Show a live timer notification while a monitored app is open.
- Customize the reminder message, sound, vibration, theme, and accent color.
- View local usage and break analytics.
- Store settings and usage history locally on the device.
- Return to the Home screen when a limit is reached.

## Platform support

- Android only
- Minimum Android version: Android 7.0 (API 24)
- No iOS version is currently available.

## How it works

Stillness uses Android's `UsageStatsManager` to detect which application is currently in the foreground. It checks the selected apps approximately once per second while the screen is active.

When a limit is reached, Stillness:

1. Stops counting the active session.
2. Returns the user to the Home screen.
3. Shows a timed break screen or daily-limit screen.
4. Sends a notification when notifications are enabled.

The break can be dismissed by returning to the Home screen, but the selected app remains subject to the active cooldown while monitoring is running.

## Required permissions

Stillness asks for the following Android permissions:

| Permission | Why it is needed |
| --- | --- |
| Usage Access | Detect foreground apps and calculate usage sessions |
| Display over other apps | Show the break screen above another application |
| Notifications | Show the monitoring timer and break reminders on Android 13+ |
| Vibration | Provide optional vibration reminders |

Stillness does **not** request Accessibility Service permission and does **not** request Internet permission.

## Installation from source

### Requirements

- Android Studio with Android SDK 36 installed
- JDK compatible with the Gradle/Android Gradle Plugin versions in the project
- An Android device or emulator running API 24 or newer

### Build

Clone the repository and open it in Android Studio:

```bash
git clone https://github.com/aghilanchandrasekaran-creator/Stillness.git
cd Stillness
```

You can then build and run the `app` configuration from Android Studio.

From a Unix-like shell, a debug APK can also be built with:

```bash
./gradlew assembleDebug
```

The generated APK is placed under:

```text
app/build/outputs/apk/debug/
```

A release build requires your own signing keystore. Never commit keystores, passwords, or signing keys to the repository.

## First-time setup

After installing Stillness:

1. Open Stillness.
2. Grant Usage Access when prompted.
3. Allow Stillness to display over other apps.
4. Allow notifications if you want timer and break reminders.
5. Open the Apps screen and select the apps you want to monitor.
6. Configure the session limit and break duration.
7. Enable monitoring.

Some Android manufacturers use aggressive battery management. If monitoring stops unexpectedly, allow Stillness to run in the background and exclude it from battery optimization where your device provides that option.

## Privacy

Stillness is designed to keep its data on the device.

- Settings are stored locally using Android DataStore.
- Usage sessions and break history are stored locally using Room.
- The app has no account or cloud-sync feature.
- The app does not include a visible analytics or advertising service.
- The break screen uses Android secure-window flags to discourage screenshots.

Usage Access and overlay permissions are sensitive Android permissions. Only install builds from sources you trust, and review the source code before distributing modified builds.

## Limitations

Stillness currently does not:

- Block websites, browser tabs, or individual content inside an app.
- Provide an iOS version.
- Provide cloud sync or multi-device synchronization.
- Prevent a user from uninstalling the app, force-stopping it, or revoking its permissions.
- Provide a parent-controlled PIN, device-owner mode, or guaranteed tamper resistance.
- Guarantee identical background-service behavior on every Android manufacturer.

For these reasons, Stillness should be treated as a self-management aid rather than a security boundary.

## Project status

Stillness is actively evolving but remains an early-stage project. Test it on the Android versions and devices you intend to support before relying on it for important routines.

Bug reports, reproducible examples, and improvement suggestions are welcome through GitHub Issues.

## Contributing

Before opening a pull request:

1. Explain the problem and the proposed change.
2. Test the change on a physical Android device when it affects Usage Access, overlays, notifications, or background services.
3. Avoid committing secrets, keystores, generated build files, or personal device data.

## License

No open-source license has been specified yet. Until a `LICENSE` file is added, reuse and redistribution rights are not clearly granted.
