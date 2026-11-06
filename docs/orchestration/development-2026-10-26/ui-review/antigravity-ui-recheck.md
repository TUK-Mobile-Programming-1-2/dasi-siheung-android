# Android UI·접근성·상태 수정사항 재검수 보고서 (`test` 브랜치)

- **작성 일시**: 2026-10-26 (KST)
- **작성자**: `test` 팀 Antigravity (인수·UI 검수, 보고서 전용)
- **검수 대상 브랜치 / 워크트리**: `test` (`/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android`)
- **선행 검수 보고서**: `docs/orchestration/development-2026-10-26/ui-review/antigravity-ui-review.md`
- **실행 기기 / 에뮬레이터**: Android Emulator `Pixel_3a_API_35` (`emulator-5554`, `1080x2220`, 440dpi, Android 15 / API 35)
- **검수 대상 엔트리포인트**:
  - `com.dasisiheung.android/.MainActivity` (01 인증·온보딩 `COM-00` ~ `COM-03`)
  - `com.dasisiheung.android/.ProviderPreviewActivity` (06 공간 제공자 `HST-00` ~ `HST-04`, `REG-01` ~ `REG-05`, debug 전용)
- **데이터 및 서버 연동 상태 (필수 고지)**:
  - 모든 인증·공간 제공자 화면과 상태 전이는 로컬 모의 저장소(`FakeAuthRepository`, `FakeProviderRepository`) 기반 **모의 데이터(Mock Data)** 로만 동작합니다.
  - 백엔드 참조 스냅샷(`.references/backend`) 기준 실제 서버에 구현된 엔드포인트는 `GET /api/v1/system/ping` 단 하나뿐이며, **실제 서버 API 연동 통과로 보고하지 않습니다.**

---

## 1. 재검수 총평 (Executive Summary)

1차 UI·접근성 검수 보고서(`antigravity-ui-review.md`)에서 지적된 **High 2건(`H-01`, `H-02`) 및 Medium 5건(`M-01` ~ `M-05`)** 에 대한 `test` Claude의 수정 본을 실제 에뮬레이터(`emulator-5554`) 런타임 스크린샷(16장), `uiautomator` 접근성 트리 덤프, `dumpsys window` 윈도우 속성 및 소스 코드 대조로 재검수하였습니다.

| 항목 ID | 기존 심각도 | 요약 | 재검수 판정 | 비고 |
| --- | --- | --- | --- | --- |
| **H-01** | **High** | 다크 모드에서 제공자 벡터 아이콘(`bell`, `back`, `help`, `chat`, `alert`) 시인성 상실 | **PASS** | `Ds.colors` 토큰 기반 `ColorFilter.tint` 적용 및 다크 모드 런타임 캡처 확인 완료 |
| **H-02** | **High** | 스크린 리더(TalkBack) 접근성 시맨틱 누락 (`DsPrimaryButton`/`DsOutlineButton` `checkable`, 입력창·뒤로가기 `contentDescription`, `Switch` 병합) | **PASS** | 모든 화면 `NAF="true"` **0건**, 버튼 `checkable="false"`, 모든 `EditText`·뒤로가기 `content-desc` 및 `REG-03` 단일 `Switch` 병합 확인 완료 |
| **M-01** | **Medium** | `HST-00` 미구현 액션 버튼(`공간 수정`, `보완 내용 확인 후 재제출`) 활성 표시 및 색상 토큰 불일치 | **PASS (경미 잔여 참고)** | 두 버튼 모두 `enabled = false` 비활성화, `"보완 내용 확인 후 재제출"`에 `c.danger`(`#C93B2B`)+흰색 텍스트 적용 및 라벨 `0.45f` 감쇠 확인 (배경 감쇠를 원할 경우 `.alpha()` 순서만 앞당기면 됨) |
| **M-02** | **Medium** | 휴대폰 번호 입력(`COM-01-A`, `COM-01-C`, `COM-02`) 시 하이픈 치환으로 인한 커서 점프 및 끝자리 뒤바뀜 | **PASS** | 숫자 전용 상태(`filter(Char::isDigit).take(11)`) + `PhoneHyphens` `VisualTransformation`(`OffsetMapping`) 적용, 연속 입력(`01012345678` → `010-1234-5678`) 정상 확인 |
| **M-03** | **Medium** | `ProviderPreviewActivity` 소프트 키보드(`IME`) 미대응 및 하단 제스처 바 인셋 여백 부족 | **PASS** | `adjustResize` 매니페스트 반영(`dumpsys window` `sim={adjust=resize}` 확인), `RegisterScreen` `WindowInsets.ime.union(WindowInsets.navigationBars)` 및 `LazyColumn` 하단 인셋 확인 |
| **M-04** | **Medium** | 시스템 글꼴 `2.0x` 확대 시 `HST-03` 필터 칩 줄바꿈·`HST-04` `KV` 겹침·`REG-02` `EquipRow` 높이 고정 | **PASS** | `2.0x` 배율에서 필터 칩 가로 스크롤, `KV` 우측 정렬(`12.dp` 간격), `EquipRow` 가변 높이 및 `Btn` 중앙 정렬 정상 동작 확인 |
| **M-05** | **Medium** | `HST-00` 등록 공간 `0건` 빈 상태(Empty State) 분기 부재 | **UNVERIFIED (코드 PASS)** | `HomeScreen`(`ProviderScreens.kt:185-191`)에 `state.spaces.isEmpty()` 빈 상태 카드 추가를 코드로 확인; 기본 `FakeProviderRepository`가 2개 공간을 시드하고 삭제 액션이 없어 런타임 도달은 미검증 처리 |
| **L-01 ~ L-05** | **Low** | 스텝 바 고정 너비, 배너 줄바꿈, 날짜 자유 텍스트, 더미 썸네일, 비활성 스위치 대비 (의도적 보류) | **유지 (Defer)** | 금번 수정 범위에서 의도적으로 제외됨 (기존 Low 상태 유지) |

---

## 2. 항목별 상세 재검수 결과

### [H-01] 다크 모드 제공자 화면 벡터 아이콘 틴트 (`PASS`)
- **코드 확인**: `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:105-116`의 `Icon()` 컴포저블이 테마 토큰(`c.warning`, `c.pointText`, `c.point`, `c.textSub`, `c.text`)을 기반으로 `ColorFilter.tint(tint)`를 적용합니다.
- **런타임 증거**:
  - `docs/orchestration/development-2026-10-26/ui-review/recheck/11-recheck-provider-home-dark.png`: 다크 모드(`#0E0F12`) 홈 상단 우측 알림 종 아이콘(`provider_ic_bell`)이 `#F5F6F8`(`c.text`)로 선명하게 표시되며, 카드 내부 알림 아이콘은 `#FF9F2E`(`c.pointText`), 보완 요청 경고 아이콘(`provider_ic_alert`)은 `#F2C94C`(`c.warning`)로 렌더링됩니다.
  - `docs/orchestration/development-2026-10-26/ui-review/recheck/12-recheck-provider-review-dark.png`: `HST-04` 상단 뒤로가기 아이콘(`provider_ic_back`)이 `#F5F6F8`, 우측 채팅 아이콘(`provider_ic_chat`)이 `#FF8C09`(`c.point`)로 명확히 식별됩니다.
- **참고**: 인증 화면의 `DsAppIcon` 로고(`COM-00` ~ `COM-03`) 다크 모드 대비는 지시된 바와 같이 의도적 보류 대상입니다.

### [H-02] 접근성(TalkBack) 시맨틱 보강 (`PASS`)
- **코드 및 런타임 `uiautomator` 트리 확인**:
  1. **`DsPrimaryButton` / `DsOutlineButton` `Role.Button` 교정 (`Components.kt:61, 150`)**:
     - `.selectable(...)` 대신 `.clickable(enabled = enabled, role = Role.Button, onClick = onClick)`을 사용하여, `COM-00`(`01-recheck-auth-role-light.png`) 및 `COM-01-A`/`COM-01-B`의 모든 기본/보조 버튼이 `checkable="false" checked="false" clickable="true"` 및 `class="android.widget.Button"`으로 노출됩니다.
  2. **모든 텍스트 입력창(`DsTextField`, `Field`, `EquipRow`) `contentDescription` 부여 (`Components.kt:127`, `ProviderScreens.kt:513, 547`)**:
     - `COM-01-A`: `content-desc="휴대폰 번호"`, `content-desc="인증번호 6자리"` 노출 (`NAF` 0건).
     - `COM-01-B`: `content-desc="아이디"`, `content-desc="비밀번호"` 노출 (`NAF` 0건).
     - `REG-01`: `content-desc="공간명 (최대 50자)"`, `content-desc="도로명 주소"`, `content-desc="전용 면적 (㎡)"`, `content-desc="최대 수용 인원"` 노출 (`NAF` 0건).
     - `REG-02`: `content-desc="포함"`, `content-desc="추가 비용"`, `content-desc="직접 준비"`, `content-desc="정보 없음"` 노출 (`NAF` 0건).
     - `REG-03`: `content-desc="기본 요금 (1일, 원)"`, `content-desc="이용 가능 기간"` 노출 (`NAF` 0건).
  3. **`TopBar` 뒤로가기 버튼 `contentDescription` 및 제목 `heading()` (`ProviderScreens.kt:141-144`)**:
     - `REG-01` ~ `REG-05`, `HST-03`, `HST-04` 상단 좌측 뒤로가기 버튼(`[11,77][143,209]`)이 `content-desc="뒤로 가기"`와 `class="android.widget.Button"`을 가지며 `NAF="true"` 경고가 완전히 해소되었습니다.
  4. **`REG-03` `가격 협의 받기` 스위치 행 단일 노드 병합 (`ProviderScreens.kt:441-451`)**:
     - 상위 `Row`에 `.toggleable(value = d.negotiable, role = Role.Switch, onValueChange = ...)`를 부여하고 내부 `Switch`를 `onCheckedChange = null`로 설정하여, 접근성 트리에서 `[44,1185][1036,1360]` 영역 전체가 `checkable="true" checked="true" clickable="true" focusable="true"` 단일 스위치 노드로 병합되었음을 확인했습니다.

### [M-01] `HST-00` 미구현 액션 버튼 비활성 표시 및 위험 색상 토큰 반영 (`PASS`)
- **코드 확인**: `ProviderScreens.kt:128-136`에서 `Btn`에 `enabled: Boolean = true` 파라미터와 `.alpha(if (enabled) 1f else 0.45f)`가 추가되었고, `line 206`(`"공간 수정"`) 및 `line 246`(`"보완 내용 확인 후 재제출"`, `c.danger`, `Color.White`)에 `enabled = false`가 전달되었습니다.
- **런타임 증거**:
  - `docs/orchestration/development-2026-10-26/ui-review/recheck/04-recheck-provider-home-top-light.png`: `"공간 수정"` 버튼이 `enabled="false"`로 비활성화되고 텍스트가 `0.45f` 알파로 흐리게 표시됩니다.
  - `docs/orchestration/development-2026-10-26/ui-review/recheck/05-recheck-provider-home-bottom-light.png`: `"보완 내용 확인 후 재제출"` 버튼이 `c.danger`(`#C93B2B`) 배경과 흰색 텍스트(`0.45f` 알파 감쇠) 및 `enabled="false"`로 표시됩니다.
- **경미한 잔여 참고 사항 (Non-blocking)**:
  - `ProviderScreens.kt:130-132`에서 `.background(bg)`가 `.alpha(if (enabled) 1f else 0.45f)`보다 **앞에** 체이닝되어 있어, `"보완 내용 확인 후 재제출"` 버튼의 빨간색 배경(`#C93B2B`)은 불투명(`1.0f`)하게 그려지고 내부 흰색 텍스트만 `0.45f`로 흐려집니다. 배경까지 함께 반투명 감쇠시키려면 `.alpha(...)`를 `.clip(...)`/`.background(bg)` 앞으로 이동하면 됩니다.

### [M-02] 휴대폰 번호 입력 시 하이픈(`-`) 포맷팅 커서 점프 해결 (`PASS`)
- **코드 확인**: `AuthViewModels.kt:41-43, 81, 108`에서 상태값을 숫자 최대 11자리(`v.filter(Char::isDigit).take(11)`)로만 저장하고, `AuthScreens.kt:71, 152, 186, 265-273`에서 `PhoneHyphens` `VisualTransformation`(`OffsetMapping`)으로 하이픈을 렌더링하도록 변경되었습니다.
- **런타임 증거**:
  - `docs/orchestration/development-2026-10-26/ui-review/recheck/02-recheck-auth-phone-typed-light.png`: `COM-01-A` 휴대폰 번호 입력창에 `adb shell input text "01012345678"`로 11자리를 한 번에 고속 입력했을 때, 끝자리 뒤바뀜(`5687`) 없이 `010-1234-5678|`로 정확히 표시되고 커서가 문자열 끝에 위치함을 확인했습니다.

### [M-03] `ProviderPreviewActivity` IME 리사이즈 및 하단 내비게이션 인셋 여백 (`PASS`)
- **코드 및 윈도우 속성 확인**:
  - `app/src/debug/AndroidManifest.xml:5`에 `android:windowSoftInputMode="adjustResize"`가 추가되었으며, 런타임 `adb shell dumpsys window windows` 출력에서 `ProviderPreviewActivity` 윈도우가 `sim={adjust=resize forwardNavigation}`으로 동작함을 확인했습니다.
  - `ProviderScreens.kt:163, 285, 406`에서 `HomeScreen`·`RequestsScreen` `LazyColumn`의 `contentPadding`에 `WindowInsets.navigationBars`가 합산되었고, `RegisterScreen` 루트 `Column`에 `windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))`가 적용되었습니다.
- **런타임 증거**:
  - `docs/orchestration/development-2026-10-26/ui-review/recheck/05-recheck-provider-home-bottom-light.png`: `HST-00` 최하단 `"새 공간 등록하기"` 카드 하단(`[44,1600][1036,1968]`)과 시스템 제스처 내비게이션 바 사이에 충분한 여백이 확보되었습니다.
  - `docs/orchestration/development-2026-10-26/ui-review/recheck/06-recheck-provider-reg1-light.png`, `09-recheck-provider-reg3-ime-light.png`: `REG-01` ~ `REG-05` 하단 버튼 영역(`[44,1780][1036,2088]`)이 내비게이션 바 인셋만큼 안전하게 위로 배치되었습니다.

### [M-04] 큰 글꼴(`font_scale = 2.0`) 레이아웃 대응 (`PASS`)
- **코드 확인**:
  - `RequestsScreen`(`ProviderScreens.kt:270`): 필터 칩 `Row`에 `.horizontalScroll(rememberScrollState())` 추가.
  - `KV`(`ProviderScreens.kt:395-398`): `Arrangement.spacedBy(12.dp)` 및 우측 값 텍스트에 `Modifier.weight(1f)` + `TextAlign.End` 적용.
  - `EquipRow`(`ProviderScreens.kt:508`): 고정 `height(56.dp)` 대신 `heightIn(min = 56.dp)` 및 상하 패딩 `6.dp` 적용.
  - `Btn`(`ProviderScreens.kt:133-135`): 상하 패딩 `8.dp` 및 `TextAlign.Center` 적용.
- **런타임 증거 (`font_scale = 2.0`)**:
  - `docs/orchestration/development-2026-10-26/ui-review/recheck/13-recheck-provider-home-font200.png`: `"받은 신청 검토"` 버튼이 2줄로 줄바꿈될 때 텍스트가 중앙 정렬(`TextAlign.Center`)되어 균형 있게 표시됩니다.
  - `docs/orchestration/development-2026-10-26/ui-review/recheck/14-recheck-provider-requests-font200.png`: `HST-03` 상단 필터 칩(`검토 전 3`, `예약 확정 0`, `자동 취소 0`)이 세로 3줄로 찌그러지지 않고 1줄 가로 스크롤 행으로 깔끔하게 유지됩니다.
  - `docs/orchestration/development-2026-10-26/ui-review/recheck/15-recheck-provider-review-font200.png`: `HST-04`의 `"희망 기간"` 라벨과 `"2026.11.02 ~ 11.03 (2일)"` 값 사이에 `12.dp` 간격이 유지되고 우측 정렬로 겹침 없이 줄바꿈됩니다.
  - `docs/orchestration/development-2026-10-26/ui-review/recheck/16-recheck-provider-reg2-font200.png`: `REG-02`의 각 `EquipRow`(`포함`, `추가 비용`, `직접 준비`) 높이가 글꼴 크기에 맞춰 세로로 확장되어 텍스트 잘림이 전혀 발생하지 않습니다.

### [M-05] `HST-00` 등록 공간 `0건` 빈 상태(Empty State) (`UNVERIFIED` — 코드 확인 완료)
- **코드 확인**: `ProviderScreens.kt:185-191`에 `if (state.spaces.isEmpty())` 분기가 추가되어 `"아직 등록한 공간이 없어요"` 제목과 `"아래 새 공간 등록하기를 눌러 첫 공간을 올려 보세요."` 안내 문구를 표시하는 카드 UI가 구현되어 있습니다.
- **런타임 미검증 사유**: `FakeProviderRepository`가 초기 상태에 2개의 모의 공간을 시드하며 UI 상 공간 삭제 액션이 없어 런타임에서는 해당 분기에 도달할 수 없으므로, 협업 규칙에 따라 **런타임 미검증(`UNVERIFIED`) 및 코드 확인 완료**로 표기합니다.

---

## 3. 회귀 점검 (Regression Check) 및 증적 목록

### 3.1 플로우 회귀 점검 결과
- **01 인증·온보딩 (`MainActivity`)**:
  - `COM-00` 역할 선택(`01-recheck-auth-role-light.png`) → `COM-01-A` 휴대폰 번호 입력·인증요청·인증번호 입력(`02-recheck-auth-phone-typed-light.png`) → `COM-01-B` 아이디 로그인 빈 값 검증(`03-recheck-auth-id-error-light.png`) → 로그인 완료 전이까지 크래시나 레이아웃 깨짐 없이 정상 동작 확인.
- **06 공간 제공자 (`ProviderPreviewActivity`)**:
  - `HST-00` 홈 상·하단(`04`, `05`) → `REG-01` 기본 정보(`06`) → `REG-02` 비품(`07`) → `REG-03` 일정·요금(`08`, `09`) → `HST-03` 받은 신청 목록(`14`) → `HST-04` 받은 신청 검토 및 일정 겹침 경고(`10`, `12`, `15`)까지 모든 화면 전환 및 상태 동작 정상 확인.

### 3.2 재검수 스크린샷 증적 파일 목록 (`docs/orchestration/development-2026-10-26/ui-review/recheck/`)
1. `01-recheck-auth-role-light.png` — `COM-00` 역할 선택 (라이트 모드, 버튼 시맨틱 교정 확인)
2. `02-recheck-auth-phone-typed-light.png` — `COM-01-A` 휴대폰 번호 `01012345678` 고속 입력 후 `010-1234-5678` 정상 포맷팅 (`M-02` 검증)
3. `03-recheck-auth-id-error-light.png` — `COM-01-B` 아이디 로그인 유효성 에러 및 `content-desc` 시맨틱 (`H-02` 검증)
4. `04-recheck-provider-home-top-light.png` — `HST-00` 제공자 홈 상단 (`공간 수정` 비활성 감쇠, `M-01` 검증)
5. `05-recheck-provider-home-bottom-light.png` — `HST-00` 제공자 홈 하단 (`보완 내용 확인 후 재제출` `c.danger` 적용 및 하단 내비게이션 인셋 여백, `M-01`·`M-03` 검증)
6. `06-recheck-provider-reg1-light.png` — `REG-01` 기본 정보 입력 (`TopBar` 뒤로가기 및 입력창 `content-desc`, 하단 인셋 여백, `H-02`·`M-03` 검증)
7. `07-recheck-provider-reg2-light.png` — `REG-02` 비품 입력 (`EquipRow` `content-desc` 시맨틱, `H-02` 검증)
8. `08-recheck-provider-reg3-light.png` — `REG-03` 일정·요금 (`가격 협의 받기` 단일 `Switch` 병합 시맨틱, `H-02` 검증)
9. `09-recheck-provider-reg3-ime-light.png` — `REG-03` 입력창 포커스 및 `ProviderPreviewActivity` `adjustResize` 적용 (`M-03` 검증)
10. `10-recheck-provider-review-light.png` — `HST-04` 받은 신청 검토 및 자동 취소 안내 (라이트 모드 회귀 확인)
11. `11-recheck-provider-home-dark.png` — `HST-00` 제공자 홈 다크 모드 (상단 알림 종·배너 아이콘·경고 아이콘 시인성, `H-01` 검증)
12. `12-recheck-provider-review-dark.png` — `HST-04` 받은 신청 검토 다크 모드 (상단 뒤로가기·채팅·경고 아이콘 시인성, `H-01` 검증)
13. `13-recheck-provider-home-font200.png` — `HST-00` 제공자 홈 (`font_scale = 2.0`, `Btn` 텍스트 중앙 정렬, `M-04` 검증)
14. `14-recheck-provider-requests-font200.png` — `HST-03` 받은 신청 목록 (`font_scale = 2.0`, 필터 칩 가로 스크롤, `M-04` 검증)
15. `15-recheck-provider-review-font200.png` — `HST-04` 받은 신청 검토 (`font_scale = 2.0`, `KV` 우측 정렬 및 간격 확보, `M-04` 검증)
16. `16-recheck-provider-reg2-font200.png` — `REG-02` 비품 입력 (`font_scale = 2.0`, `EquipRow` 가변 높이 확장, `M-04` 검증)
