# Android model routing and operating policy

Effective 2026-11-03. This policy supersedes historical role/model tables and cross-family implementation fallbacks. It does not expand repository, feature, GitHub, or device authority. All instructions and metadata are in English.

## Routing

| Work | Normal | Escalated | Trigger |
| --- | --- | --- | --- |
| Source code and tests | Claude Sonnet 5.5 medium | Opus 5.5 high | Multiple modules, state/lifecycle changes, two failed focused attempts |
| Independent code analysis | GPT-6.1-Sol high | Sol xhigh | Races, API/state contracts, ambiguous failures |
| Device interaction and runtime QA | GPT-6.1-Terra xhigh | Same model | One controller per device; preserve data |
| Security review | Gemini 4 Argon medium | Argon high | Auth, tokens, PII/location, file/URI grants, network trust, exported components, acceptance |
| Read-only GitHub/status/formatting | Gemini 3.8 Flash low | Flash medium | PR preparation or explicitly authorized remote writes |

These are project routing choices, not benchmark claims. Exact IDs and availability evidence are in model-routing.json and rebalancing-2026-11-03/model-inventory.json. Argon and Flash encode effort in the model ID; do not append an unsupported effort flag. Native Claude Sonnet/Haiku and alternative Codex models are not automatic substitutes. max/ultra are not defaults and automatic delegation is prohibited.

## Roles and flow

Codex coordinates and analyzes; Claude is the only routine source/test writer. Reviewers write their assigned reports only. A narrow, reversible orchestration configuration edit belongs to the coordinator. Each common/provider worktree has one implementation owner and one independent Codex reviewer. Security and GitHub workers are shared on demand in test, not duplicated per feature. Figma/Docs/Notion checks are task roles, not permanent extra teams. Keep at most three active workers beyond the coordinator; a task being queued is preferable to duplicate writers.

Flow: scoped task and file lease -> Claude implementation/tests -> independent Codex review -> Argon review whenever any security trigger applies -> Claude corrections -> independent recheck of the exact revision -> authorized Flash GitHub action -> coordinator evidence summary. A model-generated approval never replaces actual build/device results. Remote issue creation, comments, push, PR, merge and deploy require existing explicit authorization; a role assignment does not grant it. main/test direct push and automatic merges remain prohibited.

Every dispatch states task ID, assigned worktree/files, model and effort, source revision/hash, acceptance checks, report destination, forbidden actions and capacity status. No task begins if ownership or model is unknown. Check model on the actual session; configured, observed and successful inference are separate facts.

## Boundaries

Write/develop only inside the worker's assigned Android worktree and explicit file lease. Other Android worktrees and backend/web/infra/docs/pinned backend are read/search only: no creation, edits, deletion, Git mutation/fetch, builds/tests/install/generation/services. No organization-parent/global settings changes or symlink escapes. Figma, Notion and Google Docs are read-only. Preserve user-feature ownership and existing WIP. No new agents/branches/worktrees just because a skill suggests them. Device controller remains exclusive; never uninstall or clear user data to solve signature mismatch.

## Recovery

Quota exhaustion: checkpoint, stop the exhausted capacity, record provider error/reset if given. No account/key rotation, duplicate sessions or retry loop. Pending requested review remains pending. Model mismatch: stop, do not silently substitute. Transient idempotent failures: at most two retries respecting Retry-After. Ambiguous writes: inspect receipts first. Role handoff needs proof previous writer stopped and no child writes, lease release and successor acknowledgement. Codex can investigate read-only while Claude is unavailable, but does not automatically write code. Missing Argon blocks security-critical acceptance. Missing Flash permits preparation and already authorized coordinator read-only checks, not automatic external mutation.

## Current rollout

The roster records selected existing terminals and their unverified capacity/model status. Redundant terminals are parked logically, not killed: restored 'done' or an idle prompt does not prove no child process exists. Do not erase sessions/WIP. No global model defaults are modified. New policy is read at next dispatch; delivery/acknowledgement evidence is recorded separately. This is a project operating policy, not an installed autonomous scheduler.

## Sonnet, Opus and conversation checkpoints

Latest user refinement: ordinary source/test implementation uses Claude Sonnet 5.5 medium (low only for trivial, bounded edits). Escalate to Opus 5.5 high for ambiguous architecture, multi-module changes, difficult concurrency or explicitly authorized subagent coordination. Codex remains the independent code reviewer. Opus self-analysis does not replace independent acceptance. Delegation inherits the same worktree/file boundaries, worker limit and single-writer rule; no automatic new persistent Orca sessions, branches or worktrees. Native model picker/account support must be verified before dispatch; catalog exposure through Antigravity alone is not native Claude invocation proof.

For large conversations, first write docs/orchestration/checkpoints/<task-id>.md inside the assigned worktree: user constraints, exact revision/WIP/file owner, completed/pending work, actual checks/artifacts, unresolved risks, next action, child commands/device leases and pending remote side effects. Prefer supported in-session compaction. A specifically requested reset/replacement must stop the previous writer and child writes, release its lease and have the successor read/acknowledge the checkpoint. Never discard source changes or app data, remove credentials, or delete all saved histories automatically. This preference authorizes the workflow, not indiscriminate session/history deletion. Context reset cannot bypass account quotas. No global settings are changed.
