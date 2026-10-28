# Codex configuration remediation

User frontend remediation authorization: 2026-10-26. Single-writer lease in fix-plan.md. Only current Android personal test worktree changed; no Git commit/merge/push.

Changed app/src/debug/AndroidManifest.xml to use debug-only res/xml/network_security_config.xml: default cleartext denied; exact emulator-host exception 10.0.2.2, no subdomains. This preserves local ping over HTTP while preventing unrelated HTTP destinations in platform-policy-aware clients. Release has no debug policy resource/manifest reference.

app/build.gradle.kts validates the optional Kakao native SDK key as empty or 32 hex digits before Java generation. Values are never echoed in validation errors. This addresses build string interpolation safety; APK extraction remains possible by design for public native client configuration. Package/keyhash restriction remains external/unverified.

core-data/build.gradle.kts validates explicitly supplied release API origins: HTTPS scheme, hostname, no userinfo/query/fragment/control characters or generated-Java string delimiters, trailing slash. Default https://api.invalid/ preserved until real production origin is confirmed. This is not release readiness certification or backend connectivity.

Actual checks (fix-config-checks.json): parsed policy assertions passed; offline Gradle help with https://example.invalid/api/ exit0; http origin and credential-bearing https origin rejected with expected sanitized message. Full tests/build/lint/manifest checks run after implementation settlement and recorded separately. No .env edits, credential writes, new dependency installations or external repo operations.
