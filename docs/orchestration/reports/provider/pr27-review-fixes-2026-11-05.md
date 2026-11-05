# PR27 R1/R2 검수 지적 사항 수정 보고서 (2026-11-05)

## 1. 인계 및 작업 범위
- **인계 배경**: 이전 작업자(Codex, tab `16140bdf-fb2b-49af-9719-a734270d1c74`)가 reviewer의 non-author 독립 검수 보고서(SHA `2a881cc29fa26bbf4ee427b8424d5182e7e23d4a803cca39e06a84cf7130ce6c`) 확인 후 수정 준비 중 사용량 한도에 도달했습니다. 사용자의 명시적 지시("orcaTabId: 16140bdf-fb2b-49af-9719-a734270d1c74 거의 다된거같은데 이어받아서마무리해")에 따라 현 세션(Gemini 3.8 Flash High)에서 인계받아 작업을 완결했습니다.
- **기준 커밋**: `b0da8d420d4997b1676ffe973f196076df2a9f8e` (provider 브랜치)
- **작업 경계 및 파일 리스**:
  - `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaceWrites.kt` (R1 수정)
  - `core-data/src/test/java/com/dasisiheung/android/core/data/RemoteProviderWritesTest.kt` (R1 회귀 테스트)
  - `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt` (R2 수정)
  - `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderSpaceWritesStateTest.kt` (R2 회귀 테스트)
  - `docs/orchestration/development-2026-11-05/swagger-mapping/provider-mapping.md` (후기 UI stale 문장 갱신)
  - `docs/orchestration/reports/provider/pr27-review-fixes-2026-11-05.md` (본 보고서)
  - 타 Android worktree(common, test), 외부 저장소(backend, web, infra, docs), 공통 설정/shared Auth/Options/app/user 파일 편집 금지 준수.

---

## 2. R1 수정 내역 (Mutation HTTP 1회 전송 보장)
- **지적 내용 (P1)**: `providerWriteHttp`가 `retryOnConnectionFailure(false)`만 적용되어 있어, OkHttp 내부에서 307/308 리다이렉트나 `503 Retry-After: 0` 수신 시 동일 요청을 자동으로 재전송하여 멱등성이 보장되지 않는 공간 등록/신청 승인 등이 중복 전송될 위험이 존재.
- **적용 수정**:
  - `RemoteProviderSpaceWrites.kt`의 `providerWriteHttp`에 `followRedirects(false)`, `followSslRedirects(false)`, `authenticator(Authenticator.NONE)` 명시.
  - 네트워크 인터셉터(`addNetworkInterceptor`)를 추가하여 응답 코드가 503인 경우 `Retry-After` 헤더를 제거함으로써 OkHttp `RetryAndFollowUpInterceptor`의 503 자동 재시도를 차단.
  - `providerUploadHttp`도 `providerWriteHttp`로부터 파생되어 동일한 단일 전송 보장을 상속.
- **회귀 검증 테스트** (`RemoteProviderWritesTest.kt`):
  - `uploadClientAllowsALongCallButStaysFinite`: `followRedirects`, `followSslRedirects`, `retryOnConnectionFailure`가 false임을 단언.
  - `productionProviderRemoteDoesNotFollow307RedirectOnRegistration`: MockWebServer에 307 Location 응답 후 201 공간 등록 응답을 큐잉했을 때, 리다이렉트를 따르지 않고 정확히 1회 전송 후 307 실패를 반환함을 검증.
  - `productionProviderRemoteDoesNotFollow308RedirectOnApplicationDecision`: MockWebServer에 308 Location 응답 후 200 승인 응답을 큐잉했을 때, 정확히 1회 전송 후 308 실패를 반환함을 검증.
  - `productionProviderRemoteDoesNotRetryOn503WithRetryAfterZero`: MockWebServer에 `503 Retry-After: 0` 응답 후 201 응답을 큐잉했을 때, 자동 재시도 없이 1회 전송 후 503 실패를 반환함을 검증.

---

## 3. R2 수정 내역 (파일 작업 및 read-back 접근 거부 시 보호 상태 격리)
- **지적 내용 (P2)**: 사진/증빙 삭제 및 사진 순서 변경 시 `ProviderAccessException`(401/403)이 발생하면 toast만 띄우고 `refreshDetail`을 건너뛰거나, `refreshDetail` 내에서 예외가 swallow되어 `editing`, `detail`, 서버 초안, 비공개 파일 행이 화면에 그대로 잔존하는 결함.
- **적용 수정**:
  - `ProviderViewModel.kt`의 `changeFiles`에서 `catch (e: ProviderAccessException)`을 분리하여 `denied(e.message)` 호출.
  - `refreshDetail`에서 `catch (e: ProviderAccessException)` 분리하여 `denied(e.message)` 호출 및 즉시 반환.
  - `confirmDeleteFile`의 `ServerFileKind.Proof` 경로에서 `repo.proofs(id)` 재조회 시 `ProviderAccessException`을 일반 Exception으로 격하시켜 삼키지 않고 재던져서 `changeFiles`의 `denied` 경로로 전달.
  - `submitDraft`에서도 `ProviderAccessException` 발생 시 `denied(e.message)` 호출.
  - `closeEditing()` 및 `denied()` 시 `detailTicket++`, `detailJob?.cancel()`, `filesJob?.cancel()`을 수행하여 비동기 지연 응답에 의해 `detail` 또는 편집 상태가 부활(resurrection)하는 현상 원천 차단.
  - 사용자가 편집 진입 전에 작성 중이던 새 공간 초안(`parkedDraft`)은 정상 보존.
- **회귀 검증 테스트** (`ProviderSpaceWritesStateTest.kt`):
  - `deletePhotoAccessDenialClearsProtectedEditAndShowsRootError`: 사진 삭제 시 `ProviderAccessException` 발생 시 홈/루트 화면 이동, `detail == null`, `editing == false`, 서버 draft 제거, parked draft 복원, `submitting == false`, `fileDeletion == null` 단언.
  - `deleteProofAccessDenialClearsProtectedEditAndShowsRootError`: 증빙 삭제 시 `ProviderAccessException` 발생 시 동일 fail-closed 상태 정리 단언.
  - `reorderPhotosAccessDenialClearsProtectedEditAndShowsRootError`: 사진 순서 변경 시 `ProviderAccessException` 발생 시 동일 fail-closed 상태 정리 단언.
  - `deleteProofSuccessFollowedByForbiddenProofsReadClearsProtectedEdit`: 증빙 삭제 요청 성공 후 proofs 재조회에서 `ProviderAccessException` 발생 시 fail-closed 상태 정리 단언.
  - `lostReorderOutcomeFollowedByForbiddenDetailReadBackClearsProtectedEdit`: 순서 변경 결과 불명 후 detail 재조회에서 `ProviderAccessException` 발생 시 fail-closed 상태 정리 단언.
  - `delayedDetailReadCannotResurrectEditAfterAccessDenialOrClose`: 상세 조회가 지연되는 도중 뒤로가기 등으로 편집을 닫았을 때 지연 응답이 완료되어도 편집 상태가 부활하지 않음을 단언.
  - `delayedFileActionCannotResurrectEditAfterConcurrentAccessDenial`: 파일 삭제가 지연되는 도중 동시 접근 거부(`denied`)가 발생했을 때 지연 완료된 파일 작업이 편집 상태나 상세를 복원하지 않음을 단언.

---

## 4. 문서 stale 문장 갱신
- `docs/orchestration/development-2026-11-05/swagger-mapping/provider-mapping.md`:
  - 26행, 152행, 174행의 후기 답글 UI 부재 문장을 b0da8d4에서 추가된 `ProviderReviewsUi.kt` 및 `ProviderScreen.Reply` 연결 상태로 정정.

---

## 5. 검증 결과
- **검증 명령**:
  ```bash
  ./gradlew --offline --no-daemon --project-cache-dir "$PWD/.cache/project-gradle" test lint assembleDebug assembleRelease --continue
  ```
- **결과**: `BUILD SUCCESSFUL in 34s`, 570 actionable tasks (137 executed, 433 up-to-date), **0 failures, 0 errors**.
- **단위 테스트 집계**:
  - `app`: 34 passed
  - `core-data`: 154 passed, 1 skipped (local backend opt-in fixture)
  - `core-ui`: 2 passed
  - `feature-auth`: 36 passed
  - `feature-common`: 50 passed
  - `feature-provider`: 205 passed
  - **전체**: 481 cases (480 pass, 1 skip, 0 fail, 0 error)
- **린트 검사**:
  - `feature-provider`: 0 errors, 8 warnings
  - `app`: 0 errors, 14 warnings
- **아티팩트**:
  - `assembleDebug` 및 `assembleRelease` 정상 완료

---

## 6. 변경 파일 SHA256 체크섬
| 파일 경로 | SHA256 |
|---|---|
| `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaceWrites.kt` | `eda6c97c5d92ad4193914b2ffe7673009b07fce9debe96e8a74c506371dcd8f2` |
| `core-data/src/test/java/com/dasisiheung/android/core/data/RemoteProviderWritesTest.kt` | `5833681574f0cf3b429e75c1237704e40265b0d7f8c3af624d5c88f3d52c095c` |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt` | `dfd1563e97c7f304c595af907bdad2c1335ec3cc37ab1a386761cbe5e7ea71a2` |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderSpaceWritesStateTest.kt` | `9d8550862f094433e12188d2e73e76a33212b349a39ce427c973ab60bd8b6c8e` |
| `docs/orchestration/development-2026-11-05/swagger-mapping/provider-mapping.md` | `23b0dcc3d3eca890fe2f8e794572f68b9ef7cab0c7efaab2a7e0815f420e0da9` |
| `docs/orchestration/reports/provider/pr27-review-fixes-2026-11-05.md` | 본 보고서 |
