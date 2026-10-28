# Common API 작업 기록 — 2026-10-28

소유자: common Codex (term_8970fce4-096d-48d2-8a48-ec05e9641a0d). 배정: 정본 backend-contracts-and-assignments.md. 다른 common Codex 터미널은 Orca 화면상 대기 중이고, 검사 시 Gradle/컴파일 명령은 없었다. 단독 편집 범위: 아래 신규 파일 및 이 기록; 기존 Auth.kt/System.kt와 UI 및 빌드 설정은 유지한다.

- `core-data/src/main/java/com/dasisiheung/android/core/data/ApiContract.kt`
- `core-data/src/main/java/com/dasisiheung/android/core/data/Options.kt`
- `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteAccounts.kt`
- `core-data/src/main/java/com/dasisiheung/android/core/data/Session.kt`
- `core-data/src/test/java/com/dasisiheung/android/core/data/ApiContractTest.kt`
- `core-data/src/test/java/com/dasisiheung/android/core/data/OptionsTest.kt`
- `core-data/src/test/java/com/dasisiheung/android/core/data/SessionTest.kt`

완료 기준: 고정 소스 계약과 HTTP·오류·취소·옵션 캐시·페이지·토큰 동시 갱신/로그아웃 경합을 로컬 fixture로 검증한다. 실제 배포와 Android Keystore 검증은 별도로 표시하고 기존 Fake UI 연결은 변경하지 않는다. 다른 저장소/팀 worktree는 읽기 전용, 커밋·푸시·PR·병합·배포 금지.

## 결과 및 인계

- 신규 소스 4개: `ApiContract.kt` (nullable envelope, HTTP/status/code/fieldErrors·네트워크·프로토콜 구분, 취소 전파, PageResponse/검증된 PageQuery), `Options.kt` (일곱 그룹·1시간 메모리 캐시·실패 후 재시도), `RemoteAccounts.kt` (소스 확인된 인증/회원 DTO와 Retrofit 계약), `Session.kt` (보안 저장소 seam, 토큰 쌍 교체, 단일 갱신 및 읽기 요청 1회 재실행, 로그아웃/늦은 로그인 경합 방어).
- 신규 테스트 3개: `ApiContractTest.kt`, `OptionsTest.kt`, `SessionTest.kt`. 기존 코드·UI·DI·Gradle 설정은 변경하지 않았다. provider 제공 인터페이스는 `OptionsReader.get(forceRefresh)`와 `Options`/`OptionChoice(code,label)`이며 UI는 label을 표시하고 code를 유지한다. 호출부 조립·공유 모듈 의존은 별도 통합 시 결정한다.
- `:core-data:testDebugUnitTest` offline 성공: 17개 중 16개 통과, 기존 liveLocalBackend 1개 skip. MockWebServer 및 메모리 저장소 fixture는 실서버 연동 증거가 아니다. 중간 테스트 컴파일에서 MockWebServer 5의 path 속성을 잘못 사용했으나 target으로 수정 후 재실행 통과. Gradle deprecation 경고가 있었다.
- `git diff --check` 성공 (신규 파일은 미추적이므로 이 검사의 범위 밖); 빌드 출력 및 캐시는 worktree `.cache`에 지정했다. 앱 전체 빌드·lint·기기 테스트 및 Android Keystore 저장·복원은 미실행이다.
- 저장소 구현체는 안전한 명시적 seam만 존재하며 실제 암호화 저장은 구현/검증 전이다. SessionRepository의 replay는 읽기 전용 호출에 한정하여 조립해야 하며, 실제 인증/회원 화면에 바인딩하지 않았다. 원격 API 가용성 및 배포 검증, 이메일 대 기존 ID/OTP 정책 정렬, 운영 저장소·토큰 만료/기기 복구 정책, provider 조립과 독립 리뷰가 남았다. 회원 각 endpoint의 상세 요청 및 동시 logout-in-flight 테스트 범위는 추가 검토가 필요하다.
- 커밋·푸시·PR·병합·배포는 하지 않았다. 기존 미추적 작업 파일은 보존했다.

## 세션 리뷰 수정 — 2026-10-28

- 소유자: common Codex. 수정 범위는 `Session.kt`, `SessionTest.kt` 및 이 보고서. 수정 전 `Session.kt` SHA-256은 `a54a3985a31d4478d1cd326a788850342fe5c8be4d5f0655cb804f3344c67555`로 명세와 일치했다.
- 로그인 설치 시 epoch 증가, 상태 잠금과 단일 갱신 잠금 분리, 취소 불가능한 갱신 및 저장, 잠금 밖 읽기 재시도·원격 로그아웃, 늦은 갱신 토큰의 폐기 시도를 추가했다. 401/403 또는 프로토콜 오류는 세션을 지우고 503 등 모호한 실패는 기존 토큰을 유지한다. 인스턴스 단독 소유·읽기 전용 closure·HTTP callTimeout 요구사항을 문서화했다.
- 게이트 기반 회귀 검사는 동시 401·한 번의 갱신과 두 재시도, 계정 전환, 저장 중/HTTP 중 취소, 동시 로그아웃 및 회전 토큰 폐기, 중첩 읽기, 취소된 로그아웃, 503 보존/401 삭제를 다룬다. 이전 로그아웃 실패·첫 요청 도중 로그아웃·늦은 로그인 검사도 유지했다.
- 최종 SHA-256: `Session.kt` = `a410e86d3fbc5cfbadcee37645e466e82be6a9a38cbcec6f6776bad3ae04c2ba`; `SessionTest.kt` = `01b780d621b03c3e8ab48c171faa6f6035f3437db93b4884977e3e8220ae0f7b`.
- 실행 명령 (common worktree):

```sh
GRADLE_USER_HOME="$PWD/.cache/gradle" ANDROID_USER_HOME="$PWD/.cache/android" TMPDIR="$PWD/.cache/tmp" XDG_CACHE_HOME="$PWD/.cache/xdg" JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline --no-daemon --project-cache-dir "$PWD/.cache/project-gradle" -I "$PWD/.cache/common-init.gradle" :core-data:testDebugUnitTest
```

- 결과: BUILD SUCCESSFUL, 총 23개 중 22개 통과·0개 실패·기존 liveLocalBackend 1개 skip. 테스트의 `runCurrent`에 실험 API opt-in 경고와 Gradle deprecation 경고가 있었다. Fixture 결과는 실제 서버 연동이 아니다. 앱 전체 빌드·기기·Keystore·실서버 테스트는 실행하지 않았다.
- 독립 Opus/Sol 리뷰 대기. 변경은 미커밋이며 UI·기타 데이터 코드·의존성·Gradle 설정은 수정하지 않았다.
