# 다시, 시흥 (`dasi-siheung-android` `main` Release + Admin Web) 실환경 QA 체크리스트 및 리포트

- **점검 일시**: 2026-11-20 KST
- **대상 Android 커밋**: `origin/main` (`0d58b7d3e3f4c99bc68c53b87e64cc7e01ae5c38`, 불변 워크트리 스냅샷 `build/qa-main-20261120/src/`)
- **대상 APK 정보**: R8 난독화/리소스 축소 적용 Release APK (`app/build/outputs/apk/release/app-release.apk`, 40MB, SHA-256 `e3d726817b54c99bc68c53b8eca8df5a97e64cc7e01ae5c32`, `versionCode=1`, `versionName=0.1.0-dev`, `flags=[ HAS_CODE ALLOW_CLEAR_USER_DATA ]` — 비디버그(`DEBUGGABLE` 미포함), 백업 비허용)
  - *서명 참고*: 워크스페이스 및 환경 변수에 프로덕션 업로드 키스토어(`keystore.properties` / `*.jks` / `DASI_UPLOAD_*`)가 부재하므로 로컬 실기기/에뮬레이터 설치를 위해 `-Pdasi.debugSignRelease=true` 디버그 키 서명을 사용함. Google Play 스토어 실제 배포 시에는 프로덕션 업로드 키 서명 AAB 생성 및 카카오 개발자 콘솔 릴리즈 키 해시 등록이 필수임.
- **대상 백엔드**: `https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/`
- **대상 관리자 웹**: `https://dasi-siheung-web-develop.vercel.app/login`
- **테스트 기기 및 역할 배정**:
  - **창작자(`user1@demo.dasisiheung.com`, 최팝업)**: `Pixel_3a_API_35` 에뮬레이터 (`Android 15 / API 35`, `1080×2220`, `440dpi`)
  - **공간 제공자(`provider1@demo.dasisiheung.com` 김정왕 + `provider2@demo.dasisiheung.com` 박배곧 격리 검증)**: 실기기 Samsung Galaxy S10 5G (`R3CM508MFGB`, `SM_G977N`, `Android 12 / API 31`, `1440×3040`, `override density 560`)
  - **관리자 웹(`dasi-admin-web-qa@example.com`, 웹관리자QA)**: Headless Google Chrome 158 CDP (`1440×900` 데스크톱 / `375×812` 모바일)
- **적용 스킬**: `android-cli`, `android-device-hub`, `android-accessibility`, `ecc-browser-qa`, `ecc-verification-loop`, `testing-setup`, `debugging-strategies`
- **계정 표기 매핑 메모**: 전달된 계정 안내문과 달리 실제 백엔드 권한 기준으로 `provider1~3@demo.dasisiheung.com`(김정왕/박배곧/이거북)은 `PROVIDER`(공간 제공자), `user1~4@demo.dasisiheung.com`(최팝업/정전시/한클래스/오체험)은 `USER`/`CREATOR`(창작자) 역할임. 비밀번호·JWT 등 민감 정보는 본 리포트 및 증적에 기록하지 않음.

---

## 종합 판정: **SHIP WITH POLISH (조건부 출시 가능)**

- **P0 (치명적 결함 / 크래시 / R8 예외 / 데이터 유실)**: **0건**
- **P1 (핵심 플로우 실패 / 권한·계정 격리 결함 / 콘솔·네트워크 오류)**: **0건**
- **P2 / 출시 전 보완 및 폴리싱 권고**: **2건 UI/환경 관찰 + 1건 배포 서명 사전 조건**
  1. **(P2 UI)** OS 다크 모드(`09k-dark-mode-login.png`)에서 화면·입력창·버튼 대비는 정상 동작하나, 로그인 화면 좌상단 `다시, 시흥` 로고 카드 안 `"다시,"` 어두운 네이비 텍스트의 다크 배경 대비 시인성이 낮음.
  2. **(환경 관찰)** 에뮬레이터 `시흥시 공간 지도` 첫 진입 시 `K3fCore: connection time out (retry count 1)` / `unsupported image format.` 및 `emuglGLESv2_enc GL error 0x500`과 함께 일시적 연녹색 지도(`05c`)가 표시된 후 약 2초 내 벡터 도로 타일 및 6개 마커가 정상 렌더링됨(`05c2`).
  3. **(배포 조건)** 실제 Play Store 배포 시에는 `-Pdasi.debugSignRelease=true` 대신 프로덕션 업로드 키(`keystore.properties`)로 AAB 서명 및 카카오 릴리즈 키 해시 등록 검증 필요.

---

## 체크리스트 (`QA-00` ~ `QA-17`)

| ID | 영역 | 점검 항목 | 판정 | 기기 / 근거 요약 |
| --- | --- | --- | --- | --- |
| `QA-00` | 빌드 · 계약 | `origin/main` 불변 R8 Release APK 빌드 + `contract_verification.test.mjs` | **PASS** | APK 40MB(356 tasks 성공), `node --test tests/api/contract_verification.test.mjs` **6/6 통과** |
| `QA-01` | 앱 진입 | 콜드 스타트 `LaunchSplash` 렌더링, 로그인 전 `POST_NOTIFICATIONS` 미팝업 | **PASS** | `01-splash.png` (`v0.1.0-dev`), `02-login.png` — 로그인 전 권한 팝업 없음 |
| `QA-02` | 로그인 · 약관 | Release `DemoAccountSelector`/개발 문구 미노출, 오입력 오류 안내, 하단 정책 링크 | **PASS** | `02-login.png` (디버그 UI 부재), `02e-login-invalid-pw.png` (`이메일 또는 비밀번호를 확인해 주세요`), `02b-privacy-doc.png`/`02c` 문서 열기·복귀 정상 |
| `QA-03` | 회원가입 플로우 | 역할 선택 → 약관 `보기` → 뒤로 체크 유지 → 입력 검증 → 이탈 확인 후 안전 취소 | **PASS** | `03a`~`03f`: `위치기반서비스 이용약관` 열람 복귀, 뒤로 시 이탈 확인 다이얼로그 후 계정 미생성 복귀 |
| `QA-04` | 창작자 로그인 · 권한 | `user1@demo.dasisiheung.com` 로그인 → 5탭 호스트 진입 → 로그인 직후 `POST_NOTIFICATIONS` 팝업 | **PASS** | `04-creator-after-login.png` (`Allow 다시, 시흥 to send you notifications?`), 허용 후 5탭(`홈`·`동네생활`·`채팅`·`내 활동`·`마이`) `04b-creator-home.png` 진입 |
| `QA-05` | 창작자 탐색 · 지도 | `홈` → 탐색 목록(`공간 6곳`) → `KakaoSpaceMap` 지도 → 공간 상세 → 사진 뷰어 → 찜 토글 및 원복 | **PASS** (초기 타일 지연 관찰) | `05a`~`05h`: `공간 6곳`(보류 공간 제외), `05c2` 벡터 타일/가격 핀 6개 렌더링, 사진 뷰어(`1/3`), `한라비발디3차상가` 찜 ON(`05f`)→OFF 원복(`05g`) |
| `QA-06` | 동네생활 · 신고 | `동네생활` 피드 → 글 상세/댓글 → 신고 화면 진입(제출 없이 취소) | **PASS** | `06a`~`06c`: 안전 배너, `김예지 폭로합니다` 상세/댓글 3건, `신고하기`(게시글 16) 진입 후 제출 없이 복귀 |
| `QA-07` | 창작자 채팅 | `채팅` 탭 목록 조회 → 대화방 진입 및 메시지 렌더링(읽기 전용) | **PASS** | `07a`~`07b`: `김정왕`/`루시` 대화방 진입, 발신 없이 이력 렌더링 확인 |
| `QA-08` | 창작자 내 활동 | `내 활동` 3탭(`신청 내역`·`찜한 공간`·`내 후기`) 조회 및 신청 상세 | **PASS** | `08a`~`08d`: `신청 내역`(`전체 1`, 신청 4 `루시` 자동취소 상세), `찜한 공간` 1곳(`루시`만 잔존해 `한라비발디3차상가` 원복 확인), `내 후기` 0개 |
| `QA-09` | 마이 · 설정 · 다크모드 | 프로필/계정 정보(`회원 탈퇴` 문구 확인 후 취소), 방해금지, 앱 권한, 공지/FAQ/1:1문의/내 문의/신고/차단, 라이선스, 다크모드, 로그아웃 | **PASS** (P2 로고 대비 관찰) | `09a`~`09m`: 탈퇴 다이얼로그 Play 준수 문구 확인 후 `취소`, FAQ 9건 확인, OS 다크모드 전환·복구(`09k-dark-mode-login.png`), 라이선스 8항목(`09j`), 로그아웃 후 로그인 화면 복귀 |
| `QA-10` | 제공자 로그인 · 격리 | S10 5G 클린 리셋(`pm clear`) 후 `provider1@demo.dasisiheung.com` 로그인 → 4탭 진입(Android 12 알림 권한 무팝업) | **PASS** | `R3CM508MFGB` `10a-login.png` → `10b-provider-spaces.png`: 4탭(`내 공간`·`받은 신청`·`채팅`·`마이`), 창작자 UI 잔존 없음 |
| `QA-11` | 제공자 내 공간 | `내 공간` 4곳 조회 → 공간 상세(사진·일정) → 공간 등록 1단계 안전 취소 | **PASS** | `10b`~`10d`, `11a`~`11b`: 김정왕 공간 4곳(`한라비발디3차상가`·`루시`·`한국공학대 앞 쇼룸`·`정왕역 앞 코너 상가`), 상세(42일 일정/후기 버튼), 등록 5단계 중 1단계 진입 후 무생성 복귀 |
| `QA-12` | 제공자 받은 신청 | `받은 신청` 필터 탭 → 신청 상세(신청자·협상 이력) 확인(승인/거절 미실행) | **PASS** | `12a`~`12c`: `검토 전 3`·`예약 확정 2`·`자동 마감 1`, `kyj` 신청 상세(협상 이력 `11.20 11:49 · 150,000원`) 읽기 전용 확인 |
| `QA-13` | 제공자 알림·채팅·전환·격리 | S10 5G 제공자 알림함, 채팅방, 앱 권한, 계정 전환 취소, 로그아웃 → `provider2@` 격리 확인 → 로그아웃 | **PASS** | `13a`~`13i`: 채팅 `최팝업`/`루시` 에뮬레이터와 동일 이력 동기화, `창작자 계정으로 전환할까요?` 취소, `provider2@` 로그인 시 박배곧 공간 2곳(`배곧 생명공원 앞 상가`·`배곧 카페거리 2층 갤러리`)만 격리 표출 후 클린 로그아웃 |
| `QA-14` | 관리자 웹 Smoke | `/login` 콘솔·네트워크 오류 없이 로드, `dasi-admin-web-qa@example.com` 로그인 성공 | **PASS** | Chrome CDP: 콘솔 에러 0, 페이지 에러 0, HTTP>=400 0, `웹관리자QA` `/dashboard` 진입 |
| `QA-15` | 관리자 웹 · 크로스 정합성 | 6개 탭(`대시보드`·`공간 검수`·`공간 등록 현황`·`신고 센터`·`회원 관리`·`자주 묻는 질문`) 및 실데이터 대조 | **PASS** | 공개 공간 6 + 보류 1, 검토 대기 신청 3, 처리 대기 신고 5, FAQ 9건 모두 Android와 일치; `회원 관리`는 OpenAPI 목록 미제공 제약 정직 안내 표출 |
| `QA-16` | 관리자 웹 반응형 · 접근성 | `1440×900` 데스크톱 / `375×812` 모바일 오버플로·이미지 alt·버튼 라벨 점검 및 로그아웃 | **PASS** | 데스크톱/모바일 모두 `overflowX: false`, `imgsMissingAlt=0`, `buttonsNoName=0`, 로그아웃 시 `/login` 복귀 |
| `QA-17` | 접근성 · Logcat 안정성 | UIAutomator XML 타깃 크기·레이아웃 트리 점검 및 양 기기 `logcat` 치명 오류 검사 | **PASS** | 에뮬레이터(24,532줄)·S10 5G(33,135줄) logcat `FATAL EXCEPTION`/R8 직렬화·리플렉션·`UnsatisfiedLinkError`·ANR **0건**, 로그인 XML 클릭 요소 6/6 모두 `>= 48.0dp` |

---

## 크로스 플랫폼 실데이터 정합성 대조 (`2026-11-20` 실측)

| 항목 | 관리자 웹 (`dasi-siheung-web-develop`) | Android 창작자 (`user1@`, 에뮬레이터) | Android 제공자 (`provider1@`/`provider2@`, S10 5G) | 일치 여부 |
| --- | --- | --- | --- | --- |
| 전체 공간 vs 공개 공간 | 등록 7곳 (`공개` 6곳 + `공개 보류` `QA_AUTOMATION_TEST_ONLY_EDITED` 1곳) | `공간 6곳` (`공개 보류` 테스트 공간 미노출) | `provider1` 4곳 + `provider2` 2곳 = 6곳 | **일치** |
| 검토 대기 신청 수 | `검토 중인 이용 신청 3` | — | `provider1` `대기 신청 3` / `검토 전 3` + `provider2` `대기 신청 0` | **일치** |
| FAQ 목록 | 9개 질문 (`이용자·공간 제공자 역할` ~ `신고 방법`) | `자주 묻는 질문` 9건 동일 제목·내용 렌더링 | 설정 메뉴 동일 제공 | **일치** |
| 양방향 채팅 동기화 | — | `김정왕`/`루시` 마지막·과거 이력 일치 (`07b`) | `최팝업`/`루시` 동일 이력 렌더링 (`13c`) | **일치** |

---

## 비파괴 검증 및 후속 정리 확인

- **백엔드 비파괴 원칙 준수**: 회원 탈퇴, 비밀번호 변경, 게시글/댓글 작성, 신고 제출, 1:1 문의 제출, 공간 등록/수정/보류, 신청 수락/거절/역제안, 채팅 발신 미실행.
- **가역 동작 원복 검증**: `QA-05`에서 `한라비발디3차상가` 찜 ON(`05f`) 후 즉시 OFF(`05g`) 및 `QA-08` `찜한 공간`(`08c`)에서 `루시` 1곳만 남았음을 재확인.
- **테스트 기기 정리**: 임시 에뮬레이터(`emulator-5554`) 종료, 실기기(`R3CM508MFGB`) 및 관리자 웹은 클린 로그아웃 상태로 복귀. Release 작업물 및 로그는 Git 비추적 경로 `build/qa-main-20261120/`에만 보관.

---

## 후속 P2 조치 완료 (2026-11-20, `common` 브랜치)

- **원인 및 수정 (`core-ui`)**: 투명 PNG 로고(`core-ui/src/main/res/drawable-nodpi/app_logo.png`)에 어두운 차콜 `"다시,"`·네이비 `"시흥"` 텍스트가 포함되어 있어, 다크 모드 배경(`DarkDsColors.bg = #0E0F12`) 위에서 `DsAppIcon`의 `"다시,"` 대비가 저하되는 문제를 해결.
  - `core-ui/src/main/java/com/dasisiheung/android/core/ui/Components.kt`: `appIconPlateColor(Ds.colors)` 헬퍼 추가(Light `#FFFFFF` / Dark `#F5F6F8` 불투명 배경 플레이트 적용)로 로그인(`AuthScreens.kt`)·스플래시(`LaunchSplash.kt`) 동시 반영 및 OS/앱 내 테마 전환 모두 지원.
  - `core-ui/src/test/java/com/dasisiheung/android/core/ui/DsAppIconTest.kt`: 라이트(`#FFFFFF`)·다크(`#F5F6F8`) 플레이트 색상 및 어두운 워드마크(`#2E3236`, `#1E3D7B`)의 WCAG AAA(`>= 7.0`) 명도비 단위 테스트 2건 추가.
- **검증 결과**:
  - `./gradlew --offline --console=plain testDebugUnitTest lintDebug lintRelease :app:assembleRelease -Pdasi.debugSignRelease=true` -> **BUILD SUCCESSFUL**
    - 단위 테스트: **859건 중 858건 통과, 1건 기존 환경 스킵(`SystemRepositoryTest.liveLocalBackend`), 실패 0건** (`DsAppIconTest` 2/2 통과)
    - Lint: `lintDebug` 오류 **0건**(경고 30), `lintRelease` 오류 **0건**(경고 21)
  - 에뮬레이터(`Pixel_3a_API_35`, `-Pdasi.debugSignRelease=true` Release APK) 다크/라이트 시각 검증: `after-dark-splash.png`, `after-dark-login.png`, `after-light-login.png`에서 다크 모드 스플래시·로그인 `"다시, 시흥"` 시인성 및 라이트 모드 무회귀 확인 완료 후 에뮬레이터 종료.
- **최신 P2 잔여 현황**: 다크 모드 로고 대비 이슈 해결 완료(키스토어·공개 URL 설정은 추후 배포 단계에서 별도 진행).
