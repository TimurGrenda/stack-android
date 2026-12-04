# Project instructions

## GitHub Actions: save minutes

Actions minutes on this private repo are limited. The emulator run costs about 15–20 minutes.

- Before pushing, check for runs still in progress for an older commit on the same branch,
  and cancel any whose results no longer matter.
- Both workflows already cancel an older run on the same branch when a new push starts one
  (`concurrency: cancel-in-progress`). Keep that setting in any workflow you add or edit.
- Pushes that only change `*.md`, `screenshots/` or `licenses/` start no workflow (`paths-ignore`).
- Run tests locally first (`./gradlew :app:testDebugUnitTest`); push only once they pass.
  Batch related changes into one push instead of several small ones.
- Don't re-run a failed workflow without a fix. Read the logs, fix the cause, then push.
- Trigger the emulator workflow by hand (`workflow_dispatch`) only when its results are needed.

## Versioning: strict semver

Versions follow [Semantic Versioning 2.0.0](https://semver.org) strictly. No other scheme.

- A release is a git tag `vMAJOR.MINOR.PATCH`, e.g. `v0.2.0`; a pre-release adds a semver
  suffix, e.g. `v1.0.0-beta.1`. Pushing the tag makes CI publish the release with its APK.
  `scripts/ci-version.sh` fails the build for a tag that isn't valid semver.
- No leading zeros (`v0.01` and `v01.2.0` are invalid), always three numbers (`v1.2` is invalid).
- Bump by what changed: PATCH for fixes only, MINOR for new features that keep the user's
  notes and widgets working, MAJOR for anything that breaks them (e.g. a data format the
  old app can't read). While MAJOR is 0, breaking changes bump MINOR instead.
- Never reuse, move or delete a published version tag; publish a new version instead.
- Don't hard-code a version in `app/build.gradle.kts`: CI sets `versionName` from the tag
  and `versionCode` from the run number. Untagged builds get a pre-release of the next
  patch, e.g. `0.2.1-dev.57+abc1234`.
- Create a release tag only when the user asks for one, and propose the number with the
  reason (which of PATCH/MINOR/MAJOR and why).
