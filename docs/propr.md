# ProPR

[ProPR](https://docs.propr.dev) runs coding agents for this repository. `.propr/setup.sh` prepares the Android build environment before each implementation run.

## Installation-level setup

The agent container needs a JDK (17 or newer), `curl` and `unzip`. A repository script cannot install system packages, so add them to the ProPR runtime packages:

```bash
propr runtime packages add openjdk-17-jdk-headless unzip curl --wait
```

If the agent image's Debian release has no `openjdk-17-jdk-headless`, use a newer `openjdk-*-jdk-headless` package.

## Commands

- Add the `AI` label (or the processing label configured in ProPR) to an issue to have an agent implement it.
- Comment `/review` on a pull request for a read-only review, and `/fix` to apply its findings.
- On this project's ProPR installation (checked 2026-12-25), comments on a pull request without a processing label such as `AI` or `propr` are ignored, and adding `!propr` does not help. Without a label, start the command on the ProPR host: `propr task followup <task-id> "/review"`. With a label, ProPR may also treat other comments on that pull request as tasks. Newer ProPR versions may run slash commands without a label.

## Pull requests

`.propr/pr-template.md` has an empty `## run` section, which keeps run details such as the model name out of pull request descriptions. Merge ProPR pull requests with squash and your own commit message, because its commits carry a `ProPR-Agent:` trailer.

## Network

The setup needs ProPR's default `open` network mode. In `restricted` mode the container only has an HTTP proxy, which `sdkmanager` and Gradle do not pick up.

## Limits

- Agents can build and run unit tests and lint. They cannot validate behavior on a real device; see `smoke-test.md`.
- The Android build tools for Linux are x86_64, so the ProPR host must be x86_64.
- CI remains the check that must pass before merging.
