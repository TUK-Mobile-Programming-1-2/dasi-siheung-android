# 다시시흥 Android 앱

> 시흥의 빈 상가를 팝업·전시·체험 같은 단기 활동과 연결하는 **다시, 시흥**의 Android 앱

이용자(창작자)와 공간 제공자가 함께 쓰는 앱입니다. 운영 서버(Cloudtype)의 Spring Boot API와 연동하며, DB에 직접 접속하지 않습니다.

## 주요 기능

| 사용자 | 기능 |
| --- | --- |
| 이용자(창작자) | 공간 탐색·검색·카카오맵 지도, 공간 상세, 이용 신청·가격 협의, 동네생활 커뮤니티, 내 활동(신청 내역·찜·후기) |
| 공간 제공자 | 공간 등록·수정(사진·권한 증빙·주소 좌표), 내 공간, 받은 신청 검토·가격 제안, 받은 후기·답글 |
| 공통 | 이메일 로그인·회원가입, 1:1 채팅, 알림함·푸시 알림(FCM), 신고·차단, 1:1 문의, FAQ, 마이·설정 |

## 모듈

| 모듈 | 내용 |
| --- | --- |
| `app` | 앱 조립, 내비게이션, 푸시 수신 |
| `core-ui` | 디자인 시스템(테마·공통 컴포넌트) |
| `core-data` | API 클라이언트, 세션, 저장소 |
| `feature-auth` | 역할 선택, 로그인, 회원가입, 계정 복구 |
| `feature-common` | 마이·설정, 채팅 목록, 알림, 신고, 문의, FAQ |
| `feature-provider` | 공간 제공자 화면 |
| `feature-explore` | 공간 탐색·신청 |
| `feature-community` | 동네생활 커뮤니티 |
| `feature-activity` | 내 활동 |

## 브랜치

```mermaid
flowchart LR
    C["common<br/>인증·공통"] -->|PR| T["test<br/>통합 검증"]
    P["provider<br/>공간 제공자"] -->|PR| T
    T -->|PR| I["integration<br/>공용 통합"]
    U["user<br/>이용자"] -->|PR| I
    I -->|PR| M["main<br/>최종"]
```

`test`·`integration`·`main`에는 직접 push하지 않고 리뷰를 거친 PR로만 병합합니다.

## 빌드·검증

```sh
./gradlew testDebugUnitTest lintDebug :app:assembleDebug
./gradlew :app:assembleRelease -Pdasi.debugSignRelease=true   # 휴대폰 QA용 릴리스(배포 금지)
```

| 설정 | 설명 |
| --- | --- |
| 루트 `.env`의 `KAKAO_NATIVE_APP_KEY` | 카카오맵 키(템플릿 `.env.example`). 비어 있으면 지도를 초기화하지 않음 |
| `app/google-services.json` | Firebase 설정. 없어도 빌드되며 푸시만 꺼짐 |
| `-PdasiApiBaseUrl=https://…/` | API 주소 변경(기본값은 Cloudtype 운영 서버, HTTPS 필수) |

## 기술 스택

Kotlin 2.3 · Jetpack Compose(Material 3) · Navigation Compose · Hilt · Coroutines · Retrofit 3 · OkHttp 5 · kotlinx.serialization · DataStore · Coil 3 · Kakao Map SDK · Firebase(FCM·Analytics) · JUnit · MockWebServer

## 현재 상태 (2026-11-23)

- 실서버 연동 완료, 9개 모듈 모두 release 앱에 포함
- 단위 테스트 파일 101개, 스토어 배포 없이 APK로 배포
- Cloudtype 무료 플랜이라 서버가 하루 한 번 중지됨

## 관련 저장소

[backend](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend) · [web](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-web) · [ios](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-ios)

## 참고 문서

- [Android 프론트 구현·엔드포인트 연결 지침](docs/integration/android-frontend-implementation-guide.md) · [개발 인계](docs/developer-brief.md) · [브랜치 정책](docs/orchestration/branch-policy.md)
