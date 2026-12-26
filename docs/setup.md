# Setup guide

How to install Work Profile Toggle, give it the permission it needs, set up a schedule and fix common problems.

You need Android 9 or newer and a work profile on the phone.

## No work profile yet?

The app controls a work profile but does not create one. Android normally allows one work profile per user.

- **For work:** your IT department sets it up, usually when you add your work account.
- **For personal use:** one of these free apps can create it: [Haven](https://github.com/Kenneth-Cho-InfoSec/Haven/releases/latest) (from GitHub), [Island](https://play.google.com/store/apps/details?id=com.oasisfeng.island) (Google Play) or [Shelter](https://f-droid.org/packages/net.typeblog.shelter/) (F-Droid).

## 1. Install

**With Obtainium (recommended).** [Obtainium](https://github.com/ImranR98/Obtainium) installs the app from GitHub and tells you when a new version is out. Add `https://github.com/Vyachean/work-profile-toggle` in Obtainium.

**By hand.** Download `work-profile-toggle-vX.Y.Z.apk` from [Releases](https://github.com/Vyachean/work-profile-toggle/releases) and open it on the phone. Android may ask you to allow installs from your browser or file manager. From a computer you can use `adb install -r work-profile-toggle-vX.Y.Z.apk`.

## 2. Give the permission

To pause and resume a work profile the app needs one permission, `MODIFY_QUIET_MODE`. You give it once.

- **Why there is no Allow button.** Android gives this permission to system apps, not to apps you install. The exception is a grant through ADB, the developer connection to a computer.
- **What it allows.** Pausing and resuming your work profile. It gives no access to your apps, files or messages.
- **What Shizuku is for.** [Shizuku](https://shizuku.rikka.app/) is a free separate app that can run commands as a computer connected over ADB can, so you need no computer. Work Profile Toggle uses it for one command, which grants this permission. After that you can stop or uninstall Shizuku: the permission stays.

Choose one way.

### On the phone, with Shizuku

[Shizuku](https://shizuku.rikka.app/) 11 or newer lets an app do this without root.

1. Install and start Shizuku. On Android 11 or newer it can start through wireless debugging, without a computer.
2. Open Work Profile Toggle. It shows three steps and ticks the ones already done: **Install Shizuku**, **Start Shizuku**, **Allow access**.
3. Do the open step with its button. On the last one tap **Grant with Shizuku**.
4. Allow access in the Shizuku prompt.

Shizuku has to be started again after a phone restart. The permission you granted stays.

### From a computer

1. Install [ADB](https://developer.android.com/tools/adb) on the computer.
2. Turn on [USB debugging](https://developer.android.com/studio/debug/dev-options) on the phone and connect it.
3. Run the command. The app shows it too, with a **Copy command** button, under **Or from a computer**. That section is already open on Android 10 and older.

   ```sh
   adb shell pm grant io.github.vyachean.workprofiletoggle android.permission.MODIFY_QUIET_MODE
   ```

4. Return to the app and tap **Check again**.

## 3. Choose the work profile

If the phone has one work profile, the app may select it for you. If it has several, tap **Choose profile**, or **Change profile** to switch later. You can now pause and resume it with the button on the main screen.

## 4. Set your work hours

The card starts with 9:00 to 18:00, Monday to Friday. If that suits you, go straight to the switch.

1. On the **Work hours** card, tap **Start** and set when work starts.
2. Tap **End** and set when work ends.
3. Tap the day letters to switch days on or off.
4. Turn on the switch on the **Work hours** card.
5. If the card shows **Allow alarms**, tap it and allow access. Without it the schedule does not run.

The work profile is on inside these hours and paused outside them, from the moment you turn the switch on. Changing the hours applies at once too.

If work ends after midnight, pick the day on which it starts: 22:00 to 06:00 on Monday means Monday evening to Tuesday morning. Start and end cannot be the same.

You can still pause or resume by hand. The profile then stays that way until the schedule next changes it, and the top card says until when. A profile you resume on a day off stays on until work ends on the next working day.

## Warning before a pause

Before a scheduled pause, a notification offers:

- **Postpone 30 min:** pause later. You can postpone again at the next warning.
- **Not today:** keep the profile on until 04:00 the next day, unless a scheduled resume comes first. For a pause planned between midnight and 04:00, it holds until 04:00 the same morning, and always for at least 30 minutes.

The warning comes 10 minutes ahead. To change that or turn it off, tap **Warn before the end** on the **Work hours** card and choose 5, 10, 15 or 30 minutes, or **Don’t warn**.

Your saved hours do not change. On Android 13 and newer, allow notifications when the app asks, or tap **Allow notifications** on the **Work hours** card. Without them the profile pauses on schedule. Power saving can delay the warning.

## Quick Settings tile

Open Quick Settings, choose to edit the tiles and add **Work profile**. Tap it to pause or resume. If setup is not finished, it opens the app.

## Shortcuts

**Launcher.** Long-press the app icon to get **Pause**, **Resume** and **Toggle**, if your launcher supports shortcuts. They act on the work profile chosen in the app.

**Samsung Modes and Routines.** Use them if you want the profile to follow something other than work hours, for example a place or a Wi-Fi network. This has not been tried on a Samsung phone yet.

1. Open **Settings → Modes and Routines → Routines** and add a routine.
2. Under **If**, choose when it runs.
3. Under **Then**, choose **Apps → Open an app or do an app action**, then Work Profile Toggle and **Pause work profile** or **Resume work profile**. The wording differs between One UI versions.
4. Add a second routine for the opposite action.

Resuming may need you to unlock the work profile, as the **Resume** button does. If work hours are on as well, a routine counts as a change by hand: it lasts until the next start or end of work.

**MacroDroid and other automation apps.** Add an action that launches an Android shortcut, choose Work Profile Toggle, then pick the profile and action.

Shortcuts made with version 0.1.5 or older no longer work. Create them again.

## Troubleshooting

**The permission command or Shizuku fails.** Some manufacturers need an extra developer option. On Xiaomi (MIUI) turn on **USB debugging (Security settings)**. Some phones do not allow this permission at all.

**The app still says setup is required.** Open **Or from a computer** and tap **Check again**. To check from a computer, run the line below and look for `granted=true`:

```sh
adb shell "dumpsys package io.github.vyachean.workprofiletoggle | grep MODIFY_QUIET_MODE"
```

**The work profile does not resume on schedule.** Android may require you to unlock it. On Android 11 and newer a scheduled resume does not prompt you, so resume it from the app and unlock.

**The schedule runs late or not at all.** Check that the **Work hours** card does not ask you to **Allow alarms**.

**Android refuses to install an update.** The installed copy was signed with a different key, usually because it is a development build. Uninstall it, then install the release. This clears the selected profile, schedule and permission.

**Something else.** Tap the information button at the top to open **Diagnostics**. For a schedule problem, tap **Copy schedule diagnostics** and attach the text to a [bug report](https://github.com/Vyachean/work-profile-toggle/issues/new/choose). It leaves out profile names and identifiers.

## Remove the permission

```sh
adb shell pm revoke io.github.vyachean.workprofiletoggle android.permission.MODIFY_QUIET_MODE
```

## Development builds

Testers can use the `work-profile-toggle-debug-apk` artifact from a successful GitHub Actions run on `main`. It is signed with a different key from releases, so uninstall one before installing the other. A published release is not considered validated until the [release smoke test](smoke-test.md) is completed on a real device.
