# GlucoMate

> An independent fork of [xDrip+](https://github.com/NightscoutFoundation/xDrip) for Android: glucose first, with built-in dose suggestions.

[![Build](https://github.com/SeanAtho/Glucomate/actions/workflows/build-fork-apk.yml/badge.svg)](../../actions/workflows/build-fork-apk.yml)
![Status: pre-release](https://img.shields.io/badge/status-pre--release-orange)
![Licence: GPLv3](https://img.shields.io/badge/licence-GPLv3-blue)

GlucoMate keeps everything xDrip+ does — CGM collection, alarms, Nightscout, watches and companion apps — and puts a modern, reading-first app on top of it, with an insulin dose suggester built in. It's heading towards its first release.

> [!WARNING]
> **GlucoMate is not a medical device.** It is not approved by the TGA, FDA or any other regulator. Dose suggestions are decision support, not instructions: check them against your own judgement and your diabetes team's advice, and confirm unexpected readings with a fingerstick. Don't rely on any phone app as your only low-glucose alarm. Provided under the GPLv3 with **no warranty**; you use it at your own risk.

## How it differs from xDrip+

| Area | In GlucoMate |
|---|---|
| **Home screen** | A glucose-first home with **Today, Log, Sensor, Alerts and More** tabs. Today shows the reading, trend and freshness at a glance, insulin on board, last carbs and sensor life, a touch-to-read chart, and Log food, Calibrate and Snooze always in reach. The classic xDrip+ screen is one tap away. |
| **Dose suggestions** | GlucoMate's carb and correction calculator, built in: insulin on board from every treatment xDrip+ holds, an 8-rule safety engine (stale data, urgent low, maximum IOB and more), slide-to-confirm for larger doses, a meal tray, **My Foods** and Open Food Facts search. |
| **Dexcom G7** | Tuned for direct Bluetooth collection: reconnect fixes from upstream, clear connection status on the Sensor tab, and the full System status one tap away. |
| **Alerts** | Snooze, alert list and alert editor rebuilt in the new style, with xDrip+'s alarm logic unchanged. Snooze buttons on the alarm notification, a cleaner reading notification, the reading on the lock screen, and a home-screen widget. |
| **Settings** | Every settings screen restyled, with icons on the menus that lead somewhere, smooth transitions between menus, and Australian defaults (mmol/L, 3.9–10.0 target). |
| **Safety and security** | A full security review: other apps on the phone can no longer switch your data source away from the G7, start a calibration, or post notifications as the app; Tasker commands are off until you turn them on; and readings and treatments arriving from other apps are sanity-checked before anything uses them. |
| **Motion** | Reading-first animations: transitions between tabs and menus, but nothing that shows glucose waits for an animation. Everything is instant with Android's "Remove animations" on. |

Everything else from xDrip+ is still there: its data sources, Nightscout and Tidepool upload, Wear OS and other watches, AndroidAPS and other companion apps, statistics, and exports.

## Install

**[Download the latest APK](../../releases/download/fork-latest/xdrip-fork.apk)** — built and signed automatically from `master` ([all builds](../../releases)).

Check the signing certificate before installing (SHA-256):

```
d9:60:30:4d:96:09:1d:be:93:5f:7f:f1:d6:dd:fc:51:04:57:88:33:e7:78:03:f7:bd:e4:91:eb:b8:df:b8:f2
```

### Coming from xDrip+

GlucoMate uses the same app ID as xDrip+ (`com.eveningoutpost.dexdrip`), so watch faces, AndroidAPS and other companion apps keep working. The catch: **it can't be installed next to xDrip+**, and switching means uninstalling xDrip+ first, which clears its data and settings.

1. In xDrip+: menu › **Import / Export features** › **Export database**. Note any settings you rely on; xDrip+ can also show them as QR codes (*Show Settings QR codes* in its settings) for GlucoMate to scan.
2. Uninstall xDrip+, then install GlucoMate.
3. In GlucoMate: menu › **Import / Export features** › **Restore Database**, and set your data source again.
4. **Dexcom G7 users:** scan xDrip's one-time G7 setup code under *Settings › Auto configure*. It's in step 4 of the [xDrip G7 guide](https://navid200.github.io/xDrip/docs/Dexcom/G7.html). Without it the sensor shows "Missing QR code" and won't connect. Then enter your sensor's 4-digit pairing code as usual.

Updates install over the top and keep your data, settings and pairing.

## Building

Builds run on GitHub Actions ([`build-fork-apk.yml`](.github/workflows/build-fork-apk.yml)): every push builds and runs the unit tests, and a push to `master` signs the APK and publishes it as the `fork-latest` pre-release.

To build locally you need JDK 17 and the Android SDK:

```
./gradlew assembleProdRelease testProdReleaseUnitTest
```

## Relationship to xDrip+

GlucoMate is based on [NightscoutFoundation/xDrip](https://github.com/NightscoutFoundation/xDrip) and pulls in upstream changes regularly, so sensor and firmware fixes keep arriving. Changes made here are marked with `// Fork:` in the code. The [roadmap](FORK_ROADMAP.md) lists what has changed and what's next.

GlucoMate is **not affiliated with or endorsed by** the xDrip+ project, the Nightscout Foundation or Dexcom. Please report GlucoMate problems [here](../../issues) (or from the app: **More › About GlucoMate › Report a problem**), not to xDrip+.

## Privacy

Your data stays on your phone unless you send it somewhere, and GlucoMate has no server of its own. [PRIVACY.md](PRIVACY.md) lists everything that can leave your phone, including the update check.

## Licence and credits

GlucoMate is free software under the [GNU General Public License v3](LICENSE), like xDrip+. If you share a build, share its source too.

None of this would exist without xDrip+ — created by jamorham and built by the xDrip+ and Nightscout communities — and everyone who tests and improves it. Dexcom and G7 are trademarks of Dexcom, Inc.
