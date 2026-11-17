# Independent common C1/C2 and R1–R7 recheck

**Final exact reviewed revision: `be17a08a452d015941ac92730f52163ea2dce9ed`**, parent `b63ac36af4f277adc52f13fd325549703516fbf2`. Also independently examined the immutable intermediate revisions `3b15d8d936a693470f5998b620c04fa15678a8af`, `7209a81a1b813077ad8f94c749623777d60bd173`, `e01d3150e940dde3dfac6b016c541f0464c165d7` and `b63ac36`, following coordinator steering in this same task. Original comparison base: `d03f046766e23a9cbd4fcb92dce0487feef9d405`.

**Final disposition:** no remaining actionable code finding was established in the requested C1/C2/R1–R7 scope at **be17a08**. The earlier findings below were repaired and independently rechecked from actual source/call sites. This is a completed independent source review, **not device, backend, FCM, security-wide or release acceptance**. OS-rendered notification-block privacy and platform restoration still require the checks described below. The result does not apply to later commits.

Reviewer: existing session `30df643b-9f47-45de-9ca2-31d4ddc68203`, task `task_0d4836651960`, dispatch `ctx_cb67fa903e5d`. Original launch receipt confirmed requested/effective GPT-6.1-Sol high; follow-up reused that session, with GPT-6.1-Sol in its projection and null new-launch model/effort fields. No replacement, other model or delegate was invoked. The only recheck write is this provider report. All source inspection commands ran from provider cwd. No Git mutation, builds/tests, device/ADB actions, network mutation, PR/push/merge, global setting change or source edit was performed by this reviewer.

## Findings raised and exact-revision closure

| Finding | Established at | Severity and concrete failure | Final source disposition |
| --- | --- | --- | --- |
| C1 | d03f046 | P2: persisted receipt scope >1 was rejected after a new ServerSession restored scope 1 | Stable member owner is persisted and checked; current-origin server detail reconciles before upload |
| C2 | d03f046 | P1: delayed non-chat title/body payload was posted without current-account authorization | All service-handled non-chat paths resolve an authorized entity and generate neutral text; no payload fallback |
| R1 | 3b15d8d | P2: `key(identity.scope)` changed the NavController saveable namespace across process restoration | Stable member+role graph key in MainActivity; missing member ID cannot mount the signed-in graph |
| R2 | 3b15d8d | P2: pendingApplication only reached CreatorApp, so provider notification taps had no provider consumer | Target now passes through SignedInHost into ProviderSignedInHost |
| R3 | 7209a81 | P2: Unit callback consumed targets even when openRequest refused registration/submission navigation | Boolean acknowledgement and ready-state retry retain temporary blocked targets |
| R4 | e01d315 | P2: terminal/missing target stayed queued and repeated not-found feedback on later readiness/list changes | Authoritative ready state treats opened or definitively nonpending/missing target as handled once |
| R5 | e01d315 | P2: stable graph could retain an ended default-key provider VM when same-account scope replacement skipped an intermediate signed-out composition | Transient generation selects a new scoped VM without changing durable account navigation identity |
| R6 | b63ac36 | P1: host used `provider:G` VM while visible ProviderRoute still used default-key VM; tabs/notifications/busy checks controlled a different instance | Actual rendered route uses the resolved host VM; initial fallback uses the identical key and entry owner |
| R7 | b63ac36 | P2: remember-only last scope reset on Activity recreation, hiding a missed same-process scope replacement while the old VMStore survived | Saveable generation/scope/process-epoch tracker distinguishes same-process recreation from a genuinely new process |

Early coordinator receipts: R1/R2 `msg_5f6ff34e9b12`; R3 `msg_8ae7e3f09a1b`; R4/R5 `msg_8cdea9f05239`; R6 `msg_7a98a6cf9ca9`; R7 `msg_f0b86b50e42e`. These are historical findings, **not open defects at the final reviewed hash**.

## C1: stable identity, draft visibility and authenticated reconciliation

- `ServerSession.kt:88`–`:95` publishes memberId, role and transient scope together in one SessionSnapshot update. Receipt creation reads that coherent snapshot rather than a separate member variable. Refresh of the same existing identity preserves the snapshot; sign-out removes member ID. Snapshot toString omits that ID. No new torn member/scope publication was found in this delta.
- `CommonViewModels.kt:597`–`:606` restores the persisted receipt owner and only exposes pending content to an authenticated matching member. Missing legacy owner is not guessed from a transient counter. `RemoteCommonRepositories.kt:391`–`:425` refuses missing/different owner before transport. Same-owner explicit retry across process scope reset or ordinary logout/relogin is permitted, while each actual detail/upload sequence captures one current AuthorizedCalls origin.
- Detail reconciliation validates the inquiry ID and photoCount before a one-shot upload. Already committed matching photos are not resent; partial/mismatched counts fail rather than claiming completion. A session replacement during detail/body preparation cannot replay that sequence under the next identity because its captured origin is checked by AuthorizedCalls. Empty attachments issue no mutation. Actual server ownership enforcement was not exercised by this reviewer.
- `MainActivity.kt:154` uses signedInGraphKey(member, role), with a member-ID guard, so the durable graph namespace no longer changes solely because scope 9 restarts at 1. Different member/role separates navigation state. Cached Navigation Compose source confirms rememberNavController uses rememberSaveable and its default positional/composite key; the original scope-key mismatch therefore mattered beyond the receipt repository.
- The real Android form’s rememberSaveable text/photos, Hilt SavedStateHandle restoration and picker grant lifetime still need platform verification. The owner-visibility JVM test checks pending state/finish rejection and return to the owner; it does not render the form or prove those platform properties. No independent cross-account rendered-draft leak was established in this recheck.

## R5–R7: actual owner/key acquisition and saver semantics

Reviewed both actual acquisition sites, the provider factory and the saveable state registration, rather than accepting integer-key tests as sufficient evidence.

At final `ProviderSignedInHost.kt:107`–`:119`, a listSaver converts ProviderGenerationState to Long generation, Long scope and String process epoch. `rememberSaveable(stateSaver = ...)` holds that state, so the mutable state value is serialized through the supplied saver. Those primitive/list values are saveable on Android. The tracker sits under the stable member/role graph namespace.

`NotificationTargets.kt:46`–`:50` supplies a process-local UUID epoch and transition rules. Within the same process, a changed scope increments generation, including after configuration recreation restores the old tracker with a retained VMStore. A different process epoch retains the saved generation and rebinds only scope/epoch; the new process has a new VMStore but can restore the prior SavedStateHandle namespace. Repeated composition with the same tuple does not increment again. Old repository/session fencing still ends old scoped work; it was not weakened to reuse an old authenticated repository.

At `ProviderSignedInHost.kt:119`, the host resolves `providerViewModel(root, key = providerModelKey(generation))`. At `:191`, the rendered ProviderRoute receives **that resolved instance**, or, during the first composition before outer root resolution, resolves the entry using **the same providerModelKey(generation)**. `feature-provider/ProviderHost.kt:22`–`:31` forwards that key to `viewModel(owner, key = key)` and creates the SavedStateHandle from those creation extras. The entry owner and key therefore agree at both sites. The previous default-key duplicate path is removed. Common exits, notification effects, bottom bar and visible provider UI now reference the same VM. Generation changes select a new instance in that owner’s store.

The debug combined host’s two acquisition sites both retain the default key; the new optional parameter preserves those callers. Its synthetic member-ID guard snapshots remain consistent with fixture publication, scope/entry/epoch checks and conditional sign-out. A fixture member ID of 1 is not evidence of authorization between distinct real accounts.

These conclusions are source-derived. Tests improve evidence with real ViewModelStore identity/navigation and retained-store generation selection, but do not run this Compose saver through Activity configuration change or OS process death. Actual restored registry contents, duplicate registration behavior under a real NavController and device lifecycle timing remain unverified; no failure in those cases was established from the reviewed source.

## C2 and all non-chat/provider target branches

- DasiMessagingService routes service-handled non-chat messages through GeneralPushLoader and never copies raw notification/data title/body. Inquiry hints require a positive ID, matching authorized detail ID and ANSWERED status, then fixed neutral text. Invalid/denied/missing/unanswered results fail closed. A malformed INQUIRY_ANSWERED hint does not fall through to an application target.
- Application hints normalize positive numeric IDs. Creator lookup uses a fresh remote application GET, not an account-wide cache; its SessionAuthInterceptor guards current credentials. Provider release DI creates RemoteProviderRepository with the captured SessionSnapshot, whose request read uses that origin. Results must match the requested ID. An identity change after either lookup drops the result, including same-owner new scope.
- Null/unknown type with a valid applicationId is deliberately treated as an application hint rather than a strict event-type allowlist. It still requires entity authorization and yields neutral text. Unknown hints without a usable entity, malformed/nonpositive IDs and failed/denied reads produce nothing. Any conversationId or CHAT_MESSAGE is handled by the guarded chat path before generic publication. No sensitive payload fallback or cached-thread authorization bypass was found.
- Cancellation propagates from loaders. Publication checks the captured snapshot immediately before notify and cancels its posted notification if it changed during that platform call. This is not an atomic transaction with Android NotificationManager and is not proof of actual lock-screen behavior.
- Provider target delivery now waits for a nonbusy, loaded, error-free, nonstale root. It retains targets during registration/review/submission/detail/list loading and retryable errors. Readiness, request changes and VM replacement retrigger delivery. The helper rereads current VM state before acting. A pending request consumes only after openRequest succeeds. A definitive missing/nonpending result follows the existing honest not-found path once, returns to the provider root so feedback is visible, and is acknowledged. No permanent target remains solely because the method returned false for that terminal case.
- Ordinary creator application routing remains wired as before. Inquiry notifications intentionally have neutral text without inventing an inquiry-history route. Activity extras are drained on queueing, pending state is saved, and the provider consumes the Activity target only after handling; actual cold/warm/recreation tap behavior still requires device checks.
- Background FCM **notification blocks** may be rendered by Android without invoking this service. requests.md correctly requests data-only/non-sensitive backend delivery read-only. No actual backend change or FCM verification was established. The in-service repair cannot certify OS-rendered cross-account privacy.

## Meaningfulness and limits of tests inspected

GeneralPushLoaderTest covers inquiry logout/denial, identity change during lookup, answered/invalid hints and cancellation. Its fixture omits memberId, and it does not exercise creator/provider application transport, unknown-type-with-application behavior, NotificationManager publication or a transition during notify. Those remain coverage gaps; source inspection found no surviving raw-payload path there.

RemoteCommonRepositoriesTest’s new same-owner scope-9 receipt against a newly restored ServerSession at scope 1 catches the original C1 comparison and verifies authorized detail reconciliation; another owner is rejected before transport. Its successful restoration response already reports the photo committed, so it does not itself test a new-process POST with photoCount zero. Existing multipart/retry/403 tests cover those operations separately. Missing member/owner, actual same-account relogin with in-flight upload, and rendered restoration still lack a full end-to-end test.

NotificationTargetsTest verifies stable account/role key separation, absent-root retention, callback order and refusal acknowledgement. ProviderNotificationDeliveryTest uses an actual ProviderViewModel for registration/back/retry, tests terminal acknowledgement and busy/stale retention, and now uses a real ViewModelStore to assert host/rendered reference identity, shared navigation and replacement for a new generation. Its retained-store/process test supplies saved tracker objects and synthetic epoch strings; it does **not** run the Compose listSaver, actually terminate the old fake VM via a real session change, or simulate Android process death. The earlier key-math-only assertions did not catch R6/R7; final closure additionally relied on inspecting all real acquisition sites, factory keys and saver code.

The only added dependency is existing catalog-pinned coroutines-test in app testImplementation, already used by provider tests. No production dependency or version changed. No source-level dependency/signature break was found; all default providerViewModel callers were searched.

## Actual verification provenance and remaining checks

**No tests or builds were run by this reviewer**, in common or provider. Coordinator/committed correction reports state:

- 3b15d8d: 755 declared tests / 754 passed / one skipped; debug assembly, release Kotlin, core-data/feature-common/app lint passed.
- 7209a81: app 53/53 and app debug/release Kotlin/lint passed.
- e01d315: app 55/55 and the same app checks passed.
- b63ac36: offline app/provider tests, debug assembly/release Kotlin/app lint passed; no new full-project count independently established here.
- Final be17a08: existing JBR `./gradlew --offline :app:testDebugUnitTest :app:assembleDebug :app:compileReleaseKotlin :app:lintDebug` exit 0, app XML **59 tests, zero failures/errors/skips**, and git diff --check passed, as reported by the coordinator and its correction report.

Author reports were read after deriving the relevant source conclusions. These reported executions are not independently rerun evidence and do not imply the initial full-project total was rerun at every follow-up hash.

Coordinator reports the S10 installation/fixture inquiry smoke is still **e01d315**, not final be17a08; it cannot validate R4–R7 or production inquiry/FCM behavior. This reviewer did not interact with that device or independently verify its installed revision. Coordinator retains sole device control.

Still unverified: actual Compose/Activity configuration and process restoration, URI grants, same-owner missed-transition/relogin on Android, final rendered provider tabs/notification/refusal/retry journeys, creator/provider live backend ownership, actual FCM and OS-rendered/lock-screen delivery, TalkBack/visual checks and installed final-APK metadata. No remaining code-level C1/C2/R1–R7 blocker was established at be17a08, but those runtime/external checks remain pending. No PR, merge or publication is authorized or performed by this report.
