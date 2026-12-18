# Privacy

GlucoMate keeps your data on your phone. It has no account and no server of its own, and its developer has no access to your readings, doses, food or settings.

## What leaves your phone

Only what you turn on, and only to where you send it:

- **Uploads you set up**: Nightscout, Tidepool, InfluxDB, MongoDB or Health Connect. If you upload to Health Connect, Google and the other Health Connect apps you allow can read that data, and Google lets you delete it later.
- **Follower sync and xDrip Cloud**, if you turn them on, use the xDrip+ project's sync servers, as in xDrip+.
- **Backups** go where you choose: a file on the phone, or your own Google Drive.
- **Food search** (Open Food Facts) sends the words or barcode you search for, and nothing else.
- **Companion apps** on your phone, such as AndroidAPS, watch faces and widgets, receive readings when you enable broadcasting.

## What GlucoMate sends by itself

- **Update check.** Every few days, GlucoMate asks GitHub's public API (`api.github.com`) for its latest release. The request carries the app's version number and no health data. You can turn automatic update checks off in the settings.

## Problem reports

**More › About GlucoMate › Report a problem** opens a new GitHub issue in your browser, filled in with your phone model, Android version, data source and, for log reports, the app's logs. Nothing is sent until you submit it on GitHub, and **GitHub issues are public**, so remove anything personal first.

## Permissions

GlucoMate asks for Bluetooth and location (needed to find Bluetooth sensors on Android), notifications, and the right to run in the background so readings and alarms keep working. Other permissions, such as contacts for incoming-call features or accessibility for always-on displays, are only requested if you turn those features on.

Questions: [open an issue](https://github.com/SeanAtho/Glucomate/issues).
