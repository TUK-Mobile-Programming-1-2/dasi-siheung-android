# provider × user-branch 공통 화면 연결 — task_d442e3f4297c (2026-11-04)

## lease·기준 (쓰기 전에 기록)

- 작성자: provider Claude, 관측 모델 Opus 5.5(`claude-opus-5-5`), effort high(사용자가 `/model`로 설정·확인). 전역 기본값은 바꾸지 않았다. 코디네이터: `term_a8b8042f…`.
- 워크트리 `/Users/woojin/orca/workspaces/dasi-siheung-android/provider`, branch `provider`, HEAD `a192c3f`. 커밋하지 않았다.
- 단독 source lease: `feature-provider/src/main`, `feature-provider/src/test`. 쓰지 않은 곳: app main/debug, settings, core-ui, core-data, feature-provider build 설정, common 워크트리.
- 읽기 전용 기준: 사용자 branch `42683857a1010b6cbbcd4231a7cce95fde331a1c` 고정 소스(`…/.cache/user-reference/4268…/source`). 읽은 파일은 `core-ui/DsBottomNavigation.kt`(`DsNavItem`, `ProviderTabItem`), `feature-common/CommonNavigation.kt`(`CommonRoutes`, `CommonNavigator`, `commonGraph`), `MyScreen.kt`, `ChatListScreen.kt`, `app/MainActivity.kt`, `DasiApp.kt`.
- common 산출물 `common/docs/orchestration/development-2026-11-04/common-user-integration.md`: 확인한 시점에는 lease 절만 있었고 provider 계약은 아직 없었다. 고정 사용자 소스를 기준으로 맞췄다.

### 착수 전 동결 해시

착수 전 기존 WIP(FR-4·FR-5 미커밋 수정)의 sha256은 `.cache/user-common-2026-11-04/baseline.sha256`에 있다. Codex 리뷰(`fr4-fr5-review-codex-2026-11-04.md`, **ACCEPT_WITH_NOTES**)가 본 diff는 `git diff -- feature-provider` sha256 `9371092d…`다.

- 이번 작업으로 `ProviderScreens.kt`, `ProviderViewModel.kt`가 바뀌었다. 따라서 그 리뷰 revision은 **이전 revision**이 됐다. 현재 `git diff -- feature-provider` sha256은 `663ade82…`이고, 새 파일 2개는 별도다(아래 표).
- FR-4·FR-5 내용(`ProviderData.kt` `0be6ef1d…`, `ProviderAttachments.kt` `17555162…`, `ProviderViewModelTest.kt` `6f4ddf2d…`)은 동결 해시와 같아 그대로 남아 있다.
- `ProviderScreens.kt`의 FR-4 줄(이름 60자, 소수 면적 입력)도 그대로다. 이번 변경은 기본 VM 공급 함수와 import만 옮겼다.

## 바뀐 파일

> 이 표와 아래 "테스트·검사"의 108개 수치는 리뷰 전 **이전 revision**이다. 현재 해시와 결과는 맨 아래 "수정 1" 절을 본다.

| 파일 | 상태 | sha256 |
| --- | --- | --- |
| `feature-provider/.../ProviderHost.kt` | 신규 | `e5d406edf950a84a73f4a52dd50514f8e88f43b6cf0596322029d25f890d91ee` |
| `feature-provider/.../ProviderViewModel.kt` | 수정(+`showRoot`, `openRequest`) | `8194e4bc310e5cc4df3795876d41fdf2d7470e97ca2da5ce0df86c0f1ed3b2a9` |
| `feature-provider/.../ProviderScreens.kt` | 수정(기본 VM을 `providerViewModel()`로 옮김, KDoc) | `940fb1ebbeff52c35b214614b0db7d869ba58c12ef2ba921f442afbf2235c1ad` |
| `feature-provider/src/test/.../ProviderHostTest.kt` | 신규, 테스트 8개 | `942a751ff077936bcb85d634b6afb366b529d7ac58730629082adfa7a67ec07b` |

공개 시그니처 호환: `ProviderRoute`, `ProviderTab`, `ProviderBottomBar`, `ProviderViewModel`의 기존 공개 함수는 그대로다. 기본값 함수 이름만 private `defaultProviderViewModel()`에서 public `providerViewModel()`로 바뀌었고, 동작은 같다(빈 DEFAULT_ARGS, 실제 첨부 reader). feature-common, 공유 core-ui 바, Hilt, DTO는 import하지 않았다. 의존성 없는 seam이라 공유 소스가 오기 전에도 모듈이 컴파일된다.

## 정확한 시그니처

```kotlin
// ProviderScreens.kt (기존 그대로)
enum class ProviderTab(val label: String) { MySpace("내 공간"), Requests("받은 신청"), Chat("채팅"), My("마이") }
typealias ProviderBottomBar = @Composable (active: ProviderTab, onSelect: (ProviderTab) -> Unit) -> Unit
@Composable fun ProviderRoute(
    onExit: () -> Unit = {},
    onTabSelected: ((ProviderTab) -> Unit)? = null,          // Chat/My 탭 → host. null = "… 화면은 아직 연결되지 않았어요"
    onOpenChat: ((requestId: String) -> Unit)? = null,       // HST-04 채팅 → host. 신청 id이며 대화 id가 아님
    viewModel: ProviderViewModel = providerViewModel(),
    facilities: ProviderChoicePresentation = ProviderChoicePresentation(),
    buildingUses: ProviderChoicePresentation = ProviderChoicePresentation(),
    bottomBar: ProviderBottomBar? = DefaultProviderBottomBar, // provider 루트에서만 보임. 등록·검토·대화상자에서는 숨김
)

// ProviderHost.kt (신규)
@Composable fun providerViewModel(owner: ViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)): ProviderViewModel
data class ProviderCommonExits(
    val openApplications: () -> Unit,                         // 마이 "신청 내역" → 받은 신청
    val openApplicationDetail: (requestId: String) -> Unit,   // 신청 링크 → 대기 중이면 그 검토
    val browseSpaces: () -> Unit,                             // 채팅 목록 빈 상태 → 내 공간
    val openFavorites: (() -> Unit)? = null,                  // 창작자 전용: provider 화면 없음
    val openReviews: (() -> Unit)? = null,                    // 창작자 전용: provider 화면 없음
    val openConversation: ((conversationId: String) -> Unit)? = null, // 사용자 branch 대화방 TODO
)
fun ProviderViewModel.commonExits(toProvider: () -> Unit): ProviderCommonExits

// ProviderViewModel.kt (신규 공개 함수)
fun showRoot(tab: ProviderTab): Boolean    // host → provider 루트. 같은 루트면 스택 유지, 다른 루트는 루트에서만, Chat/My는 false
fun openRequest(requestId: String): Boolean // host → 받은 신청 + 검토. 루트에서만. 반환값은 "지금 보이는가". 로드 중·실패면 기다림(수정 1 절). 로드 후 없거나 처리된 신청은 "신청을 찾을 수 없어요"
// 기존: onBottomTab(tab, host), openChat(requestId, host), back(), state.rootTab, state.showsTabBar
```

탭 대응: `ProviderTab` 이름은 core-ui `ProviderTabItem` 이름(MySpace, Requests, Chat, My)과 같다. host는 `ProviderTabItem.valueOf(tab.name)`과 `ProviderTab.valueOf(item.name)`으로 바꾼다. 라벨도 같다. `tabNamesMatchTheSharedProviderTabItem` 테스트가 이 계약을 고정한다.

## host 조립 레시피 (common 소유 app host에서, 코디네이터가 test에서 조립)

provider branch에서는 app main을 고치지 않았다(common 단독 작성). 아래는 common의 `commonGraph`, `CommonNavigator`, `DsBottomNavigation`, `ProviderTabItem`이 합쳐진 뒤 쓸 연결 방법이다. 사용자 main의 창작자 데모 그래프와 `PendingLogin` 우회는 가져오지 않는다.

```kotlin
@Composable
fun ProviderApp(toLogin: (AccountRole?) -> Unit /* 01 인증 host가 제공. 성공 인증을 만들지 않음 */) {
    val nav = rememberNavController()
    val activity = LocalActivity.current as ComponentActivity
    val providerVm = providerViewModel(activity)          // 마이·채팅에 다녀와도 같은 VM: 스택·초안 유지
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val toProvider = { nav.switchTab(PROVIDER) }           // 사용자 소스의 switchTab(saveState/restoreState)과 같은 방식
    val exits = providerVm.commonExits(toProvider)
    val hostBar: ProviderBottomBar = { active, onSelect ->
        DsBottomNavigation(ProviderTabItem.entries, ProviderTabItem.valueOf(active.name), { onSelect(ProviderTab.valueOf(it.name)) })
    }
    Scaffold(bottomBar = {
        // 공통 탭 루트(마이·채팅)에서만 host가 바를 그린다. provider 화면에서는 provider가 hostBar를 루트에서만 그린다.
        val commonTab = when (route) { CommonRoutes.MY -> ProviderTabItem.My; CommonRoutes.CHAT_LIST -> ProviderTabItem.Chat; else -> null }
        if (commonTab != null) DsBottomNavigation(ProviderTabItem.entries, commonTab, { item ->
            when (item) {
                ProviderTabItem.My -> nav.switchTab(CommonRoutes.MY)
                ProviderTabItem.Chat -> nav.switchTab(CommonRoutes.CHAT_LIST)
                else -> { toProvider(); providerVm.showRoot(ProviderTab.valueOf(item.name)) }
            }
        })
    }) { padding ->
        NavHost(nav, startDestination = PROVIDER, Modifier.padding(padding)) {
            composable(PROVIDER) {
                ProviderRoute(
                    onTabSelected = { tab -> nav.switchTab(if (tab == ProviderTab.My) CommonRoutes.MY else CommonRoutes.CHAT_LIST) },
                    onOpenChat = null,          // 대화방(USR-06) TODO: 연결 전까지 provider가 "채팅 화면은 아직 연결되지 않았어요"를 보여 줌
                    viewModel = providerVm,
                    bottomBar = hostBar,
                    // facilities/buildingUses: OptionsReader adapter가 붙기 전까지 기본값(미요청 상태)
                )
            }
            commonGraph(nav, CommonNavigator(
                openApplications = exits.openApplications,
                openFavorites = exits.openFavorites ?: UNAVAILABLE,      // 아래 "공백" 참조: no-op로 두지 않는다
                openReviews = exits.openReviews ?: UNAVAILABLE,
                openChatTab = { nav.switchTab(CommonRoutes.CHAT_LIST) },
                openConversation = exits.openConversation ?: UNAVAILABLE_ID,
                openChatSearch = UNAVAILABLE,                            // 사용자 소스에서도 시안 없음
                browseSpaces = exits.browseSpaces,
                openApplicationDetail = exits.openApplicationDetail,
                toLogin = toLogin,
                appVersion = BuildConfig.VERSION_NAME,
            ))
        }
    }
}
```

`UNAVAILABLE`과 `UNAVAILABLE_ID`는 host가 "아직 연결되지 않았어요"를 보이는 동작이어야 한다. `CommonNavigator`가 null을 받지 않아 provider 쪽에서는 강제할 수 없다. 더 나은 방법은 common의 `MyScreen`이 역할별로 타일을 숨기는 것이다(공백 2).

동작 보장(VM 테스트로 확인):
- 마이에서 내 공간·받은 신청을 누르면 provider는 떠날 때의 루트와 스택, 등록 초안으로 돌아온다.
- 루트가 아니면(등록·검토 대화상자·제출 중) host 명령이 흐름을 버리지 않는다.
- 공통 화면의 신청 링크는 대기 중인 신청만 검토로 연다. 없거나 처리된 신청은 알림으로 알린다.
- 등록·검토·대화상자에서는 바가 숨겨진다. 선택 탭은 `state.rootTab`이 정한다.

## 테스트·검사 (실제 실행)

- `./gradlew --no-daemon :feature-provider:testDebugUnitTest :feature-provider:lintDebug :app:assembleDebug --rerun-tasks` → exit 0. 테스트 **108개, 실패 0, 오류 0, 건너뜀 0**(기존 100 + 신규 8). lint **오류 0, 경고 7**(기존과 같음). `:app:assembleDebug` 성공(app은 바꾸지 않았고, 기존 provider 미리보기 host가 새 기본값으로 컴파일됨).
- 신규 `ProviderHostTest`: `tabNamesMatchTheSharedProviderTabItem`, `returningFromAHostTabKeepsTheDraftAndRoot`, `showRootKeepsOpenFlowsAndRefusesHostTabs`, `showRootIsRefusedWhileSubmitting`, `openRequestOpensThePendingReviewFromAnyRoot`, `openRequestForAGoneOrDecidedRequestSaysSo`, `commonExitsMapToProviderScreensAndLeaveCreatorExitsUnavailable`, `reviewChatEmitsTheRequestIdOnly`.
- 변이 검사: 처음 5개 중 2개가 살아남았다.
  - Chat/My 가드 제거: 살아남음. 가드가 중복이었다(`selectTab`이 이미 Chat/My를 거부). 가드를 지웠다.
  - `openRequest`의 루트 가드 제거: 살아남음. 등록 중 호출 검사가 없었다. 테스트를 보강했고, 재실행하니 실패로 잡혔다.
  - 최종 4/4가 실패로 잡혔다. `showRoot`가 흐름을 버림, `openRequest` 루트 가드, `commonExits`의 `toProvider` 누락, 상세 링크를 루트로 대체.
  - 원본은 sha256로 바이트 동일 복구를 확인했다.
- 실행하지 않음: 기기, 에뮬레이터, ADB, Compose UI 테스트, 화면 확인. common 공유 소스와 합친 빌드는 없다(common 코드가 이 branch에 없음). 실서버도 실행하지 않았다.

## 공백 (backend·host·제품)

1. **대화방:** 사용자 branch의 `openConversation`은 TODO다. provider의 `onOpenChat`은 **신청 id**를 낸다. 신청 id에서 conversationId를 얻는 계약(backend #36)과 대화 화면이 없다. 그래서 `openConversation = null`로 두고 "채팅 화면은 아직 연결되지 않았어요"를 보여 준다. 가짜 대화나 provider 권한을 만들지 않았다.
2. **마이 라벨(common 소유):** 사용자 `MyScreen`은 역할과 상관없이 "신청 내역 / 찜한 공간 / 내 후기 / 채팅" 타일을 보인다. provider에게 맞는 라벨("받은 신청")과 찜·후기 숨김은 common의 `MyScreen` 수정이 필요하다. provider는 의미 대응(`ProviderCommonExits`)만 제공한다. 채팅 목록 빈 상태의 "공간 둘러보기" 문구도 같다.
3. **설정·계정·신고·권한·고객지원·법률 문서:** 모두 `commonGraph` 안에서 마이 → 설정으로 이동한다(common 소유). provider 화면에는 이 화면들로 가는 시안 진입점이 없어서 provider 쪽 콜백은 만들지 않았다.
   - 신청자 신고(`CommonRoutes.report("user", …)`), 등록 화면 도움말 아이콘(현재 장식) → FAQ, 내 공간 알림 아이콘(NOTI-02)은 제품 결정이 필요하다. 결정되면 같은 방식(null이면 미연결 표시)으로 콜백을 추가한다.
4. **로그인·로그아웃·계정 전환(`toLogin`):** 01 인증 host 소유다. 현재 Fake 바인딩이다. provider는 인증 성공을 만들지 않는다.
5. **선택지 연결:** `facilities`/`buildingUses`의 OptionsReader adapter, 원격 Repository, 쓰기 API, 업로드는 범위 밖이다(별도 lease 필요).
6. **조립 검증:** 위 레시피는 common 코드와 합친 test에서 코디네이터가 조립하고 빌드해야 한다. 실제 화면 통합과 기기 확인은 그 뒤에 해야 한다.

## 수정 1: Codex 리뷰 REQUEST CHANGES(P2) — 첫 로드 전 신청 링크 유실 (task_ab9bad096e1d)

근거(읽기 전용): test `docs/orchestration/development-2026-11-04/user-common-provider/provider-codex-review.md`. 관측 모델 Opus 5.5, effort high. lease는 `feature-provider/src` main·tests로 같다. app, core, 다른 워크트리는 쓰지 않았고 커밋하지 않았다.

**결함:** 새로 만들어진 VM이 첫 로드를 끝내기 전에 `openRequest`를 받으면, 빈 목록을 근거로 "신청을 찾을 수 없어요"를 띄우고 링크를 버렸다. 로드 실패도 같은 문구로 표시돼 없는 신청과 구분되지 않았다. 리뷰어의 정적 분석대로였고, 원래 코드로 되돌린 변이에서 새 테스트 9개가 실패해 실제로 재현했다.

**수정(`ProviderViewModel.kt`만):** VM 안에 대기 링크 하나(`deferredLink`)를 둔다.

| 상황 | 동작 |
| --- | --- |
| 로드 중 또는 로드 실패 상태에서 링크 도착 | 받은 신청 루트로 가서 기다린다(스피너 또는 다시 시도). 알림 없음. 반환값 false는 "지금은 안 보임"이다 |
| 로드 성공 | 그 목록으로 판단한다. 대기 중이면 검토를 열고, 없거나 처리됐으면 기존처럼 "신청을 찾을 수 없어요". 한 번만 처리하고 다음 로드에서 다시 알리지 않는다 |
| 로드 실패 | 링크를 지키고 오류 화면을 유지한다. 다시 시도가 성공하면 그때 판단한다. 없는 신청으로 분류하지 않는다 |
| 이미 불러온 뒤 새로고침 중 | 옛 목록에 아직 없을 수 있어 묻지 않고 새 목록을 기다린다 |
| 새 `load()`가 진행 중 로드를 취소 | 취소된 로드는 아무것도 처리하지 않고, 새 로드가 한 번 처리한다 |
| 오래된 로드의 신청 읽기가 실패했는데 더 새 읽기가 이미 적용됨 | 오류가 생기지 않으므로 그 새 목록으로 처리한다 |
| 링크가 여러 개 | 마지막 링크만 남는다 |
| 이후 사용자 이동(바 탭, host의 마이·채팅 이동, 필터 변경, `showRoot`, 다른 화면 열기, 뒤로) | 링크를 버린다. 늦은 로드가 사용자를 검토로 끌고 가지 않는다 |
| 연결 안 된 탭 탭(host null) | 화면이 안 바뀌므로 링크를 유지한다 |
| 등록·검토·제출 중 도착 | 기존처럼 거부(false)하고 기다리지 않는다. 열린 흐름을 덮지 않는다 |

대기 중에는 등록을 포함해 다른 화면이 열리면 링크가 먼저 버려지므로, 늦은 링크가 제출 흐름을 덮는 경로가 없다.

**유지·한계:**
- 대기 신청만 검토로 여는 가드와, 로드 후 없음·처리됨 문구는 그대로다(처리됨도 기존 문구 "신청을 찾을 수 없어요"를 쓴다). 기존 테스트는 고치지 않았다.
- 링크는 저장하지 않는다. 프로세스가 죽으면 사라지며, host가 다시 전달해야 한다. 일회성 이벤트라 의도한 동작이다.
- `ProviderCommonExits`와 공개 시그니처는 그대로다. `ProviderHost.kt`, `ProviderScreens.kt`도 바뀌지 않았고, host 레시피를 고칠 필요는 없다.

**현재 해시(이번 수정으로 바뀐 2개가 위 표를 대체):**

| 파일 | sha256 |
| --- | --- |
| `ProviderViewModel.kt` | `bd4948ecea4f33214ddb4500c5130a4e1f6035bb849a9c25e2c32800de4d5222` |
| `ProviderHostTest.kt` | `dc677f292c9887f8346261be17973ae21c28480ccd12ed67fcc0375af89e1899` |
| `ProviderHost.kt`(그대로) | `e5d406edf950a84a73f4a52dd50514f8e88f43b6cf0596322029d25f890d91ee` |
| `ProviderScreens.kt`(그대로) | `940fb1ebbeff52c35b214614b0db7d869ba58c12ef2ba921f442afbf2235c1ad` |

FR-4·FR-5 WIP는 보존했다: `ProviderData.kt` `0be6ef1d…`, `ProviderAttachments.kt` `17555162…`, `ProviderViewModelTest.kt` `6f4ddf2d…`가 동결 해시와 같다. 리뷰 판정은 이전 ViewModel 해시 `8194e4bc…`에 대한 것이므로 재검토가 필요하다.

**실제 실행한 검사:**
- 대상 테스트 `:feature-provider:testDebugUnitTest --tests '*ProviderHostTest*'` → 17개 통과(기존 8 + 신규 9).
- `./gradlew --no-daemon :feature-provider:testDebugUnitTest :feature-provider:lintDebug :app:assembleDebug --rerun-tasks` → exit 0. 테스트 **117개, 실패 0, 오류 0, 건너뜀 0**. lint **오류 0, 경고 7**(이전과 같은 수). 빌드 성공.
- 신규 테스트: `aLinkBeforeTheFirstLoadOpensItsReviewOnceLoaded`(리뷰어 시나리오, `commonExits`와 `CompletableDeferred` 사용), `aLinkBeforeTheFirstLoadStillReportsATrulyMissingOrDecidedRequest`, `aFailedLoadKeepsTheLinkForTheRetryInsteadOfCallingItMissing`(공간·신청 읽기 실패 둘 다), `laterNavigationDropsAWaitingLink`(동작 7종), `anUnavailableHostTabDoesNotDropTheLink`, `theNewestWaitingLinkWinsAndARefusedLinkCannotReplaceAnOpenFlow`, `aReloadCancellingTheFirstLoadStillSettlesTheLinkOnce`, `aLinkDuringAReloadIsJudgedByTheNewList`, `anOutdatedLoadFailureStillSettlesTheLinkOnTheNewerList`.
- 테스트는 수정을 넣은 뒤 작성해 처음부터 통과했다. 그래서 실패 증거는 변이로 확인했다: **13/13 실패 확인**. 원래 결함 복원(실패 9개), 오류 시 대기 제거, 로딩 시 대기 제거, 성공 시 처리 제거, 오래된 실패 시 처리 제거, 오류에도 처리, 처리 후 링크 유지, `open`·필터·`selectTab`·host 탭·`showRoot`의 링크 폐기 제거, 연결 안 된 탭에서 폐기. 원본은 sha256로 바이트 동일 복구를 확인했다.
- 실행하지 않음: 기기, 에뮬레이터, ADB, Compose UI·내비게이션 테스트, common 코드와 합친 빌드, 실서버. 위 레시피의 실제 host 경로에서 콜드 링크는 아직 검증되지 않았다.
