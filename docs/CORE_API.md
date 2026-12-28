# FocusCoin core API (for the UI work), v1.3 adult sites and app PIN (on top of v1.2 profiles)

Get the container anywhere with `context.appContainer` (extension in `FocusCoinApp.kt`). Packages are `com.focuscoin.app.*`. Profile order is always by `id`; the first profile is the one with the lowest id (normally 1, "Focus"). Every guard below is enforced in the repository, so the UI only disables controls and explains why; a refused call changes nothing and returns the result named.

## AppContainer
- `clock: Clock` (`now()`, `zone()`), `scope: CoroutineScope` (process lifetime), `database` (Room version 4; `migration1To2`, `migration2To3`, `migration3To4` and `seedCallback` registered; never a destructive fallback).
- `adultSiteList: AdultSiteList` (SPEC 14.2) and `adultDomainCount: Int` (size of the shipped list, from `R.integer.adult_domain_count`, for the Websites caption). The container calls `adultSiteList.ensureLoaded()` at process start when any profile has `blockAdult` on and whenever `profileRepository.profiles` shows one on.
- Repositories: `profileRepository`, `sessionRepository`, `coinRepository`, `blockedAppRepository`, `blockedSiteRepository`, `prefs`.
- `activeBlocks: StateFlow<List<ActiveBlock>>`: one entry per LOCKED profile, in profile order. Loaded at process start and updated synchronously by every repository call, so it is current as soon as a call returns. Empty means no profile is locked. This is the one source for "any locked", the blocker and the notification.
- `suspend loadAll()`: re-reads profiles, open sessions and both block lists from Room (process start and debug reset only).
- `installedApps`, `appIcons`, `coinWriter`, `nfcRouter`, `tapHandler`, `sessionNotification.refresh()`.
- `serviceEnabled: StateFlow<Boolean>`, `blockingOn: StateFlow<Boolean>`, `refreshServiceStatus()` (call in onResume).

## Domain types (`domain/`)
- `Profiles`: `FIRST_NAME = "Focus"`, `FIRST_ID = 1L`, `MAX_NAME_LENGTH = 20`, `cleanName(name): String?` (trimmed, 1–20 chars, else null), `sameName(a, b)` (ignores case and surrounding spaces).
- `EndReason { COIN, EMERGENCY }`; `SetupProblem { NOTHING_TO_BLOCK, SERVICE_OFF }` (`NO_APPS` is gone).
- `WriteResult { OK, SESSION_ACTIVE, DUPLICATE, INVALID_NAME, NOT_FOUND, ONLY_PROFILE, INVALID_PROFILE_NAME, DUPLICATE_PROFILE_NAME }`.
- `TapOutcome`:
  - `Locked(profileName, appCount, siteCount, adult = false)` (`adult`: the profile blocks adult sites, SPEC 14.4); `Unlocked(profileName, durationMs)`; `UnknownCoin(whileLocked)` (`whileLocked` = any profile locked); `NeedsSetup(problem, profileId, profileName)`; `Ignored`.
  - Display-only intents (`TapActivity.displayIntent`) carry every field.
- `ActiveBlock(profileId, profileName, apps: Set<String>, domains: Set<String>, allowEmergency, startedAt, adult: Boolean = false)`; `adult` is the profile's `blockAdult` (SPEC 14.3).
- `AdultSiteMatcher` (SPEC 14.2): `AdultSiteMatcher.from(Sequence<String>)` / `from(Iterable<String>)`, `size`, `match(host): String?` (host, then each parent with two or more labels, longest first; a single label never matches). Holds a sorted `LongArray` of 64-bit FNV-1a hashes only.
- `EmergencyStatus(used, left, resetDate)` + `available` (whole phone, 3 per month); `DayTotal(date, focusMs)`.
- Entities (`data/Entities.kt`):
  - `Profile(id, name, allowEmergency = true, createdAt, blockAdult = false)`. `blockAdult` is the "Block adult sites" switch; column `INTEGER NOT NULL DEFAULT 0`. `Migration(3, 4)` adds it and sets it to 1 on every existing profile; fresh installs and new profiles start with it off.
  - `Coin(id, uidHex, name, createdAt, lastUsedAt?, launchRecordWritten, profileId)`.
  - `BlockedApp(profileId, packageName, addedAt)`, primary key (`profileId`, `packageName`).
  - `BlockedSite(profileId, domain, addedAt)`, primary key (`profileId`, `domain`).
  - `Session(id, startedAt, endedAt?, endReason?, startCoinId?, endCoinId?, blockedAttempts, profileId, profileName)`. `profileName` is copied at start and rewritten on rename, so History can show it after the profile is deleted.
- `AddSiteResult`: `Added(domain)`, `Invalid`, `Duplicate(domain)`, `NoProfile`. `AddCoinResult(result, coin?)` (`coin` is the saved coin on OK, the existing coin on DUPLICATE).

## ProfileRepository (R6, R14, R15)
- `profiles: StateFlow<List<Profile>>`: all profiles by id, never empty.
- `firstProfile: Flow<Profile>`: the first profile, re-emitted when it changes.
- `find(id): Profile?`, `first(): Profile?`, `isMultiProfile: Boolean` (two or more profiles).
- `suspend checkName(name, exceptId: Long? = null): WriteResult`: validates a name for the add-coin "New profile" field or the rename dialog before saving. Returns OK, INVALID_PROFILE_NAME ("Enter a profile name") or DUPLICATE_PROFILE_NAME ("You already have a profile called {name}").
- `suspend rename(id, name): WriteResult`: allowed while LOCKED; also rewrites the name on that profile's sessions in the same transaction. Can return NOT_FOUND, INVALID_PROFILE_NAME or DUPLICATE_PROFILE_NAME.
- `suspend setAllowEmergency(id, allow): WriteResult`: turning the switch on while that profile is LOCKED gives SESSION_ACTIVE; turning it off is always allowed. NOT_FOUND for a missing profile.
- `suspend setBlockAdult(id, on): WriteResult` (SPEC 14.1): turning it off while that profile is LOCKED gives SESSION_ACTIVE; turning it on is always allowed. NOT_FOUND for a missing profile. Fires the change, so `activeBlocks` (`adult`) is current on return. `anyBlockAdult: Boolean`.
- `suspend delete(id): WriteResult`: removes the profile, its coins, blocked apps and blocked sites in one transaction; finished sessions stay. Returns ONLY_PROFILE for the only profile, SESSION_ACTIVE while it is LOCKED, NOT_FOUND for a missing one. After an OK, navigate to the Apps tab on `first()`.
- There is no `create`: a profile is created only with its first coin, by `CoinRepository.addToNewProfile`.

## SessionRepository (R1, R8)
- `activeSessions: StateFlow<List<Session>>`: open sessions, one per LOCKED profile, in profile order. `activeSession` is gone.
- `anyLocked: Boolean`, `activeFor(profileId): Session?`, `isLocked(profileId)`.
- `lockedFlow(profileId): Flow<Boolean>`: emits whenever that profile's lock state changes.
- `sessions: Flow<List<Session>>`: every session of every profile, newest first. Stats and the chart sum all of them.
- `emergencyStatus: Flow<EmergencyStatus>`: the allowance for the whole phone.
- `suspend start(profileId, startCoinId): Session?` and `suspend end(profileId, reason, endCoinId): Session?` (TapHandler and tests use these; the UI does not).
- `suspend emergencyUnlock(profileId): Boolean`: ends exactly that profile's session as EMERGENCY and uses one allowance. Refused (false) unless the profile is LOCKED, has `allowEmergency = true` and allowance is left.
- `suspend recordBlockedAttempt(profileIds)`: called by the blocker service only.

## CoinRepository (R6, R15)
- `coins: Flow<List<Coin>>`: coins of every profile, oldest first. Group them by `profileId` for the Coins tab.
- `suspend add(uidHex, name, launchRecordWritten, profileId): AddCoinResult`: adds a coin to an existing profile.
  - SESSION_ACTIVE while *that* profile is LOCKED; another profile's lock does not matter.
  - NOT_FOUND for a bad UID or a missing profile, INVALID_NAME, or DUPLICATE (UID already registered).
- `suspend addToNewProfile(uidHex, name, launchRecordWritten, profileName): AddCoinResult`: the add-coin "New profile" option. Creates the profile (`allowEmergency = true`, no apps, no websites) and the coin in one transaction.
  - The new profile's id is `result.coin!!.profileId`.
  - Can return NOT_FOUND (bad UID), INVALID_NAME (coin), INVALID_PROFILE_NAME, DUPLICATE_PROFILE_NAME or DUPLICATE; none of these creates anything.
  - Allowed while other profiles are LOCKED.
- `suspend rename(id, name)`: always allowed. `suspend delete(id)`: SESSION_ACTIVE while the coin's profile is LOCKED, NOT_FOUND.
- `findByUid`, `CoinRepository.cleanName(name)`, `MAX_NAME_LENGTH = 24`.

## BlockedAppRepository (R6) and BlockedSiteRepository (R14)
- Apps:
  - `packagesByProfile: StateFlow<Map<Long, Set<String>>>`, `packagesOf(profileId)`, `packagesFlow(profileId): Flow<Set<String>>`.
  - `blockedPackages: StateFlow<Set<String>>`: the union over all profiles (the Home blocked-apps row). `apps: Flow<List<BlockedApp>>`: all rows.
  - `suspend add(profileId, pkg)`: allowed while LOCKED. Returns DUPLICATE or NOT_FOUND (missing profile).
  - `suspend remove(profileId, pkg)`: SESSION_ACTIVE while that profile is LOCKED, NOT_FOUND.
- Sites:
  - `domainsByProfile`, `domainsOf(profileId)`, `domainsFlow(profileId)`, `blockedDomains` (union), `sites` (all rows, alphabetical).
  - `suspend add(profileId, input): AddSiteResult`: normalizes what the user typed. Allowed while LOCKED; `NoProfile` for a missing profile.
  - `suspend remove(profileId, domain)`: SESSION_ACTIVE while that profile is LOCKED, NOT_FOUND.
- A fresh install gives profile 1 the four default sites; a profile created later starts empty.

## AdultSiteList (`data/`, SPEC 14.2)
- `AdultSiteList(context, scope)` (or `(scope, open: (String) -> InputStream?, io)` for tests). `matcher: StateFlow<AdultSiteMatcher?>`: null until loaded. `ensureLoaded()`: starts one read off the main thread (idempotent). Reads `ASSET` = `adult_domains.txt` and, when present, `DEBUG_ASSET` = `adult_domains_debug.txt` (debug builds only: `focuscoin-adult-test.example`). Nothing read is logged.

## TapHandler (R2–R5 per profile)
- `suspend handle(uidHex): TapOutcome`: resolves the coin, then its profile, and changes only that profile.
  - R2 (SPEC 14.1): a profile locks with at least one app, one website, or `blockAdult` on; otherwise NOTHING_TO_BLOCK.
  - The debounce is 3000 ms per profile, so another profile's coin inside the window is accepted.
  - An unknown tag is still `Ignored` inside any profile's window, as in v1.1.
  - The UI never calls this; it comes through `nfcRouter`.

## Formatters (SPEC 13.4) with words from strings.xml
- `ui/common/ProfileText(context)`:
  - `blockList(apps, sites)` gives "4 apps", "4 apps, 2 websites" or "1 website".
  - `blockCount(apps, sites)` gives "… blocked".
  - `profileNames(names)` gives "Focus", "Focus and Night" or "Focus, Night and Work".
  - SPEC 14.3: `blockList(apps, sites, adult = false)` and `blockCount(apps, sites, adult = false)`; with `adult` the text ends ", adult sites" ("4 apps, 2 websites, adult sites"), and is "Adult sites" with no apps and no websites ("Adult sites blocked").
  - Never call `blockList` or `blockCount` with both counts zero and `adult` false; the result is then "".
- The pure versions are `Formatters.blockList/blockCount(apps, sites, [adult,] words)` and `Formatters.profileNames(names, words)`; `ProfileText.words` supplies the words. `ListWords` gained `withAdult` ("%1$s, adult sites") and `adultOnly` ("Adult sites").
- Other helpers are unchanged: `Formatters.duration/timer/shortDate/clockTime`, `StatsCalculator`, `Websites`, `rememberNowMillis`.

## EmergencyPolicy
- `status(sessions, now, zone)`, `MONTHLY_ALLOWANCE = 3`, `COUNTDOWN_SECONDS = 60`.
- `canUnlock(locked, allowEmergency, status)`: the same check the repository makes.
- `offered(candidates: List<ActiveBlock>)`: true when at least one candidate allows emergency unlock. The block screen shows "Emergency unlock" exactly then (SPEC 13.5).
- `firstUnlockable(candidates: List<Long>, active: List<ActiveBlock>): Long?`: the first candidate id, in the given order, that is LOCKED and allows emergency unlock.

## Emergency entry point (takes a list of candidates)
- The emergency screen is opened with **candidate profile ids in profile order** (SPEC 13.5):
  - From the block screen: all blocking profiles (`Cover.emergencyCandidates`).
  - From a ProfileCard: that profile.
  - Single-profile: the only profile.
- Activity hand-off: `MainActivity.routeIntent(ctx, Routes.EMERGENCY, profileIds = listOf(...))`. The ids travel as the long-array extra `MainActivity.EXTRA_PROFILE_IDS` and arrive as `RouteRequest.profileIds`.
- Navigation route:
  - `Routes.emergency(candidates)` builds `"emergency?candidates=1,2"`. The destination is registered as `Routes.EMERGENCY_PATTERN` with the optional string argument `Routes.ARG_CANDIDATES`; plain `"emergency"` still matches.
  - `Routes.parseCandidates(savedState[ARG_CANDIDATES])` gives the list back.
  - `EmergencyRoute` passes it to `EmergencyViewModel(app, container, candidates)`.
- The chooser (UI layer, SPEC 13.5): `EmergencyViewModel(app, container, candidates, saved)`.
  - Live candidates are the given ids (or every LOCKED profile when none were given) that are still LOCKED; the selection is kept in the saved state.
  - The preselection is the first live candidate that allows emergency unlock; a switched-off candidate cannot be selected.
  - It closes once no candidate that is LOCKED and allows emergency unlock is left; a coin that ends the profile being waited for resets the wait to the choice.
  - The confirm press calls `sessionRepository.emergencyUnlock(profileId)` for the profile the wait was for.

## Blocker (pure parts, JVM-tested)
- `BlockDecider.coverTarget(active: List<ActiveBlock>, ownPackage, windows, adultMatcher: AdultSiteMatcher? = null): Cover?`:
  - The window walk is as in 12.5, over the union of the active apps and domains.
  - SPEC 14.3: for a window host the `Site` domain is the website-list match when there is one, otherwise `adultMatcher.match(host)` when some active block has `adult`. `Cover.profiles` are the blocks whose own domains match plus those with `adult` when the matcher matched. A null matcher matches no adult site.
  - `Cover(target: CoverTarget, profiles: List<ActiveBlock>)`: `profiles` are the blocking profiles in profile order, never empty.
- Values on `Cover` for the 13.5 block screen:
  - `profileIds` and `profileNames`.
  - `startedAt`: the earliest start, which the timer runs from.
  - `emergencyOffered` (at least one allows) and `emergencyCandidates` (all blocking profile ids).
- `CoverTarget.App(packageName)` / `CoverTarget.Site(domain, browserPackage)`, each with `key` for attempt counting (5 s grace).
- `BlockOverlay`:
  - Holds the current `Cover` (`shownCover`, `shownTarget`).
  - Calls `onEmergencyUnlock(cover.emergencyCandidates)`.
  - Draws `BlockScreen(BlockUiState(name, icon, elapsedMs = now - cover.startedAt, kind, blockingProfiles = cover.profileNames, multiProfile, emergencyOffered = cover.emergencyOffered), …)`; `multiProfile` follows `profileRepository.profiles`.
- `AppWindow`, `SupportedBrowsers`, `AddressBar`, `BrowserHostTracker` are unchanged.
- The service reads the address bar while some LOCKED profile has a website or `adult`, passes `adultSiteList.matcher.value` to the decider, and re-evaluates when `activeBlocks` or the matcher changes.

## Notification (R10)
- `SessionNotification` shows "Tap a coin to unlock" with one profile. With two or more profiles it shows "{profileNames of locked} locked. Tap a coin to unlock." (string `notification_text_multi`).
- The chronometer counts from the earliest `startedAt`.
- The container re-posts it whenever the locked set, their names or the profile count changes.

## Navigation and activities
- `Routes`: home, apps, coins, history, settings, add_coin, emergency, onboarding, websites.
  - `Routes.PROFILE = "profile"` is in `Routes.ALL`; its destination is `Routes.PROFILE_PATTERN` (`profile/{profileId}`), built with `Routes.profile(id)`.
  - The Websites destination is `Routes.WEBSITES_PATTERN` (`websites/{profileId}`), built with `Routes.websites(id)`. Both take the long argument `Routes.ARG_PROFILE_ID`.
  - `Routes.NEED_PROFILE = {profile}`, `Routes.TAKE_PROFILE = {apps, websites}`.
- `RouteRequest(route, id, profileIds: List<Long>)`. `FocusCoinRoot` applies `profileIds` to:
  - `apps` (selects that profile), `websites` (`websites/{profileId}`), `profile` (`profile/{profileId}`) and `emergency` (candidates).
  - An unknown id is ignored; without an id `apps` keeps its selection and `websites` acts on `profileRepository.first()`; `profile` needs an id.
- The Apps tab's selected profile lives in `AppsViewModel`'s saved state; other screens ask for a selection through `AppsRoute(requestedProfileId, …)` (Home cards and alert, tap result "Choose apps", after a profile delete, after a coin is saved into a new profile).
- Onboarding uses the first profile (`AddCoinViewModel(…, inOnboarding = true)` hides the profile group and saves there).
- Pure visuals: `TapScreen(TapUiState(outcome, multiProfile), TapCallbacks)` and `BlockScreen(BlockUiState, BlockCallbacks)`.
- UI helper in the UI layer: `ui/common/rememberProfileText()` (a remembered `ProfileText` for composables). No core accessor was added.

## Debug hooks (debug build only, SPEC 13.6)
- `seed` puts all data in "Focus" with `blockAdult = false`; `seed2`'s "Night" has `blockAdult = true`; `reset` leaves "Focus" with it off (SPEC 14.8).
- `seed2` is `seed` plus "Night": `allowEmergency = false`, coin "Night coin" `04AABBCCDDEEFF`, sites `example.com` and `example.org`, no apps.
- `reset` leaves one empty "Focus" with the four default sites.
- `route` takes `--el profileId <id>`:
  - Required for `profile`, optional for `apps` and `websites`, refused for other routes.
  - An unknown id is refused.
  - It is forwarded as `EXTRA_PROFILE_IDS`.

## Unchanged
- NFC and the add-coin scanner (`nfcRouter.registerScanner`, `coinWriter.write`), `NfcStatus`, `ServiceStatus`, `Prefs`, `InstalledApps`, `AppIcons`.
- Screenshots: `robo/Shots`. Regenerate with `.\gradlew.bat testDebugUnitTest --tests "*ScreenshotTest"`.

## App PIN (v1.3, SPEC 14.5–14.8)
- `AppContainer.pinStore: PinStore` (`data/`): the app's DataStore holds only `pin_hash`, `pin_salt` (16 random bytes), `pin_iterations`, `pin_wrong_count`, `pin_wait_until`. PBKDF2-HMAC-SHA256, 256-bit, `PinStore.APP_ITERATIONS = 100_000` (constructor parameter; tests use fewer). The PIN is never stored or logged.
  - `isSet: StateFlow<Boolean>` (loaded eagerly; updated before `set`/`replace`/`clear` return), `waitUntil: StateFlow<Long>`, `waitingUntil(): Long?`, `suspend wrongCount()`.
  - `suspend set(pin): Boolean` (refused when a PIN is set or `pin` is not 4 digits), `replace(newPin): Boolean` and `clear()` for callers that just verified the PIN or accepted a coin; both clear the count and wait.
  - `suspend verify(pin): PinStore.Result` = `Ok`, `Wrong` or `Wait(untilMillis)`. During a wait nothing is checked or counted. Wrong entries 1–4 give `Wrong`; the 5th and every later one in a row give `Wait(now + 30 s)` (`FREE_ATTEMPTS = 4`, `WAIT_MS`). `Ok` clears the count. A wait more than 30 s ahead (clock set back) is ignored.
- `AppContainer.appLock: AppLock` (`com.focuscoin.app`): `locked: StateFlow<Boolean>` (true at process start exactly when a PIN is set), `unlock()`, `relock()` (no-op without a PIN). `start()` wires `relock()` to `ProcessLifecycleOwner` `ON_STOP`. Removing the PIN unlocks; setting one does not lock.
- `AppContainer.secureDisabled` / `setSecureDisabled(b)`: the debug `secure` hook. `MainActivity` keeps `FLAG_SECURE` on exactly while `pinStore.isSet && !secureDisabled`, from `onCreate` and live.
- Navigation: while `appLock.locked`, `FocusCoinRoot` does not compose the `NavHost`; it shows `ui/pin/PinGate` (PIN screen and the coin reset). Route requests made while locked wait and are applied once after unlock. `MainActivity` turns an `emergency` request made while locked into an `EmergencyPass(candidates, key)`, shown by `EmergencyRoute(onClose, pass)` outside the graph; closing it (or Back) shows the PIN screen. Relocking while the graph is on Emergency unlock moves that screen to a pass.
- Screens: `ui/pin/PinScreen(PinUiState, PinCallbacks)` (titles `PinTitle.ENTER/CURRENT/CHOOSE/CONFIRM`, `digits`, `wrong`, `mismatch`, `waitSeconds`, `showForgot`, `showClose`), `ResetPinScreen(ResetUiState(nfc, unregistered), ResetCallbacks)`. `PinFlowViewModel(app, container, gate)` drives both: the gate instance (`PinPurpose.UNLOCK`) restarts each time the app locks; Settings starts `SET`, `CHANGE` or `TURN_OFF`. While the reset screen is resumed it holds `nfcRouter.registerScanner`, so a coin there never reaches `TapHandler`.
- `MainScaffold(…, snackbarHostState)` and `SettingsRoute(onBack, onMessage)`: snackbars "PIN set", "PIN changed", "PIN turned off". `SettingsUiState.pinSet`; `SettingsCallbacks.onSetPin/onChangePin/onTurnOffPin` (default no-op).
- `fcViewModel(key) { … }`: a keyed variant of `fcViewModel`.
- Debug: `reset` (and so `seed`, which starts with it) clears the PIN; `secure --ez on false|true`; `route settings` works as before.
- Tests that set a PIN must clear it in `@After`: the DataStore outlives a Robolectric test.

## Screens state added in v1.3 (adult sites)
- `WebsitesUiState.blockAdult`, `.adultCount`, `.adultSwitchEnabled` (false when LOCKED and on); `WebsitesCallbacks.onBlockAdultChange` (default no-op); `WebsitesViewModel.setBlockAdult(on)`.
- `AppsUiState.blockAdult` (selected profile). `ProfileCardState.adult`; `listEmpty` is false when `adult`.
- `TapOutcomeExtras` carries `adult` for display-only tap intents.
