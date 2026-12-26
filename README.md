# Work Profile Toggle

Turn your Android work profile off after work and back on in the morning, automatically.

| Active | Paused | Dark | First launch |
| --- | --- | --- | --- |
| ![Work profile active](docs/screenshots/active.png) | ![Work profile paused](docs/screenshots/paused.png) | ![Dark theme](docs/screenshots/dark.png) | ![Permission setup](docs/screenshots/setup.png) |

Some phones can schedule the work profile in Digital Wellbeing or in the manufacturer's settings. This app is for phones that cannot.

## What you get

- **One button** to pause or resume your work profile.
- **Work hours:** choose when work starts, when it ends, and on which days. Inside them the profile is on, outside them it is paused.
- **A warning before a scheduled pause,** 10 minutes ahead by default: postpone it by 30 minutes, or choose **Not today**.
- **A Quick Settings tile** to pause or resume without opening the app.
- **Shortcuts** for your launcher and for automation such as [Samsung Modes and Routines](docs/setup.md#shortcuts) or MacroDroid.
- **Your language:** English, Arabic, Bengali, Chinese (Simplified), French, German, Hindi, Indonesian, Italian, Japanese, Korean, Portuguese (Brazil), Russian, Spanish, Turkish and Vietnamese.
- **No network access, ads or analytics.**

## Before you start

You need:

- Android 9 or newer;
- a work profile on the phone ([how to get one](docs/setup.md#no-work-profile-yet));
- a way to give the app one permission, once (it lets the app pause and resume the profile, and nothing else; [why it is needed](docs/setup.md#2-give-the-permission)):
  - on the phone itself with [Shizuku](https://shizuku.rikka.app/) 11 or newer (no root; without a computer on Android 11 or newer), or
  - from a computer with [ADB](https://developer.android.com/tools/adb).

## Get started

1. Install the app in one of two ways:

   - **With [Obtainium](https://github.com/ImranR98/Obtainium)** (recommended, it tells you when a new version is out): tap the button below on your phone, or add `https://github.com/Vyachean/work-profile-toggle` in Obtainium.

     [<img src="docs/images/badge-obtainium.png" alt="Get it on Obtainium" width="161">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.vyachean.workprofiletoggle%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FVyachean%2Fwork-profile-toggle%22%2C%22author%22%3A%22Vyachean%22%2C%22name%22%3A%22Work%20Profile%20Toggle%22%7D)

   - **By hand:** download the latest `work-profile-toggle-vX.Y.Z.apk` from [Releases](https://github.com/Vyachean/work-profile-toggle/releases) and open it.

2. Open the app. If you have several work profiles, choose one.
3. Give the app the permission, in one of two ways.

   **On the phone, with Shizuku:**

   1. Open Work Profile Toggle. It shows three steps and ticks the ones already done: **Install Shizuku**, **Start Shizuku**, **Allow access**.
   2. Do the open step with its button. Shizuku can start through wireless debugging on Android 11 or newer. On the last step tap **Grant with Shizuku**.
   3. Allow access in the Shizuku prompt.

   Shizuku has to be started again after a phone restart, but the permission you granted stays.

   **From a computer:** turn on [USB debugging](https://developer.android.com/studio/debug/dev-options), connect the phone and run:

   ```sh
   adb shell pm grant io.github.vyachean.workprofiletoggle android.permission.MODIFY_QUIET_MODE
   ```

4. The setup card goes away when you come back to the app. If it stays, open **Or from a computer** and tap **Check again**. Pause and Resume now work.
5. Under **Work hours**, set **Start**, **End** and the days, then turn the switch on. The profile follows the hours at once.
6. If the app shows **Allow alarms**, tap it and allow access, so the schedule runs on time.
7. To get the warning before a pause, allow notifications.

Something not working? See the [setup guide and troubleshooting](docs/setup.md).

## Good to know

- This is an early version. It has had little testing across phone models, so check that the schedule works on yours during the first days.
- Android may ask you to unlock the work profile when you resume it. On Android 11 and newer a scheduled resume does not prompt you; the app tells you if unlocking was needed.
- The app does not create, remove or manage work profiles or the apps inside them.

## Verify the download

Release APKs are signed with one key. If you check apps with a tool such as [AppVerifier](https://github.com/soupslurpr/AppVerifier), compare with:

```text
io.github.vyachean.workprofiletoggle
75:9A:CC:E0:AA:D9:E9:F3:73:91:2D:A4:B6:2B:5F:4A:46:07:2F:0E:3B:92:A7:77:E6:6C:D8:CC:5B:61:37:89
```

## Translations

The translations have not been checked by native speakers. If something reads wrong in your language, [open an issue](https://github.com/Vyachean/work-profile-toggle/issues/new/choose) or edit `app/src/main/res/values-<language>/strings.xml` in a pull request.

## Help and feedback

[Report a problem or suggest an improvement](https://github.com/vyachean/work-profile-toggle/issues/new/choose). For a schedule problem, attach the text from **Copy schedule diagnostics**. It leaves out profile names and identifiers.

## For developers

[Project documentation](docs/README.md) covers the product model, platform limits, schedule runtime, testing and releases. [AGENTS.md](AGENTS.md) holds the working rules.
