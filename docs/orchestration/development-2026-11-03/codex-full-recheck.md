# Common / provider 독립 전체 재검토 — 2026-11-03

작성자: common Codex. **전체 구현 완료가 아니다.** 인증은 Fake 바인딩이며, 제공자 등록·업로드·신청 처리는 실제 서버에 연결되지 않았다. 새로운 제공자 읽기 계약 세 개는 수용 가능하지만, 이것을 제공자 기능 전체 완료로 확대할 수 없다.

## 검토 조건·파일 소유권·증거 수준

- 이 작업의 단독 작성 lease: Codex → 이 보고서 한 파일. 완료 조건은 A의 정확한 해시/CR-1 확인, B의 두 checkout 정적 감사, C의 PR 43개 소유권·구현 증거 대조다. 소스·기존 보고서·스테이징 WIP는 수정하지 않았다.
- 실제 관측 모델/effort: 현재 Orca 터미널 선택은 **GPT-6.1-Sol / high**였다. 요청한 `analysis-complex`의 xhigh 적용을 확인하지 못했다. 모델·계정·전역 설정 변경이나 새 세션 생성은 하지 않았다.
- `code-review-excellence` 및 그 review-techniques/review-patterns를 적용했다. 프로젝트 규칙·shared-skills·orchestration 문서·frontend 지침을 참고했다.
- common: branch `common`, HEAD `652a90d6a5f506c86255c6ab0dd8662a1bde2c7f`, 미커밋 두 RemoteProviderSpaces 파일 포함. 기존 staged orchestration 파일들은 검토 대상 소스 변경과 구별하고 보존했다.
- provider: HEAD `a192c3f52696b5ad26445739afed7c11b6aaf176`, 조회 시 clean. **읽기/검색만** 했다. 소스의 작성자가 누구인지 Git 내용만으로 확정하지 않고, 요청한 다섯 모듈의 현재 checkout 전체를 대상으로 했다.
- backend 기준: `57ebad8ac3c32a526aad30ef27cd7625db0e3c23`. `.cache/backend-pr-analysis-2026-11-03/manifest.json`의 11개 캐시 파일 해시가 모두 일치했다. 이 캐시는 backend 전체 소스가 아니다. 제공자 Controller/DTO는 소스 직접 대조했고, 나머지 업무는 고정 ref의 FRONTEND_GUIDE 및 저장된 PR 목록을 근거로 했다. 모든 backend Controller의 내부 권한·트랜잭션까지 독립 감사했다는 뜻은 아니다.
- 새 빌드/테스트/변이 테스트, fetch, 실제 HTTP 호출, 디바이스/에뮬레이터, Figma 접근은 **실행하지 않았다**. 아래 실행 수치는 기존 XML/로그·작성자 보고서의 증거이며 이번 실행 결과가 아니다. 운영 배포·실제 계정·스토리지·실기기 생명주기는 미검증이다.

경로 약칭(이후 `파일:행`은 아래 실제 경로를 기준으로 한다):

| 약칭 | 실제 경로 |
| --- | --- |
| C | `/Users/woojin/orca/workspaces/dasi-siheung-android/common` |
| P | `/Users/woojin/orca/workspaces/dasi-siheung-android/provider` |
| D | `core-data/src/main/java/com/dasisiheung/android/core/data` |
| DT | `core-data/src/test/java/com/dasisiheung/android/core/data` |
| FP | `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider` |
| FPT | `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider` |
| FA | `feature-auth/src/main/java/com/dasisiheung/android/feature/auth` |
| APP | `app/src/main/java/com/dasisiheung/android/MainActivity.kt` |
| BG | `C/.cache/backend-pr-analysis-2026-11-03/source/docs/FRONTEND_GUIDE.md` |
| BS | `C/.cache/backend-pr-analysis-2026-11-03/source/src/main/java/com/dasisiheung` |

## PART A — 정확한 새 테스트 해시 및 CR-1

| 파일 | SHA-256 | 결과 |
| --- | --- | --- |
| C/D/RemoteProviderSpaces.kt | `96790e9d765565c400de274a4b0a0c574a8b1071468bead6169a39b9e414806f` | 요청과 일치, 구현 변경 없음 |
| C/DT/RemoteProviderSpacesTest.kt | `7d2597355640e21c22a558da6e52fe2876434ab3d16fc2449b6df380ce3026c0` | 요청과 일치, Fix result 2 대상 |

**CR-1: resolved / accept.** `RemoteProviderSpacesTest.kt:186`의 테스트는 다음을 구분한다.

1. API seam 자체가 던진 CancellationException이 Failure로 삼켜지지 않는지 확인한다(:187).
2. 실제 로컬 MockWebServer가 요청을 받은 뒤 응답 헤더를 30초 지연한다(:194, :203).
3. 해당 클라이언트의 `EventListener.canceled(Call)`에 연결한 latch를 사용한다(:196). 호출 coroutine을 취소한 뒤 **HTTP Call 자체의 cancel 이벤트가 5초 안에 발생했는지** 검사한다(:204–205).
4. job 종료의 5초 제한과 cancelled/미완료 결과를 추가 검사한다(:206–207).

따라서 job만 cancelled가 되고 transport는 계속 도는 구현은 latch를 내리지 못해 :205에서 실패한다. 이전의 job 상태 검사만 통과하는 허점을 닫았다. `proofs`를 NonCancellable로 감싸 실제 요청 취소를 막는 변이도 같은 이유로 검출한다. 이 판단은 소스의 관찰 지점과 시간 제한에 대한 독립 정적 확인이다.

`claude-provider-read-contracts.md:69`의 Fix result 2는 해당 임시 변이에서 12개 중 1개 실패, byte-identical 복원 후 12/12 및 전체 45/0 failed/1 skipped를 보고한다. 이번에 변이를 재실행하지는 않았다. 존재하는 `.cache/build/core-data/test-results/testDebugUnitTest/TEST-*.xml`을 직접 합산하면 **45 tests / 0 failures / 0 errors / 1 skipped**, RemoteProviderSpacesTest **12/12**, XML 시각은 **2026-11-03T06:42:17Z**대로 보고와 일치한다. XML만으로 전체 실행 당시 소스 해시까지 결속되는 것은 아니다.

세 GET의 path/query/Authorization, nullable 검수 필드, Long id/size, raw decimal, offset 없는 시각, unknown code 보존, 오류/비JSON/취소, 민감 DTO toString을 다시 대조했다. `RemoteProviderSpaces.kt:94`의 `spaces(status,page,size)`, `space(spaceId)`, `proofs(spaceId)`는 고정 Controller와 일치한다. `backendRetrofit`/Envelope/PageResponse/PageQuery/apiCall 재사용이며 새 토큰 획득·DI·UI·업로드 경로를 만들지 않는다. RawNumberSerializer(:70)는 decode/encode 모두 JSON 숫자 전체 문법을 검사하고 유효 원문을 보존한다. 음수·지수 허용은 읽기 표현의 보존이며 공간 등록 validation을 대신하지 않는다.

기존 Argon recheck의 accept는 **동일 구현 + 이전 테스트 해시**에 대한 증거다. 이번 테스트 관찰 강화는 보안 sink를 추가하지 않지만, 전체 앱의 새 보안 승인으로 해석하지 않는다. 좁은 `common-provider-read-contracts` 작업 판정은 **accept**다.

## PART B — 두 worktree 전체 정적 감사

### 전체 범위와 모듈별 결론

소스/테스트 목록, 주요 실행 경로, DI·Gradle 의존/진입점, manifest·XML 리소스, 기존 검사 증거를 확인했다. Kotlin 파일은 common 39개(테스트 15), provider 45개(테스트 16)다. 테스트는 실행하지 않았으므로 모든 assertion의 변이 검출력을 인증하지 않는다. XML 리소스의 well-formed 확인은 레이아웃·접근성·Android 리소스 링크 검증을 대신하지 않는다.

| 모듈 | common 현재 상태 | provider 현재 상태 / 미검증 |
| --- | --- | --- |
| core-data | 공통 Envelope/errors/PageQuery, options 1h 캐시, auth/member 계약, session seam, ping, 새 제공자 GET 계약. prod SessionStore 없음. 아래 FR-1 존재 | 복사된 공통 기반. 최신 RemoteProviderSpaces 계약은 없음. 운영 auth/세션 바인딩 없음 |
| core-ui | theme/공통 입력·버튼/숫자 offset 변환. 기존 성능 수정 유지. 실기기 TalkBack·폰트 확대·터치 영역은 미검증 | 이전 common 기반도 포함. common 수정 수용 여부를 provider 전용 UI 검사 통과와 혼동하면 안 됨 |
| feature-auth | 역할 저장/시작 실패·재시도, email+password, signup, unrouted OTP/recovery. 비밀 상태 redaction 및 기존 회귀 수정 유지. 인증 성공 구현 없음 | 이전 공통 auth 복사본이며 common 최종 수정과 차이 있음. 아래 동기화 설명 참조 |
| feature-provider | 이전 Fake 3개 production 파일. 파일 입력은 count/boolean 모의. 아래 FR-2/3 존재 | 별도 9개 production 파일: 선택지 presentation, 실제 문서 picker/제한 reader/thumbnail, 상태·내비게이션·신청 Fake 개선. 원격 Repo 아님. FR-4/5 및 연결 gap |
| app | release graph는 role/login/email/signup뿐(C/APP:79). debug preview/지도/ping 진입점은 제품 연동 아님 | P/APP:63도 auth-only. 로그인 뒤 provider host 연결 없음. debug preview 시연은 실제 인증·제출 성공 근거가 아님 |

### 지적 사항

정적 재현 시나리오와 실행 재현을 구별한다. P2는 해당 경로를 실제 통합하기 전에 고칠 정확성 문제, P3는 문서/표현 정합성 문제다. 새 P0/P1 exploit을 확인하지는 못했다.

#### FR-1 — P2 — 로그아웃/계정 교체 후 시작된 이전 계정의 성공 응답을 반환할 수 있음

- **위치:** C/D/Session.kt:46–47, :86–87 (P의 같은 foundation도 사용 전 확인 필요).
- **시나리오:** A 자격증명으로 GET 시작 → coroutine이 응답 대기 → logout 또는 B 로그인 설치 → A GET이 200 성공. 첫 응답은 generation 확인 없이 바로 반환한다(:47). refresh 뒤 replay도 호출 *전*에만 generation을 검사하고, 응답이 끝난 뒤는 검사하지 않는다(:87). 호출자가 세션별 state 검사를 하지 않으면 로그아웃 뒤 화면/캐시에 A의 데이터를 다시 넣을 수 있다. 토큰 자체를 다시 저장하는 버그라는 뜻은 아니다.
- **권고:** 응답 전달 시점의 세션 generation과 계정 소유권을 검증하거나, repository/host에 동일한 검사와 취소의 명시적 계약을 두고 모든 consumer에서 보장한다. 첫 200·replay 200 각각의 대기 중 logout/계정 교체 테스트를 추가한다. mutation 자동 재시도를 도입해서 해결하면 안 된다.
- **현재 테스트의 구멍:** C/DT/SessionTest.kt:143은 첫 요청이 **401**인 경로의 logout 차단을 검증한다. 성공 200의 늦은 전달을 검증하지 않는다. 현재 remote auth/UI가 미연결이므로 실사용 개인정보 노출을 관측한 것은 아니며 **통합 전 foundation 위험**이다.

#### FR-2 — P2 — common 제공자 초안은 입력/복원 크기 제한 없이 SavedState에 저장됨

- **위치:** C/FP/ProviderViewModel.kt:44, :58, :143–145; C/FP/ProviderScreens.kt:458.
- **시나리오:** 주소·기간·비품 칸에 매우 큰 문자열을 붙여 넣으면 VM이 그대로 초안에 넣고 SavedStateHandle에 저장한다. Activity 상태 저장 시 Bundle 크기 초과 또는 메모리 부담 가능. 숫자 offset 변환의 기존 성능 문제와는 별개다. 오래된 큰 초안도 복원 제한이 없다.
- **권고:** 상태에 넣기 전에 필드별 상한을 적용하고, 기존 SavedState 복원도 한번 정규화한다. 정상 입력 보존·상한 초과·이전 큰 초안 복원·실제 Parcel 크기를 구분해 검증한다. provider의 경계 처리(P/FP/ProviderViewModel.kt:352, :372)는 참고 가능한 구현이며 여기서 소스를 옮기지는 않았다.
- **현재 테스트의 구멍:** C/FPT/ProviderViewModelTest.kt:227의 recreation은 정상 크기 초안만 사용한다. 현재 23개 통과가 이 문제를 검출한다는 뜻은 아니다. 실기기 TransactionTooLarge 재현은 미실행이다.

#### FR-3 — P2 — common의 중복 review 진입 뒤 이미 처리된 review가 남음

- **위치:** C/FP/ProviderViewModel.kt:82, :125, :131; C/FP/ProviderScreens.kt:402.
- **시나리오:** 같은 신청 행의 빠른 두 번 탭이 `open(Review(id))`를 두 번 전달하면 stack에 Review가 두 개 쌓인다. 승인/거절 성공은 하나만 pop하므로 아래의 같은 Review가 남는다. 화면에는 처리 버튼이 남지만 isPending guard 때문에 더 이상 동작하지 않는다. 서버 중복 승인을 주장하는 finding은 아니다.
- **권고:** 중복 목적지/처리 중 진입을 막고, mutation·refresh로 이미 결정되거나 사라진 review를 stack에서 정리한다. double-open → approve/reject → root/list 복귀를 검증한다. P/FP/ProviderViewModel.kt:183은 중복/중단 상태 진입을 이미 방어한다.
- **현재 테스트의 구멍:** C/FPT/ProviderViewModelTest.kt:92의 반복 승인 테스트는 confirmation/action 중복 방어를 검증할 뿐, review 목적지의 두 번 open을 검증하지 않는다.

#### FR-4 — P2 (실서버 연결 차단, 현재 Fake의 장애로 오인하지 않음) — 제공자 등록 폼을 그대로 SpaceRequest로 제출할 수 없음

- **위치:** P/FP/ProviderData.kt:117–159; P/FP/ProviderViewModel.kt:524. C의 이전 초안도 같은 연결 gap을 가진다. 기준: BS/dto/space/SpaceRequest.java:27–72.
- **실패 시나리오:** 현재 초안을 바로 원격 등록 DTO로 매핑하면 필수 description·latitude/longitude·activityTypes가 없고 buildingUse가 미선택이어도 최종 단계에 갈 수 있다. area는 양의 Int만 받아 유효한 33.06을 거절하고, dailyPrice는 0을 거절하면서 10,000,000 초과 Int는 허용한다. name 50 제한도 backend title 60과 다르다. period 자유 문자열은 availableDates 집합이 아니다. 시설 code UI만으로 이런 필수 계약 차이를 메울 수 없다.
- **권고:** 원격 연결 전에 title/description/좌표/decimal area/필수 용도·활동/가격/날짜 계약을 조립하고 경계값을 검증한다. capacity/Equip/협의 여부는 backend 필드가 확인된 것처럼 전송하지 않는다. region은 좌표로 서버가 판정하며 SpaceRequest에 임의 추가하지 않는다. 화면 추가 위치·문구는 제품 결정이 필요할 수 있지만 DTO/계약 검토까지 기다릴 이유는 없다.
- **현재 테스트의 구멍:** Fake.submit 기반 validDraft는 실제 SpaceRequest 필수 필드나 직렬화/400을 검사하지 않는다. MockWebServer 등록 요청 검사도 없다. 이는 Fake 작업을 부당하게 실패 처리하려는 것이 아니라 **등록 서버 연결 완료 주장에 대한 반증**이다.

#### FR-5 — P3 — 현재 source-confirmed 계약/배포 증거와 맞지 않는 주석

- **위치:** P/FP/ProviderData.kt:175, P/FP/ProviderAttachments.kt:8.
- `no upload or submit contract exists`는 #18/#19 이후 backend 기준과 맞지 않는다. 없는 것은 이 Android Repository의 원격 구현이다. `deployed Swagger` 일치는 이 재검토가 증명하지 않는다. 현재 MIME/10MB·20MB 상수 자체는 BS/service/UploadPolicy.java:14–16과 일치한다.
- **권고:** 각각 “Android remote submit/upload not implemented”, “pinned backend source policy”로 근거 수준을 표현한다. 현재 Fake 배너/성공 toast가 실제 저장을 명시적으로 부인하는 점(P/FP/ProviderViewModel.kt:528)은 올바르다. 테스트 통과로 배포 여부를 검증할 수 없다.

### 기존 닫힌 항목·동기화·보안 경계

`development-2026-11-01/common-function-audit.md`의 닫힌 F1/F2/F5/F12 및 R1/S1/T1 수정을 **common에서 새 finding으로 반복하지 않는다**. 현재 common에는 corruption handler, unknown/empty role 구분, StartupRoleState의 미전달 값 replay, auth 상태 redaction, 입력 제한, 숫자 변환 성능 수정이 유지된다. 새 회귀는 확인하지 못했다.

다만 provider HEAD의 복사된 auth/app/core-ui는 common의 최종 수정과 동일한 revision이 아니다(P/APP:49, :75, P/D/Auth.kt의 onboarding 읽기, P의 AuthViewModels/Signup/Components). 이는 common 수정의 회귀라는 판정이 아니라 **아직 전파하지 않은 다른 checkout**이다. provider feature 검사 통과를 공통 수정 포함 증거로 쓰면 안 된다. 통합 시 검토된 common 수정의 보존을 확인해야 한다. 닫힌 문제를 여기서 다시 상세 finding으로 발행하지 않는다. 반대로 provider 최신 feature-provider 수정도 common에는 없으므로 두 checkout 중 하나가 전체 완성본인 상태는 아니다.

| 보안/생명주기 영역 | 확인한 것 | 남은 한계·수용 조건 |
| --- | --- | --- |
| auth/권한 | C/D/Auth.kt:68의 CREATOR→USER 변환, 가입 USER/PROVIDER만. UI 역할 선택이 서버 권한을 부여하지 않음. Fake가 토큰/성공 인증을 만들지 않음 | 서버 token/member role에 따른 실제 host 진입·401/403 정책 미연결. OTP/recovery는 unrouted이며 새 API를 만들지 않았음 |
| 토큰/session | SessionTokens toString redaction, pair replacement seam, refresh 단일화 mutex, NonCancellable 회전 commit, generation 기반 logout/늦은 login 방어, read 1회 replay | FR-1. Android Keystore-backed SessionStore/기기 검증 없음. 실제 저장소 write 실패 시 회전된 토큰을 잃는 정책·clear 실패 처리도 메모리 fixture로 검증되지 않음. 보안 저장 구현 전 별도 검수 필요 |
| options/동시성 | C/D/Options.kt:25는 mutex, 1h TTL, backward-clock 만료, forceRefresh 실패 시 failure 전달/기존 fresh cache 유지. 취소 재전파 및 다음 시도 가능 | P presentation과 연결하는 실제 host adapter 없음. Loading/Error/Empty/NotRequested/unknown code를 UI별로 연결해야 함. facilities와 Equip는 분리되어 있음 |
| 제공자 읽기/PII | raw 시각·decimal·unknown code 보존, 명시 Authorization, private signed proof URL/원본 이름 toString redaction, body logging·자동 token 획득 없음 | 증빙 URL은 bearer secret. 현재 consumer/cache가 없다는 것과 미래 UI의 disk cache·SavedState·외부 Intent 안전성은 별개. 로그아웃 시 멤버별 데이터 폐기 필요 |
| 파일/URI | P/FP/ProviderAttachments.kt:40의 content URI 제한, limit+1 스트림 검사, signature/MIME·파일명 control/bidi 제거, 실제 bounded reader. 임시 문서 grant 복원은 NeedsCheck, submit 직전 재검사 | Android ContentResolver·BitmapFactory·문서 provider 차이·권한 회수·실제 thumbnail은 기기 검증 없음. URI/파일명 metadata는 SavedState에 있어 민감 정보로 취급해야 함. signature 검사는 안전한 파일 인증서가 아님 |
| 제공자 race | P VM은 dataset ticket/revision, mutation 후 신청 재조회, cancel 재전파, 중복 open 방어, attachment 작업 취소/늦은 결과 차단. 알려진 earlier provider 수정은 현재 코드에서 유지 | Common의 이전 제공자 VM에는 동일 방어가 전부 있지 않음. 실제 HTTP latency·process death/복원 중 파일 provider 재개는 미검증 |
| manifest/network | launcher exported와 debug preview/map/server 진입점을 구분. debug 전용 HTTP 예외와 제한된 진단 경로 확인. release 제품 기능과 혼동하지 않음 | 이전 audit에서 deferred인 backup/exported debug·네트워크 구성 등은 이번에 완료로 바꾸지 않음. 전체 merged 앱 보안 승인은 Argon의 두 파일 승인으로 대체 불가 |
| UI/접근성 | 현재 공통 theme/입력, provider 상태/오류/미연결 표시를 정적으로 확인. 미확정 HST-03은 P/FP/ProviderScreens.kt:330에 provisional로 명시 | 스크린샷/Figma 일치, 작은 버튼 터치 영역, TalkBack, 키보드/회전/대형 글꼴은 미검증. UI 완성·acceptance를 선언할 수 없음 |

### 테스트 품질·보고서 주장 대조

- RemoteProviderSpaces 테스트는 실제 Retrofit 요청을 받아 path/query/header를 검사한다. DTO를 직접 만들기만 하는 테스트보다 의미가 있으며 decimal 오염/미지 코드·큰 id/nullable을 구분한다. CR-1은 A처럼 실제 transport 취소 관찰로 강화됐다.
- OptionsTest(:18, :40, :56, :71, :84)는 만료/강제갱신 실패/empty와 null 구분/취소/동시 reader/clock rollback을 검사한다. OptionsReader만 존재한다는 이유로 provider 선택지 live 연결까지 검사한 것은 아니다.
- SessionTest는 gated coroutine으로 동시 refresh, 취소 중 commit, logout 중 rotation/늦은 login, 실패 정책을 검증한다. 그러나 FR-1의 성공 응답·실제 Keystore·디스크 실패는 빠져 있다.
- Provider의 attachment stream/상태·내비게이션·choice·VM 테스트는 잘못된 MIME/사이즈, 복원, 오래된 요청 결과, 실패 뒤 retry, 거절 사유, 수정된 필드별 입력 제한 등을 다룬다. 실제 Android reader/preview를 fixture가 대체하는 경계는 남아 있다. VM의 `bounded()` 방어와 공개 API로 도달 불가능한 최종 guard는 동작을 망가뜨려도 다른 불변식 때문에 테스트가 안 깨질 수 있다. 이는 기존 provider 보고서도 공개한 한계다.
- common 기존 XML: core-ui **2/0**, feature-auth **32/0**, feature-provider **23/0**(tests/failures), 모두 2026-11-01T14:22Z대. core-data의 새 45개 증거와 날짜가 다르다. 이 수치를 오늘 전체 빌드/검사 성공으로 합치지 않는다.
- provider `provider-function-audit.md`의 Fix result 3은 **76/0**, lint **0 errors/7 warnings**, assemble 성공을 보고한다. 이번 조회에서 common과 같은 `.cache/build/...` 위치의 provider XML은 확인하지 못했다. 따라서 그 수치는 **작성자 보고, 이번 독립 실행/결과 원본 재검증 미완료**다. 허위라고 판정하는 것은 아니다.
- common/provider report의 “Fake/local only”, 선택지 host 미연결, thumbnail/Parcel/기기 미검증 주장은 현재 코드와 일치한다. 실제 제출/업로드·실서버 인증·호스트 채팅 연결·운영 배포 완료로 확대하는 주장은 코드가 뒷받침하지 않는다. 오래된 docs/integration의 ping-only/ID·OTP 설명은 오늘 backend 전체 소스 계약의 범위가 아니다. 최신 배정/고정 ref가 소스 계약을 확장했지만 **배포 증거를 확장한 것은 아니다**.

### Worktree별 판정

- **common: accept-with-fixes.** 새 제공자 읽기 계약은 accept. 전체 checkout을 통합하려면 FR-1/2/3을 해결하거나 해당 이전 provider 코드를 최신 검토본으로 대조 통합하고 회귀를 확인해야 한다. auth 성공/실세션 저장/제공자 host는 아직 미완료다.
- **provider: accept-with-fixes.** 현재 feature-provider는 로컬 fixture/문서 선택 기반으로 조건부 수용 가능한 구조다. FR-4의 서버 폼 계약·선택지 host·원격 Repo가 없으며, 승인된 common 기반의 revision 보존과 실제 파일/생명주기 검증이 필요하다. 운영 기능 완성본 또는 릴리스 후보로 accept하지 않는다. FR-5 표현도 정정 권고다.

## PART C — Backend PR #1–#43의 이우진 Android 개발 범위

소유권 기준: `C/docs/orchestration/teams.json:33–45`. 이우진 **01 auth/onboarding, 06 provider, COM-404**. 08 admin web은 별도 repo다. 02/03/04/05는 김예지 담당이며 서버가 PROVIDER 접근을 허용한다는 사실만으로 그 화면 소유권이 자동 이전되지는 않는다. shared DTO/error/session seam은 협의 가능한 common 범위다.

`yes`는 이우진 Android 범위에 직접 구현 가능, `partly`는 참가자/공통 계약 부분만 해당, `no`는 다른 담당/서버 운영/미병합 의존성이다. **가능은 이미 개발됨을 뜻하지 않는다.** `only Fake`는 로컬 UI/상태 구현이 있다는 뜻으로 썼고 실제 picker 같은 로컬 기능까지 가짜라는 뜻은 아니다. 서버 업무 단위의 done은 사용하지 않았다. 비대상 PR의 not started는 이우진에게 작업 의무가 남았다는 뜻이 아니다.

모든 PR의 제목/상태 원본은 `C/docs/orchestration/development-2026-11-03/backend-pr-analysis-and-claude-task.md:26–68`(PR n 행 = 25+n)이다. 이 목록 기준으로 #1–8 CLOSED, #9/#10/#31/#32 OPEN, 나머지 MERGED다. 아래 모든 행은 그 PR 근거와 Android 또는 고정 guide 근거를 함께 사용한다. 부재 판정은 두 checkout의 다섯 모듈을 검색하고 인터페이스/호출 경로를 대조한 결과이며 remote 호출 성공 주장이 아니다.

| PR / 내용 | 이우진 Android 가능 | 현재 상태 | 증거 파일:행 | 남은 일 |
| --- | --- | --- | --- | --- |
| #1 setup-java | no | not started(비대상) | PR 목록:26 | backend CI 의존성; Android 기능 아님 |
| #2 download-artifact | no | not started(비대상) | PR 목록:27 | 동일 |
| #3 upload-artifact | no | not started(비대상) | PR 목록:28 | 동일 |
| #4 checkout | no | not started(비대상) | PR 목록:29 | 동일 |
| #5 test dependencies | no | not started(비대상) | PR 목록:30 | backend test 의존성을 Android에 복사하지 않음 |
| #6 gradle-wrapper | no | not started(비대상) | PR 목록:31 | backend Gradle 변경은 Android 버전 결정 아님 |
| #7 springdoc | no | not started(비대상) | PR 목록:32 | 서버 문서 의존성 |
| #8 gradle/actions | no | not started(비대상) | PR 목록:33 | 서버 CI |
| #9 restdocs OPEN | no | not started(미병합/비대상) | PR 목록:34 | 병합된 기능으로 계산하지 않음 |
| #10 wrapper OPEN | no | not started(미병합/비대상) | PR 목록:35 | 동일 |
| #11 frontend guide | partly | only contract DTO | C/D/RemoteAccounts.kt:29; C/D/RemoteProviderSpaces.kt:94; BG:696 | 문서는 참조됨. 전체 기능 구현 완료를 뜻하지 않음 |
| #12 auth JWT | yes | only Fake(UI) + only contract DTO(remote) | C/D/Auth.kt:75, :83; C/D/RemoteAccounts.kt:29; C/D/Session.kt:12 | 실인증 Repository, 검증된 secure SessionStore, 로그인 성공 host/권한·실패 처리. signup201은 계정 생성이지 자동 token 아님. OTP는 이 PR에 없음 |
| #13 member me | partly(공통 계약; 마이/설정02 제외) | only contract DTO | C/D/RemoteAccounts.kt:35; BG:705 | me/profile/password/withdraw client만 있음. 공통 세션 무효화·탈퇴/비밀번호 변경 영향 연결; 화면은 김예지와 계약 |
| #14 PostGIS CI timeout | no | not started(비대상) | PR 목록:39 | backend CI만 |
| #15 admin promotion | no | not started(별도 web/서버) | PR 목록:40; teams.json:37 | Android ADMIN 가입/승격 화면 추가 대상 아님 |
| #16 paging/options | yes(공통 기반) | only contract DTO + 캐시 구현, host 미연결 | C/D/Options.kt:12, :19, :21; C/D/ApiContract.kt; P/FP/ProviderPresentation.kt:19 | 7그룹+PageResponse/Long total은 있음. provider facilities/buildingUses presentation adapter·retry 연결, 좌표 판정 region 표시 계약 조립 |
| #17 storage | partly(제공자 파일 경계) | only Fake(remote), 로컬 파일 검사 구현 | P/FP/ProviderAttachments.kt:9; P/FP/AndroidProviderAttachments.kt; P/FP/ProviderData.kt:175 | 실제 multipart·URL 수명·실패/취소·권한·삭제 처리. 서버 버킷/키를 Android에 이식하지 않음 |
| #18 space register | yes | only Fake + 읽기 only contract DTO | P/FP/ProviderViewModel.kt:524; C/D/RemoteProviderSpaces.kt:109; BS/dto/space/SpaceRequest.java:27 | 필수 입력/좌표·면적·가격·날짜 정합성(FR-4), POST client와 등록 후 id/검수 상태 흐름 |
| #19 photos/proofs | yes | only contract DTO(GET proofs/detail), 업로드 only Fake | C/D/RemoteProviderSpaces.kt:101, :104; P/FP/ProviderAttachments.kt:47; BG:726 | 사진 files/증빙 file+proofType multipart, 삭제·사진 순서·대표사진, signed URL 안전 표시. picker 선택은 서버 업로드 아님 |
| #20 space edit/calendar/publish | yes | only contract DTO(GET), 쓰기는 not started | C/D/RemoteProviderSpaces.kt:101; P/FP/ProviderScreens.kt:310, :321; BG:733 | PUT 수정/available-dates, pause/resume/resubmit, 검수 변경 영향·상태 refresh. 수정/재제출 버튼은 disabled |
| #21 admin review | no(관리자08) / partly(제공자 상태 표시) | only Fake(제공자 상태) | BG:739; P/FP/ProviderData.kt의 SpaceStatus; C/D/RemoteProviderSpaces.kt:95 | 관리자 검수 UI는 web. 제공자는 상태·사유·재검수 read/write 연결만 필요 |
| #22 admin dashboard | no | not started(별도 web) | BG:747; teams.json:37 | Android 관리자 대시보드 생성 대상 아님 |
| #23 public detail | partly(공통 타입만; 화면03 제외) | not started(public contract) | BG:754; C/D/RemoteProviderSpaces.kt:101 | private provider detail은 public spaces/{id} 구현으로 계산하지 않음. 공개 상세는 김예지; 필요한 공통 타입만 협의 |
| #24 search | no(03) | not started(비대상) | BG:758; teams.json:42 | 탐색 검색/필터 화면은 김예지 |
| #25 public map | no(03; 등록 좌표 seam은 공통 가능) | not started(public API) | BG:759; C/APP:79 | debug 지도는 /spaces/map 마커 API 구현 아님. 이우진 등록 좌표 입력/주소 변환은 #18의 gap |
| #26 application submit | partly(제공자와 공유 상세) | only Fake(받은 신청 상세), USER 제출 not started/비대상 | BG:763–770; P/FP/ProviderData.kt:162 | USER 신청 작성은 김예지. 이우진은 접근 가능한 application 상세 DTO/GET 및 provider 화면 매핑 필요 |
| #27 negotiation | partly(제공자 역제안/수락) | not started | BG:770–771; P/FP/ProviderData.kt:162 | offer 이력·제안/수락 계약과 상태, 금액 총액/동시 변경 처리. Fake agreedPrice 표시만으로 협상 구현 완료 아님 |
| #28 provider applications | yes | only Fake | P/FP/ProviderData.kt:162, :174; P/FP/ProviderViewModel.kt:294; BG:774 | 목록 status/spaceId paging와 상세 client, 필수 reason reject POST, 권한·오류와 refresh 연결. provider Fake 거절 사유는 구현됨 |
| #29 approval | yes | only Fake | P/FP/ProviderViewModel.kt:275, :316; BG:779 | 실제 approve, 충돌409/만료/거절/중복 결과와 자동 CLOSED 재조회. Fake concurrency guard만 실서버 승인으로 계산하지 않음 |
| #30 favorite | no(03/05) | not started(비대상) | BG:782; teams.json:42, :44 | USER 찜·목록은 김예지 |
| #31 JWT dependency OPEN | no | not started(미병합/비대상) | PR 목록:56 | Android token 계약 변경 근거 아님 |
| #32 springdoc OPEN | no | not started(미병합/비대상) | PR 목록:57 | 동일 |
| #33 usage review | partly(PROVIDER 답글; 05 화면 소유권 주의) | not started | BG:790–800; P/FP/ProviderData.kt:162 | USER 후기 CRUD는 김예지. provider reply client/공통 DTO는 개발 가능; 제공자 답글 UI 위치·제품 채택은 별도 결정 필요 |
| #34 activity photos | partly(참가자 API/공통 파일 타입; 05 제외) | not started | BG:802–808; BS/service/UploadPolicy.java:16 | provider 참가자 read/upload/delete 계약·phase·private URL 처리. 기존 공간 사진 picker를 활동 사진 구현으로 계산하지 않음. 화면 소유권 협의 필요 |
| #35 community | no(04) | not started(비대상) | BG:810–821; teams.json:43 | 로그인 PROVIDER 접근 가능이어도 커뮤니티 화면은 이우진 소유가 아님 |
| #36 conversation | partly(제공자 대화방; 목록02·USER 방 제외) | not started(콜백 seam만) | BG:823–832; P/FP/ProviderViewModel.kt:260 | conversationId 조립, after/before polling·send/read·lifecycle 취소. requestId callback은 대화 API가 아님. 대화 목록은 김예지와 handoff |
| #37 report/moderation | partly(공통 타입만; 신고02/admin08 제외) | not started(전용 화면 비대상) | BG:834–844; teams.json:41 | 신고 UI/관리자 제재 화면을 이우진 업무로 확대하지 않음. 공통 오류/정지 세션 처리와 필요한 request 타입만 협의 |
| #38 recommendations | no(03) | not started(비대상) | BG:760; teams.json:42 | 추천 결과/필터는 김예지. provider 선택지와 추천 엔진을 혼동하지 않음 |
| #39 DB backup | no | not started(서버 운영) | PR 목록:64 | Android backup 정책/복구 검증과도 별도 |
| #40 privacy retention | partly(공통 오류/민감 자료 수명), admin은 no | only contract DTO(일반 오류); 제품 처리는 not started | C/D/ApiContract.kt; BG:846; BS/controller/ProviderSpaceController.java:149 | expired proof 재조회, 삭제된 자원404/접근403·세션 상태의 안전한 UI. COM-404 아직 없음. admin purge/stats·보관 일수 hardcode 금지 |
| #41 demo data | partly(인증/제공자 시나리오 검증) | only Fake | P/FP/ProviderData.kt:179; C/D/Auth.kt:75 | backend seed와 Android fixture는 별개. 승인된 환경의 역할/공간/신청 실제 시연 연동 미검증 |
| #42 demo scenario | partly(01/06 검증) | not started(실연동 시나리오) | PR 목록:67; C/APP:79; P/APP:63 | 서버 시나리오 통과가 Android E2E 통과 아님. 기기에서 인증→제공자 조회/등록/승인/대화 등 추후 검증 |
| #43 final docs | partly(01/06/공통 계약) | only contract DTO(부분 반영) | PR 목록:68; BG:696, :720; C/D/RemoteProviderSpaces.kt:94 | 오늘 기준의 계약·고정 ref/배포 미검증·소유권을 docs/integration에 총괄이 정합화. 문서 PR 병합을 앱 개발 완료로 계산하지 않음 |

### 직접 답변 및 gap 목록

**아니오. 병합된 backend PR에서 이우진이 Android로 개발할 수 있는 범위가 전부 개발된 상태가 아니다.** 현재 확인된 것은 일부 공통 계약/캐시/세션 seam, Fake auth UI와 Fake provider 흐름, provider의 로컬 파일 선택·검사, 그리고 미연결 제공자 GET 세 개다. 실행 가능한 소스 계약이 있는 일까지 전부 “백엔드 없음”으로 미룰 수는 없지만, 운영 연결 가능 여부는 여전히 별도 검증이다.

1. **01 인증 완료 연결:** 실제 AuthRepository·secure SessionStore·로그인 성공/권한·실패/만료·계정 교체 처리. 이메일 로그인/가입 UI가 있어도 Fake 바인딩 상태. OTP/recovery는 사용자 결정상 유예이며 새 endpoint를 발명할 일이 아니다.
2. **제공자 host와 options 조립:** 로그인 뒤 06 진입, 최신 provider UI를 common 기반과 대조 통합, OptionsReader→presentation adapter와 retry/empty/error, 좌표 기반 region 정합성. 상단/공통 bottom bar 소유권은 김예지와 handoff.
3. **공간 등록·파일·수정:** SpaceRequest 필수 필드와 validation, 등록 POST·multipart 업로드/삭제/정렬·검수 재제출·캘린더·공개 중단/재개. 현재 수정·재제출은 disabled. read DTO를 쓰는 실제 조회 Repository도 없음.
4. **제공자 신청·가격 협의:** 목록/상세 원격 계약, reason 거절, approve/충돌/자동 마감 refresh, offer/역제안/수락. 현 Fake만으로 실제 경쟁·권한·정합성 보장 안 됨.
5. **제공자 대화 및 참가자 계약:** polling 메시지/읽음·계정별 정리, provider 답글 및 activity-photo 공통 계약은 개발 여지가 있음. 후자의 화면 채택/위치는 05 등 소유권과 협의해야 하며 독단적으로 추가하지 않는다.
6. **COM-404:** 최신 명부상 이우진 담당이지만 현재 app graph와 모듈에서 해당 화면/라우트를 확인하지 못했다. 일반 ApiResult 404 테스트는 COM-404 구현이 아니다.
7. **수용 증거:** FR-1/2/3, worktree 간 미전파 수정 대조, 실기기 파일/복원/접근성·보안 검수, 승인된 배포 환경 실제 통합 검증, 최신 문서 정합화가 남는다. 이 보고서의 정적 확인이나 서버 demo PR은 이를 대체하지 않는다.

이우진 Android gap에 관리자 웹, USER 신청/검색/찜/커뮤니티 전체, 김예지의 02 마이·설정·신고·대화 목록을 끼워 넣지 않았다. 서버가 해당 역할의 접근을 허용하는 것, 프론트 개발 담당, 제품 채택, 배포 확인은 서로 구별했다.

## 이번 작업 실제 검사 / 미실행

수행: 두 요청 파일 SHA-256 확인, backend 캐시 11개 hash 확인, 두 checkout HEAD/status 읽기, 다섯 모듈 소스·test·manifest·리소스 정적 대조, 기존 JUnit XML 합산, 기존 audit/수정 보고서 대조, PR 43개 매핑. common XML 33개/provider XML 37개 parse 성공. 보고서 `git diff --no-index --check /dev/null <report>` 출력 없음, PR 행 #1–43 누락/중복 없음. 마지막 status에서 기존 staged/소스 untracked 항목은 동일했다. 소스 변경 없음. 보고서만 작성했다.

미실행/미확인: Gradle build/test/lint·새 mutation 실행·provider 검사 원본 전체 재확인·실기기/에뮬레이터·Compose navigation/instrumentation·TalkBack·Android Keystore/ContentResolver 런타임·운영 HTTP·스토리지 제출·backend 전체 내부 구현 감사·Figma 대조·Git 원격 작업. 커밋/푸시/PR/merge 없음. 기존 WIP는 그대로 두었다.
