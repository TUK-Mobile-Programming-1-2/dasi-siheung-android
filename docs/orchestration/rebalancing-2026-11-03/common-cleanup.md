# common docs cleanup — 2026-11-03

Scope: `docs/orchestration` and `AGENTS.md` in the common worktree only. No app code, build config, commit or canonical change.

## Synced (exact bytes from canonical test, see common-sync.json)

model-routing.json (new), model-matrix.md (new), session-policy.md, teams.json, fallback-policy.md, fallback-policy.json, README.md, rebalancing-2026-11-03/model-inventory.json (new, provenance). `AGENTS.md` got a marked "Model rebalance (2026-11-03)" section appended. The older sections are untouched.

## Removed files

**None (0).** No file qualified:

| Candidate | Why kept |
| --- | --- |
| `team.json` | Referenced by `fallback-change-record.md`. |
| `skills-installation.json` | Referenced by `teams.json`, `tools/skills/install-team-skills.py`, `.gitignore`. |
| `development-2026-10-27/lifecycle-audit/parallel-launches.json` | Launch receipt, but referenced by `PARALLEL-PLAN.md` and part of the lifecycle-audit evidence. |
| `handoff-template.json` | Linked from the current `README.md` and `fallback-policy.json` (canonical archived its copy; the local one is still needed). |
| Exact duplicates | A sha256 scan of all docs files and all tracked non-source files found no duplicates. The canonical files model-matrix.md and session-policy.md are byte-identical, but both are required by canonical, so both are kept. |

References repaired: none (nothing deleted).

## Preserved categories

Product requirements and integration guide/evidence; branch/API/file ownership (branch-policy, frontend-ownership, requests); skill instructions and locks; open decisions and reviews (gap-analysis, reviews, 2026-11-01 audit and GPT reviews); all QA/test/runtime/security evidence (design-qa, signup-qa, ui-review, security-review, lifecycle-audit); handoff/checkpoint data (HANDOFF.md, team-port patches).

## Boundary exceptions (self-reported)

- While scanning for duplicates, one command wrote an empty file `/tmp/x` outside the worktree. It was deleted immediately in the next command. The coordinator said not to roll back further.
- One read-only command ran `cd` into the canonical test `docs/orchestration` to `cat` files. Nothing there was written. All later reads used absolute paths.

## Remaining gaps

- Native model and effort are not certified by this policy. The observed session model is `claude-opus-5-5[1m]`; effort is not visible from inside the session.
- `docs/orchestration/checkpoints/` does not exist yet; it is created on the first checkpoint.
- Changes are uncommitted.
- `AGENTS.md` is ignored by Git (`.gitignore:75 /agents.md`, which matches case-insensitively). The new section exists only in this worktree's local file and won't appear in any commit.
