# Provider fix recheck — 2026-10-28

Status: **NOT AN INDEPENDENT RECHECK.**

The user directed this reviewer session (Claude Opus 5.5) to apply the fixes itself, because the provider Codex session has no tokens. The author of `claude-review.md` is therefore also the author of the fixes. The dispositions below are author self-verification. Independent acceptance requires a reviewer who did not write the fixes.

Fix report: `/Users/woojin/orca/workspaces/dasi-siheung-android/provider/docs/orchestration/reports/provider/review-fixes.md`.
Pre-fix originals: `snapshot/` (`manifest.json`).

| Finding | Self-check disposition | Evidence |
| --- | --- | --- |
| M1 busy gate blocks steps 0–2/4 | Fixed (self-verified) | New test passes. The same test fails when the old gate is restored (mutation check). Step 4 has a busy caption. |
| M2 resume re-reads everything | Fixed (self-verified) | `recheckAttachments(onlyIfNeeded = true)` on resume. The new test asserts 0 reads when all files are LocalSelected, 2 reads when a file is NeedsCheck, and that explicit retry still re-reads. Final-submit revocation test still passes. |
| L1 cancellation surfaced as file error | Fixed (compile only) | `ensureActive()` added in the IOException catches. Compiles against android-37. **Runtime behavior not tested.** |
| L2 byte-wise skip | Fixed (compile only) | Buffered bounded skip. **Runtime and decoder behavior not tested.** |
| L3 duplicated status semantics | Fixed (compile only) | Container `stateDescription` removed. **TalkBack not verified.** |
| N1–N4 | Fixed (compile only) | KDoc, neutral error copy, warning only on Content, facilities moved below Equip. N4 is a layout change, **not visually verified**. |
| N5 | Unchanged by design | The manual "다시 확인" control covers it. |
| G1, G2, G5 | Unresolved scoped gaps | Documented, not in fix scope. |
| G3 device/Compose UI tests | Unresolved | Not available here. |

Checks run (scratchpad output only, provider read-only during checks):
- 45/45 JVM unit tests pass.
- Mutation check.
- kotlinc Android adapter compile.
- Compose-plugin compile of all 8 provider main files, with stub R and cached artifact versions.
- `git diff --check`.

Unrun:
- Gradle/AGP build, lint, Robolectric/instrumentation/Compose UI tests.
- Device, picker, process-death and accessibility runtime checks.
- Live API.

Pending: an independent reviewer who did not write these fixes must recheck them before integration.
