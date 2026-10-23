# Android branch and worktree policy

Owner: test GPT/Codex coordinator. Scope of this change: this policy, branch-policy.json, teams.json, orchestration README and the test agent entry points. No application implementation is assigned by this policy. The latest user clarification makes test personal and integration shared; it supersedes earlier descriptions of test as the shared integration branch.

## Branch responsibilities

| Branch | Responsibility | Assigned writers | Integration destination |
| --- | --- | --- | --- |
| main | Reviewed release baseline; reference by default | No development writer assigned; release changes require an explicit user instruction | None |
| test | Lee Woojin personal development and common/provider consolidation | Personal test Codex; assigned test Claude files; Antigravity reports only | Reviewed proposal to integration |
| integration | Shared first-development integration for both developers | No standing worker; exact integration files require assignment | Jointly verified release proposal to main |
| dldnwls07/common | Common screens and shared components owned by Lee Woojin | Common-team writers, within their own assigned worktree and files | Reviewed changes proposed to test |
| dldnwls07/provider | Provider pages and state owned by Lee Woojin | Provider-team writers, within their own assigned worktree and files | Reviewed changes proposed to test |
| user / origin/user | User pages owned by Kim Yeji, another developer | No orchestra writer assigned | Other developer's reviewed proposal to integration |
| common / provider | Existing canonical branch references | No additional writer/worktree assigned; do not duplicate team work here | Updated only through a separately assigned integration task |

The actual team branches retain the existing dldnwls07 prefix. Do not rename them or create develop. Figma, document and Notion confirmation teams remain in test; their role does not grant application file ownership.

## Worktree rules

- Use the live mapping in branch-policy.json and teams.json. Confirm cwd, current branch and file ownership before every write. Same file, one active writer. Cross-team worktrees are read-only.
- The new main worktree was explicitly requested for the Orca sidebar. It is a release-reference workspace, not permission to develop, install dependencies, run setup hooks, launch agents, merge or push there. Its checkout is the actual main branch tracking origin/main.
- Other Android branch checkouts are not automatically authorized workspaces. Do not switch test/common/provider sessions to another branch or create sessions without a concrete instruction.
- Backend/web/infra/docs repositories and the backend snapshot remain read/search only. No mutations, Git changes/fetch, builds, tests, installations, generators or services there. No organization-parent/global setting changes or external writes through symlinks/scripts. Figma/Notion remain read-only, including comments/status. Include these boundaries in every delegated prompt.
- Keep secrets, caches and runtime receipts out of Git using the project .gitignore. Keep shared instructions, skills, sanitized examples and confirmed API contracts versioned.

## Review and integration

1. Record task, exact files, owner and completion criteria in the assigned Android worktree before implementation. user-feature files are excluded without a new explicit assignment.
2. Review the diff and scope. Codex reviews Claude implementation; a replacement follows fallback-policy.md and must preserve independent acceptance.
3. Run only checks actually present in the Android project. Report changed files, results, unrun checks, mocks and unresolved product/API decisions. Missing Gradle/app code is not a successful build.
4. Propose common/provider changes to test through a reviewed PR or an explicitly assigned integration operation. Never silently cherry-pick, merge, overwrite another worktree or resolve conflicts destructively.
5. Both developers propose their changes to integration. Jointly verify the shared result, then propose integration to main. No direct main/test/integration push, automatic merge, force push, arbitrary branch deletion or release action under this policy. Initial publication of the new integration branch and its setup policy is the only setup exception. Remote branch protection has not been configured by this documentation.

## Orca structure

main, integration, personal test, common and provider have separate Orca cards. integration was created from main, with no personal test merge and no agents. Its setup does not reassign current sessions or authorize application implementation. Read shared-integration-policy.md for the joint workflow. The main card checks out main; the common/provider cards retain their prefixed branches. There is no new user or confirmation-team worktree. Orca card lineage does not imply permission to merge or change Git branches.

branch-policy.json is an observed structure snapshot and operating policy, not an OS permission boundary or automatic enforcement. Re-enumerate Orca after a restart; do not use saved terminal handles as liveness evidence. Follow fallback-policy.md for quota, outage, ownership and recovery exceptions.
