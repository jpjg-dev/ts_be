# Tesseris Hardening Change History

이 문서는 `회원 자산/거래 기능 안정화 및 고도화` 과정에서 나온 의사결정, AI 활용, 검증 계획을 기록한다.

대화 전체를 그대로 보관하지 않는다. 대신 추적에 필요한 결정 단위만 남긴다.

## Project Direction

### 이력서 주제

`[Tesseris ERP] 회원 자산/거래 기능 안정화 및 고도화`

### 포지셔닝

- TicketLedger: 개인 프로젝트에서 직접 설계한 예매/결제 정합성, 장애 복구, 성능 개선
- Tesseris: 기존 팀 프로젝트의 회원 자산/거래 기능을 분석하고 안정화한 고도화 경험

Tesseris에서는 `결제`, `비관적 락`, `캐시`, `N+1 제거`, `EXPLAIN 기반 조회 최적화`를 전면에 두지 않는다. TicketLedger와 중복되기 때문이다.

Tesseris의 핵심 키워드는 다음으로 잡는다.

- 기존 팀 프로젝트 분석
- 회원 자산 지급/회수
- lost update
- 잔액-거래 로그 정합성
- 원자적 UPDATE
- 트랜잭션 경계
- JMeter 기반 개선 전후 검증

## Scope Decisions

### 포함

- `api/jihun/memberassetdetails`: 회원 자산 현황, 지급, 회수
- `api/jihun/memberaccount`: 회원 거래 내역 조회
- `api/jihun/common`: 엑셀 다운로드용 조회 API
- `api/jihun/usercurrentpoint`: 현재 포인트 조회 보조 검증

### 제외

- 프론트엔드
- 채팅
- 토스 충전 승인
- AWS/S3
- SNS 로그인
- 외부 파일/Post 서비스

## Data Volume Decision

대용량은 절대 기준이 아니라 현재 기능에서 병목이 드러날 만큼의 데이터로 정의한다.

1차 기준:

```text
users: 10,000
user_tesseris: 10,000
user_cm: 10,000
user_cm_log: 100,000
```

확장 기준:

```text
1차: 회원 1만 / 거래 로그 10만
2차: 회원 5만 / 거래 로그 50만
3차: 회원 10만 / 거래 로그 100만
```

이력서에는 `대용량`이라고만 쓰지 않는다. 실제 row 수를 쓴다.

## AI Usage Logging Policy

상세 기록 정책은 `docs/hardening-record-policy.md`를 따른다.

AI 사용 로그는 매 대화마다 남기지 않는다. 다음 시점에만 남긴다.

- 작업 시작 전: 목표, 가설, AI 사용 목적
- 가설이 생겼을 때: 문제 후보와 검증 예정
- AI 제안을 채택/기각했을 때: 판단 이유
- 테스트 직후: 조건, 결과, 증거 위치
- 코드 수정 직후: 변경 의도, 검증 상태
- 개선 후 재측정 직후: before/after 비교
- 하루 마무리: 완료, 남은 위험, 다음 작업

로그 형식:

```text
날짜:
주제:

내 입력:

AI 출력:

문제/검증 지점:

검증:

최종 판단:

반영 상태:

증거:
```

## Decision Log

### 2026-06-25: 이력서 주제 결정

내 입력:

- 신입 백엔드 개발자로 핀테크 및 이커머스 분야를 목표로 한다.
- TicketLedger에서는 결제/예약 정합성과 성능 개선을 이미 개인 프로젝트로 사용한다.
- Tesseris는 기존 팀 프로젝트이므로 고도화/안정화 경험으로 정리하고 싶다.

AI 출력:

- Tesseris는 `회원 자산/거래 기능 안정화 및 고도화`로 포지셔닝하는 것이 TicketLedger와 덜 겹친다고 제안.
- 조회 최적화보다 지급/회수 정합성을 메인으로 잡는 것이 낫다고 판단.

문제/검증 지점:

- `EXPLAIN 기반 조회 최적화`는 TicketLedger의 조회 성능 개선과 중복될 수 있음.
- Tesseris만의 차별점은 기존 코드에서 잔액/거래 로그 정합성 문제를 찾아 안정화하는 경험.

최종 판단:

- Tesseris 메인 주제는 `기존 팀 프로젝트의 회원 자산/거래 기능 안정화 및 고도화`.
- 조회 성능, EXPLAIN, JMeter는 핵심 성과가 아니라 검증 도구 또는 보조 근거로 사용한다.

반영 상태:

- 설계 채택.
- 이력서 문장은 개선 전후 검증 수치가 나온 뒤 작성.

증거:

- `docs/member-asset-transaction-hardening-plan.md`

### 2026-06-25: 테스트 데이터 기준 결정

내 입력:

- 조회 성능 테스트는 데이터가 없으면 의미가 없으므로 더미 데이터가 필요한지 질문.

AI 출력:

- 지급/회수 동시성 테스트는 소량 데이터로 가능.
- 조회 성능 테스트는 회원/자산/거래 로그 더미 데이터가 필요하다고 판단.

검증:

- 로컬 Docker MySQL에 다음 데이터를 삽입하고 FK 깨짐 여부를 확인.

결과:

```text
users                         10,000
user_tesseris                 10,000
user_cm                       10,000
user_cm_log                   100,000
user_role                     6
user_gender                   3
user_bank                     5
user_cm_log_payment           2
user_cm_log_transaction_type  16
user_cm_log_value_type        3
orphan_tesseris_users         0
orphan_log_party              0
orphan_log_trigger            0
```

최종 판단:

- 1차 조회 성능 테스트 기준은 `회원 1만 / 거래 로그 10만`으로 둔다.
- 더 큰 데이터는 1차 결과에서 병목이 충분히 드러나지 않을 때 확장한다.

반영 상태:

- 로컬 DB에 seed 완료.

증거:

- MySQL count 결과
- 향후 `docs/evidence/`에 seed SQL과 검증 결과 저장 예정

### 2026-06-26: AI 사용 로그 방식 결정

내 입력:

- AI를 어떻게 사용했고, 어디서 출력 문제가 있었는지 남기면 문제 추적이 쉽다는 의견을 공유.

AI 출력:

- 대화 전체를 저장하기보다 `입력 -> AI 출력 -> 문제/검증 지점 -> 최종 판단 -> 증거` 형식의 결정 로그를 제안.

최종 판단:

- AI 로그는 `AI가 답을 줬다`가 아니라 `AI 제안을 코드/DB/부하 테스트로 검증했다`는 흐름으로 남긴다.
- 잘못된 제안, 기각한 제안, 코드와 맞지 않았던 제안도 남긴다.

반영 상태:

- 본 문서에 기록 정책 추가.

## Resume Candidate Direction

수치가 나오기 전에는 아래 문장을 확정하지 않는다.

```text
기존 팀 프로젝트의 회원 자산 지급/회수 로직을 분석해 동시 요청 시 lost update와 거래 로그 불일치 위험을 재현하고, 원자적 UPDATE 및 트랜잭션 경계 정리로 잔액/로그 정합성을 개선
```

### 2026-06-29: 지급 Lost Update 개선 구현 시작

내 입력:

- 지급 로직의 기존 코드가 어떻게 되어 있는지 확인하고, 1번 개선부터 진행 요청.
- `findById`가 지급 처리에 꼭 필요한지, 애플리케이션 레벨 `stream` 처리로 충분한지 검토 요청.

AI 출력:

- 기존 `processPayment`는 `user_cm` row를 `findById`로 읽고 Java에서 `currentDeposit + amount`를 계산한 뒤 `save`하는 구조라고 확인.
- 이 구조는 동시 요청에서 같은 기존 값을 읽고 마지막 저장이 앞선 저장을 덮어쓰는 Lost Update 위험이 있음.
- `stream`은 반복 처리 표현만 바꿀 뿐 같은 DB row 동시 갱신의 원자성을 보장하지 못하므로, 지급 잔액 증가는 DB 단일 `UPDATE`로 처리하는 방식 제안.

변경:

- `AjgUserCmRepository.increaseCmDeposit(userIndex, amount)` 추가.
- `processPayment`의 `findById -> Java 덧셈 -> save` 흐름을 원자적 `UPDATE user_cm SET user_cm_deposit = COALESCE(user_cm_deposit, 0) + :amount` 호출로 교체.
- 거래 로그 저장 실패 시 `return false`로 삼키지 않고 예외를 던져 트랜잭션 롤백 대상이 되도록 변경.

줄인 위험:

- 동일 회원 동시 지급 요청에서 잔액 증가분이 일부 손실되는 Lost Update.
- 잔액은 증가했지만 거래 로그 저장 실패가 실패 응답으로만 처리되어 정합성이 깨지는 부분 쓰기 위험.

검증 상태:

- 구현 완료.
- 컴파일/테스트 및 `payment-after` JMeter 재측정 전.

### 2026-06-29: 지급 경로 UUID 기준 정리 및 쿼리 단순화

내 입력:

- DB 스키마는 건드리지 말고 백엔드에서 `null` 잔액이 생기지 않게 처리.
- 지급 API는 `user_index`/`memberId`가 아니라 UUID(`users.id`) 기준으로 통일.
- `COALESCE`는 애플리케이션 단계에서 정리할 예정이므로 지급 쿼리에서 제거.

AI 출력:

- `user_tesseris.users_id`에는 이미 UNIQUE 인덱스와 FK가 있으므로 UUID 기준 조회/조인은 가능한 상태라고 확인.
- `ddl-auto: update` 설정 때문에 `@Column(nullable=false)`를 바로 추가하면 서버 기동 시 DB 변경을 시도할 수 있어, DB 미변경 조건에 맞춰 엔티티 기본값과 저장 전 보정 방식으로 처리하는 것이 낫다고 판단.

변경:

- 지급 요청 DTO를 `members[].userId`, `amount`, `reason` 기준으로 정리.
- `currentCmHeld` 제거.
- 컨트롤러에서 `@AuthenticationPrincipal CustomUserDetails`로 로그인 사용자 UUID를 받아 서비스로 전달.
- 지급 잔액 증가를 UUID 기준 native UPDATE로 변경.
- 지급 로그 저장을 `UserTesseris` 엔티티 조회/레퍼런스 테이블 조회 없이 native INSERT로 변경.
- `UserCm` 엔티티에 기본값 0과 `@PrePersist`/`@PreUpdate` null 보정 추가.

최종 판단:

- 외부 API 계약은 UUID 기준으로 통일한다.
- 내부 금융 테이블의 `user_index` FK 구조는 유지하되, 지급 쿼리 내부에서 UUID를 `user_index`로 변환한다.
- DB 직접 변경은 하지 않는다.

검증 상태:

- 구현 완료.
- 컴파일/테스트 및 `payment-after` JMeter 재측정 전.

### 2026-06-29: 지급 API 입력 구조 통합

내 입력:

- 지급 API에서 단일/다중 분기를 없애고, 하나의 API가 항상 멀티 요청 형태로 받도록 구조 변경 요청.

AI 출력:

- 단건 지급은 별도 API/별도 분기가 아니라 `members` 배열 크기가 1인 케이스로 처리하는 것이 더 단순하다고 판단.
- 기존 `/payment` 컨트롤러는 `members == null`이면 `memberId/currentCmHeld` 단건 요청을 리스트로 변환하고, `type` 또는 음수 금액이면 회수 로직으로 라우팅하는 혼합 구조였다고 확인.

변경:

- `/payment` 요청 DTO `MemberAssetTransactionRequest` 추가.
- 지급 요청 입력을 `members`, `amount`, `reason`으로 고정.
- 기존 단건 호환 분기(`memberId` 직접 입력)를 제거.
- 지급 엔드포인트 내부의 회수 라우팅(`type=cm-collection`, 음수 amount)을 제거하고, 지급 금액은 0보다 커야 하도록 검증.
- 지급 서비스의 배치 처리 입력을 `List<Map<String,Object>>`에서 `List<MemberTarget>`으로 변경.

최종 판단:

- 지급 API는 단건/다건 구분 없이 항상 같은 요청 구조를 사용한다.
- 단건 지급은 `members`에 회원 1명만 넣는다.

검증 상태:

- 구현 완료.
- 컴파일/테스트 및 `payment-after` JMeter 재측정 전.

### 2026-06-29: 회수 before 재현 및 음수 정책 정리

내 입력:

- 회수도 지급처럼 단일/다중 구조가 섞여 있으므로 하나의 멀티 요청 구조로 통합 요청.
- 단, 개선 전 before 테스트를 먼저 수행해야 한다고 판단.
- 가상화폐/포인트 도메인이라 음수 잔액 자체는 허용 가능하다는 정책 의견 제시.

AI 출력:

- 음수 잔액 허용 여부는 비즈니스 정책이고, lost update 방지는 기술적 정합성 문제라고 분리.
- 회수 before 테스트의 판정 기준을 `음수 여부`가 아니라 `성공 응답 수 = 로그 건수 = 잔액 반영 수` 일치 여부로 바꾸는 것을 제안.

검증:

```text
API: POST /api/memberassetdetails/collection
threads: 20
ramp-up: 1s
loop: 1
amount: 1000
start: deposit=100000, withdrawal=0
expected withdrawal: -20000
actual withdrawal: -8000
HTTP 200: 20
log_count: 20
log_sum: 20000
lost requests: 12
```

최종 판단:

- 회수도 지급과 같은 `find -> modify -> save` 기반 lost update가 재현됐다.
- 음수 잔액은 허용 정책으로 두되, 동시 회수 요청 수만큼 정확히 반영되어야 한다.
- 회수 개선은 조건부 잔액 가드가 아니라 `withdrawal = withdrawal - amount` atomic UPDATE로 진행한다.

변경:

- `/collection` 요청도 `MemberAssetTransactionRequest` 기반 `members[].userId`, `amount`, `reason` 구조로 통합.
- 단일 요청 호환 분기(`memberId`, `currentCmHeld`) 제거.
- 회수 잔액 변경을 native atomic UPDATE로 변경.
- 회수 로그 저장을 native INSERT로 변경.

검증 상태:

- before JMeter 재현 완료.
- 코드 컴파일/테스트 완료.
- 개선 후 JMeter 재측정 완료.

개선 후 결과:

```text
API: POST /api/memberassetdetails/collection
threads: 20
ramp-up: 1s
loop: 1
amount: 1000
start: deposit=100000, withdrawal=0
expected withdrawal: -20000
actual withdrawal: -20000
HTTP 200: 20
log_count: 20
log_sum: 20000
lost requests: 0
elapsed avg: 98.5ms
p95: 320.45ms
```

증거:

- `docs/evidence/collection-negative-before/summary.md`
- `docs/evidence/2026-06-29-collection-after/summary.md`

### 2026-06-29: 지급 멱등성 before 재현 및 구현

내 입력:

- 지급부터 멱등성을 검증한다.
- 멱등 키는 HTTP header로 받는다.
- 지급/회수 멱등성은 각각 따로 본다.
- 멱등성 구현을 위한 DB 컬럼/unique index 추가는 허용한다.
- before/after는 캡처할 수 있도록 파일 증거를 남긴다.

검증:

```text
API: POST /api/memberassetdetails/payment
Header: Idempotency-Key: idem-payment-before-001
same request count: 2
amount: 1000
start: deposit=100000
expected deposit: 101000
actual deposit: 102000
payment_log_count: 2
payment_log_sum: 2000
```

최종 판단:

- 현재 지급 API는 `Idempotency-Key` 헤더를 무시한다.
- 같은 논리 요청이 2회 들어오면 잔액과 로그가 모두 2회 반영된다.

변경:

- `user_cm_log.payment_idempotency_key VARCHAR(100)` 추가.
- unique index 추가: `(user_cm_log_payment_index, user_index_event_party, payment_idempotency_key)`.
- `/payment`에서 `Idempotency-Key` header를 받아 서비스로 전달.
- 지급 처리에서 idempotency key가 있으면 로그를 먼저 `INSERT IGNORE`하고, 이미 처리된 키면 잔액 UPDATE를 스킵한다.

검증 상태:

- before 재현 완료.
- 코드 컴파일/테스트 완료.
- after 측정 완료.

개선 후 결과:

```text
API: POST /api/memberassetdetails/payment
Header: Idempotency-Key: idem-payment-after-001
same request count: 2
amount: 1000
start: deposit=100000
first response: 처리 완료
second response: 이미 처리된 요청
actual deposit: 101000
payment_log_count: 1
payment_log_sum: 1000
payment_idempotency_key: idem-payment-after-001
key_count: 1
```

증거:

- `docs/evidence/idempotency-before/summary.md`
- `docs/evidence/2026-06-29-idempotency-payment-after/summary.md`

### 2026-06-30: 멱등성 2차 설계 검토

내 입력:

- 기존 멱등성 검증 조건은 `같은 키 중복 지급`, `다른 키 재지급`, `같은 키 지급 후 회수`였다.
- 같은 `Idempotency-Key`라도 금액, 사유, 회원 목록이 달라지면 같은 요청이 아니라 다른 요청으로 봐야 한다고 판단.
- 멱등 TTL도 필요하며, 외부 결제 기준을 그대로 따를지 내부 포인트 지급/회수 도메인에 맞출지 검토 요청.

AI 출력:

- 현재 1차 구현은 더블클릭/재시도 방지는 만족하지만, 같은 key의 다른 payload 재사용까지 막지는 못한다고 분석.
- 문제의 핵심은 `Idempotency-Key`만 저장하고 기존 요청과 현재 요청의 payload 일치 여부를 검증하지 않는 점이라고 정리.
- `request_fingerprint`를 만들어 `operationType`, `amount`, `reason`, `members`, `adminUserId`를 정규화한 뒤 hash로 저장하는 방식을 제안.
- 멱등 테이블은 감사 로그가 아니라 중복 요청 제어용이므로 TTL이 필요하고, 내부 관리자 지급/회수 기준으로 기본 24시간을 제안.

최종 판단:

- 1차 구현은 "중복 클릭 방지"로 표현할 수 있다.
- 이력서에서 멱등 설계를 강하게 주장하려면 별도 idempotency 테이블, request fingerprint, TTL 정책까지 구현/검증하는 것이 더 적절하다.
- TTL은 기본 24시간으로 설계한다.
- 같은 key + 같은 fingerprint는 재시도로 처리하고, 같은 key + 다른 fingerprint는 충돌로 차단한다.

반영 상태:

- 설계 문서 작성 완료.
- 별도 idempotency 테이블, request fingerprint, 24시간 TTL 코드 구현 완료.
- `./gradlew.bat test` 통과.
- API after 검증 완료.

검증:

```text
API: POST /api/memberassetdetails/payment
Header: Idempotency-Key: idem-fingerprint-after-001
request #1: amount=1000, reason=idempotency-fingerprint-after
request #2: amount=5000, reason=idempotency-fingerprint-after
expected: request #1 HTTP 200, request #2 HTTP 409
actual: request #1 HTTP 200, request #2 HTTP 409
deposit: 101000
payment_log_count: 1
payment_log_sum: 1000
idempotency status: SUCCEEDED
request_fingerprint_length: 64
ttl_active: 1
```

최종 판단:

- 같은 key + 같은 요청 내용은 재시도로 처리할 수 있다.
- 같은 key + 다른 요청 내용은 `409 Conflict`로 차단된다.
- 두 번째 요청은 잔액과 거래 로그에 반영되지 않았다.

증거:

- `docs/idempotency-design-review.md`
- `docs/evidence/2026-06-30-idempotency-fingerprint-after/summary.md`

### 2026-06-29: 부분 쓰기 롤백 검증

내 입력:

- 로컬에서만 검증할 것이므로 테스트용 실패 hook 사용 가능.

AI 출력:

- 지급 처리 중 잔액 UPDATE 직후 강제 예외를 던지는 로컬 전용 헤더 방식 제안.
- 트랜잭션이 정상이라면 요청은 실패하지만 잔액과 로그는 모두 롤백되어야 한다고 판단.

변경:

- `/payment`에 `X-Fail-After-Balance-Update` header 추가.
- 지급 처리에서 해당 헤더가 true이면 잔액 UPDATE 직후 `RuntimeException` 발생.

검증:

```text
start: deposit=100000
amount: 1000
fail point: after balance update
request = failed
deposit = 100000
withdrawal = 0
current_cm = 100000
payment_log_count = 0
payment_log_sum = 0
```

최종 판단:

- 지급 처리 중 잔액 UPDATE 이후 예외가 발생해도 잔액과 거래 로그가 함께 롤백된다.
- 검증용 강제 실패 hook은 운영/일반 로컬 실행에 필요하지 않으므로 제거했다.
- 실제 지급/회수의 `@Transactional` 경계는 잔액 변경과 로그 저장을 묶는 핵심 개선이므로 유지한다.

반영 상태:

- `X-Fail-After-Balance-Update` header 제거.
- 강제 예외 분기 제거.
- 사용되지 않는 레거시 회수 로그 생성 코드와 repository의 미사용 `@Transactional` 쿼리 제거.

증거:

- `docs/evidence/2026-06-29-partial-write-rollback/summary.md`

### 2026-06-30: 멱등 예외 전수 감사 및 키리스 요청 차단

내 입력:

- 지정한 멱등 조건(더블클릭 방지 / 창 닫지 않고 재지급 / 지급 후 회수)이 실제로 통과하는지 직접 검증 요청.
- 추가로 터질 수 있는 예외가 더 없는지 전수 확인 요청.

AI 출력:

- 실행 중인 백엔드에 curl로 직접 호출해 멱등 동작을 재현·검증.
- 멱등 핵심 동작(더블클릭, 같은 키+다른 금액, 처리 중 동시 요청, TTL)은 fingerprint + 상태머신으로 이미 견고하게 처리됨을 확인.
- 남은 예외 4종을 분류: (A) 같은 키+다른 금액 = 이미 409 차단됨, (B) 두 탭/다른 키 = 다른 작업이므로 의도된 동작, (C) 초과 회수 음수 잔액 = 가드 없음, (D) 멱등 키 없는 요청 = 멱등 미적용으로 중복 반영 가능.

검증:

```text
조건1 더블클릭(같은 키 2회): 1차=처리 완료, 2차=이미 처리된 요청, deposit +1000 1회만, 로그 1건
조건2 다른 키 재지급: 정상 반영
조건3 지급 후 같은 키 회수: 둘 다 성공 (payment_index 1/2로 분리)
예외A 같은 키+다른 금액: 2차 HTTP 400/409 "다른 요청 내용", 잔액 미반영
예외D 키 없는 지급/회수: 수정 전 2회 모두 반영(중복) 확인
```

최종 판단:

- C(초과 회수 음수 잔액)는 가상화폐/포인트 도메인 정책상 음수 허용이므로 그대로 둔다(기존 정책과 일치).
- D(키 없는 요청)는 멱등 보호가 비활성화되므로 차단한다. 멱등 키를 필수로 강제한다.

변경:

- 컨트롤러 `/payment`, `/collection`에 `Idempotency-Key` 헤더 필수 검증 추가. 없거나 공백이면 400 반환.

검증 상태:

- 수정 후 curl 검증 완료: 키 없는 지급/회수 모두 400 "Idempotency-Key 헤더가 필요합니다", 키 있는 정상 요청은 통과.

### 2026-06-30: 다중 선택 지급/회수 멱등 충돌 수정

내 입력:

- 프론트엔드를 실제로 띄워 멱등성을 검증하기 위해 어드민 프론트(`ERP-Tesseris-react-admin`)를 클론·구동.

AI 출력:

- 프론트가 다중 선택 시 회원을 1명씩 N번 호출하면서 같은 멱등 키를 재사용하는 구조임을 확인.
- 백엔드 멱등 fingerprint에 회원 목록이 포함되므로, 같은 키의 2번째 회원 호출부터 fingerprint 불일치로 409 거부됨을 재현.

검증:

```text
같은 키로 회원 2명 개별 호출: 1번째 성공, 2번째 "다른 요청 내용" 거부
members 배열로 2명 한 번에 호출: 둘 다 성공
```

최종 판단:

- 백엔드 bulk 처리(`processBulkPayment`)는 회원 목록을 한 트랜잭션으로 받도록 설계되어 있으므로, 프론트가 회원별 N번이 아니라 `members` 배열 한 번으로 호출해야 한다.
- 멱등 키는 작업 단위로 1개를 생성·고정해야 한다(모달 열 때 발급, 제출/재시도에 재사용, 성공 후 교체).

변경:

- 프론트 지급/회수 제출을 `members` 배열 단일 호출로 변경.
- 멱등 키를 호출당 신규 발급이 아닌 작업 단위(모달) 안정 키로 변경.

검증 상태:

- 브라우저에서 더블클릭/재지급/지급 후 회수 동작 확인 완료.

### 2026-06-30: 미사용 코드 정리 (백엔드/프론트)

최종 판단:

- 멱등 키 필수화(D) 이후 도달 불가능해진 코드 경로를 제거한다.

변경:

- 백엔드: `processPayment`/`processCollection`의 키리스 분기(키 없는 잔액 갱신 + 로그 INSERT) 제거, 방어 가드로 대체. 그 경로 전용이던 repository `insertPaymentLog`/`insertCollectionLog`(키 없는 변형) 삭제.
- 프론트: 지급/회수 모달의 미사용 필드(`memberId`, `currentCmHeld`)와 그로 인해 죽은 `selectedMember` 상태/프롭 제거.

검증 상태:

- `./gradlew compileJava` 성공, 프론트 ESLint 0 error.

### 2026-06-30: 회원 자산 현황/내역 그리드 선택 누적 버그 수정

내 입력:

- 페이징 그리드에서 (1) 체크 없이 엑셀 다운로드 시 현재 페이지만 받아지는 문제, (2) 페이지별 전체 선택이 누적되지 않는 문제를 수정 요청. 순서는 (2) 선택 누적부터.
- 참고: 이 작업은 원래 범위에서 제외했던 프론트엔드지만, 지급/회수 대상 선택 정확성과 직접 연결되므로 포함.

AI 출력:

- MUI X DataGrid v8 서버 페이징에서 행 id가 페이지 위치 기반(`row-N`)이고, 커스텀 체크박스가 내장 선택을 잘못 재구현해 헤더/행 선택의 id 공간이 어긋나 있었음을 확인.
- 근본 원인은 안정적 엔티티 id로 된 단일 선택 소스의 부재로 진단.

변경:

- 커스텀 체크박스 컬럼·이중 선택 상태 제거 → MUI 내장 `checkboxSelection` + `keepNonExistentRowsSelected` 사용.
- 행 식별자를 안정 PK로 고정: 자산 현황은 `userIndex`, 거래 내역은 `userCmLogIndex`.
- 선택 단일 소스를 부모 컴포넌트의 `rowSelectionModel`(MUI v8 `{type, ids:Set}`)로 통일.
- 다른 페이지 선택 데이터는 누적 맵에 보존. 선택 변경 핸들러는 현재 페이지 선택만 권위있게 반영하고 다른 페이지는 보존하도록 구현(헤더 해제가 모델 전체를 비워도 다른 페이지가 유지됨).
- 거래 내역 폼의 데이터 변환 4곳에 `userCmLogIndex` 보존 추가(누락 시 getRowId undefined로 그리드 런타임 에러).

검증 상태:

- 브라우저 검증 완료: 페이지별 전체 선택 누적, 1페이지 해제 시 2페이지 유지, 선택 항목 엑셀 다운로드, 페이지 전환 모두 정상.
- 자산 현황·거래 내역 두 그리드 동일 적용.

남은 작업:

- 문제(1) 대용량 전체 다운로드는 100만 행을 브라우저에서 생성하면 메모리 한계가 있으므로, 백엔드 스트리밍(SXSSF) 도입과 함께 처리 예정.

### 2026-07-01: 검색 팩토리 개선 (4차) — 내역/현황 동적 WHERE + prefix + count 분리

내 입력:

- 내역/현황 필터 검색 쿼리와 팩토리를 개선했으니 JMeter로 부하 검증하고 근거를 남길 것.
- 케이스 매트릭스: 현황(email/name/phone → users 인덱스 후보 축소 / role만 → user_tesseris.user_role_index / 조건 없음 → 기존 페이징), 내역(trigger·party email·id → LIKE 'kw%' / party name → users.name LIKE 'kw%' / 날짜·타입 → user_cm_log 복합 인덱스 / 여러 조건 → 실제 조건만 WHERE, OR 제거).

AI 출력:

- 개선 이력을 1~3차로 재구성: (1차) role 인덱스, (2차) count 분리 + QueryDSL 동적 count, (3차) 현황 email prefix 재작성. 이번을 4차로 판정.
- 4차의 새 측정지점은 내역 검색 팩토리(`AjhUserCmLogSearchRepository`)로 특정 — 3차까지는 현황만 최적화됨.

변경:

- 내역: EntityManager 기반 동적 JPQL 조립 팩토리 신설. 입력된 조건만 WHERE에 추가(`:x IS NULL OR` 제거), email/id/name prefix LIKE(`kw%`), 목록과 별도 `COUNT(DISTINCT)` 쿼리. `UserCmLogService.searchUserCmLogs`가 위임.
- 현황: count 팩토리(QueryDSL BooleanBuilder)를 `startsWith` prefix + 검색어 없으면 `users` 조인 생략으로 정제.

검증 (evidence: `docs/evidence/2026-07-01-search-factory-after/`):

- DB 1M(users/user_tesseris), user_cm_log 100,149.
- 쿼리 레벨 EXPLAIN ANALYZE(내역 trigger email): COUNT 286ms→5.99ms(약 48x), 목록 LIMIT 25 6.71ms→0.72ms(약 9x). after 플랜은 idx_users_email prefix range → idx_ucl_trigger_log 조인.
- JMeter after(threads 10 × loops 5): 전 시나리오 error 0%. 선택적 검색 H1 email 14.8ms / H2 role 19.6ms / A1 trigger email 73.7ms / A2 party email 37.3ms. 광범위·무조건 H3 105.7ms / A3 date+type 176.4ms / A4 combo 289.5ms(p95 411ms).
- 정확성: totalElements H1=1, H2=50000, A1=1001, A3=33423 모두 실데이터 분포와 일치.

최종 판단:

- 내역 검색도 현황과 동일 원리(prefix 인덱스 + 후보 축소 + count 분리)로 개선 확인. 광범위 조건(전체의 33%, 전 유저 prefix)은 매칭 대상 자체가 커서 100~290ms이나 설계 결함 아님, 무에러.

반영 상태: 코드 반영(미커밋 워킹트리), evidence 저장, README 인덱스 갱신 완료.

## 검색 성능 개선 누적 요약 (1~4차)

| 차수 | 개선 | 대표 수치 |
| --- | --- | --- |
| 1차 | role 인덱스(`idx_user_role`) | count 266→6ms(43x), deep page 279→1.2ms(240x) @10k |
| 2차 | count 분리 + QueryDSL 동적 count | 현황 role=3 JMeter avg 4,887→21.56ms(227x), p95 6,951→29ms, tps 1.95→28.1(14.4x) @1M |
| 3차 | 현황 email prefix 재작성 + `idx_users_email` | 후보 조회 502→0.149ms, count 392→0.0305ms @1M |
| 4차 | 내역 검색 팩토리(동적 WHERE+prefix+count 분리) + 현황 count 정제 | 내역 count 286→6ms(48x), 목록 6.7→0.7ms(9x); JMeter 선택검색 15~74ms, error 0% @1M |

누적 효과(현황 검색 기준): 4,887ms(2차 before) → 15~20ms(선택적 검색 after) ≈ 약 250x, 그리고 최적화 원리를 내역까지 확장 완료.

### 2026-07-01: 검색 술어를 contains로 되돌림 (제품 판단)

내 입력:

- prefix(`kw%`) 대신 부분매칭(`%kw%`)이 필요. 1M에서 ~400ms면 감수 가능. prefix 속도로 부분매칭까지 원하면 FULLTEXT/ES 도입이 맞고, 지금은 그 인프라 없이 contains로 간다.

변경:

- 현황(list 후보/role 경로 + count 팩토리)·내역 팩토리의 검색 술어를 `kw%` → `%kw%`로 되돌림.
- prefix 전제로 지은 식별자 정리: `findUserIdsByEmailPrefix` → `findUserIdsBySearch`, 내역 팩토리 파라미터 `*Prefix` → `*Keyword`.

트레이드오프(4차 evidence 대비):

- 되돌린 필드는 다시 풀스캔. users 1M 기준 email `%kw%` ≈ 429ms, name `%kw%` ≈ 340ms(인덱스 있어도 못 씀). 대신 중간/뒤 부분매칭 가능.
- `idx_users_email/name/phone`는 이 검색에 미사용(부분매칭 니즈 확정 시 제거 검토 대상). user_cm_log 복합·role 인덱스는 조인/정렬/role에 여전히 유효.
- 부분매칭을 인덱스로 하려면 별도 도구(FULLTEXT ngram / ES) 필요 — 미도입, 확장 경로로 남김.

반영 상태: 코드 반영, 컴파일 통과. 4차 prefix JMeter evidence 폴더(`2026-07-01-search-factory-after`)는 코드가 contains로 회귀해 무효가 되어 제거함(측정 수치는 위 4차 항목·본 항목에 인라인 보존).
