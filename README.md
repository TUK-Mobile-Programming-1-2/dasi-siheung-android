# 다시시흥 — Android 신규 개발 — 공통·제공자 담당

새 개발자가 처음부터 구현합니다. 기존 앱·서버·관리자 웹 구현 코드, 빌드/테스트/배포 스크립트와 자격증명은 이관하지 않았습니다. Android 제품 화면은 공통·이용자·제공자만이며 별도 관리자 웹은 제외합니다.

## 먼저 읽기

- [신규 개발자 인계 기준](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/product-scope.md)
- [이 저장소의 개발 인계 안내](docs/developer-brief.md)
- [이관 자료 출처](MIGRATION-MANIFEST.json)
- [저장소별 브랜치 운영](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/branching.md)

## 최종 저장소 구성

| 저장소                                                                                     | 역할                                 |
| ------------------------------------------------------------------------------------------ | ------------------------------------ |
| [dasi-siheung-backend](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend) | 백엔드 신규 개발·API 명세            |
| [dasi-siheung-android](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android) | Android 신규 개발 — 공통·제공자 담당 |
| [dasi-siheung-infra](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-infra)     | 테스트·운영 인프라                   |
| [dasi-siheung-docs](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs)       | 기획·디자인·QA·공통 결정             |

기존 `dasi-siheung`은 정리 승인 대기 중이며 추가 운영 소스 저장소로 중복 사용하지 않습니다. 사용자 별도 허락 전 기존 내용을 비우지 않습니다. 테스트·운영 환경 설정은 infra에서 분리합니다.

Android 브랜치는 `main`, `test`, `common`, `user`, `provider` 다섯 개입니다. `test`에서 통합 검증하고 `main`에 릴리스합니다. 예전 AI 팀별 브랜치는 가져오지 않습니다. 사용자는 `common`과 `provider`를 담당하고 `user`는 다른 개발자 담당입니다. 세부 기술 버전은 새 팀에서 결정합니다.

## 문서 목록

- [docs/developer-brief.md](docs/developer-brief.md)
- [reference/app-design/2026-10-14-auth-first-implementation-plan.md](reference/app-design/2026-10-14-auth-first-implementation-plan.md)
- [reference/app-design/2026-10-14-screen-prd.md](reference/app-design/2026-10-14-screen-prd.md)
- [reference/integration-proposals/api-contract-needs.md](reference/integration-proposals/api-contract-needs.md)
- [reference/integration-proposals/dep-map-sdk.md](reference/integration-proposals/dep-map-sdk.md)
