# 다시시흥 — Android 앱 설계 참고자료

2026-10-16 사용자 최신 지시를 우선합니다. 기존 시제품의 앱·서버·관리자 웹 코드, 테스트 코드, 빌드 설정, 실행 스크립트, 배포 이력은 가져오지 않습니다. 새 개발자가 처음부터 구현합니다.

제품 화면은 Android의 공통·이용자·제공자 화면만입니다. 별도 관리자 웹은 제외합니다. 기획의 검수·신고 처리 주체/방법은 별도 결정할 항목이며 자동 공개·자동 승인으로 대체하지 않습니다.

과거 문서의 T1~T8 승인, 로컬 시연 정책, API 수치, 구현 완료/테스트 통과 주장은 새 개발팀의 확정 정책 또는 신규 코드의 검증 결과가 아닙니다.

## 먼저 읽기

- [신규 개발자 인계 기준](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/product-scope.md)
- [이 저장소의 개발 인계 안내](docs/developer-brief.md)
- [공통 브랜치 운영](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/branching.md)
- [이관 파일 목록과 출처](MIGRATION-MANIFEST.json)

## 저장소 구성

| 저장소                                                                                     | 담당 자료                                            |
| ------------------------------------------------------------------------------------------ | ---------------------------------------------------- |
| [dasi-siheung-docs](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs)       | 기획·공통 문서                                       |
| [dasi-siheung-backend](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend) | 백엔드 설계 참고자료                                 |
| [dasi-siheung-android](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android) | Android 앱 설계 참고자료                             |
| [dasi-siheung-design](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-design)   | 디자인·와이어프레임                                  |
| [dasi-siheung-qa](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-qa)           | QA 인수 기준·검증 계획                               |
| [dasi-siheung-infra](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-infra)     | 테스트 인프라·환경 설계                              |
| [dasi-siheung](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung)                 | 메인 서버용 예약. 사용자 별도 승인 전 기존 내용 유지 |

`main`은 검토한 자료/릴리스 기준, `develop`은 개발 통합 기준입니다. 새 기능 브랜치는 각 저장소에서 작업 단위로 만듭니다. 이전 AI 팀원 브랜치와 구현 커밋을 가져오지 않습니다.

## 이관 자료

- [reference/app-design/2026-10-14-screen-prd.md](reference/app-design/2026-10-14-screen-prd.md)
- [reference/app-design/2026-10-14-auth-first-implementation-plan.md](reference/app-design/2026-10-14-auth-first-implementation-plan.md)
- [reference/integration-proposals/api-contract-needs.md](reference/integration-proposals/api-contract-needs.md)
- [reference/integration-proposals/dep-map-sdk.md](reference/integration-proposals/dep-map-sdk.md)
