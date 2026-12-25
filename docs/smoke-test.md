# Release smoke test

Use this checklist for every signed APK before treating a release as validated.

## Recorded validation

- 2026-07-07: v0.1.3 was reported to work normally on a real device for schedule-driven work-profile Pause and Resume.

The Compose runtime Home screen introduced in v0.1.5 has not yet been recorded as validated on a real device.

## Record before testing

Record:

- app version and tag;
- device model;
- Android version and OEM/ROM version;
- fresh install or update path;
- previous installed version when updating;
- whether the tested APK is the signed GitHub Release asset.

## Preconditions

- Use a device that already has an Android work profile.
- Download the signed `work-profile-toggle-vX.Y.Z.apk` asset from the matching GitHub Release, replacing `X.Y.Z` with the version under test.
- Keep the previous release APK available when testing the update path.
- Keep ADB available for permission, alarm, and time-related checks.

## Install or update

1. Update an existing release install when validating an upgrade:

   ```sh
   adb install -r work-profile-toggle-vX.Y.Z.apk
   ```

2. Open the app.
3. Confirm that the selected profile and saved schedule remain present.
4. Confirm that the Compose Home screen renders without a blank frame or crash.
5. Verify the installed version:

   ```sh
   adb shell "dumpsys package io.github.vyachean.workprofiletoggle | grep versionName"
   ```

6. Confirm that `versionName` matches the release under test.

For a fresh install, install without `-r` and complete profile selection and permission setup below.

## Compose UI checks

1. Confirm that the Home screen scrolls on a compact display.
2. Increase system font size and confirm that cards, labels, values, and actions remain usable.
3. Check system light appearance.
4. Check system dark appearance.
5. Confirm that the primary action, the **Work hours** card, the permission card when shown, and the Diagnostics button remain visible and understandable.
6. Confirm that long active-day text and next-action text do not make essential actions unreachable.

## Setup and profile selection

1. Confirm that the app offers only switchable profiles.
2. With several profiles available, open **Choose profile**, select one, close the app, and reopen it.
3. Confirm that the selected profile persists.
4. On a fresh install, omit or revoke `MODIFY_QUIET_MODE`:

   ```sh
   adb shell pm revoke io.github.vyachean.workprofiletoggle android.permission.MODIFY_QUIET_MODE
   ```

5. Confirm that Setup reports the permission as missing.
6. Use **Copy command** (open **Or from a computer** first on Android 11 and newer) and confirm that the clipboard contains:

   ```sh
   adb shell pm grant io.github.vyachean.workprofiletoggle android.permission.MODIFY_QUIET_MODE
   ```

7. Run the command and tap **Check again**.
8. Confirm that Setup becomes ready without reinstalling the app.

## Manual actions

1. Confirm that the Home screen shows the current selected-profile state.
2. Tap **Pause** and confirm that the profile becomes paused.
3. Tap **Resume** and confirm that the profile becomes active.
4. Open Diagnostics with the information button in the top bar.
5. Run **Toggle** on a profile card.
6. Confirm that the state changes.
7. Reopen Diagnostics and confirm that the last result was updated.

## Schedule editor

1. Set Resume time, Pause time, and Active days.
2. Confirm that all three saved values are visible in the **Work hours** card.
3. Confirm that Resume time represents the start of the active interval and Pause time represents its end.
4. Enable the schedule.
5. Confirm that the card shows the enabled state and expected next action.
6. Disable and re-enable the schedule.
7. Clear the schedule and confirm that saved values and next action disappear.
8. Recreate the schedule for the remaining tests.

## Same-day and overnight schedules

1. Test a same-day interval where Resume time is earlier than Pause time.
2. Confirm that the next action and resulting state match the interval.
3. Test an overnight interval where Resume time is later than Pause time.
4. Confirm that an Active day represents the day on which the overnight interval begins.
5. Confirm that the profile remains active across midnight until Pause time.

## Inspect the registered alarm

Use this command when a test requires proof that Android has an alarm registered for the app:

```sh
adb shell "dumpsys alarm | grep -A 8 -B 8 io.github.vyachean.workprofiletoggle"
```

The exact output varies by Android and OEM version. Record the matching alarm entry and trigger time when available.

The Home screen's **Next action** is calculated from the saved schedule and current local time. It is useful product status, but by itself it does not prove that `AlarmManager` contains the corresponding registered alarm.

## Exact-alarm recovery

1. Configure a valid schedule.
2. Temporarily revoke exact-alarm access on Android 12 or newer:

   ```sh
   adb shell appops set io.github.vyachean.workprofiletoggle SCHEDULE_EXACT_ALARM deny
   ```

   The exact command and effect can vary by Android or OEM version. Use system settings when the app-op command is unsupported.

3. Confirm that the **Work hours** card reports missing access and shows the settings action.
4. Enable the schedule and confirm that it is reported as blocked rather than silently scheduled inexactly.
5. Inspect `dumpsys alarm` and confirm that no work-profile boundary alarm is registered while the schedule is blocked.
6. Open settings from the app and grant access.
7. Return to the app.
8. Confirm that the blocked state disappears and schedule planning refreshes.
9. Inspect `dumpsys alarm` and confirm that a boundary alarm is registered again.

## Schedule execution

1. Configure the next Resume or Pause boundary a few minutes ahead.
2. Confirm that the displayed next action matches the expected operation and time.
3. Inspect `dumpsys alarm` and confirm that the registered trigger matches the expected boundary when the platform exposes that detail.
4. Wait for the boundary without keeping the app in the foreground.
5. Confirm that Android applies the expected work-profile state.
6. Reopen the app and confirm that the next action moved to the following boundary.
7. Inspect `dumpsys alarm` and confirm that the next boundary was registered.
8. Perform a manual action opposite to the schedule's current expected state.
9. Confirm that the next boundary reconciles the profile to the scheduled state.

## Time and timezone changes

1. Keep a valid enabled schedule configured and record the current matching `dumpsys alarm` entry.
2. Change the device time so the expected next boundary changes.
3. Allow the system broadcast to be processed without relying on opening the app first.
4. Inspect `dumpsys alarm` and confirm that the registered trigger was recalculated.
5. Open the app and confirm that **Next action** agrees with the registered boundary.
6. Restore automatic time and confirm the registered alarm updates again.
7. Change the device timezone.
8. Inspect `dumpsys alarm` and confirm that the boundary is recalculated from local schedule time.
9. Open the app and confirm that **Next action** agrees with the registered boundary.
10. Restore the original timezone and confirm planning updates again.
11. Configure a near-future boundary and confirm delivery after the final restored time and timezone state.

## Reboot recovery

1. Keep a valid enabled schedule configured.
2. Reboot the device.
3. Unlock the device.
4. Before opening the app, inspect `dumpsys alarm` and confirm that the package has a future boundary alarm after boot rescheduling completes.
5. Open the app.
6. Confirm that the profile selection and schedule remain present.
7. Confirm that **Next action** agrees with the registered boundary.
8. Wait for a near-future boundary and confirm that the expected state is applied.

## Diagnostics privacy and usefulness

1. Use **Copy schedule diagnostics** for a configured schedule.
2. Confirm that the payload includes app version, current time and timezone, saved schedule values, exact-alarm state, runtime result, next boundary, and failure category when relevant.
3. Confirm that the payload does not include profile names, serial numbers, `UserHandle` values, or raw profile identifiers.
4. Confirm that blocked and failed runtime states are understandable from the payload.

## Quick Settings tile

1. Open the system Quick Settings editor and add **Work profile**. Add it manually; the app does not prompt for it.
2. Open the shade with a selected profile and confirm that the tile subtitle shows **Active** or **Paused** and matches Home.
3. Tap the tile and confirm that the profile changes, and that the subtitle matches the new state after the shade is reopened.
4. Confirm that the last result in Diagnostics was updated.
5. Revoke `MODIFY_QUIET_MODE`, reopen the shade, and confirm that the tile shows **Setup needed**. Tap it and confirm that the app opens.
6. Restore the permission and confirm that the tile recovers without reinstalling.

### Locked device

1. Lock the device with the profile active.
2. Tap the tile. Confirm that Android asks for unlock and that the profile does not change while locked.
3. Unlock and confirm that the profile changes once.
4. Confirm that the subtitle is correct after the shade is reopened.

### Profile that needs unlock

1. Use a profile that Android protects with a credential, and let the device lock with the profile paused.
2. Tap the tile to resume. Confirm that Android shows the work profile unlock screen.
3. Unlock and confirm that the profile resumes and the tile shows **Active**.
4. If Android rejects the request, confirm that the tile shows the real state and that Diagnostics records the result.

### After a scheduled change

1. Configure a schedule boundary a few minutes ahead and keep the shade closed.
2. Wait for the boundary, then open the shade.
3. Confirm that the tile shows the state the schedule applied, not the state from before the boundary.
4. With the shade open during a boundary, confirm that the tile updates without reopening the shade.

## Shortcut behavior

1. Choose a work profile in the app, then long-press the app icon.
2. Run the Pause, Resume, and Toggle shortcuts.
3. Confirm that each shortcut performs its action without bringing the main UI to the foreground.
4. Test the legacy shortcut picker through the intended automation app when compatibility is part of the release scope.
5. Recreate old shortcuts if they open the app instead of running the action.
6. On a Samsung phone, add Pause and Resume as actions of two routines and run them, also with the screen locked.

## Release acceptance

A release is accepted when:

- the signed APK installs or updates from the previous release;
- selected profile and schedule data persist across update;
- the Compose Home screen is usable in light, dark, compact, and increased-font configurations;
- profile selection and ADB permission recovery work;
- manual Pause, Resume, and advanced Toggle work;
- same-day and overnight schedule values and semantics are correct;
- exact-alarm access is clear, blocking is explicit, and recovery registers the expected alarm;
- schedule boundaries apply the expected state and register the following boundary;
- manual time, timezone, and reboot events update the actual registered alarm, not only displayed status;
- shortcuts perform actions without opening the main UI;
- Diagnostics remains useful and copied schedule diagnostics exclude profile identifiers;
- the recorded test result contains the device and software context needed to reproduce failures.

## Work hours

With the profile on, set hours that do not include now and check that it is paused at once; set hours that include now and check that it resumes, with the unlock screen if it has its own lock. Pause and resume by hand and check the time named under the status.

## Pause warning

Set a pause 12 minutes ahead. Check that the warning arrives about 10 minutes before it, that **Postpone 30 min** and **Not today** move the pause and are shown in the status card, and that a postponed pause survives a reboot. Change **Warn before the end** to 5 minutes and then to **Don’t warn**, and check that the warning follows. Check the time picker in light and dark theme and after rotating the phone.
