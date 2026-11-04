# Android branch and worktree policy

Effective: 2026-11-04. The user's latest QA-only test instruction supersedes older implementation permissions and historical branch names in other records.

## Branch responsibilities

| Branch | Allowed work | Delivery |
| --- | --- | --- |
| test | Execute functional tests and write evidence-based test reports; no application implementation or bug fixes | Receive reviewed common/provider PRs, then retest |
| common | Implement assigned auth/shared foundations and fix corresponding test findings; respect Kim Yeji's ownership | Validate, commit, push common, open PR targeting test |
| provider | Implement assigned provider pages and fix corresponding test findings | Validate, commit, push provider, open PR targeting test |
| user | Kim Yeji's user features; no orchestra implementation without explicit assignment | Reviewed proposal to integration |
| integration | Joint acceptance of both developers' reviewed work | Verified PR to main |
| main | Release baseline; read-only reference unless explicitly assigned release work | No routine development |

## Test findings and repair workflow

1. In test, reproduce the issue and report severity, steps, expected/actual behavior, revision/APK, evidence, and checks not performed. Do not patch application source, resources, dependencies, build configuration or executable test infrastructure in test.
2. Assign the issue and exact files to the existing common or provider team. Shared/auth foundations go to common; provider UI/state goes to provider. Cross-module issues require explicit file ownership; user-owned code requires coordination with Kim Yeji.
3. The assigned writer fixes and validates the issue only in that team's worktree. New automated regression test code belongs in the implementation branch as well.
4. Commit and push the implementation branch, then open a PR with base test, linking the test report and actual validation results. Independent review is required; do not directly push test or silently copy/cherry-pick fixes into it.
5. Merge the reviewed PR into test through an explicitly authorized merge operation. This policy defines the workflow; it does not itself authorize an immediate commit, push or automatic merge.
6. Retest the merged revision in test and update the report. Both developers subsequently propose their reviewed work to integration; jointly verified integration is proposed to main.

## Test documents and debug host ownership

- Test reports and policy documents written in test reach origin through a docs-only PR with base test, never a direct push. The PR contains no application source, resources, dependencies or build files.
- The debug host files (`app/src/debug/.../ProviderCombinedHost.kt`, `ProviderHostLogic.kt`, `SignOutReceipts.kt`, `ProviderPreviewActivity.kt`, `CommonDataModule.kt` and `app/src/testDebug/.../ProviderHostLogicTest.kt`) are owned by common. Common syncs test before changing them.
- Recorded exception: commit `459cb43` added the debug host directly to test without a PR on 2026-11-04. The user decided to keep it rather than revert it. It is not a precedent.

## Boundaries

- Actual current team branches are common and provider. Older dldnwls07/common and dldnwls07/provider references are historical; do not rename or switch branches as part of this policy update.
- Keep secrets, caches and runtime receipts out of Git using the project .gitignore.
- integration has no standing worker; work there requires an assignment naming the exact files and writer.
- One active writer per file; record assignments before writes. Each worker writes only its assigned existing Android worktree. Writing policy documents outside the assigned worktree requires an explicit user request naming that update, and covers only that update.
- Test policy maintenance explicitly requested by the user is an administrative exception, not permission for application implementation. Preserve pre-existing changes; do not reset, move or discard them under this rule.
- Backend/web/infra/docs repositories, backend snapshots, Google Docs, Figma and Notion remain read-only for Android workers. No organization-parent/global changes or external writes via symlinks. Propagate boundaries and this QA-only rule to every delegate.
- No direct main/test/integration push, automatic merge, force push, arbitrary branch deletion or develop creation. Existing separate web assignments do not expand Android worker authority.
- Existing model routing remains in effect. Claude may be paused temporarily when its usage quota is exhausted; that does not change its role. No new sessions are authorized by this documentation update.
- Local documentation is not GitHub branch protection. No user worktree is currently present; this policy defines its ownership without changing that developer's branch.

Read shared-integration-policy.md for joint acceptance and fallback-policy.md before exceptional handoffs. Re-enumerate sessions after restart rather than assuming saved handles are live.
