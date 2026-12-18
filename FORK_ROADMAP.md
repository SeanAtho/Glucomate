# GlucoMate roadmap

GlucoMate is an independent fork of [xDrip+](https://github.com/NightscoutFoundation/xDrip), based on upstream `master` at `b20dbda` (5 Dec 2026) and merged up to 12 Dec. The [README](README.md) covers what it is and how to install it; this page tracks what has changed and what's next.
This app reads a CGM and raises alarms, so every change here gets tested on a second phone or alongside fingersticks before it is relied on.

## How this fork is run

- **Stay mergeable with upstream.** Keep changes small and in their own commits, and mark fork-only code with a `// Fork:` comment. Pull upstream in about once a month, so sensor and firmware fixes keep arriving.
- **Same app ID** (`com.eveningoutpost.dexdrip`). Watch faces, AAPS and other companion apps keep working. Because this build is signed with your own key, the first install needs official xDrip+ uninstalled. **Before that, export your database** (menu > Import / Export features > Export database), then import it after installing.
- **Builds run on GitHub Actions** (`.github/workflows/build-fork-apk.yml`). A signed build from `master` appears as the `fork-latest` pre-release under Releases.
- **Licence:** xDrip+ is GPLv3. Keep the licence, and keep the source public if you share the APK with anyone.

## Done

| Change | Why |
|---|---|
| `FireReceiver` ignores commands unless **Inter-app settings > Accept Tasker commands** is on (default off) | The receiver is exported with no permission. Any app on the phone could silently calibrate xDrip (`CAL 2.0 0`), turn low alerts off indefinitely (`SNOOZE_LOW -1`) or restart it. The local web service's `/tasker/` route reaches the same code. |
| Tasker calibrations also need **Accept Calibrations** | The NSClient and Aidex receivers already check this setting. Tasker skipped the check. |
| Fork build workflow | Produces an installable, signed APK from the fork. |

## Release plan (GlucoMate 1.0)

Decided (Dec 2026): a public release on GitHub, xDrip+'s package ID kept (AndroidAPS, watch faces and companion apps keep working; GlucoMate replaces xDrip+ rather than installing beside it), dose suggestions on, and AndroidAPS and Nightscout must keep working.

1. **Release blockers — done.** Updates come from GlucoMate's GitHub releases (`GlucoMateUpdates`), never xDrip's update server. Feedback and log reports open a GitHub issue instead of going to xDrip's developers. `glucomateVersion` in `gradle.properties` is shown on More › About GlucoMate. The first-run agreement covers GlucoMate and dose suggestions. A `v*` tag matching the version publishes `GlucoMate-<version>.apk` with its `CHANGELOG.md` section.
2. **Wording — done.** The app says GlucoMate where it means itself, in every language. xDrip+ names stay for xDrip+ things (its algorithm, sync and Cloud, Web Service, watch faces, the `Download/xDrip-export` folder). [PRIVACY.md](PRIVACY.md) and the in-app privacy screen say what can leave the phone.
3. **Finish the look.** Restyle treatment editing, backup and restore, and statistics; walk through a fresh install with a G7 as a new user would.
4. **AndroidAPS and Nightscout safety pass.** Settle the open settings without breaking either: NSClient treatments, broadcast calibrations and status, "Broadcast locally" (AAPS needs it; set *Identify receiver* to AAPS), the Broadcast Service API, and the network config for Nightscout (item 3 below). Split signing into its own workflow job and pin actions to commit SHAs. Keep an offline backup of the signing key. A test checklist on the phone with G7, AAPS and Nightscout.
5. **Release.** Tag `v1.0.0-beta.1`, use it for a week, then `v1.0.0`. Point the README at tagged releases. Before announcing it publicly, check whether the dose suggestions need TGA registration.

Also still open: treatments created inside the app (`Treatments.create`) aren't sanity-checked yet, because the first attempt dropped whole treatments and was reverted. Needs a careful second pass.

## Security

Done in the December review: other apps can no longer post notifications as the app, start a meter calibration or pick a Home action (internal-only intents); LibreAlarm data no longer switches the data source away from a non-Libre sensor; future-dated and impossible readings and treatments are rejected; the Tidepool sign-in and reminder receivers aren't exported; compatible-app actions use a per-install token; and pending intents are immutable.

Next:


1. **Local web service trusts every app on the phone.** `XdripWebService.java:276` only asks for the secret from non-loopback addresses, so any app can read glucose and treatments on `127.0.0.1:17580` with no secret. Add an option to require the secret from loopback too. Keep it optional, because watch faces use this route.
2. **Glucose broadcasts go to any app.** "Send without permission" is on by default, and broadcasts go to every app unless *Identify receiver* is set. Set *Identify receiver* to your dosage app's package, and change the fork's default to send with permission.
3. **Network config** (`res/xml/network_security_config.xml`) trusts user-installed CAs and allows cleartext everywhere. Restrict cleartext to the hosts that need it (local/Tailscale Nightscout), and trust user CAs only in debug builds.
4. **Other exported components with no permission.** The manifest has 29 components explicitly exported and more exported implicitly by intent filters. Most are gated by the chosen data source, but they accept data from any sender once enabled. The Broadcast Service API identifies callers by a self-declared key, which another app can copy.
5. **Old Google libraries** (`play-services-*` and `firebase-messaging` 15.0.0, 2018). Update them, or remove them if you don't use Google Drive backup or GCM follower sync.

## GlucoMate (merged)

GlucoMate, the dose suggester, runs inside the app: open it from the Log tab or the classic home screen. It's one app with one icon and one install. Its source is in `app/src/main/java/com/eveningoutpost/dexdrip/glucomate/`.

- **Dose maths unchanged.** `domain/` (IOB curve, the 8-rule safety engine, dose calculator, meal carb tracker, slide-to-confirm) and its 33 unit tests are GlucoMate's, apart from the package name and three safety fixes from the December review: insulin on board ignores impossible doses and never goes negative, implausible treatments are ignored, and a manual reading far from the sensor needs a second tap.
- **Data is xDrip's.** `data/XdripSource.kt` reads the latest reading with the same values xDrip's BgEstimate broadcast carried. Doses and carbs are saved with the same `Treatments.create` call the Broadcast Service API used.
- **IOB counts every treatment xDrip has**, wherever it was logged, using GlucoMate's curve and DIA. As a separate app, GlucoMate only counted doses logged in GlucoMate.
- **IOB and the dose suggestion recalculate every 15 seconds.** Before, they only recalculated when a reading or dose arrived, so a reading could go past the 15-minute stale limit without blocking a dose.
- **Removed (not needed inside xDrip):** the broadcast receiver, the foreground service, the boot receiver, the treatment broadcaster, and the Room/SQLCipher database. Saved foods ("My Foods") moved to `data/FoodStore.kt`, in GlucoMate's encrypted settings store.
- **Build:** the app module now uses Jetpack Compose and Java/Kotlin target 17 (was 1.8).

Still to do:

1. Move saved foods across from the standalone GlucoMate app. Its database is private to it, so this needs an export button there.
2. Review the 50% carb-cut rule with your endo. `tools/dose_model_sim.py` in the GlucoMate repo has the comparison.

## Bluetooth and connectivity

Done (Dec 2026):
- Upstream merged to 12 Dec, including the Home fix that only accepts voice and watch commands
  sent by xDrip itself, and G7's harmless `34000100` packet no longer logged as an error.
- Upstream PR #4810 (not yet merged upstream): when a G7 connection's service discovery comes back
  without the CGM service, reconnect once straight away instead of waiting for the next reading.
- Sensor tab shows phone Bluetooth, the Dexcom collector's own status lines (same as System
  Status), and Nightscout's last upload, backlog and last error when upload is on.

Next:
- **Nightscout stalls after network changes** (upstream #1463, cause unconfirmed): if it happens,
  capture logs, then consider evicting OkHttp's pooled connections on network change.
- **BLE library:** RxAndroidBle 1.12.1 (2020). Newer releases fix GATT error handling and Android 14+ behaviour. Upgrade and test on each sensor type you use.
- **Dexcom collector size:** `Ob1G5CollectionService` (2,630 lines) and `Ob1G5StateMachine` (2,184 lines). Change these only with logs from real sensor sessions.
- **Gather evidence first.** Turn on xDrip's extra logging for a week, then target the reconnect and missed-reading cases that actually happen on your phone, rather than guessing.

## Notifications

`utilitymodels/Notifications.java` (1,113 lines), `AlertPlayer.java` and `NotificationChannels.java`.

Done (Dec 2026):
- **Reading notification** (`modernhome/ReadingNotification.kt`): coloured reading, arrow and
  change, GlucoMate's insulin on board, a warning when readings stop, 3-hour graph when expanded.
  Range colours pass 3:1 on light and dark shades. Falls back to the classic layout on any error,
  since this notification also keeps the collector running. Setting: New-style reading notification.
- **Lock screen:** a public version with only the reading, arrow and time, so a secure lock screen
  shows the reading instead of hiding it. Setting: Show reading on lock screen (on by default).
- **Glucose alerts:** title leads with the reading and arrow, the text says which level was crossed,
  and three snooze buttons (short ones for lows, never over 30 min for urgent lows) go through
  `AlertPlayer.Snooze`. Swiping away still applies the default snooze. Falls back to xDrip's own
  wording and single button on any error.
- **Glucose widget** (`modernhome/GlucoseWidget.kt`): 4 x 2, resizable; reading, arrow, change,
  age, range and the last 3 hours. Widgets now refresh on new readings whichever xDrip widget you use.

Next:
- A per-alert-type channel layout, so Android's Do Not Disturb rules can be set sensibly
- A test-alarm button for each alert, so you know an alert will actually sound

## UI and UX

**New home screen (done, in `modernhome/`).** A Compose screen in GlucoMate's design system with
five labelled tabs on a bottom bar: Today, Log, Sensor, Alerts and More.

- **Today:** large glucose value, trend arrow and change, how old the reading is (struck through
  with "check sensor" once it's over 15 minutes old), insulin on board, last carbs, sensor time
  left, a 3/6/12/24 h chart with the target band and treatments, time in range, the 15-minute
  low re-check timer, and the main actions at the bottom.
- **Log:** GlucoMate's food and dose screens, plus Quick entry for xDrip's keypad.
- **Sensor:** data source and whether readings are arriving, sensor life, and xDrip's own sensor
  actions under xDrip's own rules (taken from its navigation menu, so a G7 never offers Stop).
- **Alerts:** what's on or snoozed until when, a banner while an alert sounds, and the snooze,
  alert-level and alarm screens.
- **More:** search across all settings first, then settings grouped by task. Every link opens the
  existing xDrip settings screen, so no setting moved. Dose calculator settings live here too.

How it fits in: classic `Home` is still the launcher entry and still does all its start-up work,
then hands over (`ModernHomeActivity.handOff`). It stays on the classic screen when the licence
hasn't been accepted, before the first reading (first-run guidance lives there), when an intent
carries a request only Home handles (voice, watch treatments, snooze dialogs, meter
calibration...), and after More > Open the classic xDrip screen. "Always use the classic screen"
turns it off; the classic menu's "New home screen" turns it back on. Collectors, alerts, sync and
Nightscout/AAPS are untouched: the new screen only reads xDrip's state and opens its screens.

Classic screens restyled (Dec 2026), through themes only, so no setting or screen moved: xDrip's
settings take the new home screen's colours, roomier rows, small section labels, rounded green
switches, matching dialogs and the fork icon; every top-level settings entry has a colour-coded
icon (teal sensor, amber alerts, blue display and cloud, purple watch/voice/insulin, grey admin).
Tool screens (data tables, snooze, alert list, history, event log) take the background, header bar
and accent. Statistics' print-colour mode stays white.

Next:
- `Home.java` is 3,900 lines and `Preferences.java` 3,400 lines. Split them before going further.
- **UI library versions:** AppCompat 1.0.0 and Material 1.1.0 (2019) on the classic screens.
- Bring treatment editing, backup/restore and the stats screens into the new style.

## The big decision: `targetSdkVersion 26`

Upstream deliberately targets Android 8. That keeps background collection and alarms reliable under old rules, but it also misses Android's newer security defaults. Raising the target touches Bluetooth permissions, foreground service types, exact alarms, the notification permission and component exports all at once. **Leave it at 26 until the work above is done.** Then raise it on a separate branch, with a test phone.
