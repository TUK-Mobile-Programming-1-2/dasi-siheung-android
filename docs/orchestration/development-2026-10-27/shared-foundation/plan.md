# Shared foundation handoff preparation

User requested three-AI discussion before starting preparation for Kim Yeji.
Existing sessions only: Codex coordinator owns synthesis and task records;
Claude owns claude.md technical review; Antigravity owns antigravity.md adoption
review. No overlapping writes. Further implementation ownership is assigned only
after review. Existing uncommitted password recovery files remain untouched.

Proposed outcome: a minimal core-ui/core-data handoff and verifiable build guide
prepared entirely in test; no direct write, checkout or merge in user/integration.
The open PR5 contains all test work and must not be described as core-only.
No new feature modules or shared bottom bar are implemented for Kim Yeji.

All writes and shell cwd stay inside this assigned Android test worktree.
Other Android worktrees and backend/web/infra/docs are read/search only; no
mutations, Git changes/fetch, builds, tests, installs, generators or services
there. Figma/Notion/Google Docs read-only including comments/status. No parent/
global settings or external writes through symlinks. No new sessions/agents,
commits, pushes, merges, deployments, user feature edits or branch changes.

Acceptance: three actual opinions with conflicts resolved, exact reusable files
and dependency limitations, safe import instructions preserving recipient work,
and an actual standalone core build if a bundle is chosen. Evidence must clearly
separate local readiness from user-branch integration or independent visual QA.
