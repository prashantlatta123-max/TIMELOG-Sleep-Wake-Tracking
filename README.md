# TIMELOG by SAROTECH

Privacy-first Android lock-state and activity timeline tracker.

## Project configuration
- Application ID: `com.sarotech.timelog`
- Minimum Android: 10 (API 29)
- Target / Compile SDK: 35
- Kotlin: 2.0.21
- Android Gradle Plugin: 8.9.2
- JDK: 17
- UI: Jetpack Compose + Material 3
- Local storage: Room / SQLite

## Features in this source iteration
- Material 3 Home, Timeline, Reports and Settings screens
- Follow System / Light / Pure Black Dark theme selection (saved locally)
- Foreground tracking service with persistent notification
- Screen ON, Screen OFF and USER_PRESENT broadcasts
- UsageStats polling for KEYGUARD_SHOWN/HIDDEN, screen interactive state and app foreground/background events
- Optional notification listener that stores package name only; never reads notification title, text, sender or extras
- Optional phone-state events; phone numbers are ignored
- Short accelerometer sampling window after screen-on; motion is supporting evidence only
- Conservative human-evidence classifier
- Local Room database with duplicate-event protection
- Confirmed keyguard-locked duration calculation\n- JSON export and restore through Android Storage Access Framework
- Boot restart attempt only when user previously enabled monitoring
- GitHub Actions debug APK build
- Unit tests for confirmed lock interval calculations

## Setup on device
1. Install and open TIMELOG.
2. Tap **Start monitoring**.
3. Open **Grant Usage Access** / Settings > Apps > Special app access > Usage access, then allow TIMELOG.
4. Optional: enable TIMELOG under Notification Access if you want notification event metadata.
5. Allow Phone permission if you want call-state metadata. TIMELOG does not collect phone numbers.
6. Keep the persistent TIMELOG notification visible while monitoring is active.

## Build
Open the project in Android Studio with JDK 17 and Android SDK 35, or run:

```bash
gradle :app:assembleDebug
```

GitHub Actions runs the same debug build on pushes and pull requests. The APK is uploaded as the `TIMELOG-debug` workflow artifact.

## Important Android limitations
- Android does not expose arbitrary touch events inside other apps to ordinary apps. `USER_PRESENT`, keyguard events and app foreground events are evidence, not proof of every human touch.
- Accelerometer movement alone is never classified as human use.
- Screen OFF does not necessarily mean keyguard locked. The locked-time report counts observed KEYGUARD_SHOWN to KEYGUARD_HIDDEN intervals only.
- UsageStats events are polled once per minute while the foreground service is alive. Some OEMs may delay or restrict background execution.
- A normal app cannot guarantee uninterrupted tracking if the user force-stops it, the OEM kills it, permissions are revoked, or the device is powered off.
- Notification access and phone-state permission are optional. No notification content, SMS content, or phone number is stored.
- This source package has not been built on a connected Android SDK in this environment. Run the GitHub Actions build and test on a real Android device before treating it as release-ready.

## Privacy
All recorded events remain in the app's private local database. No account, cloud service, analytics SDK or network permission is included.

## Sleep & Wake-up estimate

TIMELOG includes an overnight phone-inactivity estimate on the Home and Reports screens:

- Last evening unlock/use signal (from `USER_PRESENT` / `KEYGUARD_HIDDEN`).
- First morning unlock signal (first observed unlock between 4:00 AM and 12:00 PM).
- Estimated inactive interval between those signals.
- Night unlock count between 12:00 AM and 4:00 AM.
- Nearby app-foreground evidence is shown separately from the unlock signal.

This is **not actual sleep tracking**. Android does not provide ordinary apps with reliable cross-app touch telemetry, and an unlock does not prove sustained use. The estimate is only as complete as the tracking history and Usage Access permission. Keep TIMELOG monitoring enabled overnight for best results.
