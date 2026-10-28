# Frontend remediation assignment

User authorized frontend-fix work after the three-agent review on 2026-10-26. Work only in personal test Android root. No commits/merges/pushes or other repository mutations.

Single writer leases:
- Claude: core-data/src/** (Auth.kt, System.kt and tests), feature-auth/src/**, feature-auth/build.gradle.kts only if existing test dependencies needed, feature-provider/src/** Kotlin and tests (no assets), app/src/debug/java/**/MapCheckActivity.kt, app/src/main/java/**/MainActivity.kt for role navigation only. Own implementation report fixes-claude.md.
- Codex: app/src/debug/AndroidManifest.xml and app/src/debug/res/xml/network_security_config.xml; build configuration validation as needed (app/build.gradle.kts, core-data/build.gradle.kts), fix evidence/reports. Never edit Claude leased files until accepted settlement.
- Antigravity: report only fixes-antigravity.md after code is stable. No code writes.

Implement confirmed frontend fixes: duplicate auth/role guards with failure/cancellation reset; persistent fake-auth label and truthful OTP helper; client reject missing/expired/mismatched-phone challenge without inventing server OTP/cooldown policy; MapView finish; live backend test explicit opt-in plus finite timeouts; generic network result errors without response payload; provider step bounds/full validation, prevent draft edits during submit, avoid stale load replacing mutation results where practical. Meaningful tests for state behavior. Do not add real endpoints or pretend client checks implement server authorization/rate limiting. Do not add arbitrary password truncation, undocumented rejection enum or speculative limits. No blanket FLAG_SECURE/backup policy without product need; retain as release hardening decision.

Codex: debug Network Security Config denies cleartext by default, permits only 10.0.2.2. Verify release source isolation. Validate native SDK key format safely without printing it; release URL must be HTTPS when explicitly configured, no invented production address. Keep existing placeholder behavior for ordinary debug/lint workflows; explicit production release readiness remains pending.

Acceptance: unit regression tests, debug build/lint, processed release manifest, parsed network policy assertions, independent source review. Emulator smoke where available/capable, otherwise mark unverified. All temp/cache under this root .cache; Codex alone runs builds.

Boundaries for every worker: cwd assigned Android test root; writes only named leased files. Other Android worktrees and backend/web/infra/docs are read/search only, no create/edit/delete/move/Git state/fetch/checkout/commit/push/build/test/install/generator/services. Organization parent/global config/Figma/Notion/Google Docs read-only. No symlink/script escape or secrets output/copy. No nested workers, model/account changes, production scans or backend services.

Post-settlement coordinator lease: AuthViewModels.kt comment-only correction from live Google Docs recheck. Signup password policy is confirmed (8–20 chars, English letters/digits/special, differs from ID); login preserves the provided credential and does not truncate it. No auth behavior changes under this lease. USR-02 remains Kim Yeji scope; no provider/common map implementation dispatched.
