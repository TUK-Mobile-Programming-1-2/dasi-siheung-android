# 테스트 모음

이 저장소에서 다시 쓸 수 있는 테스트와 그 실행 방법을 한곳에 모았습니다. 모든 팀 브랜치가 test에서 갈라지므로, 여기 있는 파일은 common·provider·user에서도 그대로 쓸 수 있습니다.

| 종류 | 위치 | 무엇을 보나 | 빌드 |
| --- | --- | --- | --- |
| 단위 테스트 | 각 모듈 `src/test` | 저장소·ViewModel·매핑 로직 (MockWebServer, 가짜 저장소) | 없음 |
| 정적 분석 | Android Lint | 권한·리소스·API 수준 문제 | debug |
| 백엔드 계약 | `tests/api/contract_verification.test.mjs` | 실서버가 앱이 기대하는 응답을 주는지 | 없음 |
| E2E 흐름 | `flows/*.yaml` (Maestro) | 실서버에 로그인한 앱에서 화면 이동 | release, 전체 기능(integration) |
| 수동 점검 | `tools/qa/adb-ui.sh` + 아래 체크리스트 | 에뮬레이터·실기기에서 직접 누르기 | release |

## 1. 단위 테스트 · lint · 빌드

```bash
./gradlew testDebugUnitTest --continue   # 전체 모듈 단위 테스트
./gradlew lintDebug                      # 오류가 있으면 실패
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease           # debug·release 소스셋이 따로 있는 코드는 release로만 어긋남이 잡힘
```

- lint와 release 빌드를 같은 명령에서 함께 돌리지 마세요. KSP 생성 파일이 꼬여 lint가 엉뚱하게 실패할 수 있습니다. CI처럼 명령을 나눠 돌리면 됩니다.
- 결과: `*/build/test-results/testDebugUnitTest/*.xml`, `app/build/reports/lint-results-debug.xml`

## 2. 백엔드 계약 테스트

```bash
node --test tests/api/contract_verification.test.mjs
API_BASE_URL=http://localhost:8080 node --test tests/api/contract_verification.test.mjs   # 다른 서버
```

- 실서버의 `system/ping`, 공개 공간 목록, 커뮤니티 글, 관리자 API의 401·403 거절을 확인합니다. 데이터를 바꾸지 않습니다.
- 전부 404면 앱 문제가 아니라 서버가 꺼졌거나 주소가 바뀐 것입니다. 2026-11-08에 cloudtype 재배포로 이런 일이 있었습니다.

## 3. E2E 흐름 (Maestro)

```bash
maestro test flows/creator_e2e_flow.yaml    # 창작자: 홈 → 동네생활 → 채팅 → 내 활동
maestro test flows/provider_e2e_flow.yaml   # 제공자: 내 공간 → 받은 신청 → 상세 → 채팅에서 메시지 전송
```

- maestro는 `~/.maestro/bin/maestro`에 설치되어 있습니다. PATH에 없으면 이 경로로 실행하세요.
- 2026-11-09 integration `b7ebe34` release, provider1, Pixel_3a_API_35에서 `provider_e2e_flow.yaml` 14단계가 모두 통과했습니다. `creator_e2e_flow.yaml`은 창작자 계정 로그인이 필요해 이번에는 돌리지 않았습니다.
- **release 빌드, 이미 로그인한 상태**에서 시작합니다. debug 빌드는 서버 로그인이 되지 않습니다.
- 창작자 화면(홈·동네생활·내 활동)은 user 담당 코드라 **integration 빌드**에서만 통과합니다. test·common·provider 빌드에서는 그 화면이 없습니다.
- 흐름은 실서버의 특정 데이터를 기대합니다. 예를 들어 `최팝업`의 신청, `300,000원`, 이전 대화 메시지입니다. 데이터가 바뀌면 assert를 고쳐야 합니다.
- `provider_e2e_flow.yaml`은 **실서버 대화방에 메시지를 실제로 보냅니다.** 시연 데이터에 흔적이 남습니다.

## 4. 에뮬레이터 수동 점검

로컬 AVD `Pixel_3a_API_35`(Android 15)가 있습니다. Android 13 이상이라 알림 권한(#38)도 확인할 수 있습니다.

```bash
~/Library/Android/sdk/emulator/emulator -avd Pixel_3a_API_35 -no-snapshot-save &
./gradlew :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -n com.dasisiheung.android/.MainActivity

tools/qa/adb-ui.sh dump          # 화면 글자와 누를 수 있는 곳의 좌표
tools/qa/adb-ui.sh tap 540 551   # 좌표 누르기
tools/qa/adb-ui.sh shot home     # qa-shots/home.png (커밋하지 않음)
```

계정은 `docs/integration/TEST_ACCOUNTS.md`에 있습니다. 백엔드 원본은 backend 저장소의 `docs/TEST_ACCOUNTS.md`입니다. 비밀번호를 PR이나 이슈에 붙이지 마세요.

### 체크리스트 (2026-11-09 integration `b7ebe34`, provider1로 확인)

| 항목 | 방법 | 결과 |
| --- | --- | --- |
| 알림 설정 저장 | 설정에서 채팅 알림 끄기·마케팅 켜기 → `GET /members/me/notification-settings` | ✅ 저장, 동의 시각 기록 |
| 다른 기기 변경 반영 | API로 마케팅 끄기 → 설정 화면 다시 열기 | ✅ 꺼진 값 표시 |
| 푸시 끔 + 마케팅 | 푸시 끄기 → 마케팅 스위치 | ✅ 마케팅만 따로 바뀜 |
| 프로필 사진 | 사진 변경(사진 선택기) → 삭제 | ✅ Supabase 주소 생성·표시, 삭제 시 null |
| 채팅 | 채팅 탭 → 대화 열기 | ✅ 목록·메시지 로드 (전송은 안 함) |
| 받은 후기 필터 | 내 공간 → 받은 후기 | ⚠️ 서버에 후기 0건이라 확인 불가 |

- 점검으로 바꾼 값은 끝나고 되돌려 두세요. 이번에는 알림 설정을 기본값으로, 프로필 사진은 삭제로 되돌렸습니다.
- 2026-11-09 기준 실서버 공간 1~4의 후기는 모두 0건입니다. `TEST_ACCOUNTS.md`에 적힌 시연 후기 5건이 DB에 없습니다. 백엔드가 다시 넣어야 후기 답글과 필터를 확인할 수 있습니다.

## 5. CI에서 도는 것

| 워크플로 | 언제 | 무엇 |
| --- | --- | --- |
| `android-ci.yml` | PR (main·integration 대상만, draft 제외), main push, 수동 실행(workflow_dispatch). 문서만 바뀌면 건너뜀. 포함 분 소진 시 test·common·provider PR은 로컬 검증 결과를 본문에 적는다 | 단위 테스트, lint, debug·release 빌드 |
| `cross-platform-qa.yml` (integration) | PR (main·test·integration), main push, 수동 | 백엔드 계약 테스트 |

- 디버그 APK 아티팩트는 integration·main으로 가는 PR과 main push에서만 올라가고 3일 보관합니다. 단위 테스트 리포트는 실패했을 때만 올라갑니다.
- 비공개 저장소라 아티팩트 저장 공간이 약 500MB입니다. 2026-11-09에 APK가 4.4GB까지 쌓여 업로드가 막힌 적이 있습니다.
- 2026-11-10 기준 integration의 lint 오류는 0건입니다(경고 19건). `ChatNotifier.kt:155`의 마지막 MissingPermission은 #64에서 해결했습니다.

## 저장소 밖에 있는 것

다음 파일은 git에 없고 각 워크트리에만 있습니다(2026-11-09 기준). 지난 작업 기록이며, 위 테스트를 실행하는 데는 필요 없습니다.

- test 워크트리: `docs/orchestration/development-2026-11-06/backend-button-routing/`, `pr31-ci-repair/`
- common 워크트리: `docs/orchestration/checkpoints/pr31-takeover-2026-11-06.md`, `development-2026-11-06/pr31-ci-repair/`
- provider 워크트리: `checkpoints/pr31-sync-takeover-2026-11-06.md`, `pr31-ci-repair/`, `reviews/provider-negotiation-argon-2026-11-07.md`, `reviews/provider-openapi-test-accounts-review-2026-11-05.md`
