# 팀 포트 독립 리뷰 — CHANGES_REQUESTED

검토자: Codex(비작성자), 2026-10-27. 소유/쓰기 범위는 이 보고서 한 파일이다. Gradle·에뮬레이터·타 worktree 빌드는 실행하지 않았다.

검토 기준: HANDOFF.md, common `29044a78cfa94e58a90db66a7201f17e363242e3`, provider `443da7cb0c3069c5619dfdbded11c0526fefb622`, test `56e482beb5516b5e23ccd93385350c11054c6c32`.

## 발견 사항

1. **P1 · 병합 차단 — common 전체 브랜치 제안은 provider 연결 보존을 전제로 충돌 해결이 필요하다.** `app/build.gradle.kts:36`(test), `settings.gradle.kts:17`, `app/src/debug/AndroidManifest.xml:6`(test). common의 설정에는 provider 모듈 include·debug 의존성·미리보기 Activity 등록이 없다. 실제 merge-tree도 이 세 파일에서 충돌한다. common 쪽으로 일괄 해결하면 test에 남아 있는 ProviderPreviewActivity의 의존성이 없어져 debug 빌드가 깨지거나 미리보기 진입점이 사라진다. test의 provider 연결을 보존하고 충돌을 검토해야 하며, 생성된 충돌 트리를 그대로 제안하면 안 된다. 이 문제는 포트 커밋의 새 삭제가 아니라 기존 브랜치 차이에서 발생한다.
2. **P2 · 재부팅 가드 불완전 — 만료된 challenge가 유효 상태로 복원될 수 있다.** `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt:133`, `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:90`(common). `remainingSec <= 180`만으로 이전 부팅의 deadline을 구분할 수 없다. 예를 들어 deadline=200,000ms, 이전 uptime=300,000ms에서 이미 만료된 상태가 저장되고, 재부팅 후 uptime=100,000ms에 복원되면 100초가 남았다고 받아들인다. 같은 부팅임을 확인할 근거를 함께 저장하거나 확인 불가 시 challenge를 폐기하고 이 겹치는 시간대의 회귀 검사를 추가해야 한다. 수식 재현으로 확인했으며 Android 재부팅 실험은 하지 않았다. test에도 동일하게 존재하는 결함이고 실제 서버 인증 우회를 확인한 것은 아니다.
3. **P3 · 비차단 테스트 불안정 — 무작위 정답을 고정 오답으로 취급한다.** `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModelTest.kt:33`, 같은 파일 `:48`(common). 요청별 모의 코드가 우연히 `111111`이면 오답/시도 제한 테스트가 Password 단계로 넘어가 실패한다(각 challenge당 확률 1/1,000,000). 현재 demoCode와 반드시 다른 6자리 값을 사용하면 된다. test에도 동일하게 존재한다.

## 지정 수정 확인

- Signup `verify()`는 화면의 마지막 tick과 별개로 deadline을 확인한다. Account 뒤로 가기는 password/confirm·인증 상태를 제거하며 민감 입력을 SavedStateHandle에 저장하지 않는다. 재부팅 가드 한계는 위 P2와 같다.
- PasswordRecovery는 verify/save에서 deadline을 재확인하고 만료 시 인증·비밀번호를 초기화한다. demoCode는 요청마다 생성되며 UI에서 모의 처리임을 표시한다.
- MainActivity의 recovery/signup 종료는 route를 지정해 pop하며, signup 완료는 graph를 비우고 PHONE을 루트로 만든다. ID 입력은 로그인·가입 모두 12자로 제한한다.
- ProviderRoute는 collectAsStateWithLifecycle와 createSavedStateHandle을 사용한다. ProviderViewModel은 draft/등록 step을 복원하며 SpaceDraft는 Serializable이고 현재 UI가 만드는 필드 값도 직렬화 가능한 문자열·enum·기본형·map이다. 실제 Bundle 왕복/프로세스 복원은 이번에 실행하지 않았다.
- `git diff --exit-code test 29044a7 -- core-data feature-auth app/src/main/.../MainActivity.kt` 및 provider 모듈 전체 비교는 차이 없음이다. 포트 커밋은 각각 지정된 13파일/5파일만 변경하며 무관한 파일 변경은 없다. 전체 브랜치 제안에는 아래 기존 문서 변경도 따라온다.

## test 병합 시뮬레이션

요청된 `git merge-tree --write-tree test <branch>` 두 명령 모두 **exit 1(충돌)**. checkout/index/branch 변경이나 실제 merge는 하지 않았다. 아래 트리는 충돌 마커를 포함한 진단용 결과다.

| 대상 | 결과 tree | 충돌 파일 |
| --- | --- | --- |
| common | `1cfac2717dab054d2d5f5eabba2e4b50ac790505` | `.gitignore`, `README.md`, `app/build.gradle.kts`, `app/src/debug/AndroidManifest.xml`, `settings.gradle.kts` |
| provider | `abc6ce54d9501472574888313860e2d378817d61` | `.gitignore` |

`git diff --stat test 1cfac2717dab054d2d5f5eabba2e4b50ac790505`:

```text
 .gitignore                                   |  3 +++
 README.md                                    |  4 +++
 app/build.gradle.kts                         |  3 +++
 app/src/debug/AndroidManifest.xml            |  3 +++
 docs/orchestration/publication-2026-10-27.md | 40 ++++++++++++++++++++++++++++
 settings.gradle.kts                          |  5 ++++
 6 files changed, 58 insertions(+)
```

`git diff --stat test abc6ce54d9501472574888313860e2d378817d61`:

```text
 .gitignore                                         |  3 +
 .../provider/development-report-2026-10-26.md      | 74 ++++++++++++++++++++++
 docs/orchestration/publication-2026-10-27.md       | 21 ++++++
 3 files changed, 98 insertions(+)
```

추가분은 충돌 마커와 기존 브랜치 문서이며 앱 기능 코드에는 차이가 없다. `.gitignore`는 test의 생성물 제외 규칙을, README는 integration 운영 설명을 보존해야 한다. provider 제안도 `.gitignore` 충돌 및 기존 보고서 유입을 검토해야 하므로 현재 상태를 무충돌/무변경 제안으로 승인할 수 없다.

## 검사와 잔여 작업

두 커밋의 `git diff --check` 통과, 지정 소스 및 회귀 테스트 정적 검토, test 소스 동일성 비교, merge-tree와 결과 diff 확인을 수행했다. 기존 `session-cleanup.md` 미추적 파일은 건드리지 않았다. 빌드·단위 테스트·lint·기기 검사는 지시대로 미실행이며 HANDOFF의 기존 성공 기록을 이번 실행으로 간주하지 않았다. 충돌 해결안과 P2 처리를 받은 뒤 재검토가 필요하고, 병합·커밋·push는 수행하지 않았다.
