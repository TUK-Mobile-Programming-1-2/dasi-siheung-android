# 다시시흥 Android — test 브랜치

test는 이우진 개인 개발·통합 브랜치입니다. common·provider에서 리뷰를 거친 변경을 PR로 받아 앱 전체를 모아 빌드·검증하고, 검증된 결과를 integration으로 제안합니다.

## 브랜치 흐름

```
dldnwls07/common ─┐
                  ├─ PR → test (통합·검증) → integration (두 개발자 공동 검증) → main
dldnwls07/provider┘
```

- test에서 버그를 찾으면 해당 팀 브랜치(common: app·core·feature-auth / provider: feature-provider)에서 고친 뒤 다시 PR로 올립니다.
- test·integration·main에는 직접 push하지 않습니다(정책: `docs/orchestration/branch-policy.md`).
- PR 충돌 시: 설정 파일(`README.md`, `settings.gradle.kts`, `app/build.gradle.kts`, debug `AndroidManifest.xml`, `.gitignore`)은 test 쪽, 코드는 팀 브랜치 쪽으로 해결합니다. test만 provider 모듈을 연결합니다.

## 모듈 구조 (Graphify 기준, 691 nodes · import cycle 없음)

| 모듈 | 내용 | 주요 심볼 |
| --- | --- | --- |
| `app` | `MainActivity` 인증 내비게이션, debug 전용 `ServerCheckActivity`·`MapCheckActivity`·`ProviderPreviewActivity` | `AuthNavHost` |
| `core-ui` | 디자인 토큰·테마·공통 컴포넌트 | `DasiTheme`, `DsTextField`, `DsPrimaryButton` |
| `core-data` | ping API(유일한 실제 API), 역할 저장(DataStore), 인증 저장소(가짜), 입력 검증 | `SystemRepository`, `OnboardingRepository`, `FakeAuthRepository`, `AuthValidation` |
| `feature-auth` | 역할 선택, 휴대폰·아이디 로그인, 회원가입 4단계, 비밀번호 찾기(모의) | `SignupViewModel`, `PhoneLoginViewModel`, `PasswordRecoveryViewModel`, `OtpCountdown`, `OtpBootSession` |
| `feature-provider` | 제공자 홈, 받은 신청·검토(승인 시 겹침 자동 취소), 공간 등록 5단계 | `ProviderViewModel`, `ProviderRoute`, `FakeProviderRepository` |

코드 관계 탐색: `tools/graphify/run build`, `tools/graphify/run query|explain|affected <Symbol>` (결과는 git-ignored `graphify-out/`).

## 빌드·검증

```sh
JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' \
  ./gradlew --offline test lint assembleDebug assembleRelease
```

- 지도 키는 루트 `.env`의 `KAKAO_NATIVE_APP_KEY`(템플릿 `.env.example`), 비어 있으면 지도 미초기화.
- debug는 `10.0.2.2:8080`만 평문 허용, release API 주소는 `-PdasiApiBaseUrl=https://…/` (HTTPS 필수).

## 현재 상태 (2026-10-27)

- 확정 업무 API는 `GET /api/v1/system/ping` 하나입니다. 인증·제공자 화면은 가짜 데이터로 동작하며 실제 로그인·저장은 되지 않습니다.
- 계정 규칙: 아이디 12자까지, 비밀번호 8~20자 영문·숫자·특수문자 조합(프런트엔드 정의서 「계정·정책 규칙」).
- 감사·리뷰 기록: `docs/orchestration/development-2026-10-27/`.

## 참고

- [Android 프론트 구현·엔드포인트 연결 지침](docs/integration/android-frontend-implementation-guide.md) · [백엔드 참조 스냅샷](docs/integration/backend-reference.md) · [개발 인계](docs/developer-brief.md)
- [제품 범위](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/product-scope.md) · [미정 항목](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/pending-decisions.md) · [브랜치 운영](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/branching.md)
- 관련 저장소: [backend](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend) · [web](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-web) · [infra](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-infra) · [docs](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs)
