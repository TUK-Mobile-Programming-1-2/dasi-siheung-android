# Local Graphify setup

Owner: test GPT/Codex. User requested setup on 2026-10-27.
Upstream: https://github.com/Graphify-Labs/graphify (Apache-2.0 / MIT components).
Pinned source and version are recorded in `upstream.json`; runtime dependencies
are pinned in `requirements.lock`. The CLI and download/build caches remain in
`.cache/graphify/`, never in global tool settings.

Run `tools/graphify/setup` to restore with an existing Python >=3.10 and uv.
Run `tools/graphify/run build` to create the ignored `graphify-out/` graph.
Run `tools/graphify/run query "AuthRepository"` to inspect relationships.

The wrapper sets GRAPHIFY_BACKEND=none and uses --code-only. No API key or
semantic AI extraction is required. `.graphifyignore` excludes secrets, builds,
reference snapshots, tools, skills and documentation. Kotlin source is parsed
with tree-sitter; relationships can be incomplete for Compose, Hilt-generated
code and dynamic calls. This is an exploration aid, not build or security proof.
No MCP server, background watcher or automatic agent hook is enabled.
The English project skill is shared through .claude/skills and .agents/skills;
normal discovery is available on the next turn/session.

## View the generated graph

From the Android repository root on macOS:

```sh
open graphify-out/graph.html
```

This opens a local HTML file in your default browser. Search or select a node
to explore connections. The text summary is `graphify-out/GRAPH_REPORT.md`;
the machine-readable graph is `graphify-out/graph.json`. These are generated
local outputs and are intentionally excluded from Git.
