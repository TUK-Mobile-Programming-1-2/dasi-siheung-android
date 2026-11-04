# Shared first-development integration

Effective: 2026-11-04. Read branch-policy.md first; its QA-only test rule takes precedence over historical personal-development wording.

- Lee Woojin implements assigned work and repairs test findings in common/provider, validates there, commits and pushes the team branch, and opens a reviewed PR targeting test.
- test executes functional tests and writes reports only. Application fixes and new executable test infrastructure are authored in common/provider, never directly in test. After an authorized PR merge, test retests the merged revision.
- Kim Yeji retains ownership of user features and her development branch. The orchestra does not edit them without explicit assignment.
- Both developers propose reviewed results to integration for joint acceptance. Only jointly verified integration is proposed to main through a reviewed PR and an explicit merge/release instruction.
- No direct main/test/integration push, automatic merge, destructive conflict resolution, force push, arbitrary branch deletion or develop creation. This policy is not an instruction to publish or merge existing changes now.
- Each writer stays in the assigned Android worktree; one writer per file. integration work requires an assignment naming the exact files and writer. Keep secrets, caches and runtime receipts out of Git using the project .gitignore. Other repositories and external design/planning sources remain read-only for Android workers. No global or organization-parent changes. Propagate these rules to delegates.
- Report actual revision, evidence, checks and results, unrun checks, mock limitations and unresolved decisions. Preserve existing WIP. Policy documentation is not remote branch protection.
