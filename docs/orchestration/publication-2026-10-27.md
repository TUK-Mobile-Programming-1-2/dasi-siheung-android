# common 브랜치 게시 기록 (2026-10-27)

- 대상: `dldnwls07/common` → `origin refs/heads/common`
- 기준 원격: `21dc325db470aba6d9da308050c87550e093f3e8` (게시 전 origin/common = 로컬 HEAD, 분기 없음)
- 동기화 원본: test 루트의 커밋 `3edac46f9ab968b934b883b0e5cffaff0854b632`에서 `git archive`로 추출(커밋된 내용만, test 작업 트리의 미커밋 비밀번호 찾기 파일은 제외)

## 범위

- `.gitignore`: test의 정리된 기준본을 그대로 복사
- 루트 Gradle·wrapper·카탈로그: `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `gradle/`, `gradlew`, `gradlew.bat`
- `core-ui/`, `core-data/`, `feature-auth/` (로그인·가입·검증 테스트 포함)
- `app/`: 인증 진입(MainActivity), debug 서버 확인(ping)·지도 확인 화면

이전 common 작업 트리 고유 코드(FakeAuthRepository, 가입 안내 임시 화면 등)는 test에서 리뷰된 구현으로 대체되어 test 버전을 채택했다.

## 제외

- `ProviderPreviewActivity.kt`와 debug 매니페스트의 해당 activity
- `settings.gradle.kts`의 `:feature-provider` include, `app/build.gradle.kts`의 `debugImplementation(project(":feature-provider"))`
- 에이전트 지침·스킬 설치(`AGENTS.md`, `CLAUDE.md`, `ANTIGRAVITY.md`, `.claude/`, `.agents/`), `docs/orchestration/`의 다른 파일, `.cache/`, 빌드 산출물
- `.env.example`, `tools/graphify/`, `README.md` 등 배정 범위 밖 루트 파일

## 검사

Android Studio JBR, 설치된 Gradle 9.8.0 실행 파일, 작업 트리 로컬 `GRADLE_USER_HOME=.cache/gradle`, `ANDROID_USER_HOME=.cache/android`, `TMPDIR=.cache/tmp`. `DASI_LIVE_BACKEND` 미설정.

`gradle testDebugUnitTest assembleDebug lintDebug` → BUILD SUCCESSFUL

| 모듈 | 결과 |
| --- | --- |
| core-data | AuthValidationTest 3/3, SystemRepositoryTest 3/4 (1건은 실서버 게이트로 skip) |
| feature-auth | AuthViewModelsTest 14/14, PhoneHyphensTest 2/2, SignupViewModelTest 10/10 |
| lint | app 0 errors / 10 warnings, core-ui·core-data·feature-auth 이상 없음 |

## 한계

- 로컬 Gradle 캐시에 새 의존성(serialization 플러그인 등)이 없어 `--offline` 실행은 실패했다. 의존성은 작업 트리 로컬 캐시로만 내려받았다.
- 실서버 ping은 실행하지 않았다(mock·단위 테스트 결과이며 실연동 증거가 아님).
- `.env.example`이 없으므로 카카오 지도 키는 비어 있으며 지도는 초기화되지 않는다.
- feature-provider 없이 빌드되며, provider 미리보기는 provider 브랜치 몫이다.

---

# Provider branch publication — 2026-10-27

- Branch: `dldnwls07/provider` → `origin refs/heads/provider` (normal fast-forward push)
- Base: `f4f53d8` (equal to remote `provider` before push)
- Source revision: `feature-provider/` and `.gitignore` byte-synchronised from test commit `3edac46f9ab968b934b883b0e5cffaff0854b632` (`git archive`, verified with `diff -r`; only ignored `.claude-flow`/`.swarm` caches differ).

## Scope
- `feature-provider/` module only: provider screens/ViewModel/data (mock repository), vector assets, unit tests.
- `.gitignore` from test (secrets, build output, runtime caches ignored).
- `docs/orchestration/provider/development-report-2026-10-26.md` and this file.
- Not included: app/core/settings scaffold, agent instructions/skills, machine receipts, root uncommitted auth work.
- Removed stale untracked `res/drawable-night` and `design-assets/dark` (superseded in test by token tinting); moved out of the tree, not committed.

## Checks
- Staged secret pattern scan and >1 MB file check: none found.
- `git diff --cached --check`: clean.
- Build/tests: NOT run here. This branch is module-only and has no root Gradle scaffold, so it cannot build standalone. Any build/test pass is inherited from test commit `3edac46` verification, not a new local pass.

## Limitations
- Provider data is mock only; the sole confirmed backend API is `GET /api/v1/system/ping`. No provider API paths are implemented.
- Compiles only when combined with common/core modules (e.g. `core.ui.DsTextField`).
