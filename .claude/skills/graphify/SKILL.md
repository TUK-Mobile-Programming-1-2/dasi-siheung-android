---
name: graphify
description: Build and query a local Kotlin/Android code relationship graph for architecture exploration and change impact analysis.
---

# Graphify for this Android worktree

This is a project-scoped adaptation of Graphify Labs Graphify 0.9.96.
Run commands from the assigned Android test worktree only:

- Install or restore: `tools/graphify/setup`
- Build or refresh the code graph: `tools/graphify/run build`
- Query: `tools/graphify/run query "AuthRepository"`
- Explain: `tools/graphify/run explain "SignupViewModel"`
- Trace: `tools/graphify/run path "SignupViewModel" "AuthRepository"`
- Impact: `tools/graphify/run affected "AuthRepository"`

Read `tools/graphify/README.md` for scope and limitations. Generated results live
in ignored `graphify-out/`. Rebuild after code changes; validate graph claims
against actual source and tests. A missing edge is not proof of no dependency.

Use the wrapper: it disables LLM backends and restricts extraction to local code.
Never run upstream global installation, hook registration, cloud upload, semantic
extraction, watchers, or cross-repository indexing as part of this skill. Do not
read credentials. Honor `.graphifyignore`, assigned file ownership, and AGENTS.md.
Other Android worktrees and backend/web/infra/docs remain read-only; this skill
never grants permission to run tools there. Do not create agents, branches,
commits, or pushes automatically.
