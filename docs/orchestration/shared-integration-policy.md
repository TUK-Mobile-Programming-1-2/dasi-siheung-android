# Shared first-development integration

Owner of this setup: test GPT/Codex coordinator, explicitly requested by the user.
Setup ownership: branch creation and this policy file only. No app implementation, worker launch, existing-branch merge or release is assigned.

## Branch flow

- Lee Woojin develops common/provider changes in the existing assigned worktrees and consolidates his work in the personal test branch.
- Kim Yeji develops user pages in her own development branch. The orchestra must not modify her user feature or branch without an explicit instruction.
- Both developers propose reviewed changes to the shared integration branch. Neither developer's personal branch is the shared acceptance baseline.
- Run joint first-development checks in integration. Only the verified integration result is proposed to main through a reviewed PR and an explicit release/merge instruction.
- integration started from main, not from the personal test branch. Creating it does not mean personal work has been merged or verified.

## Boundaries and gates

Use only the explicitly assigned Android worktree. Other Android team worktrees are read-only; the integration workspace is authorized for this setup only until an integration task assigns exact files and a writer. No agents were assigned or launched here.
Backend/web/infra/docs repositories and backend snapshots are read/search only: no file mutation, Git changes/fetch, build, test, installation, generators or services. No organization-parent or global-setting changes, including indirect external writes through scripts/symlinks. Figma and Notion are read-only, including comments/status. Propagate these boundaries to every worker.

One active writer per file. Record ownership, acceptance criteria and actual test evidence before integrating. Do not overwrite dirty changes, automatically merge, force push, delete branches or create develop. No direct main/test/integration push during normal development: propose reviewed PRs. The initial integration setup publication is the explicit exception needed to make this new shared branch available to both developers.

No API assumptions, mock-as-live claims or independent self-approval. Report changed files, checks performed and their results, unrun checks and unresolved decisions. This documentation is not a GitHub branch protection rule. Existing test/common/provider sessions remain where they are; do not migrate them automatically.
