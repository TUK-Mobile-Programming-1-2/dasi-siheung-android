# Android 담당 요청 — 백엔드 담당에게 필요한 API 계약 항목 목록

**이전 설계 참고자료** — 새 개발팀의 확정 계약이나 새 코드의 실행 결과가 아닙니다.
최신 범위는 [개발 인계 기준](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/product-scope.md)을 우선합니다. 관리자 웹은 제외하며 이전 시제품 코드는 이관하지 않습니다.

작성일: 2026-10-02  
작성: Android 담당 (feat/app)  
수신: 기획·조정 담당 → 백엔드 담당 중계 요청  
상태: 백엔드 담당 API 계약 초안 대기 (계약 동결 전)

> 아래 경로와 필드명은 **Android 담당 요청 항목 목록**이며 확정 엔드포인트가 아니다.  
> 백엔드 담당가 정본 API 계약을 작성하면 기획·조정 담당이 동결하고 이 문서를 동기화한다.

---

## F01 역할 기반 회원가입 및 로그인

- [ ] POST /auth/register (역할 포함: 이용자/제공자)
- [ ] POST /auth/login (passkey-only, ID/PW 없음)
- [ ] POST /auth/refresh (세션 갱신)
- [ ] DELETE /auth/logout (서버 세션 즉시 폐기)
- [ ] passkey relying party ID 및 assetlinks.json 호스팅 경로

## F02 역할별 접근 권한 제어

- [ ] 역할(Role) 표현 방식 (토큰 내 클레임 형식)
- [ ] 역할 겸임 가능 여부 및 처리 방식
- [ ] 권한 없음 시 응답 코드 (401 vs 403 구분)

## F03 개인정보 및 보안 생명주기 관리

- [ ] DELETE /auth/account (탈퇴, 세션·데이터 처리)
- [ ] 개인정보 보관·삭제 정책 (보관 기간, 백업 처리)
- [ ] 탈퇴 후 재가입 정책

## F04 공간 제공자의 상세 공간 등록

- [ ] POST /spaces (필수 필드·허용 필드·검증 규칙)
- [ ] 사진 업로드 방식 (multipart vs 별도 엔드포인트)
- [ ] 공간 상태 명칭 확정: 작성 중·검수 대기·공개·수정 요청·중단·만료

## F05 공간 정보 수정 및 공개 상태 제어

- [ ] PUT /spaces/{id} (제공자 수정)
- [ ] PUT /spaces/{id}/availability (가능 날짜)
- [ ] PUT /spaces/{id}/refresh (최신성 재확인)
- [ ] GET /spaces/mine (제공자 자기 공간)

## F07 지도 마커 뷰

- [ ] GET /spaces (지역·날짜·태그 필터, 마커용 좌표 포함)
- [ ] 좌표 형식 (위도/경도 표현)

## F08 다면 조건 필터 검색 및 목록 뷰

- [ ] GET /spaces (필터: region, date, tag, category, page/size)
- [ ] 페이징 방식 (cursor vs offset)
- [ ] 응답 내 최신성 필드 포함 여부

## F09 상권 테마 및 업종별 세분화 추천

- [ ] GET /spaces?tag= 또는 GET /spaces?category= (태그·카테고리 목록)
- [ ] 태그·카테고리 마스터 목록 제공 여부

## F10 공간 상세 조회 및 스크랩

- [ ] GET /spaces/{id}
- [ ] POST /bookmarks/{spaceId}
- [ ] DELETE /bookmarks/{spaceId}
- [ ] GET /bookmarks

## F11 이용 신청서 작성 및 제출

- [ ] POST /applications (필수 필드)
- [ ] 신청 상태 명칭: 신청·승인·거절·기간만료 등

## F12 희망 가격 제안 프로세스

- [ ] 가격 단위(원/일, 원/월, 원/평 등) — **백엔드 담당 결정 필요**
- [ ] 가격 제안 흐름: 신청 시 포함 vs 별도 엔드포인트
- [ ] 역제안(Counter offer) 지원 여부 및 엔드포인트
- [ ] 가격 합의 상태 표현 방식

## F13 공간 제공자의 신청 승인·거절 처리

- [ ] GET /applications?spaceId= (제공자 신청함)
- [ ] PUT /applications/{id}/approve (승인, 멱등성)
- [ ] PUT /applications/{id}/reject (거절)
- [ ] 동시 승인 충돌 시 오류 코드 및 응답 형식

## F14 트랜잭션 기반 중복 일정 원천 차단

- [ ] 승인 시점 날짜 충돌 검사 방식 (DB 트랜잭션 격리 수준)
- [ ] 클라이언트 멱등성 키 지원 여부
- [ ] 날짜 구간 표현 형식 (시작일 포함·종료일 처리)
- [ ] **14일 노후 정보 제외 기준 확정** (기획·조정 담당 사용자 확인 선행 필요)

## F15 이용 일정 확정 및 상태 통보

- [ ] 이용자 취소 권한 및 엔드포인트
- [ ] 승인 후 취소 절차: 취소 요청→양측 확인→관리자 확정 (MVP 포함 여부)
- [ ] 상태 통보 방식 (푸시/인앱 알림)

## F16 공간 제공자-이용자 간 1:1 소통 창구

- [ ] WebSocket 엔드포인트 및 프로토콜 (raw WS vs STOMP)
- [ ] 메시지 형식 (text, type, timestamp)
- [ ] 채팅방 개설 조건 (신청 승인 후 vs 신청 즉시)
- [ ] GET /chats (대화 목록)

## F17 지역 기반 커뮤니티 게시판

- [ ] GET /posts?region=
- [ ] GET /posts/{id}, GET /posts/{id}/comments
- [ ] POST /posts, PUT /posts/{id}, DELETE /posts/{id}
- [ ] 지역(region) 허용값 목록

## F18 상가 이전/퇴거 전용 집기·물품 거래

- [ ] GET /items, GET /items/{id}
- [ ] POST /items, PUT /items/{id}, DELETE /items/{id}
- [ ] PUT /items/{id}/status (판매 중 / 거래 완료)
- [ ] 거래 상태 명칭 확정

## F19 활동 전후 사진 기록 아카이빙

- [ ] POST /photos (multipart/form-data, context: pre/post)
- [ ] DELETE /photos/{id}
- [ ] 사진 접근 권한 (공개/비공개), 용량·형식 제한 확정값

## F20 이용 후기 및 평점 시스템

- [ ] POST /reviews (별점 범위, 내용 길이)
- [ ] GET /reviews?spaceId=
- [ ] DELETE /reviews/{id} (자기 후기 삭제)

## F21 관리자 통합 운영 및 신고 센터

- [ ] POST /reports (targetType, targetId, category, content)
- [ ] GET /reports/mine
- [ ] GET/PUT /notifications (알림 조회·읽음 처리)
- [ ] FCM 토큰 등록 엔드포인트 (선택안: FCM 사용 시)

---

## 공통 계약 항목

- [ ] 오류 응답 형식 (code, message, field)
- [ ] 권한 실패 시 HTTP 상태 (401 vs 403 구분)
- [ ] 페이징 방식 (cursor vs offset)
- [ ] 날짜 표현 형식 (ISO 8601, KST 기준)
- [ ] 입력 검증 실패 시 응답 형식 (필드별 오류 포함)

---

기획·조정 담당은 이 목록을 백엔드 담당에 전달하고, 백엔드 담당가 초안 작성 후 Android 담당과 검토·동결 절차를 진행할 것을 요청한다.
