# Work-profile schedule runtime

## Status

Implemented baseline, still in real-device validation.

The app calculates the next schedule boundary, schedules an Android exact alarm, reconciles the selected work profile at the boundary, persists a structured runtime result, shows user-facing runtime status, provides copyable schedule diagnostics, and reschedules after key app and system events.

This document is the runtime contract for future changes. Keep it updated in the same PR as behavior changes.

## Product intent

The runtime provides a Digital Wellbeing-style schedule for an existing Android work profile on devices where the built-in Google or OEM schedule is missing or unavailable.

The feature is not a generic automation engine. It decides whether the selected work profile should be active or paused for the current schedule interval.

## User model and terminology

The user configures:

- **Start** (resume time) — when work starts and the profile becomes active;
- **End** (pause time) — when work ends and the profile becomes paused;
- **Active days** — days on which the active interval begins;
- schedule enabled or disabled.

The intended state is:

```text
inside configured work hours  -> work profile active
outside configured work hours -> work profile paused
```

The switch applies the expected state at once. A change of hours or days is applied two seconds after the last edit, or when the screen is left, and only if it changes the state the schedule asks for right now; otherwise a choice made by hand stays. Both need the next boundary to be planned. Hours that start and end at the same time, or have no day chosen, are not saved: the previous ones keep running until the edit is completed. An alarm or a successful action by hand ends the waiting, so a later apply cannot undo it. Edits finished off screen never ask to unlock the profile. A change made on the screen may show the unlock screen. Manual Pause and Resume remain available, and the status card says until when the profile stays as it is.

## Implemented runtime model

The runtime uses state reconciliation, not fire-and-forget toggles.

At each schedule boundary:

1. Load the saved schedule.
2. Calculate the expected state for the current local time.
3. Discover available work profiles.
4. Resolve the selected work profile.
5. Read the actual selected-profile quiet-mode state.
6. If the actual state already matches the expected state, record a no-op success.
7. If the actual state differs, request the expected state through the shared work-profile action path.
8. Read the final state when possible.
9. Persist the last schedule result.
10. Refresh the next boundary plan.

The runtime does not assume that a previous trigger succeeded.

## Boundary calculation

The schedule engine calculates absolute next boundaries from the saved local schedule whenever planning or runtime reconciliation runs.

Inputs:

- enabled flag;
- active days;
- resume time;
- pause time;
- current local date and time;
- device timezone.

Rules:

- Until changed, resume time is 09:00, pause time is 18:00 and the active days are Monday to Friday. The schedule is off until the user turns it on.
- If the schedule is disabled, no runtime boundary is scheduled.
- If active days are empty, the schedule is incomplete and does not run.
- If resume or pause time is missing, the schedule is incomplete and does not run.
- If resume time is before pause time, the active window is same-day.
- If resume time is after pause time, the active window crosses midnight.
- For an overnight active window, an active day is the day when the interval starts.
  - Example: `MONDAY`, resume `22:00`, pause `06:00` means active from Monday 22:00 until Tuesday 06:00.
  - Sunday 22:00 until Monday 06:00 is controlled by `SUNDAY`, not `MONDAY`.
- If resume time equals pause time, the schedule is invalid.
- An invalid schedule must not produce a next boundary or schedule an alarm. This prevents immediate rescheduling loops when a boundary would otherwise be calculated as `now`.
- Daylight-saving and timezone changes are handled by recalculating boundaries from local time, not by repeating a fixed duration.

## Trigger mechanism

The current runtime uses:

- `AlarmManager` for the next boundary;
- `setExactAndAllowWhileIdle(...)` for scheduled boundaries;
- an exact-alarm access check before planning exact alarms on Android versions that require it;
- a `BroadcastReceiver` as the alarm entry point;
- `BroadcastReceiver.goAsync()` for bounded background execution;
- the shared work-profile action dispatcher/controller path for state changes;
- explicit rescheduling after every handled boundary.

The receiver must keep orchestration short and always finish its pending result. If reconciliation grows beyond short bounded work, move execution to a more appropriate background mechanism instead of expanding receiver work.

## Exact-alarm behavior

The runtime currently uses exact alarms because delayed boundaries can leave the work profile active outside work hours or paused inside work hours.

Setup and blocking behavior:

- On Android versions where exact-alarm access is not required, planning can proceed without extra user action.
- On Android versions where access is required, the app checks `canScheduleExactAlarms()` before scheduling.
- If access is missing, the app does not schedule the boundary and records `EXACT_ALARM_ACCESS_MISSING`.
- The **Work hours** card shows the access state and a settings action for configured schedules.
- An enabled configured schedule is shown as blocked while access is missing.
- The app refreshes planning after returning from settings and after exact-alarm access change broadcasts.

Known limitation:

- Exact alarms reduce timing drift compared with inexact alarms, but Android and OEM power management can still affect delivery and the subsequent work-profile API call.

Future decision:

- Add an optional inexact fallback only if there is a clear product reason. A fallback must be explicit in UI and diagnostics because delayed boundaries are not equivalent to exact schedule behavior.

## Rescheduling events

The runtime reschedules from persisted settings after:

- schedule settings change;
- selected work profile change;
- a handled schedule boundary;
- device reboot;
- app update;
- timezone change;
- manual time change;
- exact-alarm access change;
- opening the app.

Direct Boot support is not enabled. Schedule state is stored in credential-protected app storage and becomes available after the device has been unlocked following a reboot.

## Missed boundaries

When the app regains control after reboot, app update, a time or timezone change, exact-alarm access change, or when the user opens it, an enabled schedule is resynchronized:

- if the planned boundary time has passed, or the expected state differs from the one planned, the selected profile is reconciled immediately and the next boundary is planned;
- otherwise the alarm for the same boundary is registered again and the last boundary result is kept.

A force stop cancels alarms until the app is opened or the device restarts. Updating the app does not by itself change the profile.

An unexpected error while reconciling is recorded as a runtime exception and does not stop planning of the next boundary.

On Android 11 and newer, scheduled resume never shows the unlock screen. Pause and Resume started by the user, including shortcuts, let Android ask to unlock the work profile.

## Manual override behavior

Manual actions remain allowed.

If an alarm was lost and a boundary passed, opening the app applies the scheduled state, even when the profile was switched manually after that boundary.

Baseline rule:

- Manual Pause or Resume changes the current state immediately.
- The next boundary that asks for the other state overrides the manual one. A boundary that asks for the state the profile is already in changes nothing.
- The status card names that time.
- A profile resumed by hand within the warning time before a pause gets the warning.

Postponing from the warning is the only way to override a future boundary. See [Warning and postponing](#warning-and-postponing).

## Warning and postponing

Before a scheduled pause (10 minutes by default; the user can choose 5, 15 or 30, or turn the warning off) the app shows a notification with two actions:

- **Postpone 30 min** moves this pause 30 minutes later. It can be used again on the next warning.
- **Not today** keeps the profile on until 04:00 after the day of the pause, a pause planned at or before 04:00 counting for the previous day, and for at least 30 minutes. It is then paused without a warning, or stays on if a scheduled resume comes first.

The saved schedule does not change. The moved pause is stored next to it, so it survives a reboot, an app update and resynchronization, and it is shown in the status card. A pause moved to or past the next resume is dropped. Turning off the schedule discards it. An edit that keeps the planned pause keeps it too; any other edit discards it and applies the new hours at once. A time zone change that moves the planned pause off the schedule discards it too.

A swiped warning is not shown again for the same pause.

The warning needs notification permission on Android 13 and newer. The app asks when the schedule is turned on, and the **Work hours** card offers it again while it is missing. Without it the profile is paused on schedule as before. No warning is shown if the profile is already paused or the permission to switch it is missing.

A profile resumed from a tile or shortcut that takes more than a few seconds to unlock may miss a warning that came due while it was paused.

The warning uses its own exact alarm. Android may deliver it late under power saving.

## Runtime result model

The runtime persists structured results for the last schedule attempt.

The result records:

- trigger time;
- expected state;
- selected profile status;
- requested action;
- action result;
- whether the final state was confirmed;
- next scheduled boundary;
- failure category when blocked or failed.

Failure categories:

- schedule disabled;
- schedule incomplete;
- schedule invalid;
- selected profile missing;
- work profile unavailable;
- permission missing;
- credential required;
- Android request rejected;
- exact alarm access missing;
- runtime exception.

User-facing status should be concise and actionable. Raw Android details belong in Advanced/Diagnostics or explicitly copied diagnostics.

## Copyable diagnostics

The **Work hours** card provides a copyable diagnostics payload for configured schedules.

The payload is stable plain text intended for debugging real-world reports. It includes:

- app version name;
- current time and timezone;
- saved enabled flag;
- saved active days;
- saved resume time;
- saved pause time;
- exact-alarm access state;
- whether a runtime result is present;
- runtime trigger time;
- expected state;
- selected profile status;
- requested action;
- action result;
- final-state confirmation flag;
- next boundary timestamp and expected state;
- failure category.

The payload must not include profile names, serial numbers, or raw user/profile handles.

## Permission and setup model

Reliable schedule execution requires:

- a selected switchable work profile;
- readable quiet-mode state;
- `MODIFY_QUIET_MODE` or an equivalent platform capability;
- Android acceptance of the requested state change;
- exact-alarm access when Android requires it.

Schedule settings may remain saved when setup is incomplete. Runtime execution must report the missing requirement instead of pretending that scheduling is working.

Exact-alarm access is schedule-specific. It does not block profile selection or manual Pause/Resume.

## Current automated coverage

Existing unit tests cover:

- same-day and overnight active windows;
- overnight active-day semantics;
- inactive days;
- equal resume/pause time invalidation;
- incomplete and disabled schedules;
- timezone-aware boundary calculation;
- alarm scheduling, cancellation, rejected alarms, past/now boundaries, and exact-alarm checks;
- boundary planner result persistence;
- runtime reconciliation orchestration;
- next-boundary refresh after handling;
- runtime failure precedence and exception persistence;
- runtime status summary mapping;
- selected-profile availability, no-op success, Pause/Resume dispatch, read failures, request failures, and unconfirmed final state;
- reschedule receiver action filtering;
- diagnostics formatting for complete and missing runtime results;
- Home state mapping and the typed Home event-to-action contract.

Known automated coverage gaps:

- no end-to-end instrumentation test for `AlarmManager -> BroadcastReceiver -> UserManager.requestQuietModeEnabled`;
- no deterministic screenshot tests;
- no CI real-device or managed-device smoke test;
- no automated reboot, time, timezone, or exact-alarm-settings end-to-end verification.

## Required real-device validation

Use [Release smoke test](smoke-test.md) as the canonical release checklist.

Runtime-specific acceptance must include:

1. Install or update the signed release candidate while preserving app data when testing an update.
2. Confirm the selected profile and saved schedule persist.
3. Confirm the Home screen shows the correct next action.
4. Confirm near-future Pause and Resume boundaries apply the expected state.
5. Confirm a manual action is reconciled at the next boundary.
6. Confirm reboot restores planning after unlock.
7. Confirm manual time and timezone changes refresh the next boundary.
8. Confirm exact-alarm access loss produces a blocked state and recovery action.
9. Copy schedule diagnostics and confirm the payload is readable and contains no profile names, serials, or handles.

## Current follow-ups

- Complete real-device validation of the Compose schedule UI and runtime paths.
- Add deterministic Compose screenshot tests from the existing `HomeUiState` and previews.
- Broaden validation across Android versions and OEM power-management behavior.
- Decide whether an explicit inexact fallback provides enough value without weakening reliability expectations.
