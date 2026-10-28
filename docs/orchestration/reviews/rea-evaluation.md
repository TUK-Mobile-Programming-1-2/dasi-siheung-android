# REA Evaluation

Owner: test GPT/Codex coordinator. Date: 2026-10-23.
Decision: do not install for the current project stage.

## Sources reviewed

- Repository: https://github.com/morluto/rea
- Pinned revision: 74ed67da7fe61e9d4ce7879c3abfb2422c420a64 (observed with git ls-remote).
- README.md, package.json, docs/installation.md, and .agents/skills/reverse-engineer-anything/SKILL.md.
- README lookup displayed approximately 366,200 stars. This is not a quality or safety guarantee. The package manifest identified rea-agents 6.7.0; the skill metadata identified version 45. Main-branch documentation may differ from the published npm release.

## What it does well

REA provides CLI/MCP workflows for investigating packaged applications, native binaries and runtime behavior. Android capabilities include APK declarations, classes, decompiled methods and references using JADX/Java; APK signature inspection; and separate adb/resource-analysis workflows. Its evidence model distinguishes observed facts, inferences, incomplete coverage and unknowns. The skill explicitly excludes ordinary architecture analysis of a complete source repository.

## Fit for this project

Current usefulness: low. The current task is new Android development from product/design/API requirements, and there is no built APK to investigate. Source search, Gradle checks, Compose tests and adb QA are the immediate needs. Existing installed skills cover those needs more directly.

Future usefulness: potentially high for a specific authorized APK-only dependency investigation, packaged-resource discrepancy, signature inspection or native crash investigation. A concrete target and question should determine the required provider and installation scope.

## Installation implications

Skill-only installation supplies instructions, not functioning analysis tools. The default setup registers an MCP server and installs personal skills; Claude defaults write to global client configuration. Even the documented Claude local-scope route stores registration in the user's global configuration file. Those setup paths conflict with the current no-global-writes rule. Project-contained configuration might be designed for a future bounded task, but was not implemented or validated here.

The supported Node versions and optional providers vary by route. Deep APK code analysis requires the appropriate JADX/Java environment; resources, native binaries and runtime observation have separate prerequisites. No existing engine or complete host readiness was checked. No npm setup, doctor, package execution, installation script, target launch, MCP registration, instrumentation or system configuration change was performed. Runtime and static analysis correctness were not independently tested; this was a documentation/fit review, not a full code audit.

## Language and boundary checks

All 13 installed skill packages were scanned. No Korean text was found in their instructions, references or metadata. The catalog was translated to English, and an English-only authoring rule was added. Skill-related entry-point text was translated without replacing Android boundary instructions or changing product copy.

All local writes remain inside the assigned test Android worktree. Other worktrees and backend/web/infra/docs remain read-only. Figma and Notion were untouched. No agents, branches, hooks or recurring jobs were created.
