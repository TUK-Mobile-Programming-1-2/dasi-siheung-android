# Provider local attachment implementation — 2026-10-28

## Lease and scope (recorded before code writes)

Owner: existing provider Codex session, acting developer under the user's direct assignment.
Root: `/Users/woojin/orca/workspaces/dasi-siheung-android/provider` on `dldnwls07/provider`.
Baseline: clean worktree, no pending command in this session; `lsof` found no open handles on existing target source/test files. Canonical 2026-10-28 assignment states no concurrent Claude writer is assigned; this session is the sole provider source writer. Independent review/assembly belongs to test coordinator later.

Exact files leased:
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderData.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachments.kt` (new)
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/AndroidProviderAttachments.kt` (new)
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachmentUi.kt` (new)
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderPresentation.kt` (new)
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModelTest.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachmentsTest.kt` (new)
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachmentStateTest.kt` (new)
- This report/lease only. Module Gradle changes are not planned.

Acceptance: real content URI and measured metadata replace mock flags; separate proposal MIME/size policies; bounded cancellable IO and sampled preview; cancellation preserves draft; removals and restored/revoked URI access are safe; saved state contains no file bytes/bitmap; local-selected wording never implies upload; host presentation contract remains network-free and equipment categories unchanged; meaningful policy/ViewModel tests added.

Boundaries: no app/core/build root/catalog edits, no other worktree writes, no reference execution, no endpoint/DTO/client duplication, no secrets, no installs/new workers, no commit/push/PR/merge. Temporary/cache output stays under own `.cache`. No root scaffold or copied common source. Library-only Gradle execution is unavailable; tests must be reported unrun unless a permitted existing independent tool can execute them without a scaffold.

Sources read: own AGENTS/model guidance/orchestration README and shared-skills catalog; canonical 2026-10-28 assignment, requests, current frontend guide; pinned main ec8b4a7619a70df70a6d57d3bfa068168c01e5ce OptionsResponse/OptionItem and unmerged c60df286 UploadPolicy. Source-confirmed contracts are not live deployment proof; old HTTPS GETs returned404. No upload controller exists.

## Implemented slice

- `ProviderAttachments.kt`: serializable content-URI/name/MIME/measured-size/kind/access metadata, main-safe reader seam and constant-memory signature/size validation. Actual reads stop at the category limit + 1 byte even for absent, negative or dishonest size metadata. Separate unmerged proposal rules: SPACE_PHOTO JPEG/PNG/WEBP <=10*1024*1024; SPACE_PROOF PDF/JPEG/PNG <=20*1024*1024. MIME claims must match the detected signature when supplied (generic octet-stream/unknown is sniffed). Display names are plain sanitized text; file extensions are not trusted. Headers are a local filter, not a security certificate.
- `AndroidProviderAttachments.kt`: ContentResolver query/read on an injected IO dispatcher using `runInterruptible` and cancellation checks; all cursors/streams close with `use`. Image bounds must decode and match MIME. Previews use bounded streams and power-of-two sampling to roughly <=512px per axis. Bitmap references live only in the visible lazy photo cards, not saved state/ViewModel; never recycle a published bitmap while Compose can draw it.
- `ProviderAttachmentUi.kt` + `ProviderScreens.kt`: route-level OpenDocument/OpenMultipleDocuments launchers survive wizard-step changes and rotation. Separate proof/image selection; actual metadata, local preview, individual remove, retry/check and cancel controls. Picker cancellation is a no-op. Status explicitly says locally selected/not uploaded; size/type limits are labelled proposal, upload/API pending. Existing registration layout/tokens are used, controls have >=48dp targets and accessible status/preview descriptions. No PDF rendering and no arbitrary photo-count policy.
- `ProviderData.kt` + `ProviderViewModel.kt`: mock attached/count fields replaced by proof/photo metadata. Validation batches apply atomically; cancellation/failure preserves the old draft; removal/exit invalidates late results. Reselecting a URI refreshes its metadata without duplicates. Same URI used for proof and photo has independent removal. Restoration marks all references NeedsCheck; resume/retry and final simulation re-read the source, and revoked/deleted/changed-invalid files become Unavailable with metadata retained. Final submission stays a FakeProviderRepository local simulation.
- URI ownership: only temporary picker read access is used. No persistent grant is taken/released, no external file is copied/deleted, and no shared host grant is revoked on removal. Restoration is not proof of ongoing access or long-term storage.
- `ProviderPresentation.kt`: network-free host code/label + NotRequested/Loading/Content/Error + retry contract. Current fields have no approved server-option mapping, so no new dropdown/field is rendered or bound. Equipment Included/Extra/Bring/Unknown remains exactly unchanged; no Facility replacement, recommendation rule, Options DTO, HTTP/session/client or core-data dependency was added.

## Tests and actual checks

1. **PASS — 7 pure policy JUnit tests** in `ProviderAttachmentsTest.kt`: separate MIME policies, exact 10/20MiB limits and +1 byte, unknown/negative/dishonest sizes, actual byte measurement, signature/MIME mismatch, invalid schemes, sanitized names, cancellation and stream closure. Generated streams keep fixture memory constant. These validate local fixtures only.
2. **PASS — direct Kotlin compiler check** of `ProviderAttachments.kt`, `AndroidProviderAttachments.kt`, `ProviderPresentation.kt` against the installed Android SDK37 jar and bundled coroutines. This is a limited source/API compile, not a standalone Gradle/module/app build.
3. **PASS — scope/whitespace/source checks**: `git diff --check`, new-file trailing whitespace check, exact 11 source/test/report paths, no staged changes, HEAD still `0521bbc716f6e200ab06a5bf489ee636c377ab08`, module/root/shared source untouched, no scaffold/Wrapper added, no network or core-data imports, old mock attachment fields removed, Equip unchanged, AI setup still Git-ignored.
4. **PASS — reference integrity**: UploadPolicy/OptionsResponse/OptionItem read-only cached bytes match manifest SHA-256. Main source ref ec8b4a7619a70df70a6d57d3bfa068168c01e5ce; storage proposal ref c60df2860a4da48ab2c3bf3154f03a1e769e2340 remains unmerged.
5. **Added, NOT RUN — 8 attachment ViewModel tests** in `ProviderAttachmentStateTest.kt`: cancelled/failed selection, explicit IO cancellation, late result after removal/exit, atomic batch and duplicate reselection, restore/revocation, metadata-only serialization, final-submit permission recheck, cancellation during recheck, and independent proof/photo URI references (some cases share one test). Existing `ProviderViewModelTest.kt` registration fixtures were adapted to real metadata/reader injection; those tests are also unrun in this slice.

Execution used installed tools only: Android Studio JBR/Kotlin compiler, SDK android-37.0/android.jar, bundled JUnit and an already cached Hamcrest jar read from the existing provider cache. No old verify-harness Gradle/scaffold/source was executed or copied. The first JUnit invocation could not start because Hamcrest was absent from its classpath; adding the existing local cached jar resolved it, and the actual 7 tests then passed. Compiler emitted JBR/Jansi/Unsafe tool warnings, no source errors.

Reproduction inputs/command vectors and outcomes are recorded in ignored `.cache/provider-attachments-2026-10-28/checks.json`; outputs `policy-tests.jar`, `android-adapter.jar` and compiler temp files are under that same cache. Each compiler/runner command set GRADLE_USER_HOME, ANDROID_USER_HOME, TMPDIR, XDG_CACHE_HOME inside provider `.cache`, plus JVM java.io.tmpdir. No global install/configuration or dependency download was performed.

## Unrun verification and remaining gaps

- No root settings.gradle.kts/Wrapper/app exists here. Full Gradle compile, lint, ViewModel/Compose tests and app assembly were not run. No common scaffold was copied and test worktree was not written. Coordinator must independently review and assemble this library into test before app verification.
- System picker result delivery/rotation/process restoration, real revoked/deleted/cloud document providers, sampled image decoding on device, large-font/TalkBack/contrast and UI screenshots are **unverified**. The SDK compile does not exercise Android runtime behavior.
- Cancellation is cooperative and interruptible where the provider supports it; an external provider's non-interruptible blocking call can remain until it returns. Byte reads/decoder inputs are bounded, and cancelled/stale jobs cannot replace selections. Provider-specific blocking/revocation behavior still needs device tests.
- Persistent app-relaunch drafts are not implemented; saved metadata does not persist a read grant or file data. No camera capture or PDF renderer was added.
- No upload/space endpoint, multipart part name, URL, presigned contract, Supabase client/key, remote approval or storage privacy/expiry guarantee is introduced. UploadPolicy is an unmerged proposal, not a deployed guarantee; deployment remains unverified (historical origin GET404). No backend code was executed, and no production or credential requests were made.
- Common owns Options/API/session work. Host choice mapping/field adoption waits for approved design/space contracts; no account or shared navigation scope was expanded.

Changed versioned scope remains the 10 Kotlin source/test files listed in the lease plus this report (11 files total). Module Gradle/README/app/core/root files are unchanged. Changes are **uncommitted**, ready for independent coordinator review; no commit/push/PR/merge/deploy or lifecycle message with old Dispatch IDs was performed.

References: [Android document access](https://developer.android.com/training/data-storage/shared/documents-files) and [ContentResolver](https://developer.android.com/reference/android/content/ContentResolver) for picker access lifetime, URI permission loss, queries and streams.
