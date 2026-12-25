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
- A self-hosted ProPR that polls GitHub ignores these comments on a pull request without a processing label such as `AI` or `propr`, and adding `!propr` to the comment does not help. Without a label, start the command on the ProPR host: `propr task followup <task-id> "/review"`. With a label, ProPR may also treat other comments on that pull request as tasks.

## Network

With ProPR's `restricted` network mode, also allow `dl.google.com`, `maven.google.com`, `repo.maven.apache.org`, `plugins.gradle.org`, `services.gradle.org` and the hosts they redirect to.

## Limits

- Agents can build and run unit tests and lint. They cannot validate behavior on a real device; see `smoke-test.md`.
- The Android build tools for Linux are x86_64, so the ProPR host must be x86_64.
- CI remains the check that must pass before merging.
