# Port test fixes back to the owning team branches (option 1)

- Date: 2026-10-27. Decided by the user: keep the test commits and apply the same changes in the owning worktrees, then propose them back to test through review.
- Why: the audit fixes were committed directly to test (`c7f2b7b`, `8103733`, plus the earlier auth hardening in `50bf000`). common/provider still hold the older code and would overwrite these fixes on their next proposal to test.
- Source of truth: test `8103733`. Patches are generated against each team branch HEAD and checked with `git apply --cached --check` on a temporary index (no worktree touched).

| Patch | Target | Base | Scope |
| --- | --- | --- | --- |
| `common.patch` | `dldnwls07/common` worktree | `a1f40a0` | 13 files: `app/src/main/MainActivity.kt`, `app/build.gradle.kts` (only `lifecycle-runtime-compose`), `core-data/Auth.kt`, feature-auth main + tests (password recovery, OtpCountdown, signup/login lifecycle fixes, ID 12-char cap) |
| `provider.patch` | `dldnwls07/provider` worktree | `b549758` | 5 files in `feature-provider`: lifecycle-aware collection, registration draft/step kept in SavedStateHandle, `lifecycle-runtime-compose` dependency, tests |

Deliberately excluded from `common.patch`: the provider wiring that exists only in test (`debugImplementation(project(":feature-provider"))`, `ProviderPreviewActivity`, the `:feature-provider` include in `settings.gradle.kts`).

## Completion criteria per team

1. `git apply` the patch in your own worktree; no other files change.
2. common: `./gradlew --offline test lint assembleDebug assembleRelease` passes. provider: the module branch has no Gradle scaffold, so record build/test as not run here (the identical content passed on test: 75 tests, 0 failures, 1 skipped).
3. Commit locally on your branch. No push, PR, merge or rebase until the user approves.
4. Independent review by a non-author is still required before the proposal to test (the changes were authored by test Claude).

Verification already done on test: unit tests, lint, debug/release assemble, and an emulator run of M3/M4/L3/L6 and the 12-char ID cap.
