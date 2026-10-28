# Codex proposal

The current user branch has no Android module scaffold. Copying core directories
alone will not build; settings, root plugin declarations, version catalog,
Gradle wrapper and compatible local JDK/SDK are also needed. Copying current
app/settings unchanged pulls in feature-auth/provider and is not core-only.

Propose a deterministic local handoff bundle from committed source, containing
only root Gradle configuration, wrapper/catalog, core-ui and core-data. Generate
separate settings including just these two library modules and no Kakao repository.
No app, user screens, auth/provider feature modules, agent tooling, secrets,
local.properties, caches, reference repos or Git metadata. Bundle in ignored
.cache inside test; do not apply it to user or create a new Git branch. Keep a
portable English guide and manifest (revision and file hashes) in test. Have
Claude author preparation tooling after both reviewers respond; root validates.

Important limitations: core-data/Auth.kt contains shared role/auth contracts and
FAKE Hilt bindings; this does not deliver production auth. NetworkModule exposes
only ping, not a general authenticated API client. Debug URL is emulator-local
HTTP, release defaults to api.invalid. A consuming app must own its manifest and
narrow debug network policy; no broad cleartext exception should be added.
core-ui has eight DsType styles without an explicit bundled FontFamily (Figma
requires Noto Sans KR and has 17 styles), no shared bottom bar and no skeleton.
Existing components are reusable seeds, not a complete certified design system.

The recipient should reconcile build files and local commits before import,
compose her new modules with core-ui and necessary core-data entry points, and
own common navigation/UI while coordinating shared files with Lee Woojin.
Review/import into integration must be separately assigned. PR5 is a full test
proposal, not a core-only proposal. No branch split/merge is inferred here.
