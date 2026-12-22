---
description: Core invariants, build/test commands, and safety boundaries for this Android 17 Shizuku fork.
---

# Shizuku Android 17 Fork — Agent Operating Contract

## Immutable Project Invariants
- Package ID MUST remain `moe.shizuku.privileged.api`. Never change `applicationId` or `moe.shizuku.manager.permission.API_V23`.
- Preserve `api` Git submodule integrity (`git submodule status` must stay clean). Do not edit files inside `api/` unless explicitly requested.
- Never read, print, create, modify, or stage `signing.properties`, `*.jks`, `*.keystore`, `*.p12`, or secret env files.
- Prefer feature branches and PRs for non-trivial changes; direct pushes to `master` are allowed for small maintenance/config fixes or when explicitly requested by the repo owner. Never force-push any branch, and never manually edit `.release-please-manifest.json` / `CHANGELOG.md` (owned by `release-please`).
- Every commit and PR title MUST use Conventional Commits (`fix(a17): ...`, `feat(adb): ...`, `test(adb): ...`, `ci: ...`, `chore: ...`).

## Required Local Verification Before Reporting Completion
1. `./gradlew :manager:testDebugUnitTest :manager:assembleDebug`
2. Verify `git status` shows no untracked keystores, `signing.properties`, or stray build outputs.
3. Report exact commands executed and actual pass/fail outcomes; never claim tests pass without executing them.

## Upstream Attribution
- Preserve upstream credits to `RikkaApps/Shizuku` and `thedjchi/Shizuku` in `README.md` and `LICENSE`.
