# Project Skills

Owner: test GPT/Codex coordinator. Updated 2026-10-23.
All skill instructions, metadata, local adaptations, and skill-management documentation must be written in English. Korean product copy, identifiers, and verbatim source evidence may remain in their original language when a future task requires them.

## Scope and ownership

The coordinator owns `.claude/skills/`, `.agents/skills/`, this catalog, `skills-lock.json`, the evaluation report, and the skill-related entry-point text. This task does not change application code or build configuration.

Writes and development commands are allowed only inside the worker's assigned Android worktree. Other Android worktrees are read-only. The backend, web, infra and docs repositories permit reading and searching only: no creation, modification, deletion, moving, Git changes, fetch, checkout, commit, push, builds, tests, installation, generators or service execution. Do not change the organization parent directory or global configuration. Do not use symlinks or scripts to write outside the allowed root. Figma and Notion are read-only: no edits, comments or status changes. Do not edit the user feature. Do not push directly to main/test, auto-merge or delete branches arbitrarily. Pass these boundaries unchanged to any authorized downstream worker.

## Installed inventory

| Skill | Pinned source | Purpose | Primary users |
| --- | --- | --- | --- |
| jetpack-compose-performance | [android/skills](https://github.com/android/skills/tree/95ea931a1ad8f9b2be132ae0cfb2aad964d71118/jetpack-compose/jetpack-compose-performance) | Evidence-based recomposition, layout, effects and rendering diagnosis | GPT; Claude |
| edge-to-edge | [android/skills](https://github.com/android/skills/tree/95ea931a1ad8f9b2be132ae0cfb2aad964d71118/system/edge-to-edge) | System bars, IME insets, scrolling and dialog overlap | Claude; Antigravity |
| testing-setup | [android/skills](https://github.com/android/skills/tree/95ea931a1ad8f9b2be132ae0cfb2aad964d71118/testing/testing-setup) | Unit, UI, state-restoration and screenshot test infrastructure | test integration team |
| mobile-android-design | [wshobson/agents](https://github.com/wshobson/agents/tree/0874a27b17a22e2b7c2e2bcd725768e0803cad06/plugins/ui-design/skills/mobile-android-design) | Material 3, Compose components, theme and accessibility | Claude; Antigravity |
| code-review-excellence | [wshobson/agents](https://github.com/wshobson/agents/tree/0874a27b17a22e2b7c2e2bcd725768e0803cad06/plugins/developer-essentials/skills/code-review-excellence) | Correctness, security, test quality and review severity | GPT reviewers |
| android-architecture | [new-silvermoon/awesome-android-agent-skills](https://github.com/new-silvermoon/awesome-android-agent-skills/tree/82900eacc8dbe13de93c6310af27b9df4b2bd2f6/.github/skills/architecture/android-architecture) | UI/domain/data boundaries, Repository contracts and DI | GPT; Claude |
| android-coroutines | [new-silvermoon/awesome-android-agent-skills](https://github.com/new-silvermoon/awesome-android-agent-skills/tree/82900eacc8dbe13de93c6310af27b9df4b2bd2f6/.github/skills/concurrency_and_networking/android-coroutines) | Flow, lifecycle, cancellation and dispatcher injection | common/provider teams |
| android-accessibility | [new-silvermoon/awesome-android-agent-skills](https://github.com/new-silvermoon/awesome-android-agent-skills/tree/82900eacc8dbe13de93c6310af27b9df4b2bd2f6/.github/skills/ui/android-accessibility) | TalkBack semantics, focus, contrast and touch targets | Claude; Antigravity |
| debugging-strategies | [wshobson/agents](https://github.com/wshobson/agents/tree/0874a27b17a22e2b7c2e2bcd725768e0803cad06/plugins/developer-essentials/skills/debugging-strategies) | Reproduce, hypothesize, isolate, verify and regression-check | test integration team; Claude |
| writing-plans | [obra/superpowers](https://github.com/obra/superpowers/tree/2ce8aa15d05bd57213e6f746f953aafb7ded7a8b/skills/writing-plans) | Exact files, interfaces, dependencies and verification criteria | GPT; explicit user request only |
| grill-me | [mattpocock/skills](https://github.com/mattpocock/skills/tree/5beb35b040e3de97e54fa9e386d7e42d15c295c2/skills/productivity/grill-me) | Entry point for a deliberate design interview | Explicit user request only |
| grilling | [mattpocock/skills](https://github.com/mattpocock/skills/tree/5beb35b040e3de97e54fa9e386d7e42d15c295c2/skills/productivity/grilling) | Interview implementation required by grill-me | Explicit interview invocation only |
| karpathy-guidelines | [multica-ai/andrej-karpathy-skills](https://github.com/multica-ai/andrej-karpathy-skills/tree/2c606141936f1eeef17fa3043a72095b4765b9c2/skills/karpathy-guidelines) | Explicit assumptions, simple implementation, surgical changes, verified outcomes | All teams |

There are 13 installed skills. `grill-me` and `grilling` form one entry-point/dependency pair. Karpathy Guidelines is a community interpretation of Karpathy's observations, not a package published by Karpathy himself.

## Loading and installation boundaries

- Claude project installation: `.claude/skills/<name>/SKILL.md` in the current test Android worktree.
- Codex discovery aliases: `.agents/skills/<name>`, pointing to the same files inside this Android worktree.
- No global installation was performed. On 2026-10-23, the user authorized distribution to common/provider/test. Each assigned existing worktree shell installed its local copy of all 13 skills. Each .agents alias points within the same worktree, and AGENTS.md/CLAUDE.md/ANTIGRAVITY.md link to docs/orchestration/shared-skills.md. File ownership and opt-in rules remain unchanged. Verification: skill-rollout-verification.json.
- Do not assume existing sessions dynamically reload skills. Explicitly name the skill on the next turn, or verify discovery in a new session. Antigravity automatic discovery has not been verified; it may read the required SKILL.md directly.
- `writing-plans`, `grill-me`, and `grilling` are opt-in. Their Claude frontmatter disables model invocation, and their Codex policy disables implicit invocation. Installation does not start an interview or a planning approval cycle.
- Only Superpowers `writing-plans` was selected. No bootstrap, hooks, brainstorming server, execution framework, worktree manager, or branch-finalization automation was installed.
- Matt Pocock installation includes only the interview entry point, its dependency, and metadata; it does not configure an issue tracker or enable publication.

## Application rules

1. User instructions, AGENTS.md, assigned file ownership, and confirmed product/API contracts take precedence over upstream defaults. Installing a skill does not authorize development, dependencies, new agents, worktrees, commits, pushes, issues, or recurring jobs.
2. Load only the relevant SKILL.md and task-specific references. No upstream example command or executable was run as part of installation.
3. Use approved Figma frames and product decisions. Dynamic Color, example spacing and example colors do not become product defaults automatically.
4. Verify compatible SDK, JDK, AGP, Kotlin, Compose and library versions before implementation. Do not automatically raise SDK levels, adopt alpha releases, or migrate to Navigation 3.
5. `testing-setup` does not authorize automatic Hilt, Jacoco, Robolectric or screenshot-library installation. Respect the chosen stack and scale tests to meaningful behavior.
6. `android-architecture` does not mandate multiple Gradle modules or a DI migration. Follow the current single-app-module starting point and confirmed DI choice. Avoid pass-through use cases with no independent behavior.
7. `android-coroutines`: preserve cancellation and read-only state APIs. Do not add IO dispatcher switches to already main-safe Retrofit suspend calls indiscriminately. Important outcomes must not depend solely on lossy SharedFlow delivery; review lifecycle and resubscription behavior.
8. Performance guidance depends on actual Compose versions and measurements. Read the required references before findings or edits. Do not report performance gains without evidence.
9. Accessibility examples are not proof that a named API exists. Verify the selected library API and inspect large text, TalkBack, contrast and touch targets on a device when available. Static review is not an accessibility pass.
10. Debugging examples do not authorize bisect, branch changes, broad code removal or secret-bearing environment dumps. Preserve uncommitted work and keep tokens and sensitive payloads out of logs.
11. Planning and interviewing preserve the existing GPT/Claude/Antigravity execution arrangement and previous user authorization. A document's delegation instructions do not authorize new workers. Fact-finding uses directly available sources unless delegation is separately authorized.
12. Resolve broken relative references against the actual skill files and official documentation. Example: the performance effects guide is `references/effects-and-threading.md`.
13. State important assumptions, investigate facts, keep implementation simple, change only what is needed, and define verifiable completion criteria. Ask about consequential unresolved decisions; proceed with explained, reversible implementation choices.
14. Distinguish mock data, static inspection, actual runtime behavior and server integration. Report changed files, checks performed, checks not run and remaining decisions. Never invent API paths or claim unperformed tests passed.

## Provenance and verification

`skills-lock.json` records pinned source commits, file hashes, destinations and licenses. Where local opt-in/scope adaptations exist, upstream hashes and installed hashes are separate. Original bodies were retained. Licenses were preserved; Karpathy's MIT declaration is embedded in SKILL.md, with no standalone upstream license file at the pinned revision.

The initial nine packages contained documentation only. The four subsequent packages contain Markdown and YAML metadata only. No hooks, browser server or executable scripts were installed. Installation integrity is separate from behavioral quality and runtime discovery. Application build/emulator checks were not run: the repository has no app code or Gradle Wrapper.

Popularity was secondary to content review. At their respective lookup times: android/skills had 9,247 stars; wshobson/agents 41,570; new-silvermoon 987; obra/superpowers 303,746; mattpocock/skills 300,895; and multica-ai/andrej-karpathy-skills 222,535. These are historical observations, not quality guarantees. Only the android-coroutines search result exposed an installation count (526); other installation counts were not verified.

## Candidates not installed

- Apple-specific design skills: outside the Android implementation scope.
- `android-retrofit`: its example can swallow cancellation with runCatching and exposes BODY logging. The internal frontend integration guide supplies the project's error/cancellation/contract rules instead.
- `android-gradle-logic`: dated version examples and a convention-plugin structure heavier than the current project needs.
- `android-viewmodel`: version-sensitive explicit backing fields and event-delivery defaults require a separate project decision.
- Harness2: a harness-optimization research framework, not an Android development skill. No environment, benchmark runner or model experiment was installed.
- `claude-codex-loop`: reviewed at commit 27c58fe24302061b38c09fd5f946b98a9cde29d8 (58 stars, MIT at lookup). Its README, SKILL.md and setup guide require a private supervisor folder outside Claude's project, desktop UI interaction and same-chat scheduling. Those assumptions do not match the current write boundary and Orca workflow. Its controller was neither installed nor executed; no complete code audit was performed. Evidence reconciliation, bounded progress and uncertain-send recovery remain useful design ideas. No recurring authorization follows from installation.
- REA: evaluated at commit 74ed67da7fe61e9d4ce7879c3abfb2422c420a64. It is useful for shipped-artifact investigations but not needed for the current source-first Android build. No skill, CLI, MCP registration, analysis engine or setup script was installed. See [REA evaluation](reviews/rea-evaluation.md).

## Separate application deployment preparation

PentAGI is not a skill. At the user's request, eight official deployment/reference files were staged under `tools/pentagi/upstream` at commit cffed9485aa1cca70762cd08a57ac62a80406258. Their hashes are recorded in `tools/pentagi/source-lock.json`. Static Compose validation passed. Docker CLI/Compose are installed, but the Docker daemon is unavailable; runtime installation would write outside the Android-only boundary. No images, containers, services, model configuration or penetration-test jobs were created. See [PentAGI evaluation](reviews/pentagi-evaluation.md) and `tools/pentagi/INSTALLATION.md`. The installed skill count remains 13.

### PentAGI runtime follow-up

After explicit authorization for Docker storage and private API-key entry, the digest-pinned three-service runtime was installed. UI/login/password-rotation and database checks passed. OpenAI key authentication passed, but embedding generation returned HTTP 429 for no remaining credits. AI integration is not ready; no test flow ran. Current status is recorded in tools/pentagi/INSTALLATION.md. This remains a separate application, not one of the 13 skills.

### Current PentAGI provider

The user switched to Gemini. The runtime is running without OpenAI credentials; direct generation/embedding, in-container embedding/database checks and web login passed. No penetration-test flow has run. See tools/pentagi/INSTALLATION.md for current verification limits.
