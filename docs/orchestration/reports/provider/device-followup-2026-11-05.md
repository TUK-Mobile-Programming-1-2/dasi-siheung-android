# Provider 실기기 확인

## 기기·파일 lease
- 사용자 직접 요청: 현재 provider 세션에서 실기기 확인. 담당: term_ef4a9f89-33a0-4105-9644-ccff54e94455, 기존 모델/세션 유지. 새 agent/session/model 대체 없음.
- 기기: SM-G977N (Galaxy S10 5G), Android12/API31, USB device (에뮬레이터 아님). 다른 기기 제어자 활동/현재 기기 lease를 찾지 못했음. 본 세션이 이 검증 동안 단일 controller.
- 편집: 이 보고서 및 provider .cache/provider-device-2026-11-05 증거만. 앱 소스/테스트/타 worktree 변경 금지.
- 설치: 기존 앱과 서명 일치 시에만 adb install -r. uninstall/clear-data/개인 앱 데이터 조회/계정 로그인/운영 mutation 금지. 모의 후기 저장만 허용.
- 시작 시 source drift 0, APK가 직전 검증 receipt와 일치. 기존 설치 versionCode1/versionName0.1.0-dev, debug.
- 완료 기준: 이번 APK 설치·화면 진입, 받은 후기 목록/답글 검증·수정·뒤로가기, 신청 채팅 미연결 안내, 기기 crash 확인. 서버 통합/실제 채팅방은 별도 미확인.

## 설치 경계 및 안전한 대체 경로

기존 설치 APK SHA256 065533c8cd3a9b2286ffcb5725a9f433421705b73c3b111b0b6123839a61ad64, 검증 대상 원본 APK 2d8d796ca7d99cb648c228d22e65583d5edfeac9969c325f04ea5afc6c6c34e1. 두 개발 서명이 다르므로 기존 패키지 install -r를 실행하지 않음. 기존 앱 uninstall/clear-data/강제 종료/재서명도 하지 않음.

provider 내부 유일한 개발 키가 기존 서명과 불일치하므로, `.cache/provider-device-2026-11-05/qa-package.init.gradle`로 debug applicationIdSuffix만 `.providerqa`로 설정하고 app 출력 디렉터리도 이 cache 내부로 바꾸는 일회성 빌드를 사용. 앱 소스·root/module Gradle 파일은 편집하지 않음. 검증 package는 `com.dasisiheung.android.providerqa`. 이는 같은 소스의 debug fixture UI 확인이며 원래 패키지의 기존 사용자 세션·데이터·production 통합 검증은 아님.

## 결과

**제한 범위 통과:** USB 실기기 Galaxy S10 5G/Android12에서 provider debug fixture UI를 직접 조작해 확인. 생산 서버·실계정 검증 아님. 기존 앱은 그대로 두고 QA 패키지를 설치했고, 검사 뒤 모의 fixture를 정상 뒤로가기로 종료/재진입해 QA 홈 화면에 둠.

| 실제 확인 | 결과·증거 (.cache/provider-device-2026-11-05/) |
| --- | --- |
| 동일 소스 QA debug 빌드·실기기 설치/실행 | build.log BUILD SUCCESSFUL, adb install Success, COLD launch1324ms(1회 측정, 성능 인증 아님), 재진입 WARM198ms |
| 받은 후기 진입 및 모의 상태 표시 | home.png / reviews.png |
| 답글 빈 값 거절 | reply-validation.png: 답글을 입력해 주세요 |
| 로컬 답글 저장 및 목록 반영 | reply-saved.png: QA reply, 기기 안에서 답글을 모의 저장했어요 |
| 기존 답글 편집 초기값 | reply-edit-prefill.png: QA reply |
| 미저장 수정 취소 시 원문 유지 | reply-cancelled.xml/png: QA reply, 임시 unsaved 내용은 목록에 저장되지 않음 |
| 실제 501자 입력과 저장 거절 | reply-boundary-before.xml/png의 501 / 500, reply-boundary-error.xml/png의 답글은 500자까지 쓸 수 있어요 |
| 긴 답글 목록 스크롤/수정 버튼 노출 | reviews-long-scrolled.png에서 실제 스와이프 후 답글 수정 버튼 시각 확인 |
| 새로고침으로 저장된 모의 답글 유지 | reviews-refreshed-final.xml/png, 501자 임시 수정은 반영되지 않음 |
| conversationId 존재·host 미연결 | chat-host-unavailable.xml/png의 채팅 화면은 아직 연결되지 않았어요 |
| conversationId 없는 신청 | chat-link-missing.xml/png의 이 신청의 채팅 연결 정보가 아직 없어요 |
| 뒤로가기/미리보기 재진입 | final-home.xml/png, 정상 홈 표시 |
| 크래시 | 검증 종료 때 실행 중 QA PID의 crash buffer에서 FATAL/해당 Process 항목 0건; qa-crash-buffer.txt. 전체 OS/다른 PID/ANR 전체 검사나 장시간 안정성 통과는 아님 |
| 원래 설치 앱 보존 | 설치 전후 APK SHA256 동일, 기존 lastUpdateTime 유지. 원래 앱의 데이터 조회·삭제·초기화·업데이트 명령 없음 |
| source 보존 | 이전 validation-receipt의 14개 소스/테스트 해시 재대조 drift 0개. 이번 QA는 소스 수정 없음 |

입력 자동화 주의: 첫 501자 일괄 ADB 입력은 실제 490자로 들어와 정상 저장됨. 그 시도(reply-too-long.xml/png)는 제한 검사의 통과 근거로 사용하지 않음. 후속 소량 입력 후 화면의 **실제 501자**를 확인하고 저장 거절을 재검증했음. UI 트리에서 scrollable 플래그가 없었던 시도와 찾을 수 없는 대상 클릭은 성공으로 집계하지 않았음. 실제 보이는 UI 노드 bounds에서 좌표를 계산했으며 screenshot 좌표 추정은 하지 않음.

## 검증 경계 및 산출물

- QA package: `com.dasisiheung.android.providerqa`, APK SHA256 `926eca2e458f14639e987d843b87404cd718dbb2a69457c673f079486998f151`. 원래 패키지와 applicationId가 다르므로 원래 설치의 사용자 데이터·세션 마이그레이션 통과는 주장하지 않음.
- UI/screenshot/XML/log/해시: `.cache/provider-device-2026-11-05/device-receipt.json`. 증거는 provider 내부 ignored cache에만 보관. 서명 비교 과정의 기존 APK도 ignored cache에만 있으며 공개/commit하지 않음.
- **미실행/미확인:** 실제 계정 로그인, production received-reviews GET/답글 POST, 실제 conversation 화면 및 ID 소비, 미배포 capacity/equipment/negotiable 필드, release 설치/서명, 회전·프로세스 사망 복원, 업로드/문서 권한, 빈 목록/오류/네트워크 경합의 실기기 강제 재현, TalkBack/전체 접근성/성능/독립 보안 승인. 해당 상태 단위 테스트와 이번 물리 기기 fixture UI 증거는 별개임.
- 앱·root/module 빌드 소스, 다른 worktree 및 backend 변경 없음. 앱 uninstall/pm clear, production mutation, commit/push/PR/merge/새 agent/새 session 없음.
- 기기/보고서 lease: 검증 종료 후 해제. 진행 중 ADB/Gradle command 없음. 별도 QA 앱은 사용자가 확인할 수 있도록 홈에 남겼으며 기존 앱은 제거하지 않음.
