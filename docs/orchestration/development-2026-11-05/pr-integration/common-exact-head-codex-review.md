# Independent common review — PR 26 exact head

**Source verdict: request_changes.** Reviewed `dcd4727b780b978f5fa7667dfe5a39ea1c43135e`, relative to `df59f231c43a62dadf6162a6c1ceb03cd3ec5087`. Two P2 findings remain below. Separately, the pull-request CI gate is blocked; a successful push run does not supersede the failed PR run. This is not authenticated live, device, or combined-provider acceptance.

## Identity, scope and preservation

Reviewer: existing Codex terminal `term_405303fe-3a4c-4590-92d2-b0c97359020a`, task `task_80c247f67746`, dispatch `ctx_ab627032d0bd`. Actual session screen metadata again shows **GPT-6.1-Sol high**. Current inference and read-only tool calls succeeded; no remaining-quota amount or future capacity is claimed. No model/account/session substitution, quota retry cycle or additional worker was used.

**Non-author declaration:** I did not write any application, test or build source in this source set, including the Codex takeover or the subsequent Claude/additive-contract changes. My earlier work in this terminal was review-only. I remain independent for all reviewed changes.

Coordinator message `msg_04a5177a051c` superseded the original 11:40 WIP freeze and report destination. I did not issue an approval of that moving target: I re-established the clean committed head above and checked all **42** current manifested source/test/build files against both their SHA-256 entries and `git show dcd4727:<path>`. All matched. The complete base-to-head diff contains 54 files; all 42 Kotlin/build files in it are in the manifest. Provider implementation and provider-named adapter paths have no base-to-head changes. The four original ReportEntry/CommonPreview/CommonNavigation/build WIP hashes are preserved in this committed head. The common worktree was clean at entry to this exact-head review.

Manifest metadata still names `acee6c0`; this is historical metadata, not the reviewed revision. Its actual hashes cover the five `dcd4727` delta files as well. I verified the Argon report's five hashes and independently compared its other 37 files byte-for-byte with `acee6c0`: no differences. Argon's exact source coverage is therefore traceable, although its approval does not resolve the independent findings below.

Read canonical AGENTS.md, orchestration README, session-policy.md, model-routing.json, branch-policy.md, shared-skills.md, original review task and current pr-integration/plan.md. Applied code-review-excellence and both references in full, with android-coroutines for cancellation/main-safety analysis. Read current common mapping/verification/security reports, the original complete 78-operation/124-schema OpenAPI, operations.json and the saved 13:32 drift. Reviewed clients, repository/UI wiring, relevant tests, actual diffs and stored test/build artifacts. No production business GET was repeated.

Only this report is writable. No source, test, build, other worktree, repository state, device, credentials, external document or global setting was changed. No builds/tests/services/install/generators were executed by this reviewer. GitHub access was read-only: the connector returned 404 for the run, so `gh` API reads were used; nothing was posted or rerun.

## Required findings

### COMMON-EXACT-1 — P2: the live withdrawal action retains an unsupported reservation safeguard in its confirmation

- **Location:** [AccountScreens.kt:237](/Users/woojin/orca/workspaces/dasi-siheung-android/common/feature-common/src/main/java/com/dasisiheung/android/feature/common/AccountScreens.kt:237), related lines 184–191 and 238; [RemoteCommonRepositories.kt:130](/Users/woojin/orca/workspaces/dasi-siheung-android/common/core-data/src/main/java/com/dasisiheung/android/core/data/common/RemoteCommonRepositories.kt:130).
- **Concrete trigger:** a signed-in member opens withdrawal while having a confirmed reservation, relies on the confirmation's claim that such members cannot withdraw, and confirms with a valid password. The client unconditionally invokes the immediate withdrawal endpoint. A 200 response ends the session; there is no client reservation check. The remote profile mapper also sets `hasConfirmedReservation=false` rather than having server evidence of eligibility.
- **Evidence:** both saved OpenAPI versions describe immediate personal-data removal and inability to log back in for `POST /api/v1/members/me/withdraw`; neither specifies a confirmed-reservation refusal. Current `common-mapping.md` explicitly confirms its referenced MemberService only checks the password, and identifies this mismatch as unresolved. The dialog nevertheless promises a reservation block. `ReviewFixesTest.kt:53` freezes that unsupported statement as “the real rule,” rather than proving backend enforcement. No real withdrawal was attempted in this review.
- **Consequence:** a newly live, irreversible API operation is presented with a safeguard the implementation/contract does not establish. The generic permanent-account warning does not make the additional reservation promise true. This is an integration defect even though the copy originated before the remote binding; it must not be silently treated as adopted backend policy.
- **Smallest fix:** obtain the product decision and align the confirmation/button/success copy with the implemented immediate operation, removing the unsupported eligibility promise; if that safeguard must remain product policy, keep this live action unavailable until the server enforces the agreed rule. Do not weaken the old literal assertion and claim server behavior was tested.
- **Meaningful regression:** verify the approved confirmation for a server fixture that accepts immediate withdrawal despite a reservation, or verify the action remains disabled until the required refusal contract exists. Check that users are told when deletion happens before the POST, including the login confirmation path. UI/device execution remains unrun.

### COMMON-EXACT-2 — P2: changing the composition key does not release the outgoing identity's navigation ViewModel stores

- **Location:** [MainActivity.kt:114](/Users/woojin/orca/workspaces/dasi-siheung-android/common/app/src/main/java/com/dasisiheung/android/MainActivity.kt:114), related lines 140–152; provider-host common destinations have the same ownership pattern at [ProviderSignedInHost.kt:60](/Users/woojin/orca/workspaces/dasi-siheung-android/common/app/src/main/java/com/dasisiheung/android/ProviderSignedInHost.kt:60).
- **Concrete trigger:** sign in as A, visit common chat/account destinations so their Hilt ViewModels are created, then sign out or switch to B without destroying the Activity. The keyed NavHost is removed and a fresh controller is remembered, but its ViewModelStore is inherited from the Activity; no outgoing back stack or identity-specific store is cleared by this host.
- **Evidence:** source contains no identity-owned ViewModelStoreOwner or disposal/stack-clear operation around these hosts. The actual cached Navigation 2.10.2 binaries were inspected read-only in memory: NavHost obtains the local owner's store and calls `setViewModelStore`; its disposal callbacks reference transition completion, not a store clear. NavController's store provider uses keyed child stores (`getOrCreate` / `clearKey`). Removing this composition leaves the old entries in the abandoned controller's back stack, so completing transitions does not pop them. The [official NavHost implementation](https://github.com/androidx/androidx/blob/androidx-main/navigation/navigation-compose/src/commonMain/kotlin/androidx/navigation/compose/NavHost.kt) corroborates that distinction; the local binaries, not an assumed online version, are the dependency evidence here.
- **Consequence:** old common ViewModels, their loaded private conversation/state values and their viewModelScope jobs can remain retained until the Activity's store is destroyed. The new scope key isolates the next UI graph but is not lifecycle cleanup. This is not a claim that A's response is displayed as B: ServerSession's origin checks remain valuable and tests cover those checks. The new real common-data bindings make the older host ownership gap relevant to this integration.
- **Smallest fix:** use a lifecycle-correct identity-owned child ViewModel store (with Hilt/saved-state factories preserved) and clear it when that identity leaves, or explicitly tear down the outgoing controller's complete back stack/store. Apply it to common destinations in both host branches; preserve the intended bounded NonCancellable withdrawal finalization.
- **Meaningful regression:** a host/Compose lifecycle test should create a probe ViewModel on A's common route, leave A while the Activity remains alive, then assert its `onCleared` and cancellable scope completion before B's graph starts; repeat for provider-host common destinations. Existing JVM request-isolation tests do not instantiate this host. This lifecycle schedule is a static finding; its Android runtime reproduction is unrun.

## Prior concerns rechecked against this head

| Concern from the superseded WIP | Current evidence / disposition |
|---|---|
| Report double tap sends twice | Fixed at CommonViewModels.kt:401 with a Sending guard; current CommonViewModelsTest includes the gated duplicate-submit regression. Not retained. |
| ContentResolver metadata on Main | Fixed: RemoteCommonRepositories.kt:247 moves body preparation to IO. Not retained. |
| Account captured after slow metadata lookup | Fixed: origin captured at line 246 before the IO suspension, passed to mutateOnce at 248. The new repository test changes identity during the injected lookup and asserts no photo request. Not retained. |
| Withdrawal reply loss / caller cancellation / failed disk clear | Bounded NonCancellable repository operation plus matching-epoch endAfterWithdrawal handles confirmation and MEMBER_NOT_FOUND; store read/delete failures close matching memory without touching a replacement. Tests cover those schedules. Remaining bytes on disk and next-start verification are disclosed, not certified erased. |
| Refresh races and late responses | Existing gated SessionTest covers two stale-token 401s, one refresh/two replays, cancellation during commit, logout while refresh is pending, late-token revocation and nested replay reads. ServerSessionTest covers origin-checked admission/results and no mutation replay after 401. No old 2026-10-28 defect is carried forward without inspecting this implementation. |
| 401 versus 403 | Wire failures retain distinct status; ordinary authorization 403 is surfaced rather than blindly refreshed. Refresh refusal 401/403 clears the session; transient 503 retains it. Source checks are not authenticated-live acceptance. |

## API mapping and explicitly pending extensions

All original **46** common method/path pairs have real client declarations; 18 original provider operations and 14 admin operations remain separate/inventory-only. Existing raw-number serialization preserves decimal source text, monetary fields use the spec's integer units, dates/query LocalDates preserve date-only text, and timestamps are not silently shifted. Options preserves the legacy seven fields and decodes all twenty groups; tests give distinct nonempty code/label values to all groups. Unknown response codes remain strings; generic success-only data can be absent. Semantic-required IDs/page fields still fail malformed decoding instead of inventing usable identity/page values.

Paging tests cover multiple pages, repeated page index, a finite 50-page cap, visible later-page failures and deduplication when a row moves between pages. These fixtures do not establish snapshot consistency under live concurrent list changes.

The saved original spec is `6cfbae5a8256d3f6ef193c470eb055676d81cf40a579d1d1cc0990248fd7a93b` (78/124). The saved 13:32 spec is `bb877fbf25f1fe1b5168f02e2fa271926c6c8668fa9bb93d3ef6b2f4bcb02715` (78/125). I compared their entire parsed operation/schema sets: **one changed operation**, reports, and four changed/added schema definitions (ReportRequest, ReportResponse, ReportPhotoResponse, AdminReportResponse). The report adapter correctly uses multipart text parts and optional photos for the newer description. Count/synthetic filenames/omitted optional detail and signed-link redaction have meaningful local HTTP assertions. Actual server field binding/upload remains unrun, and an old backend checkout with JSON RequestBody is not evidence against the newer captured deployment contract.

| `dcd4727` preparation | Confirmed deployed contract versus review scope |
|---|---|
| Application/detail summary `conversationId` | Nullable preparation; absent from both saved deployed schemas. Legacy decode must remain supported. No fabricated conversation navigation accepted. |
| `GET /api/v1/provider/reviews` | New helper outside the original 46/18/14 inventory, absent from both saved deployments. **Pending backend**, not a verified endpoint; MockWebServer route assertions prove only client serialization. |
| `maxCapacity`, `priceNegotiable` aliases | Nullable preparation; names/aliases absent from both saved space schemas. No default value or real filtering capability is established. |
| Equipment text/categories/aliases | Optional preparation, absent from both deployed space schemas; no promise about future server shape or facility-enum equivalence. |
| TRADE / NETWORKING / LOCAL_INFO / QUOTE | Figma/future categories, absent from both saved deployed PostCategory enums and original options evidence. **Pending backend**; positive synthetic response tests do not certify these values are accepted by the server. Current supported NOTICE integration does not use them. |

Do not enable these pending operations/categories in user/provider consumers based on this review or the Argon report's additive-contract acceptance. The original endpoint inventory remains historical, not a new 79-operation deployed claim. No new phone/ID-to-email rewrite was found: the auth diff adds the withdrawal banner, while the email route existed at the base. Existing UI nickname/intro/OTP gaps remain explicit refusals and user-feature UI stays outside this assignment.

## Tests, artifacts and CI: inspected versus unrun

I independently summed the original 11:40 XML as 439 cases = 438 executed + 1 skipped, with zero failures/errors, and checked both then-current APK digests. That WIP evidence is superseded. Current stored local XML totals **453 cases = 452 executed + 1 skipped**, with zero failures/errors: app 34, core-data 183, core-ui 2, feature-auth 36, feature-common 58, feature-provider 140. The opt-in liveLocalBackend is the skip. Local XML dates and APK mtimes relate to the `acee6c0` re-verification, not a claim that a local all-module run followed every later commit. Current lint XML has 14 warnings, no Error/Fatal. Debug lint is not release lint. Current local APK hashes are recorded below; their older timestamps do not certify the `dcd4727` extras.

Exact-head GitHub evidence was read independently:

- [Push run 41977205166](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android/actions/runs/41977205166): **success**, head exactly `dcd4727...`. Its uploaded module HTML reports independently total 453 cases, zero failures, one skip (452 executed). Artifact `13392258162`, ZIP SHA-256 `9475136fdc8fcfb652f3c3c74cde3a8b814fab0bd06a9caab1c5799cb71632d7`.
- [PR run 41977211685](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android/actions/runs/41977211685): **failure**, same advertised head, pull_request event. Artifact `13392655840`, ZIP SHA-256 `31df8bfc5dca18087da5b96cfca0f50b46221fc8048031e8dfd5fdac592c650f`; module HTML totals 453 cases, **2 failures**, 1 skip: 450 passed / 2 failed / 1 skipped. Lint and APK build steps were skipped after the test failure.
- Job log and uploaded failure HTML identify `RemoteProviderRepositoryTest.a403OnAReadDropsWhatWasShownAndSaysWhy` and `aReadRefreshesAndReplaysOnceAfterA401`: concurrent Main dispatcher reset/access, with resetMain at the test teardown and executor activity afterward. This is a concrete provider-owned fixture race, not an inferred failure of the 46 common API mappings.
- Read-only inspection of provider `b0da8d4` shows its owner-added cancellation/join of created ViewModel jobs before resetMain. That separate fix is **not present in PR26** and was not built/merged/tested here; it is not credited as fixing this PR's CI. No blind rerun was requested. PR26 remains OPEN/UNSTABLE at the inspected head.

Coverage significance: MobileContractsTest groups many operation exchanges inside a small number of test cases; neither 453 nor 452 is an API-operation coverage count. Provider's 140 cases refer to the provider baseline included in common, not the successor PR27 implementation. Local SessionStore/stream/body fixtures do not execute Android Keystore, real ContentResolver grants, Compose disposal, or authenticated server mutations. The author's local protection-off run is historical evidence; I did not perform a mutation test or rerun it.

**Unrun by this reviewer:** every build/test/lint command; device/real URI/Keystore flows; authenticated live API traffic; report multipart binding on the real server; populated business rendering; signed APK installation; provider-combined successor compilation/runtime; future categories/received-review deployment; the host lifecycle regression above. Public business receipts remain author-collected read-only evidence, not reviewer-run Android integration.

## Exact source and evidence identities

All paths in the source table below are relative to `/Users/woojin/orca/workspaces/dasi-siheung-android/common/`. Hashes describe the reviewed clean `dcd4727` contents, not only filenames or an old manifest revision label.

| Source/test/build file | SHA-256 |
|---|---|
| app/src/debug/java/com/dasisiheung/android/CommonPreviewActivity.kt | `317af11913a8d943c33063e2356852a1a5d54a358e5ca757c9a2d062d781e71a` |
| app/src/main/java/com/dasisiheung/android/MainActivity.kt | `5990dc2778429134c89129c57b541f1931514197521c681cbaf426b92d3ab1c9` |
| app/src/release/java/com/dasisiheung/android/CommonDataModule.kt | `190f126cd2e121f4216a70d579abe0d6644e8df0c0e527da627883ae84d7eb79` |
| app/src/testDebug/java/com/dasisiheung/android/ProviderHostLogicTest.kt | `813138fddbdc18799c60c5f0dc1966dd3ef491408290574f2d8c97147b9386c2` |
| core-data/build.gradle.kts | `73e79a493be1324a68e0a114801db68e4626e8d7d3553dc8fb41fb9b26238d6c` |
| core-data/src/debug/java/com/dasisiheung/android/core/data/common/FakeCommonRepositories.kt | `8861d632d20944617dcfd30b618c0bbe45067e77f1c6d28e3d7d5ea34badcf40` |
| core-data/src/main/java/com/dasisiheung/android/core/data/Options.kt | `03ef774c3901b4614327aaac8d460006b19768df5892eaf64270aec1cfd859b5` |
| core-data/src/main/java/com/dasisiheung/android/core/data/RemoteAccounts.kt | `46685825fb41b19e1a88bacb0fb07e8fa4fee2c212665516e84820d0c4f46073` |
| core-data/src/main/java/com/dasisiheung/android/core/data/ServerSession.kt | `4a57e55e36cad47dc06f7066f4cf8f5d38dccba69c8a80f157505e502a1d5af6` |
| core-data/src/main/java/com/dasisiheung/android/core/data/Session.kt | `073b0e89b71be3c525257b9dab7a3d51cb9ecb8b512f881207b60ba77dde39a8` |
| core-data/src/main/java/com/dasisiheung/android/core/data/System.kt | `96b586fd75f06e72a2b7e800adb44ac3973c5df824c26d57cbc50dae32cbd762` |
| core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonModels.kt | `0aa281d933a50f55aa3f533dfdf3532ff34386c3c0ade037c7325786e856d984` |
| core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonRepositories.kt | `17a756a35d28dedc1c18936fbd4b580917992b6f2994a6df399bb10291c69d5f` |
| core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonSession.kt | `2138023121c9e651bde7b0e3b381b2067bfea195ea05aff026cc728f1a845c3a` |
| core-data/src/main/java/com/dasisiheung/android/core/data/common/PendingCommonRepositories.kt | `7293dbf9701b60e164e6786ef1fe66b64c6e3dad1ede13ba5309cdfa39882a5f` |
| core-data/src/main/java/com/dasisiheung/android/core/data/common/RemoteCommonRepositories.kt | `26a02b8d70cff27569405d51f3e0621519692a4254154f8a3cbb8fc85736a3cf` |
| core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteApplications.kt | `06888882773df51e483fd816d48396b4ce643487b66b45b694d0a01f89c30dfe` |
| core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteCommunity.kt | `22f19a2b28c90f080f5aafd50bc9b2a069d306371e1de2b5046cf703f33d5121` |
| core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteConversations.kt | `c93e5d6afe9f9a53c4d17216e25698c606c2a3cda336d7203a2199e19fc5170c` |
| core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteReports.kt | `66c910ee1cc99a78fe12c29c98d56a74c334df475ff41e8d85c01d70107b1344` |
| core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteReviews.kt | `ca5c81c4d10928c954f8cf19f8a756958d02ad9b962dd5d451a129165417d599` |
| core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteSpaces.kt | `fd6662be86c4f2c89bc4a22b753462ee0fcc2ef2cf67df62f9b31eedb3d35c22` |
| core-data/src/test/java/com/dasisiheung/android/core/data/OptionsTest.kt | `7aeff1ab33a63ca653883bd33236a157ccfca665ddd5a7e34555cbad59865f0f` |
| core-data/src/test/java/com/dasisiheung/android/core/data/ServerSessionTest.kt | `52f1bdb4817226f27c4aee34f791d93d2ba2a1c9d1093c8528e3860cbf2d81e5` |
| core-data/src/test/java/com/dasisiheung/android/core/data/common/CommonSessionTest.kt | `872835c1f2873cca281c3a9bae62660bf531670467c1c3cea0502f2829e308e5` |
| core-data/src/test/java/com/dasisiheung/android/core/data/common/FixtureScopeTest.kt | `416f86ba9ff56f48dcd87d99d1fa28b22f1abf1dcd25ffdfc98f01a111d6f2dd` |
| core-data/src/test/java/com/dasisiheung/android/core/data/common/RemoteCommonRepositoriesTest.kt | `0d47668db686b99d7ddd8bcd03e2a2a02dde8f0d133d5b354bc412eb46a82643` |
| core-data/src/test/java/com/dasisiheung/android/core/data/common/SessionSnapshotTest.kt | `81ff1df0e8776bf0bd609f7f3d3f20d5b70fe1469c813570b3aadf3722239efa` |
| core-data/src/test/java/com/dasisiheung/android/core/data/remote/MobileContractsTest.kt | `3ca3e25f8f3157d933d686755a32a4728cb1d104576eb24621027f540ebba362` |
| core-ui/src/main/java/com/dasisiheung/android/core/ui/DsOverlays.kt | `4739ff935d3b44aca303d4ca8bea4876026d91d6567809f14af09e582f77a45a` |
| feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthScreens.kt | `ff46cb5852b7aa510dac458444c92e270ff9e065c34a1968819bb26aa12db1b1` |
| feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt | `1ca45c36be386738c286d7da7b844b34edc953dea86e4f939bd7203a4fdc07a9` |
| feature-common/src/main/java/com/dasisiheung/android/feature/common/AccountScreens.kt | `dc83beb5387c357378b9fce2db62064cdda1c010b3be52be43bcd75d5d072b3b` |
| feature-common/src/main/java/com/dasisiheung/android/feature/common/ChatListScreen.kt | `59f40f2b3dd51ff91f5acd3b463e9198969c5d5fbc3ecbb4fc4c9bc18d2639c5` |
| feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonNavigation.kt | `5c380cdf00604fe279d2de694008f978dd439c47514d0fe91aeac088c3c8a0c7` |
| feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonScaffold.kt | `560ab2d16c7c52bd8e3cfb1a399774b1659627f295feb3bcce3eb8d332578db2` |
| feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonSessionLogic.kt | `408c4c536f6af5831303ff11bcac2601ad1e9cbc8f5610919513c40adaedbd2d` |
| feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt | `c03beaddc363718aed9ed78a85524d7f79fef16f7746834c7d3ec8a8a4823ced` |
| feature-common/src/main/java/com/dasisiheung/android/feature/common/ReportAndSystemScreens.kt | `e7c1aef81c0e486261f3edf78c30f2e2098d37ecb5e76e07edd01a0d801ff9f0` |
| feature-common/src/main/java/com/dasisiheung/android/feature/common/SupportScreens.kt | `6d208bc598cadad50eeeebc82c61bfbbc3f4f877540e89e09399d430249bb55e` |
| feature-common/src/test/java/com/dasisiheung/android/feature/common/CommonViewModelsTest.kt | `8b73e5e6e5a328de3264e039bd2d7632ebde6d9f0a1aea0092f1078d40b19a97` |
| feature-common/src/test/java/com/dasisiheung/android/feature/common/ReportEntryTest.kt | `5d0db805ba8d1b0465d9e5ac28495f8c6a86a042ea9d5a30c3dfa388c6d5f0cc` |

### Supplemental dependency/source reads

| File relative to common root | SHA-256 |
|---|---|
| app/src/main/java/com/dasisiheung/android/ProviderSignedInHost.kt | `653ca67261009b89e871215275ee4d8cb3b282db2bdd62e5ce10bc0635c7c8e7` |
| core-data/src/main/java/com/dasisiheung/android/core/data/ApiContract.kt | `e23400bbc796e62214ac9019ed2331ad0bd6ae36fd03529546a796d33ba3066c` |
| core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt | `708320b0191c9195cb0e8ac42c690f0797846bc06e4dfcfc2b853d03732e3316` |
| core-data/src/test/java/com/dasisiheung/android/core/data/SessionTest.kt | `426a6beb5f3936999617db324ace6f6b73cf4d3ef5f0c575052da5ba8812082a` |
| feature-common/src/test/java/com/dasisiheung/android/feature/common/ReviewFixesTest.kt | `a4534b622a2498c0619616d60530aa71af63c5f342a3ac134863f3041be858c9` |

The cached Navigation 2.10.2 AAR SHA-256 values inspected in memory were compose-android `659fd5bb30acf15f52c5a21475cf85618af603aca78660110e514b2df7df3110`, runtime-android `91a240425d3ea6702e5d8eabef52d23155e5856f6528ea33f06a5f60e3ef4b4f`, common-android `b231c0345d98d62de551ea5ffd94a955910ac2bb3cc61ae94fca4219e7c323f2`. This did not execute app code or write extracted files.

### Evidence document identities

| Evidence relative to common swagger-mapping directory | SHA-256 |
|---|---|
| source-hashes.json | `118cf7bcf3047802362c5807c66c8926a52bcf78e94229e2d7dcc096bf576e97` |
| common-mapping.md | `3d75a486e1668cd6147378db91794918ead5df5e46d395d14337f2f4f85ab5d1` |
| verification.json | `6d153f6e709d0c3239bb9fafcd98ea276fc7e5d5471862991fe3bb21c9ab63bb` |
| argon-security-review.md | `7861b7ed480b6acdcb7960e30aa25a166573605b5ec1e597f284ab11207dac92` |
| live-openapi-recheck-1332.json | `bb877fbf25f1fe1b5168f02e2fa271926c6c8668fa9bb93d3ef6b2f4bcb02715` |
| operation-contracts.json | `fe6e3f4568c1d7efa3e8add81982fd0d5612e19fba39bcf32afb552509eef6ea` |

Local APK hashes observed during this exact-head review were debug `d45e66a34fd1e13c2782a8a49327341f797a9c9fcc421214cca3b6bb48603158` and unsigned release `3ca010e51ee091fbe2013099da8682f9c23e818ae8c1022833ae009c27d3fcac`; their build timestamps precede the later additive changes, so they are historical artifact identities, not exact-head device evidence.

## Final preservation check and blocked gates

The final check retained HEAD `dcd4727b780b978f5fa7667dfe5a39ea1c43135e`, the manifest digest, and **all 42 reviewed file hashes unchanged**. However, the common worktree was no longer clean: `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/RemoteProviderRepositoryTest.kt` became modified and `docs/orchestration/reports/provider/pr27-exact-head-codex-review-2026-11-05.md` appeared untracked there. Those are outside this report's write lease. I made no changes to them and did not review/credit their moving contents. Escalation `msg_648cb2f3e35c` notified the coordinator to confirm ownership and capture any successor revision.

Accordingly this source verdict is **only for the committed dcd4727 contents and unchanged manifested files**. Current common-worktree acceptance is blocked by protected-path drift, in addition to the failed PR CI and the two P2 source findings. A later dispatcher-test edit or provider report cannot silently replace the reviewed revision. No previous WIP approval, Argon approval, push success or unmerged provider fix is promoted into combined acceptance.

Required next actions belong to the coordinator/assigned source owners: resolve the withdrawal confirmation contract and outgoing identity ViewModel ownership, re-freeze/review the exact corrections, then obtain the actual required PR/combined checks. Authenticated/device/real file-provider and combined-provider behavior remain unrun. This dispatched review task is complete as a request_changes report; implementation and merge acceptance are not complete.


