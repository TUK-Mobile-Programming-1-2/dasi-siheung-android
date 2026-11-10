# PentAGI Evaluation and Installation Status

Owner: test GPT/Codex coordinator. Date: 2026-10-23.
Requested scope: evaluate PentAGI and install what is possible within the assigned Android worktree.
Changed files: tools/pentagi deployment preparation, this report, and the project tooling catalog entry. No Android source/build files, sibling repositories or global settings were changed.

## Assessment

PentAGI is a self-hosted multi-agent penetration-testing application, not an Android implementation skill. The upstream README describes autonomous task planning, Docker-based security tooling, multiple model providers, PostgreSQL/pgvector persistence and optional observability/knowledge-graph services.

Project fit is low for the current new-app development stage. It may be useful later for a separately scoped API/security assessment, but does not replace Kotlin/Compose implementation, Android lint, unit/UI tests or mobile-specific code review. The report is based on upstream documentation and Compose configuration, not a complete source audit or independent security evaluation. Marketing statements about isolation were not treated as verified guarantees.

## Installation result

A pinned set of upstream deployment files was placed under tools/pentagi/upstream with licensing notices and file hashes. A local English installation status document describes the runtime requirements and current blockers. No skill entry was added because this is an independent application.

Docker CLI and Compose are available; Docker daemon connection failed because its configured socket does not exist. Starting the daemon and pulling/running containers would write outside the Android-only root. No OS, global tool or Docker runtime changes were made. No existing agent credentials were repurposed. Runtime installation and end-to-end operation remain incomplete.

No security test was initiated and no backend, web, infra, docs repository or external endpoint was selected as a target.

## Sources

- https://github.com/vxcontrol/pentagi/tree/cffed9485aa1cca70762cd08a57ac62a80406258
- Pinned README.md, docker-compose.yml, .env.example, installation_configuration.md and worker_node.md in tools/pentagi/upstream.
- Exact file identities: tools/pentagi/source-lock.json.

## Runtime follow-up

The user subsequently authorized Docker storage use and provided a key through the private local .env. The three core services were installed and started with digest-pinned images and a loopback-only UI. Authentication, password rotation and a second local login passed; OpenAI model listing returned 200. Database/extension/table checks passed, but the embedding request returned 429 with no remaining API credits. The limited provider check was cancelled after that quota result. No test flows or attacks ran. Installation is complete; usable AI/embedding integration remains blocked on API credits. See tools/pentagi/INSTALLATION.md for current status.

## Gemini follow-up

The user supplied a Gemini key through the ignored .env. Direct generation and embedding returned HTTP 200. The runtime was recreated without OpenAI credentials, using googleai embeddings. In-container etester passed database, extension, table, single-query and multi-document embedding checks with 3072-dimensional vectors. UI and rotated-password login passed after recreation. No security flow has been executed. See the current installation status for the bounded role-test result.

The bounded simple-role/basic check completed 7/9. Both failed cases returned Gemini HTTP 503 high demand, not key-authentication errors. Basic and streaming echo-function calls passed. The tester returned exit 0 despite these failures; no full-pass claim is made. The exact Markdown report is saved as tools/pentagi/gemini-role-test.md. No additional retry loop or security test was started.
