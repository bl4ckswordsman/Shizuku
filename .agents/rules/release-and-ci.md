---
trigger: glob
globs: ".github/workflows/*.yml, build.gradle, manager/build.gradle, signing.gradle, release-please-config.json"
description: Release Please, signing safety, and GitHub Actions invariants.
---

# Release & CI Safety Rules

1. Never add `pull-request-title-pattern` to `release-please-config.json` and never set `release-type` as a workflow input while using manifest mode.
2. Always preserve `fetch-depth: 0` and `submodules: recursive` in CI checkouts so `versionCode = git rev-list --count HEAD` remains strictly monotonic.
3. Always compare `release-please` outputs explicitly (`== 'true'`), never bare truthiness.
4. Never allow CI release builds to silently fall back to debug signing (`-PrequireReleaseSigning=true` is mandatory).
5. Write temporary CI signing material strictly inside `$RUNNER_TEMP`, never inside `$GITHUB_WORKSPACE`.
