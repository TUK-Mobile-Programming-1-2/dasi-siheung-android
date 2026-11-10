# test 재검증: 36b2731

2026-11-05, PR 19·20·21 병합 후 `test` HEAD `36b27319866091f72303299bf1819e9c128732d3`. 시작 시 `git status --short --branch`는 `## test...origin/test`만 출력했다. 이 보고서는 QA 기록이며 배포 승인이나 전체 통과가 아니다. PASS는 명시한 사례에 한정하고 PARTIAL은 일부만 확인, UNRUN은 이 리비전에서 증거가 없다는 뜻이다.

## 환경과 산출물

- 지정 기기는 처음에 `adb devices -l`에 없고 5556 연결이 거부됐다. 이전 `user-common-provider/latest-apk-terra-qa.md`의 동일 AVD·기존 userdata 경로와 `-read-only -no-snapshot -port 5556` 복구 명령을 사용해 시작했다. `adb emu avd name`은 `Lifecycle_Audit_API_35`, `sys.boot_completed=1`. 초기화·삭제·uninstall 없이 debug `adb install -r` 성공. read-only 실행이므로 종료 후 게스트 변경의 지속성은 보장되지 않는다.
- debug APK SHA-256 `4cb1d17e7d221287ae8787057d04835951f759ff26a508f7f5e6f5812a3f7513`; 설치된 `base.apk`의 `sha256sum`이 설치 직후와 마지막에 동일했다. 이 일치는 APK 식별 확인이며 재현 빌드 증명은 아니다.
- release `app-release-unsigned.apk` SHA-256 `5dd18e088b819e77ace7f5cdffb3949f16d840f30bb4bfdbf7e90e2aa7ec853c`. `apksigner verify`는 `DOES NOT VERIFY`, `Missing META-INF/MANIFEST.MF`. 서명 설정 변경이나 기존 앱 삭제 없이 설치할 수 없어 release 기기 검사는 UNRUN.
- `./gradlew testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`: **첫 실행 BUILD SUCCESSFUL**, 527 tasks 중 295 executed, 232 up-to-date. 이번 실행에서 `lintAnalyzeDebugUnitTest` 실패나 재시도는 없었다. 이전 두 번의 실패는 이번 실행에서 재현되지 않았다. JUnit XML 38 suites, 382 tests, failures 0, errors 0, skipped 1 (증분 결과 포함). `app/build/reports/lint-results-debug.txt`: 0 errors, 14 warnings.
- release APK manifest의 activity는 `MainActivity`만 있고 debug `ProviderPreviewActivity`/`ServerCheckActivity`는 없다. APK DEX 문자열 검사에서도 이 두 Activity와 `FakeAuthRepository`는 발견되지 않았다. HTTPS `https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/`가 DEX에 존재한다. 다른 fake repository 클래스들은 APK에 존재한다(아래 결함). Release DI 소스는 `ServerSession`과 02 Pending 저장소들을 바인딩한다. 문자열 및 바인딩 정적 확인은 실행 증거가 아니다.
- UI 근거는 `adb exec-out uiautomator dump /dev/tty`의 실제 텍스트·좌표와 회전 값, 위 설치 해시다. 별도의 캡처 파일은 작성하지 않았다. debug `FakeAuthRepository`는 실제 로그인 코드를 실행하지 않는다. 실제 계정, 인증 POST, 라이브 서버 쓰기는 하지 않았다.

## 이전 보고서 항목 재검증

| 항목 | 결과·근거 및 제한 |
| --- | --- |
| 로그인·세션 | PARTIAL: 역할 선택 후 로그인 빈 값 제출 시 이메일·비밀번호 각각 입력 안내; 합성 문자열과 비밀번호 제출 시 서버 미연결 안내 및 로그인 화면 유지. debug fake 응답이다. 실제 성공, 토큰 저장·갱신·만료, 다계정, 실제 로그아웃은 UNRUN. |
| 권한/인가 | PARTIAL: release manifest에서 preview activity 부재와 인터넷 권한 확인. 기기 권한 허용·거부, release 접근 제어, 서버 401/403은 UNRUN. |
| 입력값 | PARTIAL: 가입 약관 동의 후 계정 정보에서 `invalid`, 7자 `abc1234`에 이메일 오류와 `✗ 영문과 숫자를 포함해 8~64자` 표시. 빈 정보에서 다음 단계로 진행하지 않았다. `AuthValidationTest` XML 성공: 이메일 254/255자, 비밀번호 7/8/64/65자 및 영문·숫자 사례 등 JVM 검증; 모든 경계의 기기 입력 및 서버 일치는 UNRUN. 로그인은 공백 검사 사례만 확인하고 가입 규칙과 동일하다고 가정하지 않는다. |
| 데이터 적합성 | PARTIAL: preview의 공간 목록·신청 3건·채팅·마이 fixture 표시와 프로필 fixture 저장 토스트 확인. 실제 DTO·저장·서버 및 다기기 정합성 UNRUN. |
| 중복 클릭 | PARTIAL: `AuthViewModelsTest.loginSubmitsOnceTrimsEmailAndKeepsPasswordVerbatim` JVM 결과 성공; 이번 기기에서 빠른 중복 탭 및 네트워크 호출 계측은 UNRUN. |
| 반응형 | PARTIAL: preview 새 공간 등록 기본 정보에서 portrait→landscape로 `uiautomator` rotation 1, 같은 기본 정보 단계 표시 확인 후 portrait 복귀. 입력값 보존, 다른 해상도·폰트·IME·접근성 조합은 UNRUN. |
| API 오류 | PARTIAL: 이번 JVM 테스트 묶음 성공과 로컬 MockWebServer 테스트 범위만 해당; 서버 인증·제공자 오류, 실제 401/403/429/5xx 및 오프라인 복구 UNRUN. Mock은 실제 통합이 아니다. |
| 로딩·성능 | PARTIAL: JVM 테스트 묶음 성공; debug 로그인 미연결 메시지 표시. 스켈레톤 실화면, 통제된 release 실기기 프레임·시작시간·메모리 측정은 UNRUN. |
| 배포 후 회귀 | UNRUN: 배포 버전 및 승인된 안전 계정이 없고 배포하지 않았다. |

## UI 요소

| 요소 | 결과 |
| --- | --- |
| 토스트 | PASS: preview 마이→프로필 관리→기존 값 저장 후 `프로필을 저장했어요` UI tree. fixture에 한함. |
| 모달 | PARTIAL: 설정→계정 전환에서 창작자 로그인으로 이동한다는 확인 대화상자 표시, Back으로 닫음. 실제 전환 성공과 모의 전환 완료 문구는 이번에 UNRUN. |
| 바텀시트 | PARTIAL: 방해금지 시작 시간 선택 시 18:00~23:00·확인 버튼과 `Close sheet`, `Drag handle` 표시. Back으로 닫힘. 선택 저장·드래그·TalkBack은 UNRUN. |
| 드롭다운 | PASS: 마이→1:1 문의→유형 메뉴에서 `기타` 선택 후 `기타 ▾` 표시. 문의 전송은 하지 않음. |
| 토글 | UNRUN: 이번 조작에서 꺼짐과 하위 비활성 상태를 확실히 관찰하지 못함. |
| 탭 | PASS: preview 내 공간·받은 신청·채팅·마이 순회, 각 제목과 fixture 표시. 전체 기능은 범위 밖. |
| 스켈레톤 | PARTIAL: JVM 테스트 묶음 성공; 느린 응답의 실제 시각·종료·접근성은 UNRUN. |
| 툴팁·캐러셀 | UNRUN: 실행 가능한 사례를 이번 기기에서 확인하지 못함. 부재·미구현을 단정하지 않음. |

## 결함과 관찰

1. **P2 · release APK에 공통 fake repository 클래스가 포함됨 — common (core-data 패키징 소유).** 재현: 위 release APK의 `classes*.dex`에서 문자열을 검색한다. 기대: 요청된 release 산출물에 fake repository가 없어야 한다. 실제: `FakeAccountRepository`, `FakeChatRepository`, `FakeSupportRepository`, `FakeNotificationSettingsRepository`, `FakePhotoRecordRepository` 클래스 디스크립터가 발견된다. `FakeAuthRepository`는 발견되지 않고 release `CommonDataModule`은 Pending 구현을 바인딩하므로 fake가 운영 중 사용된다는 증거는 없다. APK 포함 범위에 대한 결함이며 실행상 오동작이나 보안 악용을 단정하지 않는다.
2. **P3 · 한국어 UI의 바텀시트 접근성 설명이 영어 — 김예지 (02 공통 UI).** 재현: preview 마이→설정→방해금지 시간→시작 시간. 기대: 한국어 사용자를 위한 현지화된 설명. 실제 UI tree에 `Close sheet`, `Drag handle`. TalkBack 청취와 로케일별 동작은 UNRUN.
3. **P2 · 모의 계정 전환 안내의 정확성 재확인 필요 — 김예지 (02 문구), common (debug 호스트).** 재현: preview 마이→설정→계정 전환. 기대: 미리보기에서 실제 가능한 동작 안내. 실제 대화상자는 창작자 로그인 이동을 예고한다. 이전 보고서의 미연결 결과는 이번 리비전에서 전환 완료까지 반복하지 않았으므로 이번에는 확인 필요 관찰이며 운영 결함으로 단정하지 않는다.

이전 보고서의 실제 인증·제공자 운영 연결 미완료와 권한 안내 관찰은 이 재검증만으로 해결 여부를 판정하지 않는다. 실제 로그인 성공, 기기 토큰 갱신, 기기 Keystore, 라이브 제공자 데이터, release 설치 및 실행, 모든 경계·성능·배포 후 회귀는 UNRUN이다. 앱·빌드·의존성·테스트 코드를 수정하지 않았고 커밋·푸시하지 않았다.
