# Parallel memory verification plan

User authorization: parallel Claude Opus 5.5 and GPT 6.1 sessions to verify the
suspected map memory leak. Model identifiers and effective launch receipts must
be recorded; do not silently substitute models.

Coordinator: GPT test coordinator, current test Android worktree only.
Claude runtime owner: exclusive adb interaction with emulator-5556; output only
.cache/lifecycle-audit/parallel-claude/ and parallel-claude.md in this directory.
GPT independent reviewer: no emulator mutation or adb sampling during Claude's
run; output only .cache/lifecycle-audit/parallel-gpt/ and parallel-gpt.md here.
Coordinator owns this plan, launch receipts and PARALLEL-RESULTS.md.

No production source edits, Gradle/config/dependency changes, commits, pushes,
branches, new worktrees, global settings or additional delegated sessions.
Preserve all existing WIP. Other Android worktrees and backend/web/infra/docs
repositories are read-only (no Git changes/fetch, build/test/install/service).
Figma/Notion/Google Docs read-only. No symlink escapes or secret output.

Acceptance: controlled clean-process comparisons, exact APK/serial/PID and
single-map stack verification, equal timing and teardown waits, Java/native/PSS
separation, suitable heap/native evidence if feasible, and independent review.
Memory growth alone does not prove a leak; incomplete cases remain unverified.

Launched on Run run_b3ca467855d6: runtime task task_16a42475bb2e / dispatch ctx_2a43fe4383ac, effective claude-opus-5-5; independent review task task_6f6ca0d0afbc / dispatch ctx_d1da0f8a3606, effective gpt-6.1-sol. See parallel-launches.json. Both starts observed turn-start and accepted input. Runtime worker acknowledged emulator lease. Existing test Claude was notified through its own Run run_3a8148217c92 to avoid concurrent device operations. Its earlier install/navigation test explains a plausible source of the prior uncontrolled task/PID change.
