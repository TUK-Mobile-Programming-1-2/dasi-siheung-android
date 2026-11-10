# Shared Android Development Skills

Owner: the assigned worktree team. Authorized by the user on 2026-10-23.
All 13 canonical skills are installed locally in .claude/skills; .agents/skills
contains aliases to those same local files. Instructions and metadata are English.
Read the canonical test-worktree docs/orchestration/skills.md for application
constraints. Its source commits and hashes are in skills-lock.json there.

Use only skills relevant to assigned common/provider/test tasks. writing-plans,
grill-me and grilling remain opt-in. Existing team/file ownership takes precedence.
Do not create sessions, branches, commits, pushes or dependencies automatically.
Write and run development commands only inside this assigned Android worktree.
Other worktrees and backend/web/infra/docs are read-only: no mutations, Git changes,
builds, tests, installation, generators or services there. Do not change parent
directories or global settings. Never use symlinks/scripts to write outside the
allowed root. Figma/Notion are read-only; no editing, comments or state changes.
Do not edit the user feature, push directly to main/test, auto-merge or delete
branches arbitrarily. Forward these boundaries to every authorized worker.

PentAGI remains a single test-worktree deployment, not a branch skill. Never copy
tools/pentagi, API keys, .env, administrator credentials or Docker state here.
This installation did not change Git branches, application code or build settings.
Runtime auto-discovery in an already-open agent is unverified. Name the skill
explicitly on the next turn or verify it in the next normally started session.
