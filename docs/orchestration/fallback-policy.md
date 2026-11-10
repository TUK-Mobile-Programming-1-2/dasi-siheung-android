> Current precedence (2026-11-03): model-routing.json and session-policy.md supersede older role/model assignments and automatic cross-family implementation fallbacks. Historical task records remain evidence only.

# Exception recovery and role handoff

Owner: test coordinator. Machine-readable companion: `fallback-policy.json`.
This is an operating policy for supervised sessions, not an installed automatic failover service. It does not activate a handoff or certify current session availability. `teams.json` defines team membership, assigned models and write roots; enumerate live sessions before selecting a replacement.

## Invariants

- Write only inside the replacement's existing assigned Android worktree and explicitly assigned files. Other team worktrees are read-only. Backend, web, infra, docs repositories and the pinned backend snapshot are read/search only: no file mutations, Git changes/fetch, builds, tests, installations, generators or services. Organization parent folders and global settings must not change. Do not escape through symlinks or scripts.
- Figma and Notion remain read-only, including comments and status. Preserve the user-feature exclusion, existing branches, no direct main/test pushes, no automatic merge and no arbitrary branch deletion. Pass these boundaries in every delegated prompt.
- Use existing sessions and approved assigned models. This policy authorizes bounded role reassignment, not new sessions, agents, accounts, API keys, paid endpoints, model substitutions or global defaults. PentAGI credentials and API capacity are separate and are not orchestration fallback credentials.
- Exactly one writer owns each file. An unavailable or unresponsive session is not proof it stopped writing. Confirm a stop acknowledgement with no outstanding command, or termination and completion of its child processes. If this cannot be established, freeze overlapping writes and escalate to the user.
- Never fabricate a review, tool connection, model identity, quota reset time, successful build or live API result. Mock checks remain mock checks.

## Replacement order

| Unavailable role | Eligible existing replacement | Limit |
| --- | --- | --- |
| Codex coordinator / contracts / integration | Same-team Claude, after a recorded handoff | May coordinate and perform assigned checks in its own worktree. Only test Claude acting as test coordinator may maintain canonical test orchestration records. No cross-worktree writes. |
| Claude implementation / integration fixes | Same-team Codex, after a recorded file assignment | Only the assigned implementation files; arrange an independent review. Latest model routing and explicit authority in session-policy.md take precedence. |
| Antigravity UI / accessibility / acceptance review | Same-team Codex, then Claude, who did not author the change | Requires actual screenshot, emulator/browser and relevant connector capabilities. Self-checks do not count as independent acceptance. |
| Figma / Notion / document confirmation | Another existing member of that confirmation team | Original source access and required skills are prerequisites. Without them, record the check as blocked. |
| Both Codex and Claude unavailable | Antigravity may record evidence and read-only triage | No implementation, integration or coordinator write authority. Pause affected development and report to the user. |
| All eligible reviewers or all providers unavailable | No replacement | Preserve the checkpoint and report the blocked work to the user. Resume only when an eligible session returns. |

Availability alone does not confer capability. Check the actual model, worktree, tools, source access, remaining capacity and conflict with authorship. A session in another worktree cannot inherit write authority here. Another session using the same provider/account may share the same exhausted quota; do not cycle through sessions to evade limits.

## Exception handling

| Trigger | Required response |
| --- | --- |
| Context window nearly full | Checkpoint before exhaustion; use supported compaction in the same session. If recovery requires a replacement session, obtain separate authorization. This is distinct from account quota exhaustion. |
| Token, usage, daily quota, credits or budget exhausted | Stop calls to the exhausted capacity, record the actual error and any provider-reported reset, then select an eligible different available provider only where session-policy.md routing and explicit authority allow it; otherwise the work stays pending. No account rotation, purchased capacity or credential changes. |
| Transient rate limit (429) | Classify the response first. For an idempotent read only, allow at most two retries, waiting at least 2 then 10 seconds and honoring a longer Retry-After. If reset is long, checkpoint and defer instead of blocking the coordinator. Quota/funds errors must not be retried as transient throttling. |
| Provider 5xx / timeout / network outage | At most two retries for idempotent reads with the same delay policy. For a write, dispatch or other ambiguous side effect, inspect the receipt and resulting state before retrying. Then hand off or mark blocked. |
| Authentication / permission / revoked access | Stop the affected operation and report the missing access. Never copy credentials, switch accounts or broaden permission. Other independent authorized work may continue. |
| Model unavailable or tool incompatible | Record the requested and observed model/tool. Use an eligible existing session retaining its approved model and required capabilities. Do not silently substitute a model or API. |
| Session crash, disconnect or stale terminal handle | Re-enumerate, inspect output and outstanding processes, checkpoint recoverable state. Do not equate idle with completion or blindly resend a task. |
| Build/test failure or repeated implementation failure | Keep the failing evidence, identify a concrete cause, and assign a focused diagnosis to an eligible peer. After two unsuccessful fix-and-check cycles for the same failure, escalate with evidence instead of repeating unchanged attempts. |
| Missing API / SDK decision / Figma / Notion / emulator | Mark the dependent check blocked or unverified; preserve confirmed contracts. Record external change proposals in Android requests.md. Do not invent APIs, install unapproved dependencies or claim visual acceptance. |
| Conflicting edits / dirty files / unknown writer / ambiguous dispatch | Freeze affected files, capture diff and command receipts, establish ownership with the active writer. Do not reset, discard, overwrite, auto-merge or duplicate dispatch. |
| Boundary breach or suspected secret exposure | Stop affected commands, avoid reproducing secrets in logs, record sanitized evidence and notify the user. Do not modify another repository or rotate credentials without explicit authorization. |
| User stop / cancellation / task change | Stop affected work and outstanding commands safely. A fallback must not revive canceled work. Preserve a checkpoint and follow the latest scope. |

## Handoff protocol

1. Detect and classify the failure using sanitized evidence. Inform the user of the affected task and intended replacement; no approval is needed for an eligible bounded transfer under this policy.
2. Checkpoint task status, acceptance criteria, assigned files, diff/hashes, commands and results, unfinished checks, pending side effects and actual source/model/tool availability. Never store secrets or private reasoning.
3. Establish that the previous writer and outstanding processes have stopped. Until then, only non-overlapping read-only investigation is allowed.
4. Select an eligible existing replacement and independent reviewer. For test coordinator failure, test Claude may record its acting assignment after confirming the previous coordinator stopped. Other team coordinators record events only in their own worktrees; the test coordinator later consolidates them.
5. Write an event based on `handoff-template.json` under the assigned worktree's `docs/orchestration/fallback-events/`. Record the exact file lease and replacement acknowledgement before writes. A send receipt alone is not acknowledgement or proof of execution. If no eligible recorder exists, report the block to the user without starting writes.
6. Resume only the checkpointed authorized scope. Validate changes with actual available commands; report changed files, passed/failed/unrun checks and remaining decisions. Preserve independent acceptance requirements.
7. When the original worker recovers, it stays read-only until the acting owner reaches a safe checkpoint and explicitly transfers ownership back. Record release, acknowledgement and the new owner. Never allow automatic simultaneous resumption.

If the previous session died before checkpointing, reconstruct from files, diffs, receipts and process state; mark missing evidence unknown. Do not infer completion from a terminal being idle. Handoff records are coordinator-maintained instructions, not an OS lock; verify live ownership before every transfer.
