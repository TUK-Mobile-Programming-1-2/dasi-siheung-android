# Android 코드 원칙

새 코드와 리뷰의 기준입니다. 일반론 목록(SOLID, 객체지향 생활 체조 등)을 전부 적용하지 않고, Google의 Android 앱 아키텍처 가이드와 Kotlin 관용구를 기준으로 이 프로젝트에 맞는 것만 골랐습니다.

기준 문서: [Guide to app architecture](https://developer.android.com/topic/architecture), [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html).

브랜치·작업 범위 규칙은 이 문서가 아니라 `AGENTS.md`와 `docs/orchestration/branch-policy.md`를 따릅니다.

## 1. 공통 원칙

- **KISS · YAGNI**: 지금 필요한 것만 만듭니다. 새 의존성 추가는 공통 변경으로 검토합니다.
- **관심사 분리**: 화면(Compose)과 ViewModel은 Retrofit·OkHttp를 직접 쓰지 않습니다. `core-data`의 저장소 인터페이스를 거칩니다.
- **불변성**: 기본은 `val`과 `data class`입니다. 상태를 바꿀 때는 `copy()`로 새 값을 만듭니다.
- **순수 함수로 규칙 분리**: 검증, 상태 판정, 서버 값 변환은 순수 함수로 두고 단위 테스트합니다. 예: `core-data/.../remote/Mappers.kt`, `feature-provider/.../SpaceDraftLimits.kt`.
- **Fail-Fast는 경계에서만**: 사용자 입력과 프로그래머 실수는 즉시 막습니다. 서버 응답은 관대하게 받습니다. 필드 하나가 이상하다고 앱이 죽으면 안 됩니다.

## 2. 모듈 구조

```text
app                 앱 조립, 내비게이션, 푸시 수신
feature-*           화면(Compose) + ViewModel. 기능 모듈끼리는 서로 의존하지 않음
core-data           저장소 인터페이스와 구현, API 클라이언트, 세션
core-ui             디자인 시스템(테마, Ds* 컴포넌트)
```

- 의존 방향: `app → feature-* → core-data, core-ui`. 기능 모듈 사이의 의존은 추가하지 않습니다. 여러 기능이 같은 코드가 필요하면 `core-*`로 내립니다.
- **도메인 계층(유스케이스)은 선택입니다.** 같은 로직이 여러 ViewModel에서 반복될 때만 둡니다. Google 가이드도 같은 입장입니다.
- 저장소는 인터페이스로 정의하고, 실제 구현과 가짜 구현이 같은 인터페이스를 따릅니다. 바인딩은 Hilt 모듈에서 바꿉니다.
- `core-data` 안에서는 패키지로 경계를 보이게 합니다: 도메인 모델, 저장소, `remote`(API·DTO·매핑). 모듈을 더 쪼개지는 않습니다.

## 3. Kotlin·Compose 규칙

### 단방향 데이터 흐름
화면마다 불변 상태 `data class` 하나를 `StateFlow`로 노출하고, 이벤트는 ViewModel 함수로 받습니다. 쓰기용 `MutableStateFlow`는 비공개로 둡니다.

```kotlin
data class HomeState(
    val popular: LoadState<List<Space>> = LoadState.Pending,
    val region: Region? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(...) : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()
}
```

### 코루틴
- ViewModel 작업은 `viewModelScope`에서 실행합니다.
- 늦게 도착한 응답이 화면을 덮지 않도록 기능별 세대(revision) 카운터나 `Job` 취소를 씁니다.
- 테스트에서 상태 변화를 확인할 때는 고정 시간 대기 대신, 확인하려는 상태가 될 때까지 기다립니다. 요청이 도착한 것과 응답 처리가 끝난 것은 다릅니다(PR #176).

### ID는 타입으로 감싸기
공간 ID와 신청 ID를 서로 바꿔 넘기는 실수를 컴파일러가 잡게 합니다. Kotlin의 `value class`는 실행 비용이 없습니다.

```kotlin
@JvmInline value class SpaceId(val value: Long)
@JvmInline value class ApplicationId(val value: Long)
```

새 코드부터 적용하고, 기존 `Long`·`String` ID는 기능을 손볼 때 바꿉니다.

### 조기 리턴
분기가 깊어지면 `?: return`, `if (...) return`으로 먼저 빠져나갑니다. 값에 따라 갈리는 분기는 `when`을 씁니다.

### Fail-Fast
프로그래머 실수는 `require`/`check`/`requireNotNull`로 막습니다. 새 코드에서는 `!!`를 쓰지 않습니다(기존 코드는 손볼 때 바꿉니다). 서버 응답 파싱은 예외를 던지지 않고 기본값이나 실패 상태(`LoadState.Failed` 등)로 바꿉니다.

### Compose는 작게
한 파일이 500줄을 넘거나 한 Composable이 화면 여러 부분을 그리면 하위 Composable로 나눕니다. 상태를 갖지 않는 Composable을 기본으로 하고, 상태는 ViewModel에서 내려받습니다.

### 이름
Kotlin 코딩 컨벤션을 따릅니다. 람다 인자가 길게 쓰이면 `it`이나 한 글자 대신 이름을 붙입니다.

### 시간 · 날짜
비즈니스 로직(ViewModel·Repository·매퍼)은 `LocalDate.now()` / `LocalDateTime.now()`를 직접 호출하지 않고 `today: () -> LocalDate` 또는 `now` 기본값 인자로 주입받습니다. 테스트는 고정 날짜를 넘겨 실행 날짜에 영향받지 않게 합니다(`DirectClockUsageTest`로 자동 검사).

## 4. 하지 않을 것

- **기능마다 domain·data 모듈을 따로 만드는 것**, **모든 호출을 유스케이스로 감싸는 것**: 지금 규모에서는 파일 수만 늘어납니다.
- **CQRS**
- **객체지향 생활 체조 대부분**: 들여쓰기 한 단계, 한 줄에 점 하나(Compose `Modifier` 체인과 부딪힘), 인스턴스 변수 3개 이하, 일급 컬렉션, Getter 금지는 Compose와 맞지 않습니다. 조기 리턴과 ID 타입 감싸기만 가져옵니다.
- **DTO와 도메인 모델의 전면 분리 작업**: 서버 응답 형식이 자주 바뀌기 시작하면 합니다.

## 5. iOS와 구조 맞추기

[iOS 앱](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-ios)은 이 앱의 화면 흐름을 옮긴 앱입니다. 기능 이름, 규칙, 오류 문구를 바꿀 때 iOS의 대응 위치도 함께 알려 주세요.

| Android | iOS |
| --- | --- |
| `core-data/.../remote/Mappers.kt` | `Features/Explore/Domain/ExploreRules.swift` |
| `feature-provider/.../ProviderData.kt`, `SpaceDraftLimits.kt` | `Features/Provider/Domain/ProviderRules.swift` |
| `core-data/.../Auth.kt` | `Features/Auth/Domain/AuthValidation.swift` |

iOS는 푸시(FCM)를 제외하고, 카카오맵 대신 MapKit을 씁니다.

## 6. 기존 코드에 적용하는 방식

이 문서 때문에 기존 코드를 한 번에 고치지 않습니다. **새 코드는 처음부터 따르고, 기존 코드는 기능을 고칠 때 그 범위에서 맞춥니다**(보이스카우트 규칙).

- 기능을 고치면서 그 기능의 ID를 `value class`로 감싸고, 500줄 넘는 파일을 나누고, `!!`를 없앱니다.
- 리팩토링만 하는 변경은 기능 변경과 PR을 나눕니다. 리뷰하는 사람이 "동작이 바뀌었는지"를 따로 볼 수 있게 합니다.
- 담당 범위를 넘는 정리는 하지 않습니다. 작업 범위 규칙(`AGENTS.md`)이 이 문서보다 우선합니다.
- 구조 규칙(2장)은 이미 지켜지고 있으니, 어기는 변경은 리뷰에서 막습니다.

## 7. PR 체크리스트

- [ ] 화면·ViewModel이 Retrofit·OkHttp를 직접 쓰지 않는다
- [ ] 기능 모듈 사이에 새 의존을 만들지 않았다
- [ ] 화면 상태는 불변 `data class` + 비공개 `MutableStateFlow`로 노출한다
- [ ] 새 규칙·검증·매핑에 단위 테스트가 있다
- [ ] 비즈니스 로직에서 LocalDate.now()를 직접 호출하지 않고 주입받으며, 날짜 의존 테스트는 고정 날짜를 넘긴다
- [ ] `./gradlew testDebugUnitTest lintDebug :app:assembleDebug` 통과
- [ ] iOS와 동작이 달라질 변경이면 PR에 적었다
