# AGENTS.md

## What this is

FocusCoin is a native Android app (Kotlin, Jetpack Compose, Room) that blocks chosen apps, and websites in Chrome, while a session started by tapping an NFC tag ("coin") is running. One Gradle module, `app`. No network access, no accounts, no backend.

## Map

- `app/src/main/java/com/focuscoin/app/`
  - `FocusCoinApp.kt`, `AppContainer.kt`: the Application class and the hand-written dependency container (no Hilt). `AppLock.kt`: app PIN lock state.
  - `data/`: Room database (`FocusCoinDatabase.kt`, migrations inside), entities, DAOs, repositories, DataStore prefs, `PinStore`, `AdultSiteList`.
  - `domain/`: pure Kotlin rules, JVM-tested: `TapHandler`, `EmergencyPolicy`, `Websites` (normalize, hostOf, match), `AdultSiteMatcher`, `StatsCalculator`, `Formatters`.
  - `nfc/`: reader mode, tag routing, writing the launch tag (`CoinWriter`), UID formatting.
  - `blocker/`: the accessibility service, the overlay block screen, `BlockDecider` (pure), `BrowserHostTracker` (pure), the session notification.
  - `ui/`: Compose screens, one package per screen, plus `theme/`, `components/`, `navigation/`, `MainActivity`, `tap/TapActivity`.
- `app/src/debug/`: debug-only test hooks (`DebugActivity`, `DebugReceiver`) and a made-up test domain for the adult list. Never in release.
- `app/src/test/`: JVM and Robolectric tests. `robo/*ScreenshotTest.kt` write screen images to `qa/shots/`.
- `app/adult-list/adult_domains.txt.gz`: the built-in adult-site list, stored gzip-compressed; the build unpacks it into the app's assets as `adult_domains.txt` (task `unpack<Variant>AdultList` in `app/build.gradle.kts`). Rebuilt with `tools/build-adult-list.py`; source and steps in `docs/ADULT_LIST.md`. Never print or paste its entries.
- `docs/SPEC.md`: the behaviour spec (rules R1 to R15, P1 to P7, screens, limits). Read the section you need, not the whole file: list headings with `grep -n "^## \|^### " docs/SPEC.md`.

## Prerequisites

| Need | Check |
|---|---|
| JDK 17 | `java -version` |
| Android SDK with platform 35 | `$ANDROID_HOME/platforms/android-35` exists |
| SDK location | `ANDROID_HOME` is set, or `local.properties` at the repo root has `sdk.dir=...` |
| `adb` (SDK platform-tools), for installs | `adb version` |
| A phone with USB debugging on, for installs | `adb devices` lists it as `device` |

If `local.properties` is missing and `ANDROID_HOME` is unset, ask the user where the SDK is. In `local.properties` on Windows, write the path with forward slashes (`sdk.dir=C:/Android/sdk`). Gradle must run on JDK 17: if `java -version` shows another version, set `JAVA_HOME` to a JDK 17. Do not install SDKs or JDKs without asking.

## Commands

Use `./gradlew` on macOS and Linux, `.\gradlew.bat` on Windows. Run one Gradle command at a time.

```sh
./gradlew assembleDebug          # debug APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # all unit tests, including the screenshot tests
./gradlew testDebugUnitTest --tests "com.focuscoin.app.robo.*ScreenshotTest"   # screen images only
./gradlew assembleRelease        # release APK, see "Release build with your own key"
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The screenshot tests always record (Roborazzi, `RoborazziTaskType.Record` in `app/src/test/java/com/focuscoin/app/robo/Shots.kt`); there is no separate verify step. Images go to `qa/shots/<name>.png` at the repo root; the folder is created on the first run and is git-ignored.

A first debug build takes about a minute plus dependency downloads. The unit tests take a few minutes; do not treat a quiet terminal as a hang.

## Install it on the user's phone

1. Run `adb devices`. Exactly one phone must show as `device`. If it shows `unauthorized`, ask the user to unlock the phone and accept the USB debugging prompt. If none shows, ask them to turn on USB debugging and plug in. If several show, ask which one and pass `-s <serial>` to every `adb` command.
2. Check for an existing install: `adb shell pm list packages com.focuscoin.app`.
3. Build: `./gradlew assembleDebug`.
4. Install: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
   - `INSTALL_FAILED_UPDATE_INCOMPATIBLE` means the phone has a FocusCoin signed with a different key, usually the release download. Stop and tell the user. Do not uninstall to get past it.
5. Tell the user exactly what to do on the phone:
   1. Open FocusCoin and tap **Get started**.
   2. On "Turn on blocking", tap **Open settings** and turn on the FocusCoin accessibility service. If Android shows "Restricted setting": Settings > Apps > FocusCoin, three-dot menu, **Allow restricted settings**, then turn the service on again.
   3. Allow notifications if asked; turn NFC on if the screen says it is off.
   4. On "Add your first coin", hold an NFC tag to the back of the phone and name it. Any blank NFC tag works; NTAG213, NTAG215 and NTAG216 work fully (README, "Coins").
   5. Choose apps to block and tap **Finish**. Tap the coin to start a session; tap it again to end it.
6. Tell the user that this debug build has test hooks (below). For daily use they should install a release build: the signed download at https://github.com/kazimali07/focuscoin/releases/latest, or one built with their own key (next section).

Never do these without the user's explicit yes:

- Uninstall FocusCoin. Uninstalling deletes their coins, profiles, block lists and history, and Android backup is off for the app, so nothing comes back. A debug build cannot be installed over the release download because the signing keys differ.
- Change any phone setting (`adb shell settings`, accessibility, developer options), reboot the phone, or clear app data.
- Run the debug hooks `seed` or `reset` (SPEC section 9) on a phone that holds real data: both wipe the database.

## Release build with your own key

1. Create a keystore once, outside version control, for example:
   `keytool -genkeypair -v -keystore keystore/release.jks -alias focuscoin -keyalg RSA -keysize 2048 -validity 10000`
   The user types the passwords; do not invent or echo them.
2. Create `keystore.properties` at the repo root with exactly these four keys (`storeFile` is relative to the repo root):
   ```properties
   storeFile=keystore/release.jks
   storePassword=...
   keyAlias=focuscoin
   keyPassword=...
   ```
3. Run `./gradlew assembleRelease`. Output: `app/build/outputs/apk/release/app-release.apk`. Without `keystore.properties` the release APK is unsigned and will not install.
4. Never commit, print or upload a keystore or `keystore.properties`. Check that `git status` does not list them before any commit.

The release build is not minified on purpose (comment in `app/build.gradle.kts`). A phone can only update between builds signed with the same key.

## Rules for changing the code

- No `INTERNET` permission, no network libraries. The app must work fully offline.
- Logs never contain a URL, host, address-bar text, coin UID or profile name. Log exception class names, not messages that may carry them.
- Never a destructive Room migration and never `fallbackToDestructiveMigration`. Installed copies hold real coins and history. Bump the database version, add a `Migration` in `FocusCoinDatabase.kt`, and add a test in `app/src/test/java/com/focuscoin/app/robo/DatabaseMigrationTest.kt` that builds a filled database of the old version and checks every row survives.
- Test hooks stay in `app/src/debug`. The release build must contain none of them.
- Pure logic goes in `domain/` (or the pure classes in `blocker/`) with JVM tests.
- Keep `./gradlew assembleDebug testDebugUnitTest` and `./gradlew assembleRelease` passing. If you change a screen, re-run the screenshot tests and look at the images.
- Behaviour changes follow `docs/SPEC.md`. Do not add features the user did not ask for.

## Debug build warning

The debug build exports `DebugActivity` and `DebugReceiver`, guarded by the `DUMP` permission, which `adb shell` holds. Anyone with USB debugging access can simulate a coin tap, wipe or seed the data, and turn off the PIN screen's screenshot protection. Use it for development only.
