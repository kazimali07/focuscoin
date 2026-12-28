# FocusCoin — Product & Technical Spec (v1)

This is the single source of truth. If something here is ambiguous, pick the simplest reading and note it in your change description. Do not add features that are not in this document.

## 1. Purpose

An Android app. Tapping a registered NFC coin on the phone starts a focus session that blocks a chosen set of apps. Tapping a coin again ends it. Unlocking needs a physical object, so the block is hard to dismiss on impulse.

- Tested on a Pixel 6 and a Pixel 9, Android 17. Installed by sideloading; not on the Play Store.
- Single user, fully offline. No accounts, no analytics, **no INTERNET permission**.

## 2. Scope

**In:** coin registration, one block list, lock/unlock by coin tap, block screen, emergency unlock, session history with simple stats, onboarding, ongoing notification, website blocking in Chrome (section 12, added in v1.1).

**Out — do not build:** multiple profiles, schedules, auto-ending timers, website blocking in browsers other than Chrome, cloud sync, widgets, anti-uninstall/strict mode, light theme, landscape/tablet layouts, translations.

## 3. Behaviour rules

These are normative. Unit tests and QA refer to them by number.

- **R1 State.** The app is `IDLE` or `LOCKED`. It is `LOCKED` exactly when one `Session` row has `endedAt = null`. There is never more than one.
- **R2 Lock.** A registered coin tapped while `IDLE` starts a session if the accessibility service is enabled and connected (section 5) and at least one app is on the block list. Outcome `Locked`. Otherwise no state change and outcome `NeedsSetup(NO_APPS | SERVICE_OFF)` (check `SERVICE_OFF` first).
- **R3 Unlock.** A registered coin tapped while `LOCKED` ends the session with reason `COIN`. Outcome `Unlocked(duration)`. Any registered coin unlocks, not only the one that locked.
- **R4 Unknown tag.** A tag whose UID is not registered never changes state. Outcome `UnknownCoin`.
- **R5 Debounce.** A tap arriving less than 3000 ms after the last accepted state change is dropped. Outcome `Ignored`, and the UI shows nothing new. (A coin held against the phone re-triggers; without this it would lock then instantly unlock.)
- **R6 Guards while LOCKED.** Coins cannot be added or deleted (rename is allowed). Apps can be added to the block list but not removed. Enforce this in the repository layer as well as the UI, and tell the user why the control is disabled.
- **R7 Enforcement.** While `LOCKED`, when a window of a blocked package comes to the foreground, the block screen covers it within about 1 s. Each time the block screen is *newly* shown, `session.blockedAttempts` increases by one. The app never blocks its own package.
- **R8 Emergency unlock.** Allowance is 3 per calendar month in device-local time. Used count = sessions with `endReason = EMERGENCY` and `endedAt` in the current month. It requires a 60-second countdown on the emergency screen; if the screen stops being resumed, the countdown resets. After the countdown the user must press an explicit confirm button. It ends the session with reason `EMERGENCY`. With none left it is unavailable and the UI shows the reset date (the 1st of next month).
- **R9 Durability.** An active session survives process death and reboot. Elapsed time is always `now − startedAt`.
- **R10 Notification.** While `LOCKED`, and if notification permission is granted, show one ongoing notification: title "Focus session active", text "Tap a coin to unlock", chronometer counting up from `startedAt`, tap opens the app. No action buttons. Remove it when the session ends. Re-post it when the accessibility service connects during an active session.
- **R11 Coin identity.** A coin is identified only by its tag UID, stored as uppercase hex with no separators. NDEF content is never trusted for identity.
- **R12 App picker.** Lists apps that have a launcher activity. Excludes this app, the default home app, the default dialer and `com.android.systemui`.

## 4. NFC

- **Foreground:** `MainActivity` enables NFC reader mode (`NfcA | NfcB | NfcF | NfcV`) while resumed. Every tag goes to `NfcRouter`. Never set `FLAG_READER_SKIP_NDEF_CHECK`: with it the tag has no `Ndef`/`NdefFormatable` tech and the launch record can never be written.
- **Held coin.** After every accepted state change and every completed registration that came from a real tag, call `NfcAdapter.ignore(tag, 1000, null, null)` so a coin left against the phone is not read again until it has been removed. R5 alone does not cover a phone resting on a coin.
- **Background:** `TapActivity` is exported with these filters so a tap from any screen reaches the app (the phone must be unlocked):
  - `NDEF_DISCOVERED`, category DEFAULT, data `focuscoin://tap`
  - `TECH_DISCOVERED` with `res/xml/nfc_tech_filter.xml` holding three tech-lists: `NfcA + MifareUltralight`, `NfcA + MifareClassic`, `NfcV`. This matches coin-type tags and deliberately not bank or transit cards (IsoDep), which would otherwise pop up "Unknown coin".
- **Launch record.** When a coin is registered and the user left "Set up for taps from any screen" on, write an NDEF message to it: record 1 = URI `focuscoin://tap`, record 2 = Android Application Record for `com.focuscoin.app`. Use `Ndef` if writable and large enough, else `NdefFormatable.format`. Do the I/O off the main thread. If writing fails or the tag is read-only, still register the coin with `launchRecordWritten = false`.
- **NfcRouter.** If the add-coin screen is waiting for a scan, the tag goes to that flow. Otherwise the UID goes to `TapHandler` and the outcome is shown by `TapActivity`.
- **Trust.** `TapActivity` only changes state from a real NFC intent carrying `NfcAdapter.EXTRA_TAG`. It may also be started internally with a display-only outcome extra, which never changes state.
- `uses-feature android.hardware.nfc` must be `required="false"` so the app installs on an emulator. If the device has no NFC adapter, show "This device has no NFC" where a scan prompt would be and do not crash.
- If compiling against API 35 exposes `NfcAdapter.isTagIntentAllowed()`, surface a Home alert when it returns false ("NFC launch is turned off for FocusCoin", action opens `ACTION_CHANGE_TAG_INTENT_PREFERENCE`). Skip silently if the API is not available.

## 5. Blocking

- **Mechanism.** The block screen is an accessibility overlay window (`TYPE_ACCESSIBILITY_OVERLAY`) that `BlockerAccessibilityService` adds over the blocked app. It is not an Activity and there is no `BlockActivity`. An Activity-based block screen was built first and failed on a Pixel 6 with Android 17: when the blocked app opened a second window, Android aborted the launch (start result 102) or did not bring the Activity to the front, and the app stayed usable.
- **Service config.** Event types `typeWindowStateChanged|typeWindowsChanged`, `canRetrieveWindowContent="true"`, `accessibilityFlags="flagRetrieveInteractiveWindows|flagReportViewIds"`, `notificationTimeout` 0. Description string: "FocusCoin uses this to see which app is in front so it can cover the apps you chose to block. During a focus session it also reads the address bar in Chrome to check for websites you chose to block. It does not read anything else on your screen and it stores none of it."
- **One rule.** While `LOCKED`, the overlay is shown exactly when a visible application window belongs to a blocked package; otherwise it is hidden. Visible application windows are the `getWindows()` entries of `TYPE_APPLICATION` that are not in picture-in-picture, and a window's package is `window.root?.packageName`. Our own package is never blocked. The overlay names the top-most blocked package.
- **When the rule is evaluated.** On every accessibility event the service receives, when a session starts or ends, when the block list changes, and on a 1-second heartbeat that runs only while `LOCKED` and the screen is interactive. The heartbeat exists because some transitions emit no event, for example a blocked app regaining focus after `TapActivity` closes. Evaluation is idempotent: no retry timers, no "user left" tracking, no launch dedupe.
- **Pure decision logic.** The rule lives in a class with no Android dependencies (inputs: locked, block list, own package, the visible app windows top-most first; output: the package to cover or none, plus attempt counting), so it is unit-tested on the JVM. The service only gathers inputs and shows or hides the overlay.
- **Overlay window.** Full screen, including behind the system bars and the display cutout, opaque `bg` colour, focusable so it receives Back. Content is the block screen of 6.8 (the same composable), padded by the system-bar insets. It must lay out without clipping in portrait and landscape (scrollable), because the app underneath may be in landscape.
- **Overlay actions.** "Back to home screen" and the Back key: hide the overlay and call `performGlobalAction(GLOBAL_ACTION_HOME)`. "Emergency unlock": open `MainActivity` at the emergency route. Our own window is then in front, so the rule hides the overlay; it returns if the user goes back to the blocked app.
- **Attempts.** `blockedAttempts` increases when the overlay goes from hidden to shown, except when it is shown again for the same package within 5 s of being hidden (for example after a coin-tap result screen).
- **NFC while blocked.** The overlay is not an Activity, so it has no reader mode. Coin taps reach `TapActivity` through the manifest filters of section 4. While `TapActivity` or `MainActivity` is in front the rule hides the overlay, so tap results are visible.
- **Connected.** The service sets an in-process `serviceConnected` flag in `onServiceConnected` and clears it in `onUnbind`/`onDestroy`. "Blocking is on" means enabled in settings *and* connected. R2 and the Home alert both use that combined status. If the service is enabled but not yet connected when a tap arrives, wait up to 1500 ms for it before answering `SERVICE_OFF`.
- The service reads session and block-list state synchronously from in-memory `StateFlow`s held by the app container (same process), which are loaded eagerly from Room at process start.
- "Service enabled" is read from `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` and rechecked on every resume.

## 6. Screens

All copy below is final. Sentence case, no exclamation marks, no emoji. Every screen scrolls vertically if content does not fit. Portrait only.

**Navigation.** `MainActivity` hosts a bottom bar with four tabs: Home, Apps, Coins, History. Settings opens from a gear icon on Home. Add coin, Emergency unlock and Onboarding are full-screen routes without the bottom bar.

### 6.1 Onboarding (first launch, four steps, segmented progress at top)

1. **Welcome.** CoinRing in its locked look. Title "Lock distracting apps with a tap". Body "Tap an NFC coin on your phone to block the apps that pull you away. Tap it again to get them back." Button "Get started".
2. **Turn on blocking.** Body "FocusCoin uses an Android accessibility service to see which app is on screen, so it can cover the ones you've blocked. During a session it also checks the address bar in Chrome for websites you've blocked. Nothing leaves your phone."
   - Row "Accessibility service" with status On/Off and button "Open settings" (`ACTION_ACCESSIBILITY_SETTINGS`).
   - Expandable help "Setting greyed out?": "Android restricts this for apps installed outside the Play Store. Open App info for FocusCoin, tap the menu in the top corner, choose Allow restricted settings, then try again." Button "Open app info".
   - Row "Notifications" (API 33+ only): "Shows a timer while a session is running", button "Allow".
   - Row "NFC is off" with button "Turn on" (`Settings.ACTION_NFC_SETTINGS`), only when NFC is off.
   - "Continue" is enabled once the accessibility service is on. Text button "Skip for now".
3. **Add your first coin.** The add-coin flow (6.4) embedded. Text button "Skip for now".
4. **Choose apps to block.** The app picker (6.3) embedded. Button "Finish". On first launch only, these are pre-selected when installed, and the user can untick them before finishing: YouTube (`com.google.android.youtube`), Instagram (`com.instagram.android`), LinkedIn (`com.linkedin.android`), Facebook (`com.facebook.katana`). Nothing is written to the block list until "Finish" is pressed. Keep the package list as one constant in `domain/`.

### 6.2 Home

Top bar: "FocusCoin" on the left, settings gear on the right.

- **IDLE hero:** CoinRing idle. Title "Unlocked". Body "Tap a coin on the back of your phone to start a focus session."
- **LOCKED hero:** CoinRing locked. Title "Locked". Timer `HH:MM:SS` in the display style, ticking every second. Line "Started {time} · {n} apps blocked". Hint "Tap a coin to unlock". Text button "Emergency unlock".
- **Alerts** (AlertCard, shown between the top bar and the hero, only those that apply):
  - "Blocking is off" / "Turn on the accessibility service so FocusCoin can block apps." / action "Fix"
  - "NFC is off" / "Turn on NFC to use your coins." / action "Turn on"
  - "No coins yet" / "Add a coin to start locking." / action "Add coin"
  - "No apps selected" / "Choose which apps to block." / action "Choose apps"
- **Stats:** two StatTiles side by side, "Today" and "Last 7 days", each showing total focus time.
- **Chart card:** seven bars for the last seven days ending today, weekday initial under each bar, today's bar in the coin colour and the rest in the outline colour. A session crossing midnight is split between the two days. With no data, show flat 2 dp bars, not an empty card.
- **Blocked apps row:** up to five app icons overlapping, "+N" if more, label "{n} apps blocked", chevron. Opens the Apps tab.

### 6.3 Apps

Title "Blocked apps". Search field "Search apps". Section "Blocked ({n})" first, then "All apps", both alphabetical. Row = app icon, name, switch. Load the app list off the main thread and show a small progress indicator while loading.

While `LOCKED`, show a notice at the top "Session active. You can add apps, but not remove them until you unlock." and disable the switches of blocked apps.

### 6.4 Coins

Title "Coins". List of CoinRows: coin glyph, name, "Added {date} · Last used {relative time}" (or "Never used"), and the caption "Works from any screen" or "Works while FocusCoin is open" according to `launchRecordWritten`. Row menu: Rename, Delete (delete asks for confirmation: "Delete {name}?" / "You won't be able to lock or unlock with this coin." / "Delete" / "Cancel"). Button "Add coin".

Empty state: CoinRing idle at small size, "No coins yet", "Register an NFC coin to start locking apps.", button "Add your first coin".

While `LOCKED`: Add and Delete are disabled, with the notice "Session active. Coins can't be added or deleted until you unlock."

**Add coin flow**
1. Title "Add a coin". Switch "Set up for taps from any screen", on by default, caption "Writes a small FocusCoin tag to the coin so it works even when the app is closed. This replaces anything already stored on the coin." Below it a pulsing CoinRing and "Hold a coin against the back of your phone".
2. On scan:
   - UID already registered: "This coin is already registered as {name}." and stay on step 1.
   - Otherwise write the launch record if the switch is on, then go to step 3.
3. Title "Name your coin". Text field prefilled "Coin {n}", max 24 characters, must not be blank. The field is focused with the whole name selected, so typing replaces it. The rename dialog on the Coins screen behaves the same way. If the write was requested and failed, show "Couldn't write to this coin. It will still work while FocusCoin is open." Button "Save coin".

### 6.5 History

Title "History". Header card: "Last 7 days" total, session count, and "Emergency unlocks: {used} of 3 this month". Then sessions grouped by day, newest first, with headers "Today", "Yesterday", then the date. Row: "{start} – {end}" (or "{start} – now" for the active one), duration, a chip "Coin" or "Emergency", and "{n} blocked attempts" when n > 0.

Empty state: "No sessions yet", "Your focus sessions will show up here."

### 6.6 Settings

Title "Settings", back arrow.
- Section "Blocking": rows "Accessibility service", "NFC", "Notifications", each with its status and an action button when it needs attention.
- Section "Emergency unlock": "{left} of 3 left this month" / "Resets {date}".
- Section "About": "Version {versionName}".

### 6.7 Tap result (`TapActivity`)

Full-screen, background colour, centred CoinRing with the result under it. Haptic on show.

| Outcome | Title | Body | Buttons |
|---|---|---|---|
| Locked | Locked | {n} apps blocked. Tap a coin to unlock. | none, closes after 1600 ms |
| Unlocked | Unlocked | Session length {duration}. | none, closes after 1600 ms |
| UnknownCoin while IDLE | Unknown coin | This coin isn't registered with FocusCoin. | Add coin, Close |
| UnknownCoin while LOCKED | Unknown coin | Use a registered coin to unlock. | Close |
| NeedsSetup NO_APPS | Nothing to block yet | Choose the apps you want blocked, then tap your coin again. | Choose apps, Close |
| NeedsSetup SERVICE_OFF | Blocking is turned off | Turn on the FocusCoin accessibility service, then tap your coin again. | Open settings, Close |
| Ignored | (no UI change; if nothing is showing, finish immediately) | | |

Locked animates the ring from idle to locked; Unlocked animates the other way.

### 6.8 Block screen (overlay, section 5)

Centred: the blocked app's icon at 72 dp with a small lock badge, title "{App name} is locked", line "Focus session · {HH:MM:SS}" ticking, hint "Tap a coin to unlock". At the bottom: primary button "Back to home screen", text button "Emergency unlock".

### 6.9 Emergency unlock

Title "Emergency unlock", close icon. Body "For when you really need an app and don't have your coin. You get 3 a month." Line "{left} of 3 left · resets {date}".

- Ready: button "Start 60-second wait".
- Counting: circular progress with the seconds remaining in the centre, "Stay on this screen. Leaving restarts the wait.", text button "Keep session locked".
- Done: danger-styled button "Unlock now", text button "Keep session locked".
- None left: "No emergency unlocks left" / "Resets {date}. Until then, use a coin." and no start button.

If a coin unlocks the session while this screen is open, close it without using an allowance.

### 6.10 Formats

- Durations: "2h 28m", "45m", "<1m", "0m" for zero. Timer: `HH:MM:SS`.
- Clock times follow the device 12/24-hour setting. Dates like "27 Nov".

## 7. Design system

Dark theme only, regardless of the system setting. Calm and minimal. Amber means "a session is active" and is used sparingly otherwise. All colours, type styles and dimensions come from the theme objects; no hard-coded colours in screens.

**Colours**

| Token | Hex | Use |
|---|---|---|
| bg | #0D0E11 | screen background |
| surface | #16181D | cards, bottom bar |
| surfaceRaised | #1E2128 | secondary buttons, fields |
| outline | #2A2E37 | dividers, idle ring, inactive bars |
| textPrimary | #F3F4F6 | |
| textSecondary | #A1A7B3 | |
| textMuted | #7B8290 | captions only |
| coin | #F2B544 | accent |
| coinLight | #F7C766 | gradient top |
| coinDeep | #E9A52F | gradient bottom |
| onCoin | #1A1305 | text and icons on amber |
| danger | #F0705F | emergency, errors |
| ok | #58D3A0 | "On" status |

**Type** (system default font)

| Style | Size / line | Weight | Notes |
|---|---|---|---|
| display | 56 / 60 sp | Medium | timer; tabular figures (`tnum`), letter spacing −0.5 |
| titleXL | 28 / 34 | SemiBold | hero titles |
| title | 20 / 26 | SemiBold | screen titles |
| body | 16 / 24 | Regular | |
| bodySmall | 14 / 20 | Regular | |
| label | 12 / 16 | Medium | letter spacing 0.4 |

**Layout.** 4 dp grid. Screen side padding 20 dp. Card padding 16 dp, radius 20 dp. 24 dp between sections. Buttons 52 dp high, fully rounded. Touch targets at least 48 dp. Edge to edge with transparent system bars and correct inset padding.

**Components** (in `ui/components`, reused everywhere): PrimaryButton (coin fill, onCoin text), SecondaryButton (surfaceRaised), TextButton, DangerButton, Card, AlertCard (surface with a 3 dp accent bar on the left and a trailing action), StatTile, AppRow, CoinRow, StatusChip, EmptyState, SectionHeader, CoinRing.

**CoinRing** (the app's signature element, drawn with Compose Canvas)
- Idle: 176 dp circle, 2 dp stroke in outline, a contactless/NFC glyph (40 dp, textSecondary) in the centre, and a ripple ring that expands from 176 to 216 dp while fading from 25% to 0% alpha every 2.4 s.
- Locked: 176 dp circle filled with a vertical gradient coinLight to coinDeep, an inner 1.5 dp ring at 156 dp in onCoin at 20% alpha so it reads as a coin, a 44 dp lock glyph in onCoin, and a soft amber glow behind it (a larger radial gradient from coin at 18% alpha to transparent).
- Transition between the two: 400 ms fill with a scale from 0.94 to 1.
- Takes a size parameter; the glyph and rings scale with it.

**Bottom bar.** Material 3 `NavigationBar`, container surface, selected icon and label in coin, indicator coin at 16% alpha, labels always visible.

**Motion and haptics.** 200–400 ms, nothing bouncy. Confirm haptic on Locked and Unlocked, reject haptic on error outcomes.

**App icon.** Adaptive icon: background #0D0E11, foreground an amber coin disc with a dark keyhole, plus a monochrome layer. Vector drawables. Splash background = bg.

## 8. Architecture

**Stack (use exactly these unless one fails to resolve; then use the nearest stable version and report it):** Kotlin 2.0.21, AGP 8.7.3, Gradle wrapper 8.11.1, KSP 2.0.21-1.0.28, JDK 17, compileSdk 35, targetSdk 35, minSdk 26, Compose BOM 2024.12.01 with Material 3 and material-icons-extended, activity-compose 1.9.3, lifecycle 2.8.7, navigation-compose 2.8.5, Room 2.6.1, datastore-preferences 1.1.1, kotlinx-coroutines 1.9.0. Tests: JUnit 4, kotlinx-coroutines-test.

Single Gradle module `app`. Application id and namespace `com.focuscoin.app`, app label "FocusCoin", versionName "1.0.0". No Hilt: a hand-written `AppContainer` owned by the `Application` class. No network libraries.

**Packages**
```
com.focuscoin.app
  FocusCoinApp, AppContainer
  data/      Room database, entities, DAOs, repositories, Prefs (DataStore)
  domain/    TapHandler, TapOutcome, EmergencyPolicy, StatsCalculator, Formatters, models, Clock
             (pure Kotlin behind interfaces, so it is unit-testable on the JVM)
  nfc/       NfcRouter, CoinWriter, TagUid
  blocker/   BlockerAccessibilityService, BlockDecider, BlockOverlay, SessionNotification, ServiceStatus
  ui/        theme/, components/, home/, apps/, coins/, history/, settings/,
             onboarding/, emergency/, tap/TapActivity, MainActivity, navigation
src/debug    debug/DebugActivity and its manifest entry (section 9)
src/test     unit tests
```

**Data (Room)**
- `Coin(id PK auto, uidHex UNIQUE, name, createdAt, lastUsedAt?, launchRecordWritten)`
- `BlockedApp(packageName PK, addedAt)`
- `Session(id PK auto, startedAt, endedAt?, endReason? [COIN|EMERGENCY], startCoinId?, endCoinId?, blockedAttempts = 0)`
- DataStore: `onboardingComplete`.
- Timestamps are epoch milliseconds. `exportSchema = false`.

**Manifest.** Permissions: `NFC`, `POST_NOTIFICATIONS`. A `<queries>` block for `MAIN`/`LAUNCHER` intents (no `QUERY_ALL_PACKAGES`). All activities portrait.

**Build types.** Debug and release share the application id. Release: not minified (`isMinifyEnabled = false`), because the release build has no simulated-tap hook and so R8-rewritten session and overlay code could not be verified on a device; signed with your own keystore (made with `keytool`) when a `keystore.properties` file with its path and credentials exists at the project root; neither is in the repository, and without them the release build is unsigned.

**Code quality.** No TODOs, stubs or placeholder screens. User-facing strings in `strings.xml`. ViewModels expose `StateFlow`; screens survive process recreation. No unused dependencies.

**Required unit tests:** TapHandler (R2–R5, including the debounce boundary), repository guards (R6), EmergencyPolicy (R8, including month boundaries), StatsCalculator (midnight split and the seven-day window), TagUid hex formatting, duration formatting (6.10).

**Must pass:** `.\gradlew.bat assembleDebug testDebugUnitTest` and `.\gradlew.bat assembleRelease`.

## 9. Debug and QA hooks (debug build only)

`com.focuscoin.app.debug.DebugActivity`, exported but protected with `android:permission="android.permission.DUMP"` (adb shell holds it, ordinary apps cannot), declared only in `src/debug/AndroidManifest.xml`, no UI (it acts then finishes). It has its own task affinity, `excludeFromRecents` and `noHistory`, so a simulated tap does not bring FocusCoin's main task to the front and behaves like a real background tap. The emulator has no NFC, so QA drives the app through it:

```
adb shell am start -n com.focuscoin.app/.debug.DebugActivity --es cmd <cmd> [extras]
```

| cmd | extras | effect |
|---|---|---|
| `tap` | `--es uid <HEX>` | Same path as a real tap, through `NfcRouter`. The simulated tag is not writable. Because `DebugActivity` pauses whatever is in front, this behaves like a tap from another screen and never reaches the add-coin scanner. |

For a simulated tap that does not pause the foreground activity (needed to drive the add-coin flow), there is also `com.focuscoin.app.debug.DebugReceiver`, debug build only, exported with the same `DUMP` permission:

```
adb shell am broadcast -n com.focuscoin.app/.debug.DebugReceiver --es cmd tap --es uid <HEX>
```

| | | |
|---|---|---|
| `seed` | | Wipe, then insert: coins "Desk coin" `04A1B2C3D4E5F6` and "Bag coin" `04112233445566`; block list = YouTube and Chrome if installed plus up to four other launchable apps; nine finished sessions spread over the last seven days, one of them `EMERGENCY`, some with blocked attempts; `onboardingComplete = true`. |
| `reset` | | Wipe everything back to first-launch state. |
| `route` | `--es route <home\|apps\|coins\|history\|settings\|add_coin\|emergency\|onboarding>` | Open `MainActivity` at that route. |

The release build must contain none of this.

## 10. Acceptance checklist

1. Fresh install opens onboarding; all four steps render and can be completed or skipped.
2. After `seed`, Home shows IDLE with stats, chart and blocked-apps row.
3. `tap` with a registered UID locks: result screen, then Home shows LOCKED with a running timer and the notification is posted.
4. Opening a blocked app while LOCKED shows the block screen; an app not on the list opens normally.
5. `tap` again unlocks; the blocked app now opens.
6. Unknown UID, lock with no apps, and lock with the service off each show their result screen and change nothing.
7. Two taps within 3 s cause only one state change.
8. Emergency unlock: countdown, confirm, session ends as `EMERGENCY`, allowance drops by one; leaving the screen resets the countdown.
9. Force-stopping the app or rebooting while LOCKED leaves it LOCKED with the original start time.
10. While LOCKED: a blocked app cannot be removed, a coin cannot be added or deleted.
11. History lists sessions with correct durations, reasons and attempt counts.
12. Release APK installs and runs, and `DebugActivity` does not exist in it.
13. Every screen matches section 7: tokens only, no clipped or overlapping text, correct insets.

## 11. Known limitations (accepted for v1)

- Websites are blocked in Chrome only (section 12). In any other browser a site stays reachable unless that browser itself is on the app block list.
- A Chrome page that is already in full-screen video when the session starts has no address bar to read, so it is not covered until the address bar shows again.
- A blocked website is covered up to about 2 seconds after it starts loading.
- "Leave this site" opens a new blank Chrome tab each time and leaves the blocked tab open in the background. Switching back to that tab covers Chrome again; close it from Chrome's tab switcher.
- A blocked site opened inside another app (a Chrome custom tab) is covered, and "Leave this site" moves to a blank tab in Chrome, but the custom tab stays inside that app and is covered again when the app is reopened.
- A blocked app already playing in picture-in-picture when the session starts keeps playing.
- Android only reads NFC while the phone is unlocked with the screen on.
- Turning off the accessibility service, force-stopping the app (Android then disables the service) or uninstalling the app defeats the block. Home shows "Blocking is off" afterwards.
- Coin identity is the tag UID, which is not secret. Another app on the phone could forge a tap. Not defended against, because a liveness check would reject real taps where the coin is lifted quickly.
- If "Launch via NFC" is turned off for FocusCoin in Android settings, taps from other screens do nothing. The API to detect this is not in the API 35 SDK, so there is no in-app warning.
- A coin that cannot be written and is not an NTAG/Ultralight, MIFARE Classic or NfcV tag only works while FocusCoin is open.

## 12. Website blocking in Chrome (v1.1)

Everything in sections 1–11 stays as written unless this section says otherwise. Version becomes `versionName "1.1.0"`, `versionCode 2`.

### 12.1 Rules

- **R13 Websites.** While `LOCKED`, when a visible Chrome window shows a page whose host is on the website list, the block screen covers it within about 2 s. A newly shown block screen counts as a blocked attempt exactly as in R7.
- **R14 Guards.** While `LOCKED`, websites can be added but not removed. Enforced in the repository as well as the UI.
- R2 is unchanged: a lock still needs at least one blocked app. Websites alone do not allow a lock.
- The address bar is read only while `LOCKED` and only when the website list is not empty. Nothing read from it is persisted, and no URL or host is ever written to logcat.

### 12.2 Data

- New entity `BlockedSite(domain PK, addedAt)`. Database version 2.
- `Migration(1, 2)` creates the table and inserts the default sites. A `RoomDatabase.Callback.onCreate` inserts the same defaults on a fresh install. **Never** add a destructive-migration fallback: installed copies hold real coins and history, and updating must keep every row.
- Default sites, one constant in `domain/`: `youtube.com`, `instagram.com`, `linkedin.com`, `facebook.com`.
- `BlockedSiteRepository`, same shape as `BlockedAppRepository`: `blockedDomains: StateFlow<Set<String>>` (loaded eagerly at process start with the others), `sites: Flow<List<BlockedSite>>`, `add(input)` returning added / invalid / duplicate, `remove(domain)` refused while `LOCKED`.

### 12.3 Domain rules (pure Kotlin in `domain/`, unit-tested)

- `normalize(input): String?` for what the user types. Trim, lowercase, drop a leading `scheme://`, cut at the first `/`, `?`, `#`, `:` or whitespace, drop a leading `www.`. Valid when it is at most 253 characters, has at least two labels, every label is 1–63 characters of `a-z 0-9 -` and does not start or end with `-`, and the last label is letters only, 2 or more. Otherwise null.
- `hostOf(addressBarText): String?` for what Chrome shows. Remove Unicode format and control characters, trim, lowercase. Keep only the text before the first whitespace: on a page that is not HTTPS Chrome reports the address followed by a status, for example `neverssl.com. Connection is not secure` (seen on a Pixel 6), and rejecting such text left plain-http sites unblocked. Null if nothing is left. Drop a leading `scheme://`, cut at the first `/`, `?` or `#`, drop anything up to and including `@`, drop a trailing `:port` and a trailing dot. Null unless what is left contains a dot and only `a-z 0-9 . -`.
- `match(host, domains): String?` returns the blocked domain that `host` equals or is a subdomain of (`host == d || host.endsWith("." + d)`); the longest if several match. So `youtube.com` also covers `m.youtube.com` and `music.youtube.com`, and does not cover `notyoutube.com`.

### 12.4 Reading Chrome

- Supported browsers are a list constant with one entry: package `com.android.chrome`, address bar view id `com.android.chrome:id/url_bar`. Only Chrome is listed.
- For each visible application window (not picture-in-picture) whose root package is a supported browser, call `root.findAccessibilityNodeInfosByViewId(id)` and use the first node. Do not walk the node tree. The result is one of:
  - `Shown(text)`: node found and not focused.
  - `Editing`: node found and focused (the user is typing in the address bar).
  - `Missing`: no node (full-screen video, toolbar scrolled away, tab switcher, Chrome settings).
- `BrowserHostTracker` (pure, unit-tested) keeps the last known host per accessibility window id. `Shown(text)` sets it to `hostOf(text)`, which may be null. `Editing` and `Missing` keep the stored value. Window ids absent from the current evaluation are dropped. Everything is cleared when the state is not `LOCKED`.

### 12.5 Decision and service

- `AppWindow` gains `host: String?`. `BlockDecider.coverTarget` returns a `CoverTarget?`: `App(packageName)` or `Site(domain, browserPackage)`. Walk the windows top-most first, skipping non-application, picture-in-picture, unknown-package and own-package windows. A window whose package is a blocked app gives `App`. Otherwise a window whose host matches the website list gives `Site`. The first hit wins. If Chrome itself is a blocked app, the app rule applies.
- Attempt counting is keyed by target (package or domain) with the same 5 s grace.
- The service evaluates while `LOCKED` when either list is non-empty, and re-evaluates when the website list changes. Event types are unchanged. Navigation inside Chrome is picked up by the existing 1 s heartbeat. Do **not** add `typeWindowContentChanged`.

### 12.6 Block screen for a site

Same overlay window and composable as 6.8, with these differences: a globe glyph in a 72 dp `surfaceRaised` circle with the lock badge instead of an app icon; title "{domain} is locked"; primary button "Leave this site".

- "Leave this site" and the Back key: `startActivity` of `Intent(ACTION_VIEW, Uri.parse("about:blank"))` with `setPackage(browserPackage)`, `FLAG_ACTIVITY_NEW_TASK` and the extras `Browser.EXTRA_APPLICATION_ID` = our package and `Browser.EXTRA_CREATE_NEW_TAB` = true. It must always be a new tab: when the request reused an earlier tab (application id alone), Chrome loaded the blank page in a hidden normal tab and stayed on a blocked Incognito tab, leaving the block screen with no way out (seen on a Pixel 6). The cost is one extra blank tab per press. Do not hide the overlay by hand: the rule hides it once the address bar no longer shows a blocked site. If `startActivity` throws, fall back to the app behaviour (hide, then `GLOBAL_ACTION_HOME`).
- Reason: going to the home screen would leave Chrome on the blocked tab, so Chrome would be covered again every time it is opened and be unusable for the rest of the session.
- "Emergency unlock" is unchanged.

### 12.7 Screens

- **Apps tab.** Between the title (or the session notice) and the search field, a card row: globe glyph, "Websites", "{n} blocked in Chrome" ("None blocked" when 0), chevron. Opens the Websites route.
- **Websites** (full-screen route `websites`, back arrow, no bottom bar, same pattern as Settings). Title "Blocked websites". Body "Blocked in Chrome while a focus session is running. Subdomains are included, so youtube.com also covers m.youtube.com."
  - While `LOCKED`, notice "Session active. You can add websites, but not remove them until you unlock."
  - Field "Add a website", placeholder "example.com", URI keyboard, no autocorrect, Done adds. Button "Add", enabled when the field is not blank. Success clears the field. Errors under the field: "Enter a site like example.com" and "{domain} is already on the list".
  - Section "Blocked ({n})", alphabetical. Row: globe glyph, domain, remove icon button with content description "Remove {domain}", disabled while `LOCKED`. No confirmation dialog.
  - Empty state: "No websites blocked" / "Add a site to block it in Chrome during a session."
- Home, History, the tap result and the notification are unchanged.

### 12.8 Debug hooks and tests

- `reset` and `seed` put the website list back to the four defaults. `route` accepts `websites`.
- Required unit tests: `normalize`, `hostOf` and `match` tables; `BrowserHostTracker`; `BlockDecider` with hosts and both target kinds, including attempt counting; repository guard R14; migration 1 → 2 from a real version-1 database file holding a coin, a blocked app and a session (every row survives and the four defaults are present); a fresh database has the four defaults.
- Required screen images (Roborazzi, into `qa\shots`): Websites screen empty, with entries, locked, and with an error; the Apps tab with the websites row; the block screen for a site. `NavigationFlowTest` covers Apps → Websites → back.

## 13. Profiles (v1.2)

Everything in sections 1–12 stays as written unless this section says otherwise. Version becomes `versionName "1.2.0"`, `versionCode 3`.

Request (1 Dec 2026): a second coin that belongs to a separate profile with its own block list, for example a night profile that blocks explicit sites. Each coin starts and stops only its own profile, and two profiles can run at the same time. Decisions the same day: no bundled list of adult sites (the user types their own; replaced by section 14); emergency unlock is a switch per profile.

### 13.1 Concept

A **profile** owns coins, a block list (apps and websites) and its own session. **Multi-profile** below means the app holds two or more profiles. With exactly one profile (**single-profile**) every screen reads as it did in v1.1 except where this section says otherwise. Profile order is always by `id`.

### 13.2 Rules

These replace the app-wide wording of R1–R3, R5–R8, R10, R13 and R14. R4, R9, R11 and R12 are unchanged.

- **R1 State.** Each profile is `IDLE` or `LOCKED`. It is `LOCKED` exactly when one `Session` row with its `profileId` has `endedAt = null`; never more than one per profile. Any number of profiles may be `LOCKED` at once. "Any locked" means at least one profile is `LOCKED`.
- **R2 Lock.** A registered coin tapped while its profile is `IDLE` starts a session for that profile if the accessibility service is enabled and connected and the profile has at least one blocked app **or** website. Outcome `Locked`. Otherwise `NeedsSetup(SERVICE_OFF | NOTHING_TO_BLOCK)` (check `SERVICE_OFF` first). This replaces "websites alone do not allow a lock" in 12.1.
- **R3 Unlock.** A registered coin tapped while its profile is `LOCKED` ends that profile's session with reason `COIN`. Any coin of the same profile unlocks. A coin never changes another profile's state.
- **R5 Debounce** is per profile: a tap is dropped when it arrives less than 3000 ms after the last accepted state change of the tapped coin's profile. A tap of another profile's coin inside that window is accepted.
- **R6 and R14 Guards** apply per profile, while that profile is `LOCKED`: its coins cannot be added or deleted (rename allowed); its apps and websites can be added but not removed; it cannot be deleted; "Allow emergency unlock" cannot be turned on (turning it off is allowed). Other profiles are unaffected, so a coin can be added to an `IDLE` profile or to a new profile while another profile is `LOCKED`. Enforced in the repositories as well as the UI.
- **R7 and R13 Enforcement.** The block screen covers a foreground app or Chrome page that is on the block list of any `LOCKED` profile. The profiles that block the covered target are its **blocking profiles**, in profile order. Each newly shown block screen adds one to `blockedAttempts` of every blocking profile's session. The address bar is read only while some `LOCKED` profile has at least one website.
- **R8 Emergency unlock.** The allowance stays 3 per calendar month for the whole phone, counted as before. One emergency unlock ends the session of exactly one profile and uses one allowance. It is offered only for a `LOCKED` profile with `allowEmergency = true`; the repository refuses it otherwise.
- **R10 Notification.** One ongoing notification while any profile is `LOCKED`. Title unchanged. Text: single-profile "Tap a coin to unlock"; multi-profile "{names} locked. Tap a coin to unlock." where {names} is `profileNames` of the locked profiles. The chronometer counts from the earliest `startedAt` among them. Updated whenever the set of locked profiles changes; removed when none is locked.
- **R15 Profiles.** There is always at least one profile. Names are 1–20 characters after trimming and unique ignoring case. Deleting a profile removes its coins, blocked apps and websites in one transaction; its finished sessions stay in History. The only profile cannot be deleted. A profile is created only in the add-coin flow (13.5), so every new profile starts with a coin. Coins cannot be moved between profiles.

### 13.3 Data

- Database version 3. New entity `Profile(id PK auto, name, allowEmergency = true, createdAt)`.
- `Coin` gains `profileId`. `BlockedApp(profileId, packageName, addedAt)` with primary key (`profileId`, `packageName`). `BlockedSite(profileId, domain, addedAt)` with primary key (`profileId`, `domain`). `Session` gains `profileId` and `profileName`; the name is copied in at session start and rewritten on that profile's sessions when it is renamed, so History can still show it after the profile is deleted.
- No SQL foreign keys. `ProfileRepository.delete` removes the dependent rows in one transaction.
- `Migration(2, 3)`: create `profiles` and insert one profile with id 1, name "Focus", `allowEmergency = 1`. Every existing coin, blocked app, blocked site and session gets `profileId = 1`; sessions also get `profileName = 'Focus'`. Tables whose primary key changes are rebuilt (create new, copy, drop, rename). A session that is open when the update is installed stays open. **Never** a destructive fallback (12.2).
- Fresh install: the `onCreate` callback inserts profile 1 "Focus" and the four default sites for it. A profile created later starts with no apps and no websites.
- The first profile's name "Focus" is one constant in `domain/`.

### 13.4 Domain and service

- `TapHandler` resolves the coin, then its profile, and applies R2, R3 and R5 to that profile. `TapOutcome.Locked` and `Unlocked` carry the profile name; `Locked` carries the app and website counts; `NeedsSetup` carries the profile id and name.
- `ActiveBlock(profileId, profileName, apps, domains, allowEmergency, startedAt)`, one per `LOCKED` profile. The container exposes `activeBlocks: StateFlow<List<ActiveBlock>>` in profile order, loaded eagerly at process start so a tap or the service never acts on an empty list after a cold start.
- `BlockDecider.coverTarget(active, ownPackage, windows): Cover?` with `Cover(target: CoverTarget, profiles: List<ActiveBlock>)`. The window walk is as in 12.5, using the union of the active apps and the union of the active domains. `profiles` holds every active block whose apps contain the package (for `App`) or whose domains match the host (for `Site`). It is never empty.
- The service evaluates while any profile is locked and re-evaluates whenever `activeBlocks` changes. `BrowserHostTracker` is cleared when no profile is locked. Attempt counting keeps its 5 s grace keyed by target and applies to every blocking profile's session.
- `EmergencyPolicy` also checks `allowEmergency`.
- Formatters: `blockList(apps, sites)` gives "4 apps", "4 apps, 2 websites", "1 website" (plural-aware, never called with both zero). `blockCount(apps, sites)` is `blockList` followed by " blocked". `profileNames(names)` gives "Focus", "Focus and Night", "Focus, Night and Work".

### 13.5 Screens

All copy is final. Keep to the tokens and components of section 7.

- **Home, single-profile.** As 6.2, except: the locked line is "Started {time} · {blockCount}"; "Emergency unlock" shows only when the profile allows it; the alert "No apps selected" becomes "Nothing to block" / "Choose apps or websites for {profile}." / action "Choose", shown for the first profile that has a coin and an empty block list, and the action opens the Apps tab on that profile.
- **Home, multi-profile.** The hero keeps the CoinRing (locked look when any profile is locked) and the title "Locked" or "Unlocked" only. When unlocked it keeps the body line; when locked it shows no timer, started line, hint or emergency button. Between the hero and the stats, one ProfileCard per profile:
  - Row 1: the profile name in the title style; at the end a status label, "Locked" in the coin colour or "Unlocked" in the secondary text colour.
  - Row 2 when locked: the timer `HH:MM:SS` ticking, then "Started {time} · {blockCount}". When idle: `blockList`, or "Nothing to block yet" when the list is empty, or "No coin" when the profile has no coin.
  - Locked and emergency allowed: text button "Emergency unlock", which opens 6.9 for that profile.
  - Tapping the card opens the Apps tab with that profile selected.
  - The blocked-apps row shows the union over all profiles. Stats and the chart sum every session.
- **Apps tab.** Shows one profile at a time, the **selected profile**: the first by default, kept in the ViewModel's saved state. Multi-profile: under the title, a horizontally scrolling row of single-select chips, one per profile. Then the session notice when the selected profile is `LOCKED`, then two card rows: "Websites" (12.7, counting the selected profile's sites) and "Profile settings" with the profile name as its second line and a chevron, opening route `profile/{profileId}`. Search and the app list act on the selected profile. The Websites route becomes `websites/{profileId}`; multi-profile it shows the profile name as a label above the title.
- **Profile settings** (route `profile/{profileId}`, full screen, back arrow, no bottom bar). Title "Profile settings".
  - Row "Name" with the current name and a text button "Rename". The dialog behaves like the coin rename dialog (focused, whole name selected), max 20 characters, with the error "You already have a profile called {name}".
  - Switch "Allow emergency unlock". Caption when on: "The 60-second emergency unlock can end this profile's session." Caption when off: "Only this profile's coin can end its session." When the profile is `LOCKED` and the switch is off, it is disabled and the caption is "Can't be turned on during a session."
  - Text button in the danger colour, "Delete profile". Confirmation: "Delete {name}?" / "Its coins, apps and websites are removed. Past sessions stay in History." / "Delete" / "Cancel". Disabled, with a line under it, when the profile is `LOCKED` ("Unlock this profile before deleting it.") or is the only profile ("You need at least one profile."). After a delete, return to the Apps tab on the first profile.
- **Coins tab.** Multi-profile: rows are grouped under a section header per profile (the profile name); a profile without coins has no section. Delete is disabled for coins of a `LOCKED` profile. When any profile is locked the notice is "Session active. Coins in a locked profile can't be added or deleted until you unlock." "Add coin" stays enabled, because a coin can always go to a new profile.
- **Add-coin flow, step 3.** Under the name field, a group labelled "Profile" (not shown in onboarding, where the coin goes to the first profile): one radio row per profile (`LOCKED` profiles disabled, with "Locked" at the end of the row), then a radio row "New profile". Default: the first `IDLE` profile, or "New profile" if none is idle. Choosing "New profile" shows a text field "Profile name", max 20 characters; errors shown on save are "Enter a profile name" and "You already have a profile called {name}". "Save coin" creates the profile (if new) and the coin in one transaction. After saving into a new profile, open the Apps tab with the new profile selected; otherwise return as before.
- **History.** Multi-profile, or whenever the listed sessions carry more than one profile name: each row shows a chip with the session's `profileName` before the "Coin" or "Emergency" chip.
- **Tap result.** Multi-profile titles are "{profile} locked" and "{profile} unlocked"; single-profile titles are unchanged. Locked body: "{blockCount}. Tap a coin to unlock." `NOTHING_TO_BLOCK`: "Nothing to block yet" / "Choose apps or websites for {profile}, then tap your coin again." / buttons "Choose apps", "Close"; "Choose apps" opens the Apps tab on that profile. "Unknown coin while LOCKED" applies when any profile is locked.
- **Block screen.** Line: single-profile "Focus session · {HH:MM:SS}" as before; multi-profile "{profileNames of the blocking profiles} · {HH:MM:SS}". The timer runs from the earliest `startedAt` among the blocking profiles. Hint: single-profile unchanged; multi-profile with one blocking profile "Tap your {profile} coin to unlock", with two or more "Tap the coin for each profile to unlock". "Emergency unlock" is shown when at least one blocking profile allows it, and opens 6.9 with the blocking profiles as its candidates.
- **Emergency unlock** takes a list of candidate profiles (the screen shows which profiles it can unlock and the user chooses one): the blocking profiles when opened from the block screen, the card's profile when opened from a ProfileCard, the only profile when single-profile. A candidate that is no longer `LOCKED` drops out; when no candidate that allows emergency unlock is left, the screen closes.
  - One candidate: multi-profile shows one more line under the body, "This ends your {profile} session."
  - Two or more candidates: under the allowance line, a group labelled "Which profile?" with one radio row per candidate, showing the profile name and its timer `HH:MM:SS`. A candidate with the switch off is disabled and shows "Emergency unlock is off" in place of the timer. The first candidate that allows it is preselected. The line "This ends your {profile} session." sits above the start button and follows the selection. The rows are disabled once the wait starts; "Keep session locked" returns to the choice.
  - A coin that unlocks the selected profile during the wait uses no allowance: with another candidate left, return to the choice; otherwise close.
  - After "Unlock now" the screen closes as before. If another profile still blocks the app or site, its block screen shows again.
- Onboarding and Settings are unchanged. Onboarding uses the first profile.

### 13.6 Debug hooks

- `seed` as before, with everything in the profile "Focus". `reset` returns to one empty profile "Focus" with the four default sites.
- New `seed2`: `seed`, then a second profile "Night" with `allowEmergency = false`, the coin "Night coin" `04AABBCCDDEEFF`, the websites `example.com` and `example.org`, and no apps.
- `route` accepts `profile` and `websites` with `--el profileId <id>`, and `apps` with an optional `--el profileId <id>`.

### 13.7 Tests and pictures

- Required unit tests: migration 2 → 3 from a real version-2 database file holding a coin, blocked apps, blocked sites, finished sessions and one open session (every row survives with `profileId = 1`, the open session is still open, profile "Focus" exists); a fresh database has profile "Focus" with the four default sites; `TapHandler` per profile (R2 including a websites-only profile, R3, R5 per profile, two profiles locked and unlocked independently); `BlockDecider` with two active blocks (union, blocking profiles for an app and for a site, a target blocked by both); attempt counting on every blocking session; repository guards per profile (R6, R14, R15, including the emergency switch and deleting the only or a locked profile); `EmergencyPolicy` with `allowEmergency`; `blockList`, `blockCount` and `profileNames`; the service test with two profiles.
- Required screen images (Roborazzi, into `qa\shots`): Home multi-profile idle, one locked, both locked; Apps tab multi-profile; Profile settings idle, locked with the switch off, and only profile; add-coin step 3 with the profile group, with "New profile" chosen, and with a name error; Coins grouped by profile with one profile locked; the block screen multi-profile with one blocking profile, with two, and without the emergency button; Emergency unlock with two candidates, and with one of them switched off; the tap result "{profile} locked"; History with profile chips. Every single-profile image from v1.1 must still be produced, and change only where 13.5 changes the copy.
- `NavigationFlowTest` covers Apps → Profile settings → back, and add coin → new profile → Apps tab on that profile.

### 13.8 Known limitations (v1.2)

- Stats and the chart sum sessions, so an hour with two profiles locked counts as two hours.
- One emergency unlock ends one profile, the one chosen on the emergency screen. An app or site blocked by two locked profiles needs one for each, and a profile with the switch off can only be ended with its coin.
- Profiles start and stop by coin only; there is no schedule.
- A coin cannot be moved to another profile; delete it and add it again.

## 14. Adult sites and app PIN (v1.3)

Request (1 Dec 2026): a built-in block of adult sites, available on every profile, and a PIN to open the app for privacy. Decisions: one switch per profile backed by a built-in list, and an app PIN that a coin tap resets. `versionName "1.3.0"`, `versionCode 4`. Sections 1–13 hold except where this section says otherwise.

### 14.1 Adult sites: rules

- A profile has a switch, `blockAdult`. While the profile is `LOCKED` and the switch is on, a Chrome page whose host is on the built-in adult list is blocked exactly like a listed website (12.4–12.6, R7 in 13.2).
- **R2** changes: a lock needs at least one blocked app, or one website, or `blockAdult` on.
- **R6 and R14**: while its profile is `LOCKED` the switch can be turned on but not off. Enforced in the repository as well as the UI.
- The address bar is read while some `LOCKED` profile has at least one website or has `blockAdult` on.
- The app still has no network permission: the list ships inside the APK. No host is logged or persisted, as before.

### 14.2 The list

- Asset `adult_domains.txt`: one domain per line, lowercase, no leading `www.`, sorted, no duplicates, no comments, no blank lines. Every line is returned unchanged by `normalize` (12.3). At least 10,000 lines; the asset is at most 3 MB. In the source tree it is stored gzip-compressed at `app/adult-list/adult_domains.txt.gz`; the build unpacks it into the app's assets as `adult_domains.txt`.
- Built once at development time from a public adult-only blocklist whose licence permits redistribution. `docs/ADULT_LIST.md` records the source URL, the licence, the download date, the number of domains and the conversion steps; the conversion script is in `tools/`.
- `AdultSiteMatcher` (pure Kotlin in `domain/`): built from a sequence of domains. It keeps a sorted `LongArray` of 64-bit FNV-1a hashes, not the strings. `match(host): String?` tries `host`, then each parent domain that still has two or more labels, longest first, and returns the first one whose hash is present, else null. A single label never matches.
- `AdultSiteList` (in `data/`) reads the asset off the main thread and exposes `matcher: StateFlow<AdultSiteMatcher?>`. Loading starts at process start when any profile has `blockAdult` on, and whenever a switch is turned on. The service re-evaluates when the matcher becomes available; until then adult sites are not matched.
- Debug builds add one more domain, `focuscoin-adult-test.example`, so device checks never open a real adult site.

### 14.3 Adult sites: data and domain

- Database version 4. `Profile` gains `blockAdult: Boolean`. `Migration(3, 4)` adds the column (`INTEGER NOT NULL DEFAULT 0`) and then sets it to 1 on every existing profile, because the request was to turn it on for the profiles that already existed. A fresh install and every profile created later start with it off. **Never** a destructive fallback (12.2).
- `ActiveBlock` gains `adult: Boolean`. `BlockDecider.coverTarget` also takes the matcher (nullable). For a window host the `Site` domain is `match(host, union of the active domains)` when that is not null, otherwise `matcher.match(host)` when some active block has `adult`. `Cover.profiles` holds the active blocks whose own domains match the host, plus those with `adult` when the matcher matches the host, in profile order.
- Formatters: `blockList(apps, sites, adult)` is the v1.2 text followed by ", adult sites" when `adult`; with no apps and no websites it is "Adult sites". Examples: "4 apps, 2 websites, adult sites", "1 website, adult sites", "Adult sites". `blockCount` stays `blockList` followed by " blocked".

### 14.4 Adult sites: screens

All copy is final.

- **Websites** (per profile). Between the body text (or the session notice) and the "Add a website" field, a card with one switch row. Title "Block adult sites". Caption: "A built-in list of {count} known adult sites. It can't cover every site: add any it misses below." with {count} grouped by thousands ("71,204"). When the profile is `LOCKED` and the switch is on, it is disabled and the caption is "Can't be turned off during a session."
- **Apps tab**, Websites row, second line when the selected profile has the switch on: "Adult sites and {n} more blocked" (kept short: the longer line was cut off at phone width), or "Adult sites blocked in Chrome" when it has no websites. Unchanged when the switch is off.
- **Home** (locked line and ProfileCard) and the **tap result** use `blockList` and `blockCount` with `adult`. "Nothing to block" (Home alert) and `NOTHING_TO_BLOCK` do not apply to a profile with the switch on.
- **Block screen**: as 12.6, with the matched list domain in "{domain} is locked".

### 14.5 App PIN: rules

- **P1.** An optional 4-digit PIN, off by default, set, changed and turned off in Settings. Only a salted PBKDF2-HMAC-SHA256 hash is stored, in the app's DataStore; the iteration count is a constructor parameter (100,000 in the app, lower in tests). The PIN is never logged.
- **P2.** While a PIN is set the app is **locked** when its process starts and again whenever the app leaves the foreground (`ProcessLifecycleOwner` reaching `ON_STOP`). While locked, `MainActivity` shows the PIN screen instead of any other screen, whatever route was asked for; after the right PIN it shows that route.
- **P3.** Never behind the PIN: the tap result (`TapActivity`), the block overlay, the notification, and the Emergency unlock route. Leaving the Emergency unlock route for any other screen while locked shows the PIN screen.
- **P4.** The number of wrong entries in a row is persisted. From the fifth on, each wrong entry starts a 30-second wait with the keypad disabled. The right PIN or a coin reset clears the count.
- **P5.** Forgot PIN: on the reset screen, a tap of a registered coin lets the user choose a new PIN. That tap is consumed: it never locks or unlocks a profile, writes no session and shows no tap result. An unregistered coin changes nothing. The old PIN stays valid until the new one is confirmed.
- **P6.** While a PIN is set, `MainActivity`'s window has `FLAG_SECURE`, so recent apps shows no preview and screenshots are refused.
- **P7.** Sessions do not affect the PIN: it can be set, changed or turned off while a profile is `LOCKED`. Setting a PIN does not lock the app until it next leaves the foreground.

### 14.6 App PIN: domain and data

- `PinStore` (in `data/`, clock injected): `isSet: StateFlow<Boolean>` loaded eagerly at process start; `set(pin)`; `verify(pin)` returning `Ok`, `Wrong` or `Wait(untilMillis)`; `clear()` and `replace(newPin)` for callers that have just verified the PIN or accepted a coin.
- `AppLock` (in the container): `locked: StateFlow<Boolean>`, true at process start exactly when a PIN is set; `unlock()` after `Ok`; relocks on `ON_STOP`.
- The reset screen receives coin taps the way the add-coin scanner does, ahead of `TapHandler`.

### 14.7 App PIN: screens

All copy is final.

- **Settings.** New section "Privacy" between "Blocking" and "Emergency unlock", with one row "App PIN" and its status "Off" or "On".
  - Off: button "Set PIN". Flow: "Choose a PIN" / "4 digits. You'll enter it each time you open FocusCoin." then "Enter it again". On a mismatch, back to "Choose a PIN" with the error "Those didn't match. Try again." When saved, snackbar "PIN set".
  - On: text buttons "Change" and "Turn off", and the caption "If you forget it, a tap of one of your coins resets it." Both first ask "Enter your current PIN" under rule P4. "Turn off" then removes the PIN, snackbar "PIN turned off". "Change" continues with "Choose a PIN", snackbar "PIN changed".
- **PIN screen** (one composable for every PIN entry). CoinRing in its idle look, the title, four dots, a keypad with 1–9, 0 and a backspace key (content description "Delete"). It submits on the fourth digit. Locked title: "Enter your PIN". Wrong entry: the dots clear and the line "Wrong PIN" shows. Waiting: keypad disabled and "Try again in {n} s", counting down. While locked, a text button "Forgot PIN?", and Back leaves the app.
- **Reset** (from "Forgot PIN?"). Title "Reset your PIN", body "Hold one of your coins to the back of the phone.", text button "Cancel" back to the PIN screen. A registered coin continues with "Choose a PIN" and "Enter it again", then opens the app, snackbar "PIN changed". An unregistered coin shows "That coin isn't registered." With NFC off the body is "Turn on NFC to reset your PIN with a coin." with the button "Open NFC settings".

### 14.8 Debug hooks

- `seed` gives "Focus" `blockAdult = false`; `seed2` gives "Night" `blockAdult = true`. Neither sets a PIN. `reset` also removes the PIN.
- New `secure` with `--ez on false`: drops `FLAG_SECURE` until the process ends, so screens can be captured.
- `route` accepts `settings`.

### 14.9 Tests and pictures

- Adult sites, unit tests: migration 3 → 4 from a real version-3 database file holding two profiles, coins, blocked apps, blocked sites, finished sessions and one open session (every row survives, both profiles have `blockAdult = 1`, the open session is still open, Room validates the result); a fresh database has `blockAdult = 0`; an `AdultSiteMatcher` table (exact, subdomain, deeper subdomain, a longer name that only ends with the same letters, single label, empty); the shipped asset (at least 10,000 lines, sorted, unique, every line unchanged by `normalize`, and the first, middle and last lines match as themselves and with `m.` in front); `BlockDecider` with the matcher (adult-only profile, two profiles with one adult, a host on a website list and on the adult list, matcher null); `TapHandler` R2 for an adult-only profile; the repository guard (on allowed, off refused while `LOCKED`); `blockList` and `blockCount` with `adult`; the service test with an adult-only profile.
- App PIN, unit tests: `PinStore` (set and verify, the wrong count survives a new instance, the wait from the fifth wrong entry, the wait ends by the clock, the right PIN clears the count, `replace`, `clear`, nothing stored contains the PIN); `AppLock` (locked at start exactly when a PIN is set, unlock, relock on stop, setting a PIN does not lock); a coin on the reset screen leaves every profile's state and the session table unchanged; an unregistered coin changes nothing.
- Screen images (Roborazzi, into `qa\shots`): Websites with the switch off, on, and locked with it on; the Apps tab row with adult sites, with and without websites; a Home card and a tap result with adult sites; Settings with the PIN off and on; the PIN screen empty, with two digits, wrong, and waiting; "Choose a PIN", "Enter it again" and the mismatch error; Reset waiting for a coin, with an unregistered coin, and with NFC off. Every earlier image is still produced and changes only where this section changes a screen.
- `NavigationFlowTest`: locked app → PIN screen → right PIN → Home; a request for the Apps tab while locked shows the PIN screen, then Apps; the Emergency unlock route while locked shows without the PIN, and closing it shows the PIN screen; "Forgot PIN?" → coin → new PIN → app open.
- The 374 tests of v1.2 still pass, changed only where this section changes behaviour.

### 14.10 Known limitations (v1.3)

- The list holds known sites only and works only in Chrome. A site it misses can be added by hand.
- A site that is wrongly on the list can only be opened with the switch off; there is no allow-list.
- The PIN keeps out someone who picks up the unlocked phone. Anyone holding the phone and one of its coins can reset it.
- The tap result and the notification still show profile names without the PIN.
