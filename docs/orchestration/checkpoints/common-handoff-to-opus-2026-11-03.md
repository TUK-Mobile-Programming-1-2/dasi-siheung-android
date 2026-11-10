# Checkpoint — handoff from common Claude (Sonnet 5.5 medium) to common Opus 5.5 high

Date 2026-11-03. Worktree `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `common`, HEAD `652a90d`, everything below uncommitted. Previous writer (Sonnet) has stopped; no child processes; lease for the files below is released once the successor acknowledges.

## State
- Task `common-provider-read-contracts-2026-11-03` is finished and accepted by Argon (High, recheck) and Codex (code review, plus full recheck). Do not edit without a new review:
  - `core-data/.../RemoteProviderSpaces.kt` sha256 `96790e9d765565c400de274a4b0a0c574a8b1071468bead6169a39b9e414806f`
  - `core-data/.../RemoteProviderSpacesTest.kt` sha256 `7d2597355640e21c22a558da6e52fe2876434ab3d16fc2449b6df380ce3026c0`
- Staged orchestration policy/roster WIP (README, fallback-policy.*, session-policy, teams.json, model-*.json/md, rebalancing-2026-11-03/*) belongs to the policy sync: preserve. `AGENTS.md` is git-ignored and carries the rebalance section.
- Evidence: `:core-data:testDebugUnitTest` 45 tests, 0 failed, 1 skipped (JUnit XML 2026-11-03T06:42Z). Older common numbers (core-ui 2, feature-auth 32, feature-provider 23) date from 2026-11-01.

## Next work (from `docs/orchestration/development-2026-11-03/codex-full-recheck.md`)
- FR-1 P2 `core-data/.../Session.kt:46-47, :86-87`: a success response started under account A can be delivered after logout or switch to B (no generation check on delivery). Test gap: `SessionTest.kt:143` covers only the 401 path.
- FR-2 P2 `feature-provider/.../ProviderViewModel.kt:44, :58, :143-145`, `ProviderScreens.kt:458`: common provider draft is stored in SavedState without size limits. Provider checkout has the bounded version (`ProviderViewModel.kt:352, :372`) for reference only.
- FR-3 P2 `ProviderViewModel.kt:82, :125, :131`, `ProviderScreens.kt:402`: double open of a review leaves a stale Review on the stack after approve/reject.
- Larger gaps for the coordinator to prioritize (not started here): real AuthRepository + secure SessionStore, provider host wiring, options adapter, real provider write APIs (see Part C of the report).

## Rules that stay
TDD (red first), never weaken or rename an existing test, smallest diff, fix the cause not one path, worktree-local Gradle caches (`.cache`, `--offline --no-daemon`, `-I .cache/common-init.gradle`), no secrets, no ADB/device, no commit/push/PR, report honestly what was not verified.

## Update 2026-11-04 (Sonnet task_acdc6cc7d5c1)
Source edits by this task are listed in `docs/orchestration/development-2026-11-04/common-user-integration.md`. New modules/files: `feature-common`, core-ui Ds* additions, core-data `common/*` + `ThemeModeRepository`, app host/Hilt/debug preview. FR-1..FR-3 paths (`Session.kt`, `feature-provider`) were not touched here.
