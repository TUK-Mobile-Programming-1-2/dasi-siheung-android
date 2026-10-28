# Provider space options — 2026-10-28

## File lease (before this slice's edits)

Owner: existing provider Codex session, sole acting writer under the latest direct user assignment. No outstanding command or additional source writer is assigned in this session. Root: provider worktree on dldnwls07/provider. Existing local attachment WIP is preserved; baseline file hashes are in ignored `.cache/provider-space-options-2026-10-28/baseline.json`.

Exact files for this slice:
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderData.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderPresentation.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderChoiceUi.kt` (new)
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderPresentationTest.kt` (new)
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderChoiceStateTest.kt` (new)
- This report only. No module/root Gradle, catalog, app/core, attachment IO/UI/test or other worktree edits.

Acceptance: three separately injected code/label/loading/error/empty/retry groups; source-compatible optional ProviderRoute parameters; optional region/building-use single selection and facilities multi-selection with no invented count constraint; codes survive back/saved-state restoration; unknown codes are visible and removable without implicit remapping; final local review shows labels/codes; Equip and local attachment behavior remain intact; no endpoint/client/DTO duplication, live mutations, commit/push or extra workers.

UI assumptions authorized by user: region and building-use are single choice, facilities multiple choice; all optional until space-create contract confirms requiredness. New fields are functional additions without Figma parity claims. Default host must show options unavailable/unconnected, never fixture success. Options deployment remains unverified.

Read: own AGENTS/model/shared-skill/orchestration instructions, canonical frontend guide (including source-contract update) and local Android architecture/accessibility/Karpathy guidance. Common mapping report is read-only and does not block this UI contract.

## Implemented behavior

- Region and building-use fields are in registration step 0 (basic information); facilities multi-select is in step 1, separately from the existing Equip provision/cost inputs. All three are optional. No maximum selection rule or production enum/default value was added.
- Each group has its own presentation state/retry handler. NotRequested visibly says unconnected/unavailable; Loading, Error and Empty have distinct text, and retry is offered only when the host provides a callback. Content(emptyList()) normalizes to Empty, not usable loaded choices. Blank/duplicate codes or blank labels become an explicit presentation error, never first/last-item resolution.
- Selection dialogs use server-supplied labels and codes, radio roles for singles and checkbox roles for facilities, >=48dp rows/actions, current Ds typography/colors and status live regions. New fields are user-authorized functionality, **not Figma-verified additions**. Dialog checkboxes update the draft immediately; closing the dialog keeps those selections.
- Draft stores only `regionCode: String?`, `facilityCodes: Set<String>`, `buildingUseCode: String?` (defaults null/empty). Current host labels are resolved at display time; they are not persisted in place of codes. No automatic selection on load/retry/empty/error/unknown restoration occurs.
- Unknown/stale codes remain visible as `미확인 코드: <code>`, with individual remove and facility clear-all actions available even when lookup fails. Unknown values do not silently map to another code or first item. They do not create a new requiredness/validation rule; final local simulation can preserve them and visibly show their unresolved status pending a real space contract.
- Existing SavedStateHandle draft storage and forRestore() copy preserve the new codes while attachment metadata is still marked NeedsCheck. Back navigation and submit snapshot guards remain intact. Final review shows labels with exact codes (or explicit unknown codes) for all three groups; final submit remains local FakeProviderRepository simulation.

## Exact public adapter signatures

Package: `com.dasisiheung.android.feature.provider`.

```kotlin
data class ProviderChoice(val code: String, val label: String)

sealed interface ProviderChoiceState {
    data object NotRequested : ProviderChoiceState
    data object Loading : ProviderChoiceState
    data object Empty : ProviderChoiceState
    data class Content(val choices: List<ProviderChoice>) : ProviderChoiceState
    data class Error(val message: String) : ProviderChoiceState
}

data class ProviderChoicePresentation(
    val state: ProviderChoiceState = ProviderChoiceState.NotRequested,
    val onRetry: (() -> Unit)? = null,
)

@Composable
fun ProviderRoute(
    onExit: () -> Unit = {},
    onTabSelected: (ProviderTab) -> Unit = {},
    onOpenChat: (requestId: String) -> Unit = {},
    viewModel: ProviderViewModel = defaultProviderViewModel(), // existing provider-owned factory
    regions: ProviderChoicePresentation = ProviderChoicePresentation(),
    facilities: ProviderChoicePresentation = ProviderChoicePresentation(),
    buildingUses: ProviderChoicePresentation = ProviderChoicePresentation(),
)
```

The first four route parameters retain their order/types/default behavior, so existing source call sites remain valid; new arguments are optional and independent. No binary compatibility claim is made. Provider never owns the network fetch or retry coroutine. A callback is invoked only by an explicit button press, not recomposition.

ViewModel event signatures added:

```kotlin
fun selectRegion(code: String?, choices: ProviderChoiceState)
fun selectBuildingUse(code: String?, choices: ProviderChoiceState)
fun setFacilitySelected(code: String, selected: Boolean, choices: ProviderChoiceState)
fun clearFacilities()
```

New selections require an exact unique code in the current Content state; clear/remove is allowed in any lookup state. All edits use the existing submitting guard. No requiredness or count check was added to stepError().

## Common mapping and remaining host assembly

Read-only common handoff became available during this slice and was read:
`common/docs/orchestration/development-2026-10-28/space-options-common.md`.

- Host uses `com.dasisiheung.android.core.data.OptionsReader.get(forceRefresh = false): ApiResult<Options>` and maps `Options.regions`, `Options.facilities`, `Options.buildingUses` to the corresponding route parameter, retaining each `OptionChoice.code` and `label` exactly and in source order.
- Host maps each successful nonempty group to Content(list.map { ProviderChoice(it.code, it.label) }); a successful empty group maps to Empty. This is a valid empty lookup response, not a successful list of usable choices. Missing/null protocol data and request failures map to Error with safe user-facing copy, never a fabricated successful loaded list or fixture values.
- Explicit per-group retry callbacks should launch lifecycle-owned host work with `get(forceRefresh = true)`. The existing reader fetches the options endpoint; independent presentation groups do **not** imply three invented network endpoints. Its error/cache/cancellation rules stay common-owned, including no stale-success substitution after a failed force refresh.
- Initial unbound host uses the default NotRequested state. There are no production choice constants or preview fixtures in main source. Host can supply its own explicitly labelled fixtures separately, without claiming live integration.
- Coordinator must assemble the route arguments in the app/test host later. This slice changes no app/core-data/common/test file and adds no project dependency, DTO, HTTP/session client or endpoint. Source-confirmed options do not verify deployment. Real create/upload DTOs and server requiredness/count rules remain pending.

## Passed checks

- **14 JUnit fixture tests passed** using installed Kotlin/JBR/JUnit and an existing cached Hamcrest jar only: 7 new ProviderPresentationTest tests and the unchanged 7 ProviderAttachmentsTest regressions. New tests cover independent optional singles, exact-code/no-first-item behavior, facilities set/dedup/removal without a cap (100 explicitly injected test choices), error/loading/empty/not-connected selection rejection with stale-code removal, renamed labels, unknown codes, duplicate/malformed host data, serializable code/attachment restoration, and unchanged optional-field validation.
- Direct Kotlin compile of ProviderAttachments.kt + ProviderData.kt + ProviderPresentation.kt + these two test files passed. This checks pure state/model logic; it is not a Gradle/module/Compose build.
- `git diff --check` and new-file whitespace checks passed. Baseline hashes prove all 7 prior non-leased attachment WIP files (including old tests, IO/UI and report) are unchanged. Equip enum and attachment restore/UI wiring remain intact. This slice is confined to 8 leased paths; total pending WIP including the earlier slice is 15 files.
- HEAD remains `0521bbc716f6e200ab06a5bf489ee636c377ab08`; no staged changes, commit/push, dependency/root Gradle/README changes or new scaffold. Ignored cache contains exact argv/env/outcomes in `.cache/provider-space-options-2026-10-28/checks.json`, compiler/JUnit logs and `options-tests.jar`. All temp/cache output stayed in this worktree.
- No failed code/test checks in this slice. Compiler emitted existing JBR/Jansi/Unsafe tool warnings, not source errors. No installs, live network/mutation, secrets, source execution or other-worktree writes occurred.

## Added but unrun / limitations

- Three new ProviderChoiceStateTest ViewModel cases cover back + SavedStateHandle recreation with attachments, clearing unknown restored values during lookup failure, and protecting an in-flight local submission snapshot. These and the earlier attachment ViewModel tests are **unrun** here: checkout has no Gradle root/Wrapper/app, and no scaffold was recreated or copied.
- Full Compose compilation, Gradle lint/test/app assembly, actual host reader binding, device rotation/process restoration, selection dialogs, TalkBack/large fonts/contrast and screenshots are **unverified**. Pure serialization tests do not replace SavedStateHandle/device validation.
- New fields intentionally have no Figma parity proof. No actual server lookup, upload, space create or authorization flow was validated; options source availability is not deployed API evidence.

Files changed in this slice are exactly the 8 lease entries above. Earlier attachment WIP is retained, and the earlier attachment report remains a historical first-slice record; this explicit user authorization supersedes its prior deferral of option fields. Leave all code uncommitted for independent coordinator review and host integration.
