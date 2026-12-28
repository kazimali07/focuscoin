<p align="center"><img src="docs/assets/logo.svg" width="480" alt="FocusCoin logo: a gold coin with a keyhole next to the word FocusCoin"></p>

<h3 align="center">Tap a coin to lock your apps. Tap it again to unlock.</h3>

<p align="center">An Android blocker for apps and Chrome websites, switched on and off with an NFC coin. Free, open source, no account, no internet permission.</p>

<p align="center">
<b><a href="#install">Install</a></b> · <a href="#how-it-works">How it works</a> · <a href="#coins">Coins</a> · <a href="#limits">Limits</a> · <a href="#privacy">Privacy</a> · <a href="#help">Help</a>
</p>

<p align="center">
<a href="https://github.com/kazimali07/focuscoin/releases/latest"><img src="https://img.shields.io/github/v/release/kazimali07/focuscoin?label=download" alt="Latest release"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT license"></a>
<a href="https://github.com/kazimali07/focuscoin/actions/workflows/build.yml"><img src="https://github.com/kazimali07/focuscoin/actions/workflows/build.yml/badge.svg" alt="Build status"></a>
<a href="#install"><img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84" alt="Android 8.0 or newer"></a>
</p>

FocusCoin blocks the apps and Chrome websites you choose from the moment you tap an NFC coin on your phone until you tap it again. Keep the coin in another room, and opening Instagram on impulse means getting up to fetch it. Everything stays on the phone: no internet permission, no account, no tracking.

<p align="center">
<img src="docs/images/home.png" width="200" alt="Home screen with the Focus profile locked for 1 hour 23 minutes, the Night profile unlocked, and today's focus time">
<img src="docs/images/tap.png" width="200" alt="Screen shown after a coin tap: Locked, 7 apps blocked, tap a coin to unlock">
<img src="docs/images/block.png" width="200" alt="Block screen covering YouTube during a focus session, with Back to home screen and Emergency unlock buttons">
<img src="docs/images/websites.png" width="200" alt="Blocked websites screen for the Night profile, with Block adult sites switched on and two sites on the list">
</p>

## Install

You need an Android phone with NFC, Android 8.0 or newer, and at least one NFC tag (see [Coins](#coins)). FocusCoin is not on Google Play. Pick one of three ways.

### Download the app

1. On your phone, open **[the latest release](https://github.com/kazimali07/focuscoin/releases/latest)** and tap the file ending in `.apk` under **Assets**.
2. Open the downloaded file. Android asks whether your browser may install apps: allow it, then tap **Install**.
3. Open FocusCoin, tap **Get started**, and follow the setup:
   - **Turn on blocking:** tap **Open settings** and turn on the FocusCoin accessibility service. Android warns about this permission; FocusCoin uses it to see which app is on screen so it can cover the blocked ones ([Privacy](#privacy)). Allow notifications if you want a timer during a session.
   - **If the switch is greyed out or Android says "Restricted setting":** Android does this for apps from outside Google Play. Tap **Setting greyed out?** on the setup screen and then **Open app info**, tap the three-dot menu, choose **Allow restricted settings**, and turn the service on again. Menus differ by phone maker; see [Google's help page](https://support.google.com/android/answer/12623953).
   - **Add your first coin:** hold an NFC tag to the back of the phone and name it.
   - **Choose apps to block:** YouTube, Instagram, LinkedIn and Facebook are ticked if installed. Untick what you want to keep, then tap **Finish**.

Later releases install over the old one and keep your coins, lists and history. Each release's notes give the file's SHA-256.

This route has not been tried on a phone that never had the app: the author installs over USB. If it fails, use one of the two routes below or [open an issue](https://github.com/kazimali07/focuscoin/issues).

### With an AI coding agent

Claude Code, Codex, Cursor and similar agents read [`AGENTS.md`](AGENTS.md), which tells them how to build and install FocusCoin.

```sh
git clone https://github.com/kazimali07/focuscoin.git
```

Open the folder in your agent, plug in your phone with USB debugging on, and ask it to build and install FocusCoin. The steps on the phone stay yours: accepting the USB debugging prompt, turning on the accessibility service and tapping your coin.

### Build it yourself

You need JDK 17, the Android SDK with platform 35, and `adb`. Set `ANDROID_HOME`, or put `sdk.dir=/path/to/sdk` in a `local.properties` file at the repo root. With a phone plugged in and USB debugging on:

```sh
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows, run `.\gradlew.bat assembleDebug`.

The debug build has test hooks that let anyone with USB access simulate a coin tap. For daily use, install the release download, or build a release signed with your own key ([how](AGENTS.md#release-build-with-your-own-key)).

## How it works

A **profile** is a named set of coins, apps and websites; you start with one. Tap one of its coins and the profile locks: its apps and websites are covered by a block screen. Tap a coin of the same profile again to unlock. A session stays locked if the phone restarts.

<details>
<summary><b>Blocked apps</b> · cover the apps that pull you away</summary>

Opening a blocked app during a session brings up a full-screen block screen within about a second. You can add apps during a session but not remove them.
</details>

<details>
<summary><b>Websites in Chrome</b> · block sites, not just apps</summary>

Add sites such as `example.com`; subdomains are included. A blocked site is covered within about 2 seconds, and **Leave this site** opens a blank tab. New installs start with youtube.com, instagram.com, linkedin.com and facebook.com.
</details>

<details>
<summary><b>Adult sites</b> · a built-in list, one switch per profile</summary>

**Block adult sites** covers 64,304 known adult domains in Chrome. The list ships inside the app and cannot cover every site, so add any it misses by hand. During a session the switch can be turned on but not off.
</details>

<details>
<summary><b>Profiles</b> · different coins for different lists</summary>

Each profile has its own coins, apps, websites and session. A coin starts or stops only its own profile, so a day coin and a night coin can both be locked at once. Choose **New profile** when you add a coin to make one.
</details>

<details>
<summary><b>Emergency unlock</b> · when you need an app and the coin is elsewhere</summary>

Ends one profile's session after a 60-second wait; leaving the screen restarts it. You get 3 a month for the whole phone. Each profile can turn it off. It is also the way out if you lose a coin.
</details>

<details>
<summary><b>App PIN</b> · keep others out of FocusCoin</summary>

An optional 4-digit PIN, set in **Settings**, asked for each time you open the app. Forgot it? Tap **Forgot PIN?** and hold one of your coins to the phone. The block screen and emergency unlock never ask for it.
</details>

<details>
<summary><b>History</b> · see where your focus time went</summary>

Sessions by day, with length, how each ended and how often the block screen appeared.
</details>

## Coins

A coin is any NFC tag: a sticker, card, key fob or coin-shaped tag. Buy tags sold as **NTAG213**, **NTAG215** or **NTAG216**: they are common and work fully. Use blank tags, not a card you still need. With **Set up for taps from any screen** on, adding a coin writes a small FocusCoin record to it and replaces anything stored there, so taps work when the app is closed.

The author uses these, bought from Amazon Australia: [amazon.com.au/dp/B0B617SP88](https://www.amazon.com.au/dp/B0B617SP88). Listings change, so go by the tag type.

The NFC reader is on the back of the phone, on most phones near the camera. If a tag does not read, move it slowly across the back. Taps from other screens only register while the phone is unlocked with the screen on.

<details>
<summary><b>Other tag types</b> · what works with the app closed</summary>

| Tag type | While FocusCoin is open | From any screen |
|---|---|---|
| NTAG213, NTAG215, NTAG216, other NTAG and MIFARE Ultralight | Yes | Yes |
| MIFARE Classic | Yes | Yes, on phones that support MIFARE Classic |
| NFC-V (ISO 15693) | Yes | Yes |
| Any other tag FocusCoin can write to | Yes | Yes |
| Any other tag | Yes | No |

</details>

## Limits

FocusCoin helps you keep a promise to yourself. It is not parental control, and anyone determined can get past it.

- Turning off the accessibility service, force-stopping FocusCoin or uninstalling it ends the blocking.
- Websites are blocked in Chrome only. To cover another browser, block it as an app.
- A Chrome page already in full-screen video when a session starts is not covered until its address bar shows.
- An app already playing in a small floating window (picture-in-picture) when a session starts keeps playing.
- If "Launch via NFC" is off for FocusCoin in Android settings, taps from other screens do nothing, and the app cannot tell you.
- A coin's ID is not secret; another app on the phone could fake a tap.
- The adult list holds known sites only, with no allow-list for mistakes.
- Anyone with the phone and one of your coins can reset the PIN.
- Tested only on a Pixel 6 and a Pixel 9 running Android 17. Other phone makers and Android work profiles are untested.

## Privacy

FocusCoin asks for two permissions, NFC and notifications. It has no internet permission, so it cannot send anything anywhere. No account, no analytics.

The accessibility service sees which app is in front. During a session, and only when a locked profile blocks websites or adult sites, it also reads Chrome's address bar. Nothing it reads is stored or logged.

Your data stays in the app's private storage, with Android backup off, so uninstalling deletes it. The PIN is kept only as a salted PBKDF2-HMAC-SHA256 hash. While a PIN is set, FocusCoin blocks screenshots and recent-apps previews.

## Help

[Open an issue](https://github.com/kazimali07/focuscoin/issues). Reports from phones that are not Pixels help most: give the model, the Android version and what worked.

## Acknowledgements

- [Kotlin](https://kotlinlang.org) and [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines): language and background work.
- [Jetpack Compose](https://developer.android.com/compose): the screens.
- [Room](https://developer.android.com/training/data-storage/room): the database.
- [DataStore](https://developer.android.com/topic/libraries/architecture/datastore): settings and the PIN hash.
- AndroidX [Activity](https://developer.android.com/jetpack/androidx/releases/activity), [Lifecycle](https://developer.android.com/jetpack/androidx/releases/lifecycle) and [Navigation](https://developer.android.com/guide/navigation): screen state and moving between screens.
- [JUnit](https://junit.org/junit4/), [Robolectric](https://robolectric.org) and [Roborazzi](https://github.com/takahirom/roborazzi): tests and screen images.

License texts: [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## License

FocusCoin is released under the [MIT License](LICENSE). The bundled adult-site list, `app/adult-list/adult_domains.txt.gz` (unpacked into the app's assets during the build), keeps its own MIT and CC BY 4.0 terms, set out in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
