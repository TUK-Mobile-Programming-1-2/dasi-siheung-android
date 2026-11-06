# PentAGI Installation and Runtime Status

Owner: test GPT/Codex coordinator. Updated 2026-10-23.
Status: installed and running on Gemini; no penetration-test flow has been executed.

## Access

- URL: https://localhost:8443 (loopback-only).
- Initial administrator credentials were rotated; the new password is in .admin-credentials, mode 0600, excluded from Git. Do not print it in reports or chat.
- The local certificate is self-signed. Diagnostic loopback requests accepted it locally; no global trust store or external API TLS policy was changed.

## Configuration and provenance

- Pinned upstream revision: cffed9485aa1cca70762cd08a57ac62a80406258.
- Eight preserved official deployment/reference files: upstream/; hashes: source-lock.json.
- Runtime: compose.json; immutable image digests: runtime-images.json.
- Services: PentAGI, PostgreSQL/pgvector and scraper, under the dasi-pentagi Compose project.
- Runtime provider: Gemini; key is read from ignored .env (mode 0600).
- Embedding provider: googleai; model: gemini-embedding-001. PentAGI's tester returned 3072 dimensions.
- OpenAI credentials remain in the private local file but are not passed to the PentAGI container. No AI-session credentials were read or copied.
- PostgreSQL and scraper ports are not published. Only 127.0.0.1:8443 is bound on the host.

## Verification

- Compose configuration validation: passed.
- Docker runtime reachable: 29.7.2, aarch64, approximately 8 GB memory assigned.
- UI request and login with rotated administrator password: HTTP 200.
- Gemini model list: HTTP 200; available identities retained in gemini-models.json.
- Minimal direct generation using gemini-3.1-flash-lite: HTTP 200.
- Direct embedding using gemini-embedding-001 at 768 requested dimensions: HTTP 200.
- In-container etester: PostgreSQL connection, pgvector extension, embedding table, single-query embedding and two-document embedding all passed (3072 dimensions).
- Bounded ctester (Gemini simple role/basic group): 7/9 passed, including basic and streaming tool/function calls. Two tests returned provider HTTP 503 high-demand errors. The process exited 0 despite partial failures; the actual report, not the exit code, determines this result. No retry loop was started. Details: gemini-role-test.md. Other roles and multi-turn behavior remain unverified.
- Previous OpenAI authentication passed but actual embedding returned HTTP 429 for no remaining credits; the user chose Gemini instead. That earlier tester was terminated when switching providers.

## Authorized scope

The user explicitly authorized Docker storage outside the Android worktree. This exception covers engine startup and PentAGI runtime images, containers, networks and volumes, not sibling-repository changes, global AI credentials or selecting security-test targets. All project files remain inside the assigned test Android worktree. No organization parent or other repositories are mounted.

PentAGI itself has the approved Docker socket mount needed by its runtime. Nested worker socket mounting and NET_ADMIN are disabled. This is not proof of worker isolation, and no worker operation has been validated. ASK_USER=true is configured. No target, flow, scan or attack was created. User-supplied test scope is separate from installing the platform.

## Management

From the Android root:

    docker compose --env-file tools/pentagi/.env -f tools/pentagi/compose.json ps
    docker compose --env-file tools/pentagi/.env -f tools/pentagi/compose.json stop
    docker compose --env-file tools/pentagi/.env -f tools/pentagi/compose.json up -d

Do not print resolved Compose environments or inspect credential contents in tool output. Embedding-provider changes on a populated knowledge base require a separate data migration decision. No global tool settings or existing third-party Docker projects were modified.
