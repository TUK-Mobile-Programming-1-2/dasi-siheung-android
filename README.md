# 다시시흥 — 공통·이용자·제공자 Android 앱

새 개발자가 처음부터 구현합니다. 이전 앱·서버 코드와 일회성 실행 기록은 재사용하지 않습니다.

## 저장소 역할

| 저장소                                                                        | 역할                              |
| ----------------------------------------------------------------------------- | --------------------------------- |
| [backend](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend) | 서버 API·인증·도메인·데이터베이스 |
| [android](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android) | 공통·이용자·제공자 Android 앱     |
| [web](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-web)         | 공간 검수·승인용 관리자 웹        |
| [infra](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-infra)     | 테스트·운영 환경 설정             |
| [docs](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs)       | 기획·디자인·QA·공통 결정          |

기존 dasi-siheung은 사용자 요청대로 main·develop의 예약 목적 README만 유지하고 이전 작업 브랜치·초안 PR을 정리합니다. 테스트·운영은 infra에서 구분합니다.

## 먼저 읽기

- [제품 범위](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/product-scope.md)
- [미정 항목](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/pending-decisions.md)
- [브랜치 운영](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/branching.md)
- [개발 인계](docs/developer-brief.md)

브랜치는 main/integration/test/common/user/provider입니다. 사용자는 common·provider 담당이며 user는 다른 개발자 담당입니다. 현재 원격 기본 브랜치는 test입니다. test는 이우진 개인 개발용이며, 두 개발자는 integration에서 1차 통합·검증한 후 main으로 반영합니다.

## Android 프론트 구현과 API 연결

- [Notion 기반 Android 프론트 구현·엔드포인트 연결 지침](docs/integration/android-frontend-implementation-guide.md)
- [브랜치별 오케스트라 팀 명부](docs/orchestration/teams.json)

2026-10-22 실제 명세 확인 기준 업무 API는 ping 하나이며, 인증·제공자 업무 API는 계약 대기입니다. 앱 빌드·실행을 완료한 상태는 아닙니다.

## Backend reference snapshot

Use [the pinned read-only backend reference](docs/integration/backend-reference.md) for Android contract review. Do not build or modify backend source.
