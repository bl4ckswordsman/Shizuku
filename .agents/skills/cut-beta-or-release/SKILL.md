---
name: cut-beta-or-release
description: Dispatches a signed Pixel beta prerelease APK via GitHub Actions or verifies an open Release Please PR is ready for human merge. Do NOT use to push directly to master or create tags manually.
---

# Cut Pixel Beta or Stable Release

## Path A: On-Demand Pixel Beta Prerelease APK
1. Confirm `CI Verify` is green on `master` (`gh run list --workflow ci.yml --branch master --limit 3`).
2. Dispatch the release workflow:
   - `gh workflow run release.yml -f prerelease=true`
3. Watch the run to completion (`gh run watch`) and report the release URL and `SHA256SUMS.txt` checksum to the user.

## Path B: Stable Release via Release Please
1. Check for an open Release Please PR:
   - `gh pr list --label "autorelease: pending"`
2. Verify `CI Verify` checks pass on the PR and review the generated `CHANGELOG.md` diff.
3. Hand the PR URL to the user for human merge (do not self-merge or manually edit `.release-please-manifest.json`).
