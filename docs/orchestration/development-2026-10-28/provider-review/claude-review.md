# Provider review — local attachments + region/facilities/building-use choices (2026-10-28)

Reviewer: Claude Opus 5.5 (claude-opus-5-5[1m]), independent reviewer, not the implementation owner.
Method: `code-review-excellence` skill and its references (severity labels, checklists), plus Android coroutines/lifecycle/accessibility guidance as relevant.
Write lease: this file and `claude-recheck.md` only. No provider source edits, builds, tests, Git mutations or network calls were made.

## 1. Inputs and integrity

- Snapshot: `docs/orchestration/development-2026-10-28/provider-review/snapshot/` (14 files).
- I recomputed SHA-256 for all 14 files. Every snapshot file matches `manifest.json`, and every live provider file at `/Users/woojin/orca/workspaces/dasi-siheung-android/provider/<same path>` matches too (snapshot == live at review time).
- Reports I read: `provider/docs/orchestration/reports/provider/codex.md` and `space-options-provider.md`.
- Live provider state I read (read-only): HEAD `0521bbc`. It has 4 modified tracked files (ProviderData/Screens/ViewModel/ViewModelTest) and 9 untracked new source/test files, all inside the reviewed set. Nothing is staged.
- Host reference I read (read-only): the test worktree `app/src/debug/.../ProviderPreviewActivity.kt` calls `ProviderRoute(onExit = …)` with defaults, so the default ViewModel with the real reader is the path in use. The catalog has `lifecycle = 2.11.0` (provides `LifecycleEventEffect`), `activity = 1.13.0` and `composeBom = 2026.09.00`.
- Line numbers below are **original snapshot file:line**. Paths are relative to `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/` unless noted.

## 2. Verdict

**Request changes (small).** I found no Critical or High defects. Two Medium issues should be fixed before integration. They share one root cause: the `ON_RESUME` recheck re-reads every file on every resume and blocks wizard steps that do not use attachments. Everything else is Low, a nit, or a scoped gap. The core attachment safety design (content-URI only, bounded IO, revision-guarded stale results, metadata-only saved state) and the choice-field contract are sound.

## 3. Findings

### 🟡 M1 [important] Resume recheck silently disables "다음" on steps 0–2 and 4, which have no attachment UI, progress or cancel

- Evidence:
  - `ProviderScreens.kt:91`: `LifecycleEventEffect(ON_RESUME) { viewModel.recheckAttachments() }` runs on every resume, on any screen and at any wizard step.
  - `ProviderViewModel.kt:217-233`: `recheckAttachments` sets `attachmentBusy = true` while it re-reads every attachment.
  - `ProviderViewModel.kt:269`: `nextStep` returns early `if (s.submitting || s.attachmentBusy)` for **every** step. `stepError(0..2)` does not read attachments at all (`ProviderData.kt:90-104`).
  - `ProviderScreens.kt:537-538`: `DsPrimaryButton(..., enabled = !state.attachmentBusy, ...)` on every step.
  - The busy indicator and the "파일 확인 취소" control exist only inside `LocalAttachmentSection`, which is rendered only on step 3 (`ProviderAttachmentUi.kt:108-117`, `ProviderScreens.kt:516`).
- Trigger:
  1. On step 3, select a 20 MiB PDF proof plus several photos. A slow or cloud document provider makes this worse.
  2. Tap 이전 back to step 0 or 1.
  3. Switch to another app and return, or open and dismiss any activity.
  4. The full re-read starts. "다음" is disabled with no explanation, no progress and no cancel on that step until every file has been re-read.
  - Same on step 4: the button is disabled, and step 4 has no progress or cancel either.
- Impact: The wizard stalls for no visible reason on steps whose validation does not depend on attachments. For accessibility, the button is announced as disabled with no reason.
- Minimal correction: Gate on attachment work only where it matters.
  - `nextStep`: `if (s.submitting || (s.attachmentBusy && step >= 3)) return`.
  - Button: `enabled = !(state.attachmentBusy && step >= 3)`.
  - Optionally show the existing busy caption on step 4. Step 4's final submit re-reads everything anyway (`ProviderViewModel.kt:282`).
  - Fixing M2 also mostly removes this trigger, but M1 still applies after a process-death restore.

### 🟡 M2 [important] Every ON_RESUME re-reads all selected files and re-decodes every preview; total IO is unbounded and repeats on picker cancel

- Evidence:
  - `ProviderScreens.kt:91` calls `recheckAttachments()` on every resume.
  - `ProviderViewModel.kt:244-254` calls `inspectAttachment` for the proof and for **every** photo. Each call goes through `AndroidProviderAttachments.inspect`, which:
    - reads the whole stream up to the limit (`AndroidProviderAttachments.kt:45-47`, up to 20 MiB proof / 10 MiB per photo);
    - opens it again for an image-bounds decode (`:48-53`, `:110-113`).
  - On completion it bumps `attachmentVersion` (`ProviderViewModel.kt:227`). That version is a `key` for every `PhotoPreview` (`ProviderAttachmentUi.kt:164`), so every visible preview is opened and decoded again (`AndroidProviderAttachments.kt:77-85`). That is about 3 opens per photo per resume.
  - The guard at `ProviderViewModel.kt:219` skips the recheck only while busy, submitting or empty.
- Trigger:
  - Tap "현장 사진 선택" and cancel the system picker. `selectAttachments` returns early on the empty list (`ProviderViewModel.kt:171`), then ON_RESUME re-reads everything.
  - Returning from any other app does the same.
  - The photo count is intentionally uncapped, so the cost grows linearly with the selection. Each cycle also triggers M1.
- Impact: Repeated multi-MiB reads (battery, cloud provider downloads, data use for cloud-backed documents) on routine resumes. Per-file IO is bounded, but total IO per resume is not.
- Minimal correction:
  - On resume, recheck only when something actually needs it: `if (draft.proof?.access == NeedsCheck || draft.photos.any { it.access == NeedsCheck })`. This can be a small `recheckAttachments(onlyIfNeeded = true)` variant or a check in the effect.
  - Revocation of already-validated files is still caught before the local submit by `checkedAttachments(snapshot)` (`ProviderViewModel.kt:282-288`), and the manual "선택한 파일 다시 확인" button stays.
  - Optionally bump `attachmentVersion` only when the checked list differs from the current one.
- If the owner wants resume-time revocation detection for LocalSelected files, a lighter alternative is a metadata-only check: `query`/`openFileDescriptor`, without a full read or decode. That is a design choice and should be stated in the fix report.

### 🟢 L1 [low] Cancellation can surface as `LocalAttachmentException` or `null` instead of `CancellationException`

- Evidence:
  - `LimitedInput.read` throws `InterruptedIOException` when the thread is interrupted (`AndroidProviderAttachments.kt:120`, `:126`). Provider streams can also throw it once `runInterruptible` interrupts the IO thread.
  - `runInterruptible` converts only `InterruptedException`. `InterruptedIOException` is an `IOException`, so it reaches `catch (_: IOException)` and becomes `LocalAttachmentException` in `inspect` (`:61-62`) or `return null` in `preview` (`:94-95`).
- Trigger: Cancel (`cancelAttachmentSelection`, `removeAttachment`, `saveDraftAndExit`, scrolling a preview off screen) while `imageBounds`/`decodeStream` is blocked in a read.
- Impact today: masked. `selectAttachments`/`recheckAttachments` discard late results through the `attachmentRevision` guard (`ProviderViewModel.kt:189`, `:226`). In `checkedAttachments` the next `inspect` call hits the cancelled job and throws a real `CancellationException`. `produceState` writes `null` into a disposed producer. This is still a latent trap for any future caller without a revision guard (for example a real upload flow).
- Minimal correction: Add `context.ensureActive()` as the first statement of the `IOException` (and `SecurityException`) catch blocks in `inspect` and `preview`, so cancellation always propagates as cancellation.

### 🟢 L2 [low/perf] `LimitedInput.skip` skips byte by byte on an unbuffered provider stream

- Evidence: `AndroidProviderAttachments.kt:132-137` loops `read()` once per skipped byte. `ContentResolver.openInputStream` streams are usually unbuffered `FileInputStream`/`AutoCloseInputStream`, so each byte can be a syscall. The platform `BitmapFactory` stream adaptor forwards decoder skips to `InputStream.skip`.
- Trigger: A decoder skipping large metadata segments (for example a JPEG APP segment or PNG ancillary chunks). Not runtime-measured, so this is **plausible**, not confirmed.
- Impact: Possible slow bounds or preview decodes on IO threads. Correctness and the byte budget are not affected.
- Minimal correction: Skip by reading into a small scratch `ByteArray` through the bounded `read(ByteArray, …)` override and return the number of bytes actually read.

### 🟢 L3 [low/a11y] Attachment status is attached to a non-focusable container and repeated as text

- Evidence: `ProviderAttachmentUi.kt:136-138` sets `.semantics { stateDescription = status }` on a plain `Column` (not merged, not focusable), and `:148` also renders `Text(status)`.
- Impact: TalkBack either ignores the container `stateDescription` or reads the status twice, depending on traversal. This is cosmetic: the visible status text is already readable.
- Minimal correction: Drop the container `semantics { stateDescription }`, or use `semantics(mergeDescendants = true) { }` so each card reads as one unit with the remove button still separate.

### 🟢 Nits / suggestions (non-blocking)

- N1 `ProviderViewModel.kt:43`: A host that constructs `ProviderViewModel(repo)` itself and passes it to `ProviderRoute(viewModel = …)` silently gets `UnavailableAttachmentReader`, so every pick fails with "파일을 다시 선택해 주세요". The current host uses the default, so this is not live. Suggest a one-line KDoc on `ProviderRoute.viewModel` saying a custom VM must pass `AndroidProviderAttachments(context.applicationContext.contentResolver)`.
- N2 `ProviderPresentation.kt:29`: The malformed-payload error says "다시 시도해 주세요" even when the host gave no `onRetry`, so no retry control is shown (`ProviderChoiceUi.kt:94`). The copy can be neutral.
- N3 `ProviderChoiceUi.kt:67,75`: During Loading/NotRequested/Error, a valid restored code shows as "미확인 코드: X" with the warning "현재 목록에서 확인하지 못했어요". That is technically true but alarming during a normal load. Suggest showing the warning only when `shown is Content`.
- N4 `ProviderScreens.kt:489-492`: On step 1 the facilities field renders above the step's display headline ("비품 제공 조건을…"), which inverts the visual hierarchy. Not Figma-verified anyway (authorized). Consider placing it after the Equip rows or giving it its own heading.
- N5 `ProviderViewModel.kt:219`: If a picker result lands while restored items are still NeedsCheck (only possible after the user cancelled a recheck), those items stay NeedsCheck until the next resume or a manual "다시 확인". The manual control covers it. No change required.

## 4. Scoped gaps (not defects)

- G1 Saved-state size: `SpaceDraft.photos` metadata grows without limit, as authorized (no count cap). Each entry is roughly a URI plus a name of up to 200 characters plus Java-serialization overhead. Several hundred photos could approach the Binder `onSaveInstanceState` limit (`TransactionTooLargeException`). No cap is requested. Document it as a known ceiling, or later move draft storage off the Bundle when real drafts exist.
- G2 A picker result that is still being inspected when the process dies is dropped, because `attachmentBusy` and the job are not persisted. The draft itself survives. Acceptable for a local slice. Document it.
- G3 There are no Robolectric or instrumentation tests for `AndroidProviderAttachments` (real `ContentResolver`, revoked grant, cloud provider, decode bounds) and no Compose UI tests for the choice dialogs or attachment section. The owner's report already lists these as unverified.
- G4 There is no test that `nextStep` on steps 0–2 works while `attachmentBusy`. That is the regression test for M1.
- G5 SavedState classes have no `serialVersionUID`. This is harmless within one install; add it before real draft persistence exists.

## 5. Checked and accepted (evidence-based)

- **Content URI access/permissions/release:**
  - Only `content://` URIs with an authority are accepted (`ProviderAttachments.kt:37-42`), and the check runs twice (VM `:236` and the reader).
  - Only the temporary picker grant is used. No `takePersistableUriPermission`/`releasePersistableUriPermission` is called, and nothing is copied or deleted.
  - `SecurityException` becomes a friendly error (`AndroidProviderAttachments.kt:59-60`).
  - Cursors and streams are closed with `use` (`:36`, `:45`, `:82`, `:112`).
  - Removal only drops the reference, which is correct for temporary grants.
- **Bounded IO/magic/size:**
  - Reads stop at limit + 1 byte regardless of the declared size (`ProviderAttachments.kt:60-70`).
  - A declared oversize is rejected before any read (`:55`).
  - JPEG/PNG/WEBP/PDF signatures are checked, and the MIME claim must match unless it is octet-stream (`:72-80`).
  - Bidi and control characters are stripped from names, which are capped at 200 characters (`:81-82`).
  - The VM re-validates the reader output's kind, size range and MIME (`ProviderViewModel.kt:238`).
  - Photo and Proof policies are separate (`ProviderAttachments.kt:9-12`).
- **Cancellation/races:**
  - `attachmentRevision` plus `cancelAttachmentWork` prevent late results from re-adding a removed file or undoing an exit (`ProviderViewModel.kt:180`, `:189`, `:226`, `:256-260`).
  - Batches are applied all or nothing (`:178-185`).
  - `CancellationException` is rethrown in the VM and reader catch blocks.
  - Edits, choice selection, attachment selection and removal are blocked during submit (`:156`, `:171`, `:199`).
- **Process death/draft restore:**
  - Saved state holds metadata only, and `forRestore()` marks it NeedsCheck (`ProviderData.kt:83-86`).
  - Step 3 blocks anything that is not LocalSelected (`:105-110`).
  - The final simulation re-reads all files before `repo.submit` (`ProviderViewModel.kt:282-288`).
- **Leaks/preview:**
  - The reader holds the `applicationContext` resolver, so there is no Activity leak (`ProviderAttachmentUi.kt:52-53`).
  - Bitmaps live only in visible `LazyRow` items through `produceState`, are sampled to roughly 512 px or less with bounded input, and are recycled only when never published (`AndroidProviderAttachments.kt:79-90`).
- **Optional host choices:**
  - Each group has its own independent presentation, state and retry (`ProviderPresentation.kt:19-22`, `ProviderScreens.kt:84-86`).
  - Empty content becomes `Empty`, and blank or duplicate codes become `Error`. This also prevents a duplicate-key crash in `LazyColumn` (`ProviderPresentation.kt:25-33`, `ProviderChoiceUi.kt:113`).
  - Retry appears only when a callback exists and the group is not Content or Loading (`ProviderChoiceUi.kt:94`).
  - NotRequested is never presented as success.
- **Code preservation/stale labels:**
  - Only codes are persisted. Labels are resolved at display time, unknown codes stay visible and removable, and nothing is auto-selected or remapped (`ProviderPresentation.kt:35-54`).
  - Old mock wording ("모의 첨부", "올려요") is gone.
  - The "업로드 안 됨" and "로컬 모의" labels are explicit (`ProviderAttachmentUi.kt:105-107`, `:132-134`, `ProviderScreens.kt:528-537`).
- **Single/multi select:**
  - Region and building use use `selectable` + `Role.RadioButton` and close on choice. Facilities use `toggleable` + `Role.Checkbox`, with clear-all.
  - Touch targets are 48 dp or larger (`ProviderChoiceUi.kt:115-121`).
  - No requiredness or max-count rule was added (`ProviderData.kt:90-112` unchanged for steps 0–2). A 100-item fixture is tested.
- **Equip:** `Equip` enum unchanged (`ProviderData.kt:65`, diff-confirmed). Facilities are a separate `Set<String>`.
- **Navigation:**
  - The route-level launchers survive step changes.
  - `back()` and `saveDraftAndExit` cancel attachment work.
  - Picker results are accepted only on Register.
- **Final submit:** still `FakeProviderRepository` local simulation, with the toast saying "기기 안에서만 모의로" (`ProviderViewModel.kt:289-293`).
- **API compatibility:**
  - `ProviderRoute`'s first four parameters keep their order and defaults, and the new parameters are trailing with defaults, so source calls stay compatible.
  - Signatures read against catalog versions: `LifecycleEventEffect` (lifecycle 2.11), `OpenMultipleDocuments`, material3 `AlertDialog` named params, `toggleable`/`selectable`. **Not compiled by me.** Compose compilation and Gradle tests remain unrun, as the owner also reports.
- **Tests:** I read the 3 new and 1 adapted test files. Their assertions follow the code paths they claim, though I did not execute them:
  - `ProviderAttachmentStateTest`: 8 tests.
  - `ProviderChoiceStateTest`: 3 tests.
  - `ProviderPresentationTest`: 7 tests.
  - `ProviderAttachmentsTest`: 7 tests.
  - `ProviderViewModelTest`: positional `SpaceDraft(...)` arguments were re-checked against the new constructor order (`…, negotiable, proof, photos`).

## 6. Requested fix scope for the provider owner

1. Required: M1 (step-aware busy gate in `nextStep` and the primary button) plus a regression test (G4).
2. Required: M2 (resume recheck only for NeedsCheck, or a lighter resume check, with the choice stated in the fix report), plus a test that a resume with all-LocalSelected attachments does not invoke the reader.
3. Recommended: L1 (`ensureActive()` in the IO catch blocks) and L2 (buffered skip).
4. Optional: L3 and N1–N4.

I have not run any build or test, and nothing here is live API or device evidence.

READY_FOR_FIX
