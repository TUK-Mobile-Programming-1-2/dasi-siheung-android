# Provider 인계 후속 구현

## 파일 lease
- 소유자: 현재 Codex 세션 term_ef4a9f89-33a0-4105-9644-ccff54e94455. 사용자의 직접 구현 지시로 기존 독립 리뷰 역할에서 전환; 이번 변경의 독립 리뷰는 다른 non-author가 필요함.
- 시작 기준: ce18677, git status --porcelain 비어 있음. 안내의 20개 WIP는 이미 기준 커밋에 포함됨. 이전 구현자 완료/lease 해제 기록 및 현재 provider 터미널 idle 확인, 다른 개발 명령 실행 없이 시작.
- 범위: core-data RemoteProviderApplications.kt / RemoteProviderReviews.kt 및 관련 src/test; feature-provider ProviderData.kt / RemoteProviderRepository.kt / ProviderViewModel.kt / ProviderScreens.kt / ProviderHost.kt, 신규 ProviderReviewsUi.kt, FakeProviderRepository.kt 및 관련 src/test. 공간 capacity/equipment/negotiable는 배포 계약 확인 후에만 매핑하며 계약 미확인 시 변경하지 않음.
- 완료 조건: conversation ID만 호스트 전달(누락 시 명확한 실패), 받은 후기 페이지 조회/로딩/오류/빈 목록/재시도 및 답글 진입·저장, 세션 종료/뒤로가기/중복 요청 안전성, 회귀 테스트.
- 금지: 타 worktree·backend 변경, app/shared root 수정, 계정/운영 mutation, 새 세션/브랜치/에이전트, commit/push/PR/merge. 모든 캐시 provider 내부.
- 기존 동결 소스 리뷰는 현 변경 승인으로 재사용할 수 없음.

## 결과와 계약 확인

- **1 구현:** ApplicationSummaryResponse/ApplicationResponse에 nullable Long conversationId를 추가. 생략·null·잘못된 비양수 ID는 채팅 미연결이며 신청 ID로 대체하지 않음. feature SpaceRequest에는 nullable String으로 정밀도 손실 없이 보존. 신청 상세 응답의 ID/공간 일치 확인 후 conversationId를 갱신하여 openChat이 호스트에 전달. 콜백이 없으면 호스트 미연결 표시.
- **2 구현:** 요청한 GET /api/v1/provider/reviews 어댑터와 페이지 조회, 받은 후기 목록 → 답글 작성/수정 연결. 내 공간 버튼 및 ProviderCommonExits.openReviews로 진입. 로딩·조회 오류·미연결·실제 빈 목록·재시도를 구분. 기존 답글 초기값, 500자/공백 검증, 전송 중 중복 차단, 서버 확인 응답 후 반영, 결과 불명 시 자동 재전송 대신 목록 재조회. 세션 종료 시 개인정보/답글/저장 상태 제거. 동시 접근 거부 시 저장 작업 취소 및 늦은 결과 차단. 리뷰 텍스트는 SavedStateHandle에 저장하지 않으며 구성 변경은 기존 ViewModel이 유지; 프로세스 재생성은 기존 루트로 복귀.
- **3 배포 대기:** capacity/equipment/negotiable 폼·전송을 활성화하지 않음. 읽기 전용 공개 Swagger HTTP200의 SHA256은 bb877fbf25f1fe1b5168f02e2fa271926c6c8668fa9bb93d3ef6b2f4bcb02715. 그 SpaceRequest/ProviderSpaceResponse에 세 필드가 없고 conversationId와 GET /api/v1/provider/reviews도 없음. GitHub backend main 2f97a70373ef053fea8b573fa152642d3041bb67의 ApplicationSummaryResponse/ApplicationResponse/SpaceRequest/ReviewController 원본도 동일하게 없음. 다른 backend 파일/브랜치를 변경하거나 fetch하지 않았음.
- 그러므로 1은 미래 선택 필드에 안전하게 대응하는 클라이언트 준비이고 2는 사용자 지정 경로와 기존 ReviewResponse/PageResponse 패턴의 **예정 계약 어댑터**임. query page/size 및 응답 페이지 모양은 아직 이 신규 endpoint의 배포 명세로 확인되지 않았으므로 배포 시 재대조 필요. 404/405는 연결 대기로 표시하며 성공한 빈 목록으로 변환하지 않음. 실제 서버 조회/저장 완료를 주장하지 않음.
- 신규 받은 후기 UI는 기존 Ds 색상/글꼴과 48dp 터치 영역·접근성 상태 알림을 사용한 기능 확장. Figma 일치/접근성 실기기 통과는 미확인. 첨부·공간 등록/수정·시설/비품 구분 등 기존 WIP 기능은 유지.

## 공개 어댑터 및 호스트 후속

- `ApplicationSummaryResponse.conversationId: Long? = null`, `ApplicationResponse.conversationId: Long? = null`.
- `SpaceRequest.conversationId: String? = null` (후행 기본 인자로 기존 호출 유지).
- `ProviderRoute(onOpenChat: ((conversationId: String) -> Unit)? = null, …)`의 함수 타입은 기존과 같으며 전달 의미를 conversationId로 수정.
- `RemoteProviderReviews.list(authorization: String, query: PageQuery = PageQuery())` → `ApiResult<PageResponse<ProviderReviewResponse>>`. 읽기/답글 client 분리; providerRemote에서 기존 mutation 재전송 금지 client 유지.
- `ProviderRepository.reviews(): List<ReceivedReview>`; 미구현 host는 기본적으로 명확한 연결 대기 예외. `ReceivedReview(id, spaceTitle, reviewerName, rating, content, reply)`는 개인 텍스트를 toString에서 제외.
- `ProviderViewModel.openReviews(): Boolean`, `loadReviews()`, `openReply(id: String)`, `editReply(text: String)`, `sendReply()`, `refreshReviewsAfterReply()`.
- `ProviderViewModel.commonExits(toProvider).openReviews`는 제공자 받은 후기 진입. 기존 common의 제공자 메뉴 표시 정책은 common 소유이므로 수정하지 않음; 자체 내 공간 버튼으로도 진입 가능.
- app debug 호스트는 현재 onOpenChat=null이고 창작자 대화방 구현은 다른 소유자임. 실제 호스트에서 conversationId를 소비하는 연결/독립 통합 검증은 남음. app/core-ui/공통 navigation/설정·루트 Gradle은 변경하지 않음.

## 실제 검사

모든 명령 cwd는 provider이며 기존 SDK/JBR를 읽고 `--offline`으로 실행. GRADLE_USER_HOME=.cache/gradle-user-home, ANDROID_USER_HOME=.cache/android, TMPDIR=.cache/tmp, XDG_CACHE_HOME=.cache, project-cache-dir=.cache/project-gradle. 설치/원격 mutation 없음.

- 최초 targeted.log: **실패**. 새 JUnit 테스트가 runBlocking의 마지막 RecordedRequest 반환으로 void가 아니었음. Unit 반환으로 수정.
- targeted2.log: **exit0**, RemoteProviderWritesTest 및 ProviderReviewsStateTest/ProviderHostTest/ProviderNavigationTest/RemoteProviderRepositoryTest 통과.
- regression.log: **exit0**, core-data/provider 전체 단위 테스트 + provider lintDebug + app assembleDebug/assembleRelease 통과.
- 이후 접근 거부/답글 경합 보강과 회귀 테스트를 추가한 **최종 final.log: exit0, BUILD SUCCESSFUL**. 정확한 명령: `./gradlew --offline --no-daemon --project-cache-dir "$PWD/.cache/project-gradle" :core-data:testDebugUnitTest :feature-provider:testDebugUnitTest :feature-provider:lintDebug :app:assembleDebug :app:assembleRelease` (위 환경 변수 적용).
- 최종 XML 집계: core-data 151건(통과150/skip1/실패0/오류0), feature-provider 198건(통과198/skip0/실패0/오류0). **총349건, 통과348, opt-in skip1, 실패/오류0**. skip은 기존 SystemRepositoryTest.liveLocalBackend. 신규 테스트 14건: DTO/요청2, repository2, 상태·경합10. 테스트는 로컬 fixture/MockWebServer이며 live integration이 아님.
- provider lintDebug: 경고8, 오류0. 기존 shadowed extension/테스트 non-null assertion 및 Gradle deprecated 경고는 남음. app release는 unsigned 산출물이며 설치/실행 검증 아님.
- git diff --check 통과. 최종 수정 소스/테스트 14개 및 XML/APK/로그 해시는 provider 내부 `.cache/provider-followup-2026-11-05/validation-receipt.json`에 기록. 기존 frozen manifests/reports는 덮어쓰지 않음.

## 미실행/남은 경계

실계정 로그인·채팅방 이동·받은 후기 조회·답글 저장, 기기/Compose UI/TalkBack/화면 캡처, common 최신 변경과의 결합 통합 및 독립 코드/보안 리뷰는 **미실행/미확인**. backend 배포 후 conversationId 타입·nullable 규칙, provider reviews의 정확한 page/filter/응답 계약을 재대조하고 공간 세 필드의 이름/타입/검증/응답 복원 규칙이 확인되면 폼/PUT 매핑과 회귀 테스트를 활성화해야 함. 임의의 서버 필드·운영 데이터·GPS·시설 대체값은 만들지 않음.

사용자의 직접 구현 지시로 본 세션은 이번 후속 변경의 저자가 되었으므로 이전 non-author 리뷰 역할/동결 검토를 이번 구현 승인으로 재사용하지 않음. 소스/테스트는 **미커밋**이며 commit/push/PR/merge하지 않음. 구현 파일 lease는 최종 검증 후 해제, 다른 writer는 이 보고서와 정확한 diff를 읽고 새 lease로 이어받아야 함.


## 발행 전 CI 후속 lease
사용자 지시(common/provider commit·push→test 재검증→integration)에 따라 provider 발행 담당은 현재 세션. common PR26 CI run41977211685에서 RemoteProviderRepositoryTest.a403OnAReadDropsWhatWasShownAndSaysWhy 및 aReadRefreshesAndReplaysOnceAfterA401가 TestMainDispatcher 동시 접근 IllegalStateException으로 실패함을 원격 로그로 확인. 해당 테스트 파일은 기존 편집 범위이며, 생성한 ViewModel scope를 cancel/join한 뒤 resetMain하도록 정리 절차를 수정하고 검증한다. 다른 팀 파일·브랜치는 수정하지 않음.
