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

## 이메일 인증 MVP 작업 임대

소유자: 기존 common Codex 단독 작성자. 사용자 auth-mvp-email-login-spec.md 배정에 따라 Auth.kt/AuthValidationTest.kt, feature-auth/src/**, MainActivity.kt 및 이 보고서만 수정한다. 검증 기준은 이메일 로그인, Terms→Account→Done 가입, 백엔드 입력 규칙, 비밀번호 미저장, 중복 제출·취소·오류 회복, OTP/복구 미라우팅 및 Fake 바인딩 유지다. 세션/API 계약·Gradle·다른 worktree는 변경하지 않는다. 기존 미추적 파일은 보존하며 최종 검증 후 Opus 리뷰를 기다린다.

## 이메일 로그인 MVP 및 선택지 후속 검증 결과

- 이메일 로그인 화면을 단일 기본 로그인 경로로 연결했다. 휴대폰 로그인 탭과 로그아웃 상태 비밀번호 복구 진입점을 내비게이션에서 제외했다. 보류 OTP·복구 소스는 삭제하지 않고 지정된 Deferred 주석을 추가했다.
- 가입은 약관→계정 정보→정보 확인 미리보기 3단계이며 계정 단계에서 이메일·비밀번호/확인·이름·전화번호를 받는다. Fake의 Unavailable은 실제 계정 생성이나 인증 성공으로 표시하지 않고, Done은 실제 가입이 되지 않았다는 안내와 함께 로그인 화면으로 돌아간다.
- AuthRepository는 login(email,password), signup(role,email,password,name,phone)으로 변경했다. FakeAuthRepository 바인딩을 유지하며 실제 서버 호출·세션 연결은 하지 않았다. 로그인은 소스 LoginRequest의 nonblank만 확인하고 비밀번호를 자르거나 변경하지 않는다. 가입은 이메일/길이·이름/길이·전화 정규식·영문/숫자 8~64자 규칙을 적용하며 이전 ID 길이·특수문자·ID 불일치 조건을 제거했다. 로컬 역할→서버 역할은 명시적 API 경계 변환이며 권한 부여가 아니다.
- 이메일의 quoted local/국제화 도메인 등은 Hibernate의 공식 AbstractEmailValidator/DomainNameUtil을 참고해 syntax 확인을 작성했다. 참고: https://github.com/hibernate/hibernate-validator/blob/9.0.1.Final/engine/src/main/java/org/hibernate/validator/internal/constraintvalidators/AbstractEmailValidator.java 및 같은 버전 internal/util/DomainNameUtil.java. 백엔드 실행 검증은 하지 않았다.
- 로그인·가입의 중복 제출, 제출 중 수정 차단, 오류/취소 후 재시도, 비밀번호 미저장, 기존 OTP 저장 상태의 이전과 10/11자리 전화번호 표시를 검증했다. AuthViewModelsTest의 도달 불가 phone OTP 검사와 SignupViewModelTest의 OTP 단계/부트/카운트다운 검사를 새 이메일 MVP 검사로 교체했다. 도달 불가 PasswordRecoveryViewModelTest의 8개 검사는 제거했고 복구 소스는 보존했다.
- 추가 공간 선택지 작업은 `space-options-common.md`를 따른다. 기존 OptionsReader가 충분하므로 런타임 구현은 변경하지 않고 OptionsTest만 확장했다. Session.kt/SessionTest.kt, ApiContract.kt/ApiContractTest.kt, Options.kt, RemoteAccounts.kt, Gradle 및 다른 모듈 소스(core-ui/provider)는 변경하지 않았다.

실행 명령 (common worktree, 최종 실행 로그 `.cache/auth-options-verification.log`):

```sh
GRADLE_USER_HOME="$PWD/.cache/gradle" ANDROID_USER_HOME="$PWD/.cache/android" TMPDIR="$PWD/.cache/tmp" XDG_CACHE_HOME="$PWD/.cache/xdg" JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline --no-daemon --project-cache-dir "$PWD/.cache/project-gradle" -I "$PWD/.cache/common-init.gradle" :core-data:testDebugUnitTest :feature-auth:testDebugUnitTest :app:assembleDebug
```

결과: BUILD SUCCESSFUL. core-data는 총29개 중28개 통과·0개 실패·기존 liveLocalBackend 1개 skip; feature-auth는16개 전부 통과. OptionsTest는 5개 전부 통과. :app:assembleDebug 성공, APK는 `.cache/build/app/outputs/apk/debug/app-debug.apk`. 최종 실행에서 Gradle deprecation 경고가 있었다. 최초 앱 조립에서는 일부 native library 심볼을 strip하지 못해 원본으로 패키징한다는 경고가 있었다. 기능 컴파일 오류나 실패 테스트는 없었다. `git diff --check` 성공.

실제 서버 연결, provider host 연결·저장/제출, lint, 에뮬레이터/기기·스크린샷·Keystore 검사는 실행하지 않았다. 테스트는 로컬 fixture이며 실제 인증 성공 근거가 아니다. 커밋·푸시·PR·병합은 하지 않았으며 기존 미추적 자료를 보존했다. Opus 리뷰를 기다린다.

### 이메일 MVP 변경 파일 SHA-256 (보고서 자체의 자기참조 해시 제외)

- `app/src/main/java/com/dasisiheung/android/MainActivity.kt`: `3f00c11ce2a8a61d1d6823710340d83b69dbf145cee8b6ad57648f9f61e00c67`
- `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt`: `5785896c123e3411897ee190d277ddd6f12a0646f66356a3b86c50bcb56ac8a2`
- `core-data/src/test/java/com/dasisiheung/android/core/data/AuthValidationTest.kt`: `f56389d64a611e37c27b2f69f4ca62dd636a8d2a92540114d687d494b7088d09`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthScreens.kt`: `daff89e7b5f721f84814e73bbcff98a2dca9472094ffa90aba73addb93fc6fae`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt`: `6d2383271f13d028d01780fda53d4c7e6ec96898b36fb3a25ef2b0231c93731b`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/OtpBootSession.kt`: `8f45ab281994eb6af28b59ec26f790cbce2c48cc8d6ea5d7e5ba3329bcbd3ac3`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/OtpCountdown.kt`: `1876102c1e2a4da312226e840e876fe9fd38e6801518bc62f56410c02bccc75a`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecovery.kt`: `cf3fdbbe043e12351f0069179dc6c4b56872f3c82a426a3b2325e2af7c4d839e`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModel.kt`: `56720ec3973d1cc4de1c4cc3088a5dbcb62a475f82620d06c4f0d669c3ed88df`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt`: `5a696e3650bdfc5996bdcc3a9e961a46053c09c16c138027ff8a54511f7c5dbb`
- `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/AuthViewModelsTest.kt`: `f695b28d8de94917be130e2f896e957cd0124b3e748db607b52e3ae14a7c1c6c`
- `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModelTest.kt`: 삭제 (보류된 경로 전용 테스트)
- `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/PhoneHyphensTest.kt`: `f040b7db1ca83e7bff429824a27271a9798c88c4957d0aeb1f98094591dccd27`
- `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/SignupViewModelTest.kt`: `8edc27e2877861138986827fedab7ccced7b54a19ca475a5f3100d3307d794d0`

## Lease — common Claude (2026-10-28 10:26 KST)
- Owner: common Claude (polish + review task). Sole writer of: core-data Auth.kt, AuthValidationTest.kt, feature-auth/src/**, app MainActivity.kt, and this section. common Codex read-only on these.

## Common Claude — P3 polish + independent review (2026-10-28)

### P3 fixes
1. `Auth.kt:85` `AuthValidation.isEmail`: replaced the ~45-line Hibernate-style parser with `length ≤ 254` plus one regex `^[^\s@]+@[^\s@.]+(\.[^\s@.]+)*$`. The KDoc now says exactly that, and that the check is deliberately looser than the server.
   - It accepts `a.b+c@sub.example.co.kr`, IDN addresses and `x@localhost`.
   - It rejects blank input, whitespace, a second `@`, an empty local part and empty, leading or trailing domain labels.
   - Known difference: quoted local parts that contain spaces (`"John Smith"@…`) are now rejected on the client. No real user types these. The IPv4/IPv6 literal cases were removed from the test; the regex accepts them anyway.
2. Email input is trimmed on change in `EmailLoginViewModel.onEmail` (`AuthViewModels.kt:225`) and `SignupViewModel.onEmail` (`Signup.kt:145`). Passwords are not trimmed.
3. The signup email error now waits until the field loses focus once (`Signup.kt:325-329`, `onFocusChanged` + `rememberSaveable`).
   - "Tries to submit" cannot happen while the email is invalid, because the CTA is disabled when `!canSubmit`. Leaving the field is therefore the only trigger.
   - A restored non-empty email is re-checked on the first focus event.
4. The deferred OTP and recovery ViewModels were left unchanged.

### Review findings (diff `git diff HEAD`, against spec + SignupRequest/LoginRequest/ValidationPatterns)
| Sev | Location | Finding | Action |
|---|---|---|---|
| P3 | `AuthViewModels.kt:223`, `Signup.kt:145` | Untrimmed email: a keyboard-added trailing space failed signup validation and was sent raw on login | Fixed (P3-2) |
| P3 | `Signup.kt:321` (before) | The email error flashed from the first character | Fixed (P3-3) |
| P3 | `Auth.kt` `isEmail` | The KDoc claimed parity with Hibernate, but the code was more permissive | Fixed (P3-1) |
| P4 | `Signup.kt:84`, `AuthViewModels.kt:202` | `SignupState` and `EmailLoginState` are data classes holding passwords, so `toString()` would include them. Nothing logs them today (no `Log`/`println` in feature-auth or core-data main) | Not changed: it only becomes a leak if someone adds logging. Override `toString` if state logging is ever added |
| P4 | `Signup.kt` AccountStep phone | Digits are not capped at 11. A 12th digit shows the format error, and nothing invalid can be submitted | Not changed (UX preference) |
| — | Double submit | Login and signup guard synchronously on `submitting` before launching. Fields and back are frozen while submitting. Tests cover it | OK |
| — | Cancellation | Both catch `CancellationException`, reset `submitting` and rethrow. Tests cover it | OK |
| — | SavedStateHandle | Only email, name, phone, step and terms are saved. Passwords never are (asserted in tests). `Done` restores as `Account` with empty passwords, so a restore never shows success | OK |
| — | Backend rules | password regex, phone regex + hyphen strip, name non-blank ≤30, email ≤254, login non-blank only, CREATOR→USER at the boundary only: all match the DTOs | OK |
| — | A11y | Back icon has `contentDescription`; title has `heading()`; terms rows use `toggleable(Role.Checkbox)`; 보기 has `onClickLabel`; touch targets ≥48dp | OK, no change |

No correctness or state defects beyond the P3 items were found.

### Verify (exact command from the assignment; log `.cache/auth-polish-verification.log`)
- BUILD SUCCESSFUL, exit 0. Fresh JUnit XML timestamps 2026-10-28T01:31Z.
- core-data: 29 tests, 28 passed, 0 failed, 1 skipped (the existing opt-in `liveLocalBackend`). Of these, AuthValidationTest is 5/5.
- feature-auth: 16 tests, 16 passed (AuthViewModelsTest 7, SignupViewModelTest 7, PhoneHyphensTest 2).
- `:app:assembleDebug` succeeded and produced `.cache/build/app/outputs/apk/debug/app-debug.apk`. `git diff --check` is clean.
- No device, emulator, screenshot, lint or server check was run. Gradle and all caches stayed inside `.cache`.

### Changed files (sha256)
- `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt`: `f681be3b53bd901e7527e4345cd7cdc20f4bbb15de0af770fbfa69939fbd9c56`
- `core-data/src/test/java/com/dasisiheung/android/core/data/AuthValidationTest.kt`: `2d31ddb9a526ef40e75f337a91186152f0b045deaaec3f8de0a8c5531a3234ef`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt`: `2b33c3a0430b24b51382999ced6e46dc8901f68dfbc189ecc38d53325e6efd36`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt`: `29f8ddca011bb5602e9caedc3fe142d2770360af69cc63e5b32977e5164c318a`
- `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/AuthViewModelsTest.kt`: `b7fa8947fa107b714f744afb073d2b32802f9e5e4a73829fba7854d3d2d96d64` (login test now feeds a padded email and asserts it is trimmed while the password stays verbatim)
- `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/SignupViewModelTest.kt`: `c35ac876ce84150ab182c83543abc09ad927f6481d54f15ff0aa1d1647643fed` (the fixture feeds a padded email; the existing submitted-payload assertion now proves the trim)
- Unchanged by this pass: `MainActivity.kt`, `AuthScreens.kt` and the OTP/recovery files.

Nothing committed. Stopped for Opus review.
