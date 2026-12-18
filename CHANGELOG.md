# Changelog

GlucoMate's releases. Each version's section becomes its GitHub release notes. GlucoMate is based on [xDrip+](https://github.com/NightscoutFoundation/xDrip); sensor and collector changes from upstream are listed when they're merged.

## [1.0.0-beta.1]

The first GlucoMate beta: everything xDrip+ does, with a new app on top.

**New**
- A glucose-first home screen with Today, Log, Sensor, Alerts and More tabs. Log food, Calibrate and Snooze stay in reach on Today, and the classic xDrip+ screen is one tap away.
- Dose suggestions built in: carb and correction doses, insulin on board from every treatment, an 8-rule safety check, slide-to-confirm for larger doses, My Foods and Open Food Facts search.
- A cleaner reading notification, snooze buttons on alarms, the reading on the lock screen, and a glucose widget.
- Rebuilt alert screens, restyled settings with icons, and transitions between tabs and menus that never hold up a reading.
- Australian defaults on a fresh install: mmol/L with a 3.9–10.0 target.
- GlucoMate checks its own GitHub releases for updates, and **More › About GlucoMate › Report a problem** opens a GitHub issue with your phone and app details.

**Dexcom G7**
- Reconnects straight away when a connection comes back incomplete (upstream PR #4810), and the Sensor tab shows the collector's own status.

**Safety and security**
- Other apps on the phone can no longer post notifications as the app, start a calibration, or switch the data source away from your sensor. Tasker commands are off until you turn them on.
- Readings and treatments from other apps are sanity-checked: future-dated, impossible and implausible values are ignored.
- Insulin on board ignores impossible doses and never goes negative, and a manual reading far from the sensor needs a second tap before it's used for a dose.

**Known limits**
- GlucoMate uses xDrip+'s package ID, so it replaces xDrip+ rather than installing beside it. Follow the README's switching steps.
- Some less-used screens (treatment editing, backup and restore, statistics) still have the classic look.
