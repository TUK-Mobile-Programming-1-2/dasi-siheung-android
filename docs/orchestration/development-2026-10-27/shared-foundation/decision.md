# Three-AI decision and local preparation

Codex, Claude and Antigravity agree to prepare a minimal core-only starter,
not apply a full test merge to user. Codex's source coupling analysis is in
codex.md; Claude's independent Gradle/data review is in claude.md; Antigravity's
adoption/ownership review is in antigravity.md. Review details were challenged:
incorrect screen/tab mappings and unmeasured accessibility assertions were
corrected by Antigravity. Claude's initial JDK-absence claim is superseded by
actual Android Studio JBR 25.0.3 and successful isolated build evidence; future
merge conflict predictions are not guarantees and recipient settings/app work
must be preserved. The HANDOFF guide carries the authoritative practical limits.

Preparation completed in test: 19 project files (18 byte-identical tracked files
plus generated settings containing only core-ui/core-data), a portable guide,
file hashes and validation report. Local archive is .cache/shared-foundation-3edac46.zip,
22 entries, no app/features/secrets/SDK paths/build artifacts or agent tools.
Archive checksum and size are in bundle.json. ZIP CRC and file allowlist passed.

Codex actually ran :core-ui:assembleDebug and :core-data:testDebugUnitTest in a
scratch copy inside test, offline with local caches/TMP: success, six tests
passed, one opt-in live-backend test skipped. No Hilt consumer application,
recipient branch, device, visual or full accessibility acceptance is implied.
The network envelope is partial and fake auth remains bound; there is no real
JWT integration. Direct public library types may need consumer dependencies.

No app/core source refactor was needed for this handoff. All prior password
recovery WIP is preserved. user/integration/main are unchanged; no shared core
PR split, merge, new branch/session, or publication of this handoff occurred.
Subsequent explicit user instruction separately authorizes own-worktree workers
to commit/push common and provider implementations; that does not authorize
writing user or publishing this test WIP.

Claude subsequently corrected its report in status msg_b486dc317d57; its technical
verdict supports HANDOFF.md and the verified core-only starter. A redundant
follow-up dispatch ctx_c002a2e8bf00 timed out before input acceptance while the
original session was still processing prior guidance; it was not retried. The
correction itself was completed in the original session and independently read.

Publication result: origin/common a1f40a099316dc34e3f4c3cd1070a92a889bb63f
(five commits, own-worktree build and 32 tests passed/one live skip, lint zero
errors/10 warnings); origin/provider b5497589fd9b91374fa9735e9cfa715b205d5bc0
(three commits, exact module match to verified test source, standalone build not
run because no root scaffold). Source comparisons passed; user/integration/main
remote refs are unchanged. See ../publication-boundary-incident.md for the
provider worker external temporary-backup violation; no zero-exception claim.
