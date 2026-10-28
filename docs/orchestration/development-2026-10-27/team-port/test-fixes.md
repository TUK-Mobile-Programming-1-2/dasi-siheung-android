# test 기준 리뷰 지적 수정

- 사용자 직접 지시: test 브랜치 기준으로 코드를 수정한다. 기존 검토 Dispatch는 완료됐으며 이 작업은 별도 사용자 작업이다.
- 작성자/소유자: 현재 Codex 세션. 시작 기준 test `56e482b`, 추적 소스 변경 없음. 기존 미추적 보고서 두 개는 보존한다.
- 편집 범위: feature-auth의 OtpBootSession.kt(신규), AuthViewModels.kt, Signup.kt 및 AuthViewModelsTest.kt, SignupViewModelTest.kt, PasswordRecoveryViewModelTest.kt, 이 기록.
- 구현: 부팅 식별값이 같은 OTP만 복원하고 식별 불가/누락/변경 시 폐기한다. 요청별 demoCode와 반드시 다른 오답을 테스트에서 사용한다.
- 완료 기준: 동일 부팅 복원 유지, 재부팅 시간대 중첩/식별 불가 회귀 검사, 인증 단위 검사 및 lint·debug/release 빌드.
- 경계: 현재 test worktree 안에서만 편집·검사. common/provider 및 다른 저장소는 읽기 전용이다. provider 연결과 기존 test 설정을 기준으로 유지한다. 브랜치 병합·commit·push는 이 작업에서 수행하지 않는다.
- 검증 결과: 아래 명령이 exit 0, `BUILD SUCCESSFUL in 36s`로 완료됐다. 신규 DI 연결을 포함한 debug/release 컴파일·조립, 인증 회귀 검사, lint를 통과했다.

```sh
env -u DASI_LIVE_BACKEND \
  JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' \
  GRADLE_USER_HOME="$PWD/.cache/gradle" ANDROID_USER_HOME="$PWD/.cache/android" TMPDIR="$PWD/.cache/tmp" \
  ./gradlew --offline --no-daemon -Pandroid.builder.sdkDownload=false test lint assembleDebug assembleRelease
```

- 로그: `.cache/test-port-fixes-build.log`. debug 테스트 XML 집계는 core-data 7건(1 skipped), feature-auth 53건, feature-provider 19건이며 실패/오류 0이다. 인증 테스트는 이번 변경으로 실행됐고 기존 다른 모듈의 UP-TO-DATE 결과는 재실행으로 계산하지 않는다.
- 새 회귀 검사 4건: 로그인/가입 각각 uptime이 겹치는 재부팅, 저장/현재 부팅 식별값 누락. 기존 같은 부팅 복원 검사도 통과했다. 이전 버전의 부팅 식별값 없는 challenge는 재인증이 필요하며 전화번호와 가입 진행 입력은 유지한다.
- `git diff --check` 통과. app·settings·provider 연결 파일은 변경하지 않았다. common/provider/test의 HEAD도 작업 시작과 같다.
- 미실행: 실제 기기 재부팅·프로세스 복원·서버 인증. 새 수정 작성자는 Codex이므로 기존 독립 리뷰를 이번 수정의 독립 승인으로 간주하지 않는다. 팀 브랜치 전체 병합 충돌은 별도이며, 향후 제안 시 test의 provider 연결/설정/문서를 보존하는 충돌 해결이 필요하다.
