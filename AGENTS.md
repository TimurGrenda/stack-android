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
