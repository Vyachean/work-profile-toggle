# Agent Instructions

## Project goal

Build a small user-friendly Android app for controlling and scheduling Android work profile pause/resume behavior.

The app should be a simple alternative for users whose devices do not expose a convenient Digital Wellbeing-style work profile schedule.

## Product constraints

- Keep the main UI friendly and setup-first: status, readiness, pause/resume, then schedule.
- Launcher shortcuts are an advanced/secondary surface, not the primary product flow.
- The Quick Settings tile is a secondary surface: it shows the selected profile's state and pauses or resumes it, but setup, schedule, and diagnostics stay in the app.
- Schedule and background execution are active product functionality; expand them only when setup/status UX, Android capability checks, and runtime diagnostics stay clear.
- Do not add widgets, profile provisioning, app cloning, network features, telemetry, or Shelter-like management features.
- English in `res/values/strings.xml` is the source text. Every translatable string must also be added to each `res/values-*/strings.xml`; lint fails when one is missing.
- A new language also goes to `localeFilters` in `app/build.gradle.kts` and to `res/xml/locales_config.xml`.
- Prioritize validation and UX for the latest two Android versions. Keep older supported versions only when they do not add meaningful code, UX, or testing complexity.

## UX constraints

- The default screen must avoid technical Android terms unless setup is blocked and details are explicitly requested.
- Prefer user-facing terms: Work profile, Pause, Resume, Schedule, Setup, Advanced, Diagnostics.
- Keep `quiet mode`, `UserHandle`, profile serial numbers, raw exceptions, and shortcut internals inside Advanced/Diagnostics.
- If setup is incomplete, show the missing requirement and the next action before technical detail.
- Do not show ADB commands as the first thing users see. Show them only when permission setup is required.
- If multiple switchable profiles exist, the main flow should manage one selected profile and keep the raw profile list in Advanced.

## Technical constraints

- Prefer Kotlin.
- Prefer a simple Android architecture over frameworks or abstractions that are not needed for the current step.
- Treat Android profile, permission, and scheduling behavior as device-dependent until verified on real hardware.
- Do not assume profile display names are available to ordinary apps.
- Handle `SecurityException` and unsuccessful quiet-mode requests explicitly.
- Keep ADB permission setup documented and reproducible.
- Do not silently enable new scheduling modes unless the app has the Android capabilities needed to run them reliably.
- Keep `docs/schedule-runtime.md` current whenever runtime behavior, limitations, or validation status changes.

## Documentation sources

- `README.md` is the concise public entry point.
- `docs/product.md` is the product terminology, scope, and user-flow contract.
- `docs/schedule-runtime.md` is the schedule execution contract.
- `docs/roadmap.md` is the canonical current roadmap and release-readiness status.
- GitHub issues may track work, but must not contradict the canonical documents above.

## Implementation standards

- Work in small PRs with one clear product state per PR.
- Plan user flow before expanding background scheduling behavior.
- Keep public APIs small and typed.
- Avoid broad catch blocks that hide unexpected errors.
- Do not introduce telemetry or analytics.
- Do not request network permissions unless a future requirement explicitly needs them.
- Keep advanced automation integrations, such as MacroDroid-specific access control out of the main path until the built-in schedule is complete. Shizuku is used only during setup, to grant the one permission the app needs; do not add other privileged actions through it.

## Validation

Every implementation PR should include:

- what was changed;
- how it was tested;
- known device/API limitations;
- documentation updates for user-visible behavior or project rules;
- updated deterministic previews or tests for visible UI changes;
- screenshots when deterministic screenshot infrastructure exists, or an explicit note that real-device visual validation is still pending.

CI must pass for the exact PR head before merging.
