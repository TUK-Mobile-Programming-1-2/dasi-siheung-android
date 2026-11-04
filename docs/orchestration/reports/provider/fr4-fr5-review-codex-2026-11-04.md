# provider FR-4·FR-5 독립 코드 리뷰 — 2026-11-04

실제 관측 모델/effort: **gpt-6.1-sol / high**. 현재 세션 rollout의 `turn_context`에서 model과 effort를 읽어 확인했다(세션 `01a1a407-2dac-74e2-b4de-5ddf88527358`). 설정 희망값이나 작성자의 모델과 구별한다.

작업 ID: `task_0d2c5255cf8a`. 보고서 단독 작성자/lease: Codex → 이 파일만. 목적은 미커밋 4파일의 FR-4·FR-5 수정과 테스트를 독립 검토하고 증거·판정을 남기는 것이다. 소스·테스트·기존 보고서·다른 worktree는 수정하지 않으며, 기기/원격 작업/다른 에이전트를 사용하지 않는다. 허용된 Gradle 검사는 이 worktree의 로컬 캐시만 사용한다.

기준 branch `provider`, HEAD `a192c3f52696b5ad26445739afed7c11b6aaf176`. `git diff -- feature-provider | shasum -a 256` 결과: `9371092d0e63736b7a9a477f77b24e481dbc61b325bc611b1d3971527ef717b0` — 요청값 일치.

## 판정

**ACCEPT_WITH_NOTES — 이번 4파일의 경계 수정·주석 정정에 한정한다.** 새 P1/P2 회귀나 도달 가능한 숫자 변환 예외는 확인하지 못했다. 주요 경계 수정과 FR-5 정정은 수용한다. **FR-4 전체는 부분 해결이며 열린 상태**다. 이 판정을 SpaceRequest 완성·원격 등록/업로드 연결·배포 확인으로 사용하면 안 된다.

작성자 기록 `backend-alignment-2026-11-03.md:71`의 4차 절과 common의 `codex-full-recheck.md:91` 이하 FR-4·FR-5를 읽었다. 후자의 핵심은 원격 연결 전에 계약 차이를 메우라는 것이므로, KDoc은 누락의 정확한 공개로는 충분하지만 구현 완료/지적 전체 종료로는 충분하지 않다. 현재 Fake를 유지하는 제한된 수정의 수용을 막을 새 장애로 계산하지 않았다.

## 검토 범위와 근거

이하 `FP`는 `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/`, `FPT`는 `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/`다. 코드 위치는 현재 미커밋 소스 기준이다. 모든 입력별 분석은 **정적 경로 추적**이며, 이번에 실행한 자동 검사의 입력과 구별한다.

읽기 전용 backend 기준은 common의 `.cache/backend-pr-analysis-2026-11-03/source/`다. manifest의 ref는 `57ebad8ac3c32a526aad30ef27cd7625db0e3c23`이며, 다음 세 파일의 실제 SHA-256이 manifest와 일치했다.

| 파일 | SHA-256 |
| --- | --- |
| `dto/space/SpaceRequest.java` | `77787fe376901aeffc266989f6c8f98a521d180fd7828d98330cd72fd3cf07ab` |
| `service/UploadPolicy.java` | `98983cb30e9b2cb4013d3da8c627e78c3aff21c4f7bbb1d8e93314dbd72f2ca8` |
| `controller/ProviderSpaceController.java` | `50c0e91182a9d4f065b752a349a3614eafdd3e737a7449ef9bb727de43c2c135` |

Android README·developer-brief·shared-skills·프로젝트 skills 규칙, 정식 frontend 구현 지침과 참고 docs의 product-scope/pending-decisions/branching을 읽었다. 옛 문서의 앱/Wrapper 부재 설명은 현재 checkout과 다르므로 실제 존재하는 프로젝트를 검사했다. `code-review-excellence`와 review-techniques/review-patterns, 워커 전달에 `orchestration` 스킬을 적용했다. 새 워커/세션은 만들지 않았다.

## 지적 및 남은 항목

### R1 — P2 — 기존 FR-4의 원격 등록 계약 차이는 아직 남음 (새 회귀 아님)

- **위치:** `FP/ProviderData.kt:125`, `:142`, `:158`, `:165`, `:169`; `FP/ProviderScreens.kt:523`; `FP/ProviderViewModel.kt:524`.
- **재현 입력/경로:** 이름 `공간`, 주소 `시흥시`, 면적 `33.06`, 수용 인원 `10`, 비품 `의자`, 요금 `0`, 기간 `2026.11`, 접근 가능한 로컬 증빙을 넣고 용도를 선택하지 않는다. 현 검증에는 소개·좌표·활동·필수 용도 검사가 없어 최종 Fake 제출까지 갈 수 있다. 같은 초안을 backend SpaceRequest로 바로 제출할 수 없다. 이는 정적 재현이며 실제 POST를 호출하지 않았다.
- **판단:** 새 KDoc의 소개·좌표·최소 1개 활동·용도 필수 차이, 자유 텍스트 기간, capacity/Equip/negotiable 비전송, 좌표 기반 지역 판정 설명은 고정 소스와 맞다. 다만 계약 차이를 설명한 것이며 이를 해소한 DTO/매핑/검증은 아니다. 이미 공개한 미구현이므로 이번 좁은 diff의 새 차단 결함으로 올리지는 않지만 FR-4를 닫으면 안 된다.
- **날짜의 정확한 수준:** `availableDates`는 DTO에서 `@Size(max=366)`이며 `@NotNull`/`@NotEmpty`가 없다. 수정 시 null은 기존 캘린더 유지라고 명시된다. 주어진 세 소스만으로 등록 시 날짜가 무조건 필수라고 확정할 수 없다. 자유 문자열을 날짜 집합으로 곧바로 보내면 안 된다는 KDoc은 정확하다.
- **권고:** 원격 연결 작업의 완료 조건으로 description·좌표·필수 용도/활동·주소 등 DTO 제약과 날짜 의미, 실제 등록 payload/직렬화 및 400 검증을 배정한다. 화면 위치·문구 결정을 기다리는 동안에도 계약표와 매핑 불가 항목을 유지한다. 현재 Fake 성공을 서버 저장으로 승격하지 않는다.

### N1 — P3 — 면적 입력 문법은 서버 숫자값 제약보다 좁음

- **위치:** `FP/ProviderData.kt:120`, `:157`.
- **재현 입력:** 다른 기본 정보가 유효할 때 `area="0000001"` 또는 `area="5."`는 정규식에서 거절된다. 반면 `"000001"`, `"01.00"`, `"5.0"`는 통과한다. `0000001`을 BigDecimal로 해석한 값은 1이고, `5.`를 정규화한 값은 5이므로 서버의 6자리 정수부/2자리 소수부 값 제약에는 맞는다. 이는 서버가 해당 원문을 JSON 숫자로 그대로 받는다는 주장이 아니다.
- **영향:** 정상적인 `1`~`999999.99` 입력은 지원한다. 데이터 손상이나 예외는 없고, 서버 제약과 UI 표기 문법이 완전히 같다는 설명만 과도하다.
- **권고:** 현재 표기 문법을 명시하거나, 숫자값과 scale을 안전하게 검사한 뒤 앞자리 0·끝 점을 정규화할지 정한다. 정규화할 경우 편집 중 문자열은 보존하고 완료 시점 정책을 테스트한다.

### N2 — P3 — 화면 필터가 일부 잘못된 입력을 다른 유효 숫자로 바꿈

- **위치:** `FP/ProviderScreens.kt:520`, `:539`.
- **재현 입력:** 면적 칸에 `-5`를 붙여 넣으면 상태는 `5`, `33,06`이면 `3306`, `1a2`이면 `12`가 된다. 이후 기본 정보가 유효하면 통과한다. `area="-5"`를 stepError에 직접 넣으면 거절되는 것과 경로가 다르다. 요금 칸도 `-1`을 `1`로 바꾼다. 전각 숫자 `３３.０６`은 Char.isDigit 필터를 통과하지만 면적 정규식에서는 거절된다.
- **판단:** 잘못된 문자를 삭제하는 기존 숫자 필터의 동작이며, 음수 처리 등을 이번 변경에서 처음 만든 회귀라고 주장하지 않는다. 다만 새 소수 입력에서도 쉼표 등을 지우면 다른 면적이 되므로 입력 정책상 주의가 필요하다. 특정 IME가 쉼표를 실제로 내보내는지는 확인하지 않았다.
- **권고:** 원격 연결 전에 소수 구분자·붙여넣기 정책을 정하고, 허용하지 않는 표기는 오류로 보존/거절하거나 명시적으로 정규화한다. 특히 부호·소수 구분자를 조용히 지워 유효값으로 만드는 사례를 테스트한다.

### N3 — P3 — 새 테스트는 순수 검증의 주요 경계를 잡지만 UI/VM 소수 경로는 잡지 못함

- **위치:** `FPT/ProviderViewModelTest.kt:145`; `FPT/NumberUnitTransformationTest.kt:9`; `FP/ProviderViewModel.kt:365`, `:374`.
- **재현 입력/검출 공백:** `33.06` 또는 `999999.99`를 `editDraft`→`nextStep`→SavedState 복원에 전달하는 assertion이 없다. 따라서 화면의 소수점을 다시 제거하거나, VM에서 면적에 무조건 정수 파싱을 적용하는 회귀가 나도 새 테스트 자체는 통과할 수 있다. 단위 변환 테스트도 정수만 사용한다.
- **권고:** 후속 테스트는 소수 입력의 편집/진행/복원 보존과 `33.06㎡`의 모든 유효 offset 왕복을 검사한다. UI의 이름 자르기 60과 소수 필터/키보드는 화면 검사로 보완한다. 실행하지 않은 변이의 검출을 실제 측정값으로 보고하지 않는다.

## 항목별 확인

### stepError 경계와 변환 예외

다른 필드를 유효하게 둔 정적 결과다.

| 대상 | 입력 | 결과 |
| --- | --- | --- |
| 이름 | 빈 문자열/공백만 | 거절 |
| 이름 | 한글 60자 / 61자 | 통과 / 60자 오류 |
| 면적 | `1`, `1.00`, `33.06`, `40.5`, `999999.99` | 통과 |
| 면적 | 빈 문자열 또는 공백만 | 숫자 입력 오류 |
| 면적 | `0`, `0.99`, `1000000`, `33.061` | 범위/소수 자릿수 오류 |
| 면적 | `1.2.3`, `.`, `5.`, `-1`, ` 5`, `5 `, `1e2`, `３３.０６` | 정규식에서 거절 |
| 면적 | `000001`, `01.00` / `0000001` | 통과 / 정수 표기 7자리로 거절 |
| 요금 | `0`, `10000000` | 통과 |
| 요금 | `10000001`, `2147483647` | 상한 오류 |
| 요금 | 빈 문자열, 공백, `-1`, `1.2`, `2147483648`, `9999999999` | toIntOrNull 단계에서 거절 |
| 요금 | `0000`, `+0`, 전각 `１００` | Kotlin 정수 파서상 0/0/100으로 통과; 화면 필터와 원문 검증은 구별 필요 |

`area.toBigDecimal()`은 ASCII 숫자 1~6자리와 선택적 소수 1~2자리 정규식이 일치했을 때만 평가된다. `||` 단락 평가로 malformed/큰 문자열은 변환하지 않는다. 도달 가능한 문자열 길이도 최대 9여서 이 경로의 NumberFormatException 원인을 찾지 못했다. 요금은 같은 불변 문자열의 `toIntOrNull()` 성공 및 비음수 판정 이후에만 `toInt()`를 호출하므로, Int 오버플로/잘못된 원문으로 두 번째 변환이 던지는 경로도 찾지 못했다. 더 단순하게 한 번 파싱할 수는 있지만 필수 수정으로 보지 않는다.

### 화면·오프셋·이름

`ProviderScreens.kt:515`의 라벨·카운터·take()와 stepError가 동일한 60 상수를 쓴다. Kotlin String.length/take와 Java String의 Size는 UTF-16 단위라는 점도 일치한다. 한글 60/61은 새 테스트가 검사한다. 이모지 경계에서 take가 surrogate를 가르는 가능성은 기존 take 방식에도 있으며 이번에 기기 검증하지 않았다.

면적 Field는 `decimal=true`이고 Field의 분기가 KeyboardType.Decimal을 우선한다(`:640`, `:645`). 중복 점은 필터에서 남아도 stepError가 막고, `5.`처럼 편집 중 문자열은 VM이 보존하되 다음 단계에서 막는다.

`NumberUnitTransformation("㎡")`는 grouped=false다. `core-ui/.../Components.kt:194`에서 commas(i)=0이므로 소수점도 그대로 표시하고 originalToTransformed(i)=i다. transformedToOriginal은 단위 영역에서도 원문의 마지막 offset으로 매핑한다. `33.06`의 원문 offset 0..5는 그대로 왕복하고 표시문 `33.06㎡`의 마지막 offset 6은 5로 매핑된다. 빈 문자열은 Identity다. 소수점 때문에 범위를 벗어나는 매핑을 정적 분석에서 찾지 못했다. 실제 IME/선택/커서 조작은 미검증이다.

### inputLimitError / bounded와 복원

MAX_DIGITS는 10이다. 허용되는 새 면적 문자열의 최대 길이는 `999999.99`의 9, 최대 요금은 `10000000`의 8, 이름은 60이라 각 VM 상한(10/1000)과 충돌하지 않는다. `bounded()`는 길이 10 이하의 문자열을 그대로 돌려주므로 유효 소수의 편집·nextStep 사전 검사·복원은 정수 파싱을 거치지 않는다.

작성자의 공개 한계는 사실이다. 예컨대 저장된 `area="123456.7890"`(11자)는 앞 10자의 정수 변환 실패로 빈 값이 된다. 그러나 이미 AREA_SQM에서 거절되는 값이며 이번 변경으로 정상 허용한 면적의 유실 사례는 아니다. 정수 전제 KDoc과 구현은 후속 정리 대상이지만 현재 제한된 diff의 차단 결함으로 보지 않는다. 초안의 잘못된 긴 입력까지 보존해야 한다는 정책은 별도로 정해야 한다.

### FR-5의 근거 수준

`ProviderData.kt:191`은 backend에 등록/사진/증빙 업로드가 있고 Android 원격 구현이 없다고 정확히 구분한다. 고정 Controller에 POST 등록과 multipart 사진/증빙 메서드가 실제 있다. `ProviderAttachments.kt:8`은 pinned source와 배포 미검증을 명시하며 UploadPolicy의 Photo=10×1024², Proof=20×1024² 및 형식 집합과 맞다. 사진 10장 주석도 Controller의 소스 설명을 근거로 한다. 이번 검토는 MIME 정책과 파일 타입 대응을 확인한 것이며 업로드 보안 전체/실배포를 인증하지 않는다. **FR-5는 해결됨**으로 판단한다.

### 새 테스트의 검출력과 기존 테스트 보존

추가된 테스트는 60 허용/61 거절, 정상 소수와 최댓값, 빈 면적, 최소 미달/정수부 초과/소수부 초과/잘못된 점, 무료 요금/요금 최댓값/빈 요금/상한+1을 직접 검사한다. 따라서 제목 50 복귀, 정수 면적 복귀, 면적 최솟값 제거, 무료 거절, 요금 상한 제거의 주요 회귀를 assertion 구조상 검출한다. 이는 **정적 검출력 판단**이며 작성자의 5개 변이 검사를 이번에 재실행한 것은 아니다.

테스트 diff는 메서드 1개 15줄 추가뿐으로 기존 assertion/fixture 삭제나 완화가 없다. 기존 `tenDigitOverflowIsStoppedByNextAndFinalSubmit`도 유지되고 이번 실행에서 통과했다. 새 테스트의 -1·공백·전각·끝 점·앞자리 0 및 실제 요청 직렬화/필수값 누락 검사는 없고, N3의 UI/VM 공백은 남는다.

## 실행 명령과 결과

모든 셸 cwd는 배정 provider 루트였다. source/test 변이는 하지 않았다. 따라서 변이 원본 복원 작업도 없었다. 기존 작성자의 변이 통과 주장은 독립 재실행으로 인증하지 않는다.

Gradle 환경은 명령 단위로 아래처럼 지정했다(전역 설정 변경 없음). 로컬 JDK 25는 저장소의 Gradle daemon 기준에 의해 worktree 캐시에 준비되었고, bootstrap JAVA_HOME은 기존 환경을 유지했다.

```sh
GRADLE_USER_HOME="$PWD/.cache/gradle-user-home" \
GRADLE_RO_DEP_CACHE=/Users/woojin/.gradle/caches \
ANDROID_USER_HOME="$PWD/.cache/android" \
TMPDIR="$PWD/.cache/fr4-fr5-tmp" \
JAVA_OPTS="-Djava.io.tmpdir=$PWD/.cache/fr4-fr5-tmp" \
./gradlew --no-daemon --rerun-tasks \
  -Dorg.gradle.jvmargs="-Xmx3g -Dfile.encoding=UTF-8 -Djava.io.tmpdir=$PWD/.cache/fr4-fr5-tmp" \
  :feature-provider:testDebugUnitTest :feature-provider:lintDebug
```

- 첫 시도는 GRADLE_RO_DEP_CACHE를 실수로 `/Users/woojin/.gradle/caches/modules-2`로 지정했다. layout 경고로 읽기 전용 캐시가 비활성화되어 검사를 완료하지 않고 내가 시작한 single-use daemon(PID 25803)을 SIGTERM으로 종료했다. 해당 시도는 daemon disappeared, exit 1이며 성공 검사에 포함하지 않는다.
- 경로를 위의 caches로 수정한 같은 명령(--rerun-tasks 제외)은 **exit 0, BUILD SUCCESSFUL, 16s, 1 executed/70 up-to-date**였다. 이 단계에서 테스트/분석은 기존 결과 재사용이었다.
- 위의 **--rerun-tasks 실행은 exit 0, BUILD SUCCESSFUL, 19s, 71 executed**였다. testDebugUnitTest와 lintAnalyzeDebug가 실제 실행된 것을 출력으로 확인했다.
- 이번 실행 XML 7개 합계: **100 tests / 0 failures / 0 errors / 0 skipped**. ProviderViewModelTest 56개 및 새 테스트 이름의 통과를 확인했다. XML 시각은 2026-11-04T00:52:24Z대다.
- 이번 lint SARIF: **error 0 / warning 7**(VisibleForTests 2, ConfigurationScreenWidthHeight 1, VectorPath 2, UseKtx 2). 컴파일의 기존 !!/annotation 관련 경고와 Gradle deprecated 기능 안내도 있었으며 실패는 아니다. 작성자 기록의 경고 수와 같지만 전체 경고의 역사적 동일성을 새로 검증한 것은 아니다.
- `git diff --check -- feature-provider`: exit 0, 출력 없음. 최초/최종 `git diff -- feature-provider | shasum -a 256`는 위 지정값과 같았다. Git 상태의 원래 5개 수정 파일을 보존했고 새 보고서 파일은 이 파일뿐이다(현재 untracked). Gradle 캐시/생성물은 허용된 로컬 검사 산출물이다.
- 보고서 `git diff --no-index --check /dev/null <보고서>`는 첫 검사에서 EOF 빈 줄을 지적했고 이를 이 보고서에서 제거한 뒤 재검사 출력이 없었다.
- Python으로 현재 세션 turn_context의 model/effort, backend 세 파일의 manifest 해시, JUnit XML 및 lint SARIF를 읽어 확인했다. 파일 열람·검색과 Git 상태/HEAD/branch 조회도 수행했다.

## 미실행·남은 결정

새 변이 검사, 추가 입력별 JVM 테스트, Android instrumentation/Compose UI 테스트, 기기/ADB/에뮬레이터, 실제 소수 키패드·커서·붙여넣기·프로세스 종료/복원, TalkBack, assembleDebug/Release, 실제 backend/HTTP/업로드, 서버 빌드/테스트, Figma/Notion 및 Git 원격 작업은 실행하지 않았다. 새 테스트의 TDD red 단계도 내가 관측한 것이 아니다.

남은 결정은 원격 등록 payload와 필수 필드 수집 위치·문구, 날짜 모델/등록 시 요구 조건, 소수 표기 정규화·붙여넣기 정책, 입력/복원·UI 검증의 배정이다. 소스·테스트 수정은 수행하지 않았고 이번 승인으로 작업 범위나 원격 권한을 확대하지 않는다.
