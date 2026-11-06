# 제공자 하단 탭바 — common 인계

## 파일 임대 (구현 전 기록, 2026-10-29)

작성자: common Claude 단독. 사용자 최신 지시로 제공자 하단 탭바 완성에 한해 이전 "김예지 공통 탭바 대기" 제한을 대체한다. 창작자/user 탭·화면은 구현하지 않는다.

| 파일 | 소유 | 상태 |
| --- | --- | --- |
| `core-ui/src/main/java/com/dasisiheung/android/core/ui/ProviderBottomNavigation.kt` | common Claude | 신규 |
| `core-ui/src/main/res/drawable/ds_nav_*.xml` (4개) | common Claude | 신규 |
| `core-ui/src/test/java/com/dasisiheung/android/core/ui/ProviderNavItemTest.kt` | common Claude | 신규 |
| `core-ui/build.gradle.kts` | common Claude | `testImplementation(libs.junit)` 한 줄만 추가 (기존 카탈로그 항목) |
| 이 보고서 | common Claude | 신규 |

다른 파일, app/feature-provider, 다른 worktree, 참고 저장소는 수정하지 않는다.

## 공개 API (안정 제안)

패키지 `com.dasisiheung.android.core.ui`, 파일 `core-ui/src/main/java/com/dasisiheung/android/core/ui/ProviderBottomNavigation.kt`.

```kotlin
enum class ProviderNavItem(val label: String, @DrawableRes val icon: Int) { MySpace, Requests, Chat, My }

@Composable
fun ProviderBottomNavigation(
    selected: ProviderNavItem,
    onSelected: (ProviderNavItem) -> Unit,
    modifier: Modifier = Modifier,
    disabled: Set<ProviderNavItem> = emptySet(),
)
```

- 요청 시그니처 `(selected, onSelected, modifier)`를 그대로 유지하고, 비활성 의미 요구 때문에 기본값이 있는 마지막 인자 `disabled`만 추가했다. 기존 3인자 호출은 그대로 컴파일된다.
- 라벨 순서: 내 공간 / 받은 신청 / 채팅 / 마이. 라우트·선택 상태·재선택 처리는 호스트(provider) 소유다. core-ui는 상태를 저장하지 않고, 이미 선택된 탭을 눌러도 `onSelected`를 호출한다.
- feature-provider 의존이 없다 (core-ui → compose material3만 사용).

## 디자인 대응

| Figma (HST-00 bottom-nav 839:9984, 정의서 행 27–31·195–196) | 구현 |
| --- | --- |
| 불투명 바, 배경 color/bg | `ShortNavigationBar(containerColor = Ds.colors.bg)` |
| 위 구분선 color/line | `HorizontalDivider(color = Ds.colors.line)` |
| 높이 64, 탭 균등 배치 | M3 `ShortNavigationBar` (material3 1.4.0, 안정 API) 64dp, 균등 배치 |
| 선택 탭 point-tint 알약 56×32 | `selectedIndicatorColor = pointTint`, M3 short-bar 지시자 56×32 |
| 선택 라벨 12/16 Bold color/text, 비선택 12/16 Medium color/text-sub | `DsType.captionMedium`(선택 시 Bold), 아이콘·라벨 색 동일 |
| 아이콘 24px 2px 선 (839:9986/9991/9995/9999) | `core-ui/src/main/res/drawable/ds_nav_*.xml`, 런타임 tint |

정의서는 `NavigationBar`라고 적지만 기본 M3 NavigationBar는 80dp에 64×32 지시자이다. Figma 수치(64dp, 56×32)와 맞는 M3 컴포넌트는 `ShortNavigationBar`이므로 이것을 사용했다.

아이콘 출처: 기존 test 스냅샷 `development-2026-10-26/figma-provider-context.txt`에 적힌 Figma MCP 자산 URL 4개를 curl로 stdout에서 읽기만 해 path를 옮겼다. 이번 작업에서 Figma MCP로 최신 파일을 새로 조회하지 않았으므로 **최신 Figma 확인은 아니다**. Figma 쓰기 없음.

## 접근성·인셋

- 각 탭은 M3 `selectable(role = Tab)`라 선택 상태가 읽히고, `disabled`에 넣은 탭은 비활성 의미와 38% 색으로 표시되며 누를 수 없다. 아이콘 `contentDescription = null`이라 라벨이 한 번만 읽힌다.
- 터치 영역: 탭 높이 64dp, 360dp 폭 기준 너비 90dp, 둘 다 48dp 이상.
- 인셋: `ShortNavigationBarDefaults.windowInsets`(내비게이션 바 하단·좌우)를 바 안에서 한 번만 적용한다. 호스트는 `Scaffold(bottomBar = { ProviderBottomNavigation(...) })`에 넣고 `navigationBarsPadding()`을 다시 붙이지 않는다. 내용 영역은 `Scaffold`의 `innerPadding`을 쓴다.

## Provider 통합 안내 (provider 소유, 이 작업에서 수정하지 않음)

provider 브랜치에는 아직 이 파일이 없다. provider 호스트는 하단 바 자리를 `bottomBar: @Composable () -> Unit` 슬롯으로 두고, 지금은 자체 임시 어댑터를 쓰다가 coordinator가 이 core-ui 변경을 통합한 뒤 `ProviderBottomNavigation`으로 바꾸면 provider 빌드가 깨지지 않는다. 제공자 데이터는 계속 명시적 로컬 fixture다. 새 서버 엔드포인트·인증 우회는 없다.

## 실행한 검사

명령 (worktree 안 캐시·출력, offline):

```
GRADLE_USER_HOME="$PWD/.cache/gradle" ANDROID_USER_HOME="$PWD/.cache/android" TMPDIR="$PWD/.cache/tmp" XDG_CACHE_HOME="$PWD/.cache/xdg" JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline --no-daemon --project-cache-dir "$PWD/.cache/project-gradle" -I "$PWD/.cache/common-init.gradle" -Djava.io.tmpdir="$PWD/.cache/tmp" :core-ui:testDebugUnitTest :core-ui:lintDebug :app:assembleDebug
```

- 결과: BUILD SUCCESSFUL (로그 `.cache/provider-nav-verification-2026-10-29.log`). 컴파일된 `ProviderBottomNavigationKt.class`가 소스보다 나중 시각이라 새 소스가 실제로 컴파일되었다.
- `ProviderNavItemTest` 2개 통과, 실패 0 (라벨 순서, 탭별 아이콘 고유).
- `:core-ui:lintDebug` 이슈 0. core-ui 컴파일 경고 없음. `git diff --check` 통과.
- material3 1.4.0의 `ShortNavigationBar`에 실험 API 표식이 없음을 aar 바이트코드로 확인했다 (`.cache/tmp`에서 확인 후 삭제).

## 실행하지 않은 검사

- Compose UI 테스트(선택/비활성 semantics, 48dp 터치 영역 측정): core-ui에 ui-test 의존성이 없고 이번 작업은 새 의존성 추가 금지라 실행하지 않았다. 위 접근성 항목은 M3 컴포넌트 동작과 수치에 근거한 설명이며 측정 결과가 아니다.
- 에뮬레이터·실기기 스크린샷, 다크 모드 화면 확인, TalkBack: 미실행. ADB 조작 없음 (실기기 단독 작성자는 Terra).
- provider 호스트 연결: provider 소유라 미실행. `:app:assembleDebug` 성공은 탭바가 화면에 연결되었다는 뜻이 아니다 (app은 아직 이 컴포넌트를 쓰지 않는다).

## 작업 중 발견한 외부 변경 (수정하지 않음)

`app/src/main/java/com/dasisiheung/android/MainActivity.kt`가 이 작업 중(11:34:16) 다른 작성자에 의해 수정되었다 (DasiTheme 아래 불투명 `Ds.colors.bg` Box 추가). 시작 시 git status에는 없던 변경이다. 이 작업은 해당 파일을 쓰지 않았고 그대로 보존했다. 위 `:app:assembleDebug`는 이 변경이 포함된 상태로 컴파일되었다.

## 보존·미변경

이전 backend/첨부/옵션 리뷰 보고서와 `development-2026-10-26/common-report.md`(기존 미추적 파일)는 건드리지 않았다. 커밋·push·PR 없음. app·feature-provider·다른 worktree·참고 저장소 미변경.

`ProviderBottomNavigation.kt` SHA-256: `2adf5e552a68b207f15b7aa764de461663ff4c8468e3dbe5b391cd751939bc8e`.
