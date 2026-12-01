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
  - ⚠️ 정정(2026-12-01): 실제 구현은 성공뿐 아니라 실패·타임아웃에도 키를 교체했고, 모달을 다시 열 때도 새 키를 발급해 "같은 키 재시도" 경로가 없었다. 아래 "2026-12-01: 결과 미확정 요청의 멱등 키 유지" 항목에서 수정.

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

### 2026-07-01: 검색 술어를 contains로 되돌림 (제품 판단)

내 입력:

- prefix(`kw%`) 대신 부분매칭(`%kw%`)이 필요. 1M에서 ~400ms면 감수 가능. prefix 속도로 부분매칭까지 원하면 FULLTEXT/ES 도입이 맞고, 지금은 그 인프라 없이 contains로 간다.

변경:

- 현황(list 후보/role 경로 + count 팩토리)·내역 팩토리의 검색 술어를 `kw%` → `%kw%`로 되돌림.
- prefix 전제로 지은 식별자 정리: `findUserIdsByEmailPrefix` → `findUserIdsBySearch`, 내역 팩토리 파라미터 `*Prefix` → `*Keyword`.
- 현황 목록 조회는 `%kw%` 정책을 유지하면서도, 대량 상세 조인을 바로 수행하지 않고 사용자 후보 id를 먼저 조회한 뒤 상세 조회를 수행하는 수동 Deferred Join/Late Materialization 패턴으로 정리.
- 내역 조회는 Deferred Join이 아니라, 입력된 조건만 WHERE에 추가하는 동적 쿼리 방식으로 정리해 `OR :param IS NULL` 고정 조건을 제거.

트레이드오프:

- 되돌린 필드는 다시 풀스캔. users 1M 기준 email `%kw%` ≈ 429ms, name `%kw%` ≈ 340ms(인덱스 있어도 못 씀). 대신 중간/뒤 부분매칭 가능.
- `idx_users_email/name/phone`는 이 검색에 미사용(부분매칭 니즈 확정 시 제거 검토 대상). user_cm_log 복합·role 인덱스는 조인/정렬/role에 여전히 유효.
- 부분매칭을 인덱스로 하려면 별도 도구(FULLTEXT ngram / ES) 필요 — 미도입, 확장 경로로 남김.

반영 상태: 코드 반영, 컴파일 통과. 검색 최적화(prefix) 관련 JMeter evidence는 코드가 contains로 회귀해 무효가 되어 전부 제거함.

### 2026-07-01: 대용량 엑셀(CSV) 전체 다운로드 스트리밍 (문제1 / B-8)

내 입력:

- 목표: 100만+ 규모 데이터를 엑셀 형태로 다운로드. 문제: 브라우저에서 100만 행을 만들면 OOM + 매우 오래 걸림. 기존 다운로드는 최근 3만 건으로 잘라놓은 상태.
- 발견한 버그: 내역/현황에서 필터 검색으로 120건이 나와도, 미선택(무선택) 전체 다운로드는 그 필터를 무시하고 DB 전체를 긁어옴. 사용자가 본 결과와 다운로드가 불일치.
- 제약: SOLID/YAGNI를 지키면서 "누구나 호출해서 쓸 수 있는" 재사용 구조. 라이브러리/방법 1~2개가 아니라 그 이상 비교.

변경 (구현):

- `CsvExportWriter` (신규 재사용 유틸, `common/util`): 도메인을 모르는 순수 CSV/ZIP 스트리밍 라이터. 호출자는 헤더 + `nextBatch`(배치 공급 람다) + `toRow`(행 변환 람다) 3개만 주면 됨. 배치마다 flush → 메모리 O(배치). 총건수가 파일당 한계를 넘으면 `writeZippedCsv`로 100만 행씩 잘라 `part_1.csv, _2.csv...` zip 압축. UTF-8 BOM + CSV escaping. 순수 로직 JUnit 2개(escaping / 청크경계 분할) 통과.
- 현황·내역 각각 **export 전용 키셋(커서) sibling 쿼리** + 서비스 `findForExport`/`countForExport` 추가. 기존 검색 WHERE절과 DTO 매퍼를 그대로 재사용하고, 키셋 조건 1줄 + `ORDER BY ... DESC`만 더함. 그리드(OFFSET) 경로는 건드리지 않음.
- `ExcelDownloadService`/`ExcelDownloadController` 전면 재작성: `StreamingResponseBody`로 스트리밍, 총건수 > `MAX_ROWS_PER_FILE(100만)`이면 zip 자동 분할, 아니면 단일 csv. 3만 건 하드캡 제거.
- **버그 수정(재설계의 척추):** 미선택 전체 다운로드가 현재 formData 필터를 파라미터로 관통(현황/내역 폼의 else 분기 교체 + blob 저장 헬퍼 `saveBlobResponse`). 서버 `Content-Disposition` 파일명으로 저장(.csv/.zip 자동).
- 죽은 코드 삭제: `ExcelDownloadRepository`, `ExcelDownloadDto`(옛 최적화 레이어, 264줄). `ExcelDownloadConfig/Properties`는 taekjun 모듈이 써서 유지.

설계 결정 & 트레이드오프 (면접 방어카드):

- **CSV (≠ xlsx/POI):** 1M+ 안전 다운로드의 본질은 "스트리밍"이지 "셀 서식"이 아니다. 프로젝트에 POI 의존성 없음, CSV는 신규 의존성 0 + 스트리밍이 자연스럽고 + 행 한계 없음. 서식이 진짜 필요해지면 `CsvExportWriter` 자리에 POI SXSSF 구현을 끼우면 됨(인터페이스 유지).
- **고정행수 분할 (≠ 년도 분할):** 엑셀 뷰어 104만 행 한계는 사용자가 부딪히는 벽이고 개발자가 풀어야 함. 년도 분할은 바쁜 해가 또 한계를 넘어 "각 파일이 열림"을 보장 못 함(분포 의존). 고정행수(≤100만/파일)는 분포와 무관하게 무조건 각 파일이 열리고, group-by 없어 단순하며, 날짜 없는 현황에도 적용됨.
- **동기 스트리밍 (≠ 비동기 export job):** 진짜 초대용량 운영이면 비동기 job + 오브젝트스토리지 + presigned URL이 정석. 포트폴리오/사내툴엔 YAGNI. 동기 스트리밍으로 견고성 확보하고 비동기는 확장 경로로 문서화.
- **키셋(export) + OFFSET(grid) 병행:** OFFSET은 깊은 페이지에서 앞 행을 전부 스캔·폐기해 100만째가 느림("오래 걸림"의 원인). export는 처음→끝 순차라 키셋이 딱 맞고 페이지당 상수시간. 그리드 UI는 임의 페이지 점프가 필요해 OFFSET 유지(키셋으로 갈아엎지 않음).

검증 (B4, curl · 로컬 1M 시드, `/search`의 totalElements 대비 export CSV 데이터행수 비교):

- **현황 필터정합성(미선택=필터 관통, 버그 수정 증명):** `userEmail=perfuser000123` → search 0 / export 0 ✓, `perfuser00002` → 1 / 1 ✓, `perfuser0001` → 10 / 10 ✓. 멀티배치: `perfuser001` → search 10099 / export 10099 ✓ (약 4s, 3배치 순회).
- **내역 필터정합성:** `eventTriggerUserEmail=perfuser00002` → search 1067 / export 1067 ✓, `perfuser0001` → 10000 / 10000 ✓ (2배치 순회 → 키셋 커서 정상 전진·종료 증명).
- **인코딩:** 응답 선두 3바이트 `EF BB BF`(UTF-8 BOM) 확인 → 엑셀 한글 정상.
- **3만 캡 제거:** 임의 건수(10000·10099 등)를 잘림 없이 정확히 반환. `Content-Type: text/csv; charset=UTF-8`.
- **메모리:** 배치(5000행) 단위 flush로 O(배치) 유지(스트리밍 본질). 총건수 > 100만이면 zip 자동 분할(로컬 시드 정확히 100만이라 이 경로는 단위테스트 `CsvExportWriterTest`로 검증, curl은 단일 csv 경로).
- **알려진 성능 한계(정합성과 무관):** 무필터 1M 풀덤프는 스트리밍되나 응답시간이 김 — 상세 쿼리의 무거운 LEFT JOIN + 배치마다 `temporary_regular_master` GROUP BY 서브쿼리가 재계산됨(원본 조회 쿼리에서 상속). 필터가 있으면 빠름(위 4s). 개선안: 서브쿼리 사전집계/커버링 인덱스 또는 응답 타임아웃 상향 → 별도 최적화 과제로 분리.

반영 상태: 백엔드/프론트 코드 반영, 컴파일·eslint 통과, `CsvExportWriter` JUnit 2 통과. 서브에이전트 구동(Task마다 새 구현자 + 스펙/품질 리뷰)으로 실행.

확장 경로 (안 만든 것 + 이유):

- **비동기 export job:** 진짜 초대용량 운영 정석(job 상태머신 + S3 presigned + 폴링/알림). AWS S3 SDK가 이미 build.gradle에 있어 확장 가능. 지금은 동기 스트리밍으로 견고성 확보 후 YAGNI로 보류.
- **년도별 zip:** 고정행수보다 "열림 보장"이 약함(분포 의존). 내역(시계열)엔 의미 있으나 현황(스냅샷)엔 불가 → 비대칭이라 채택 안 함.
- **XLSX 서식:** 필요 시 `CsvExportWriter` 자리에 POI SXSSF 구현 스왑(슬라이딩 윈도우, 시트당 104만 → 멀티시트). 인터페이스 유지하므로 호출부 무변경.

부수 발견 (범위 밖, 별도 처리 대상):

- **날짜 필터 선재 버그:** 프론트는 `<input type="date">`의 `yyyy-MM-dd`를 그대로 전송하는데, 백엔드 `parseDateTime`은 `yyyy-MM-dd HH:mm:ss`를 기대 → 파싱 실패 시 null 반환 → 날짜 필터가 grid 검색·export 양쪽에서 조용히 드롭됨. 이번 export 기능이 만든 게 아니라 기존 grid도 동일(export는 grid와 일관되게 동작). 수정안: 프론트가 `00:00:00`/`23:59:59`를 붙이거나, 백엔드 파서가 date-only도 허용.
- **현황 export 키셋 + 곱셈 조인 잠재 위험(최종리뷰 finding A, follow-up):** 현황 export는 `user_index` 단일 키셋인데, 상세 쿼리가 `store`/`suggestion_user`를 `DISTINCT`/`GROUP BY` 없이 LEFT JOIN한다. 한 `user_index`가 여러 store/suggestion을 가지면 같은 키의 행이 여러 개 나오고, 그 중복 행이 5000행 배치 경계를 걸치면 다음 배치의 `user_index < :lastUserIndex`가 해당 유저를 통째로 제외 → 남은 중복 행이 유실될 수 있다. 현재 로컬 시드에선 `store`/`suggestion_user`가 비어 있어 1:1이라 미발생(B4에서 10099/10000 정확 일치로 확인). 그리드 조회(`findMemberAssetDetails`)도 동일한 비그룹 조인이라 export는 그리드와 동일 형태를 유지(plan의 "그리드 미러" 원칙)하기로 하고 수정은 보류. 근본 해결: 상세 쿼리를 `user_index` 기준 1:1로 접기(GROUP BY + `ANY_VALUE`) — count가 이미 distinct user 기준이라 의미도 일치. 내역 export는 유니크 PK(`userCmLogIndex`) 키셋이라 무관.

> **RESOLVED (2026-07-02):** 이후 light-export-query 리팩토링이 `store`/`suggestion_user`/`temporary_regular_master` 1:N 조인을 export 경로에서 전부 제거해 이 위험은 코드상 소멸했다. 현재 `findMemberAssetDetailsForExport`의 조인은 `users`/`user_cm`/`user_role`뿐(전부 1:1/N:1). 상세는 아래 "2026-07-02: 남은 백로그 3종 처리" 참고.

---

## 부록: 용어 정리 (대용량 다운로드 관련 · 직접 공부용)

이 절은 위 작업에서 쓴 개념을 면접/학습용으로 풀어둔 것. 코드보다 이 이해가 더 중요하다.

- **키셋(Keyset) / 커서(Cursor) 페이징:** "다음 페이지"를 페이지 번호가 아니라 마지막으로 본 행의 키로 지정하는 방식. `WHERE id < :lastId ORDER BY id DESC LIMIT N`. 매 페이지가 인덱스 범위 스캔이라 몇 페이지째든 상수시간. 단점: 임의 페이지("47페이지로 점프")가 안 됨 → 순차 순회(=export)에 최적.
- **OFFSET 페이징:** `LIMIT N OFFSET M`. DB가 앞의 M개 행을 실제로 읽고 버린 뒤 N개를 반환 → M이 커질수록(깊은 페이지) 선형으로 느려짐(사실상 O(M)). 임의 페이지 점프가 되니 그리드 UI엔 맞음. 100만 번째 페이지가 느린 근본 원인.
- **Late Materialization / Deferred Join(지연 조인):** 무거운 컬럼/조인을 먼저 다 끌고 오지 말고, ① 조건에 맞는 "후보 PK 목록"만 싸게 뽑은 뒤 ② 그 PK들로만 상세 컬럼/조인을 수행. 대량 LEFT JOIN 결과를 필터 전에 만드는 낭비를 줄임. 단, ①의 키 선택이 인덱스로 싸야 이득(=술어가 sargable해야 함).
- **Sargable(Search-ARGument-able) 술어:** 인덱스를 탈 수 있는 조건. `email LIKE 'kw%'`(접두 일치)나 `id = :x`는 sargable → 인덱스 범위 스캔. `email LIKE '%kw%'`(선행 와일드카드)나 `SUBSTRING_INDEX(email,'@',1) = :x`(컬럼에 함수 적용)는 non-sargable → 풀스캔. 이번엔 부분매칭(`%kw%`) 요구라 일부러 non-sargable을 감수함.
- **스트리밍(Streaming)의 본질:** 전체 결과를 메모리에 다 모아서 한 번에 주는 게 아니라, "조금 만들고 → 즉시 내보내고 → 버리고"를 반복. 최대 메모리 사용량이 전체 크기가 아니라 한 배치 크기(O(batch))로 고정됨. OOM 방지의 핵심.
- **StreamingResponseBody(Spring MVC):** 컨트롤러가 `byte[]`/객체를 반환하는 대신 `OutputStream`을 받아 직접 응답 스트림에 써 내려가는 반환 타입. 서버가 전체 응답을 버퍼링하지 않아 대용량 다운로드에 적합. 우리 `CsvExportWriter`가 이 스트림에 CSV를 흘려보냄.
- **ZipOutputStream / 고정행수 분할:** JDK 표준 zip 스트림. 파일당 100만 행이 차면 현재 엔트리를 닫고 `part_(n+1).csv` 엔트리를 열어 계속 씀 → 디스크/메모리에 전체를 모으지 않고 압축 스트리밍. 각 part는 자체 BOM+헤더를 가져 독립적으로 엑셀에서 열림.
- **UTF-8 BOM(Byte Order Mark, `EF BB BF`):** 파일 맨 앞 3바이트. 엑셀은 BOM이 없으면 CSV를 시스템 기본 인코딩으로 읽어 한글이 깨짐. BOM을 붙이면 UTF-8로 인식 → 한글 정상.
- **CSV vs XLSX / POI / XSSF / SXSSF:**
  - CSV: 순수 텍스트, 스트리밍 자연스럽고 행 한계 없음, 서식 없음.
  - Apache POI: 자바 엑셀 라이브러리. `XSSF`=xlsx를 메모리에 통째로(대용량 OOM 위험). `SXSSF`=스트리밍 xlsx, "슬라이딩 윈도우"(최근 N행만 힙에 두고 오래된 행은 임시 디스크로 flush)로 메모리 상수 유지. 서식이 꼭 필요할 때의 대안.
- **FULLTEXT ngram 인덱스 / Elasticsearch:** 부분매칭(`%kw%`)을 인덱스로 빠르게 하려면 n-gram 토크나이저 + 역색인이 필요(MySQL FULLTEXT ngram, ES의 analyzer가 같은 계열). 지금은 미도입 → contains 풀스캔 감수, 확장 경로로 남김.

### 2026-07-02: 진행도 문서 최신화

내 입력:

- 프로젝트 진행도와 문서를 최신화 요청.

정리:

- `member-asset-transaction-hardening-plan.md`의 Current Status를 2026-07-02 기준으로 갱신.
- 완료 항목을 지급/회수 lost update, 멱등성, 트랜잭션 롤백, 검색 병목, CSV/ZIP export로 재분류.
- 당시 남은 항목을 거래 내역 N+1 확인, 날짜 필터 파싱, 현황 export 1:N 조인 안정화, 부분매칭 검색 확장 경로로 분리.
- `docs/evidence/README.md`에 현재 evidence 상태와 후속 evidence 후보를 추가.

최종 판단:

- 현재 이력서/포트폴리오 메인 주제는 `회원 자산/거래 기능 안정화 및 고도화`로 유지한다.
- 검증 완료 항목은 이력서 후보에 포함 가능하다.
- 이 시점에는 거래 내역 N+1, 날짜 필터, 현황 export 1:N 조인 안정화를 검증 전 또는 후속 백로그로 두었다.
- 이후 2026-07-02 "남은 백로그 3종 처리"에서 위 3종은 모두 처리/검증 완료했다.

### 2026-07-02: CSV export 1M 성능 재측정 및 UI 상태 분리

내 입력:

- 1M 데이터 기준으로 CSV 다운로드가 실제로 끝나는지 확인하고, 다운로드 중 그리드 조회 화면이 가려지는 문제를 해결 요청.

변경:

- `StreamingResponseBody` 응답이 30초/10분 타임아웃에 걸리는 문제를 확인하고 MVC async timeout을 조정.
- Actuator metrics를 추가해 heap, Hikari active/pending, CPU, thread를 수집.
- 회원 자산 현황 CSV export에서 그리드 표시 컬럼 기준으로 컬럼을 축소하고, export 쿼리의 불필요한 store/temp/bank 계열 조회를 제거.
- export batch size를 `5000 -> 50000`으로 조정.
- 프론트의 회원 자산 현황/내역 화면에서 조회용 `loading`과 엑셀 다운로드용 `excelDownloading`을 분리해, 다운로드 중 DataGrid overlay가 기존 데이터를 가리지 않도록 수정.

검증:

```text
target: 회원 자산 현황 CSV 전체 다운로드
db_row_count: 1,000,000
http_code: 200
csv_data_rows: 1,000,000
time_starttransfer: 9.22s
time_total: 99.92s
file_size: 110.1MB
heap_peak: 627MB
hikari_active_max: 1
hikari_pending_max: 0
evidence: docs/evidence/2026-07-02-csv-export-1m-after-batch50000
```

최종 판단:

- 현재 병목은 커넥션풀 고갈이 아니다. Hikari pending은 0이고 active는 1로 유지된다.
- 이번 개선은 메모리 절감보다 처리량 개선 효과가 크다. 이전 10분 timeout/부분 CSV 상태에서 1M 전체 다운로드 완료 상태로 개선됐다.
- 더 줄이려면 다음 단계는 export 쿼리의 남은 조인/컬럼 비용 측정, batch size 추가 실험, 또는 비동기 export job으로 사용자 요청 점유 시간을 분리하는 방향이다.

### 2026-07-02: CSV export 쿼리 병목 분리 및 1M 재개선

내 입력:

- CSV 다운로드 시간을 더 줄이고 싶고, batch 로그를 파일로 남겨 직접 분석할 수 있게 요청.

AI 출력:

- batch별 `fetchMs/writeMs` 계측을 추가해 병목을 분리.
- `logs/tesseris.log` 파일 로그를 추가해 콘솔이 밀려도 `csv_export_batch`를 grep할 수 있게 제안.

문제/검증 지점:

- batch 로그에서 `writeMs`는 약 80ms 수준인데 `fetchMs`가 앞쪽 batch에서 8~9초로 큼.
- 실제 `findMemberAssetDetailsForExport`가 아직 그리드용 무거운 쿼리 형태를 유지해, CSV에 쓰지 않는 `store`, `user_bank`, `suggestion_user`, `temporary_regular_master` 조인을 수행하고 있었음.

검증:

```text
before batch sample:
batchNo=1 fetchMs=8880 writeMs=97
batchNo=2 fetchMs=9168 writeMs=87
batchNo=3 fetchMs=9431 writeMs=82

old EXPLAIN ANALYZE:
actual time=9805..9813ms
Table scan on user_tesseris rows=1,000,000
Sort: u.user_index DESC

new EXPLAIN ANALYZE:
actual time=4.52..423ms
Index scan on user_tesseris PRIMARY reverse
rows=50,000

after:
http_code=200
csv_data_rows=1,000,000
time_starttransfer=0.93s
time_total=14.35s
heap_peak=598.65MB
hikari_active_max=1
hikari_pending_max=0
batch_avg_fetch=630.55ms
batch_avg_write=67.8ms
```

최종 판단:

- CSV writer는 병목이 아니었다.
- 병목은 export 경로에서 그리드용 무거운 조인을 그대로 사용해 5만 행 LIMIT에도 100만 행 scan/sort가 발생한 점이었다.
- export 전용 쿼리를 CSV 표시 컬럼 기준으로 줄여 1M 다운로드 시간을 `99.92s -> 14.35s`로 줄였다.

증거:

- `docs/evidence/2026-07-02-csv-export-1m-light-export-query-after`

### 2026-07-02: CSV export batch size 300,000 실험

내 입력:

- 10초대 초반 진입 가능성을 확인하기 위해 batch size를 300,000으로 올려 재측정 요청.

검증:

```text
batch_size=300,000
http_code=200
csv_data_rows=1,000,000
time_starttransfer=4.35s
time_total=14.56s
heap_peak=1,621.93MB
hikari_active_max=1
hikari_pending_max=0

batch logs:
1: rows=300000 fetchMs=4022 writeMs=474 elapsedMs=4499
2: rows=300000 fetchMs=4197 writeMs=449 elapsedMs=9146
3: rows=300000 fetchMs=3240 writeMs=439 elapsedMs=12826
4: rows=100000 fetchMs=1238 writeMs=157 elapsedMs=14222
```

비교:

```text
batch 50,000: 14.35s, first byte 0.93s, heap 598.65MB
batch 300,000: 14.56s, first byte 4.35s, heap 1,621.93MB
```

최종 판단:

- 300,000 batch는 총 시간을 줄이지 못했고, 첫 응답 지연과 heap 사용량을 크게 악화시켰다.
- 로컬 8GB / Java heap 1GB 안쪽 기준에서는 채택하지 않는다.
- 이 시점의 임시 기준은 50,000 유지였다. 이후 30,000/10,000 추가 실험으로 최종 기준은 30,000으로 변경됐다.

증거:

- `docs/evidence/2026-07-02-csv-export-1m-batch300000-after`

### 2026-07-02: CSV export batch size 150,000 실험

내 입력:

- 300,000이 메모리 기준을 넘었으므로 중간값인 150,000으로 재측정 요청.
- yml의 Hibernate `default_batch_fetch_size`, `jdbc.batch_size`, `jdbc.fetch_size`가 이번 export에 영향을 주는지도 확인 요청.

검토:

- `default_batch_fetch_size`: JPA lazy 연관관계 batch fetch용. 현재 export는 native query + `List<Object[]>` + DTO 매핑이라 직접 영향 거의 없음.
- `jdbc.batch_size`: insert/update/delete 쓰기 batch용. CSV export는 읽기라 무관.
- `jdbc.fetch_size`: JDBC ResultSet fetch hint. 현재 export는 DB cursor streaming이 아니라 `LIMIT :batchSize` 쿼리 결과를 `List<Object[]>`로 materialize하므로, 실제 메모리/시간에는 `EXPORT_BATCH_SIZE`가 더 크게 작용.

검증:

```text
batch_size=150,000
http_code=200
csv_data_rows=1,000,000
time_starttransfer=9.01s
time_total=35.50s
heap_peak=914.54MB
hikari_active_max=1
hikari_pending_max=0

batch logs:
1: rows=150000 fetchMs=8676 writeMs=271 elapsedMs=8949
2: rows=150000 fetchMs=7433 writeMs=201 elapsedMs=16584
3: rows=150000 fetchMs=6030 writeMs=160 elapsedMs=22775
4: rows=150000 fetchMs=4672 writeMs=187 elapsedMs=27636
5: rows=150000 fetchMs=3633 writeMs=177 elapsedMs=31447
6: rows=150000 fetchMs=2473 writeMs=186 elapsedMs=34107
7: rows=100000 fetchMs=935 writeMs=116 elapsedMs=35159
```

비교:

```text
batch 50,000: 14.35s, first byte 0.93s, heap 598.65MB
batch 150,000: 35.50s, first byte 9.01s, heap 914.54MB
batch 300,000: 14.56s, first byte 4.35s, heap 1,621.93MB
```

최종 판단:

- 150,000 batch는 총 시간과 첫 응답을 모두 악화시켰다.
- 300,000보다 heap은 낮지만, 50,000보다 느리고 메모리도 더 많이 쓴다.
- 이 시점의 임시 기준은 50,000 유지였다. 이후 30,000/10,000 추가 실험으로 최종 기준은 30,000으로 변경됐다.

증거:

- `docs/evidence/2026-07-02-csv-export-1m-batch150000-after`

### 2026-07-02: CSV export batch size 30,000 재측정

내 입력:

- batch size를 30,000으로 변경하고 서버를 재시작했으니 같은 조건으로 다시 테스트 요청.

검증:

```text
batch_size=30,000
http_code=200
csv_data_rows=1,000,000
time_starttransfer=0.79s
time_total=12.68s
downloaded_size=110.10MB
heap_used_after=426.12MB
hikari_pending_after=0

batch metrics:
batches=34
total_fetch_ms=10,878
avg_fetch_ms=319.94
max_fetch_ms=468
total_write_ms=1,421
avg_write_ms=41.79
max_write_ms=54
last_elapsed_ms=12,339
```

비교:

```text
batch 30,000: 12.68s, first byte 0.79s, heap after 426.12MB
batch 50,000: 14.35s, first byte 0.93s, heap peak 598.65MB
batch 150,000: 35.50s, first byte 9.01s, heap peak 914.54MB
batch 300,000: 14.56s, first byte 4.35s, heap peak 1,621.93MB
```

최종 판단:

- 현재 로컬 1M 데이터 기준에서는 30,000 batch가 가장 빠르게 측정됐다.
- fetch 합계가 write 합계보다 훨씬 크므로, 병목은 CSV writer가 아니라 DB fetch 경로다.
- 큰 batch는 쿼리 횟수를 줄이지만, 한 번에 materialize되는 객체가 커져 첫 응답 지연과 heap 사용량을 악화시켰다.
- 현재 기준은 30,000 채택 후보로 두고, 10,000 추가 실험으로 최종 확인한다.

증거:

- `docs/evidence/2026-07-02-csv-export-1m-batch30000-after`

### 2026-07-02: CSV export batch size 10,000 실험 및 최종 정리

내 입력:

- batch size를 10,000으로 변경하고 서버를 재시작했으니, 30,000보다 나은지 같은 조건으로 재측정 요청.
- 최종 채택값은 30,000으로 두고, 최적화값을 찾기 위한 실험 기록은 메인 성과가 아니라 과정으로 정리 요청.

검증:

```text
batch_size=10,000
http_code=200
csv_data_rows=1,000,000
time_starttransfer=0.60s
time_total=16.16s
downloaded_size=110.10MB
heap_used_after=451.57MB
hikari_pending_after=0

batch metrics:
batches=100
total_fetch_ms=14,042
avg_fetch_ms=140.42
max_fetch_ms=276
total_write_ms=1,568
avg_write_ms=15.68
max_write_ms=59
last_elapsed_ms=15,736
```

최적화 탐색 결과:

```text
batch 10,000: 16.16s, first byte 0.60s, fetch 14,042ms, write 1,568ms
batch 30,000: 12.68s, first byte 0.79s, fetch 10,878ms, write 1,421ms
batch 50,000: 14.35s, first byte 0.93s, fetch 12,611ms, write 1,356ms
batch 150,000: 35.50s, first byte 9.01s
batch 300,000: 14.56s, first byte 4.35s
```

최종 판단:

- 10,000 batch는 첫 응답은 가장 빠르지만, 100번의 keyset query가 발생해 총 시간이 30,000보다 느리다.
- 150,000/300,000처럼 큰 batch는 한 번에 materialize되는 객체가 커져 첫 응답과 heap 사용량을 악화시킨다.
- 현재 로컬 1M 기준 최종 채택값은 `EXPORT_BATCH_SIZE=30,000`.
- 이력서/포트폴리오 메인 성과에는 batch size 탐색 전체를 전면에 두지 않고, "1M CSV 다운로드 99.92s -> 12.68s, 필터 정합성 및 Hikari pending 0 확인"을 중심으로 쓴다.
- 10초 이하 또는 즉시 반응을 목표로 하면 단순 batch 조정보다 DB fetch 경로 추가 개선, JDBC cursor streaming, 또는 비동기 export job으로 사용자 대기 방식을 분리하는 방향이 다음 설계 대상이다.

증거:

- `docs/evidence/csv-export-1m-metrics-summary.md`
- `docs/evidence/2026-07-02-csv-export-1m-batch10000-after`
- `docs/evidence/2026-07-02-csv-export-1m-batch30000-after`

### 2026-07-02: CSV export 추가 최적화 중단 결정 (DB 조인 floor 실측 근거)

내 입력:

- 다운로드 시간을 10초 이하로 더 줄일지 판단하기 전에, 현재 export 쿼리의 EXPLAIN과 남은 조인/컬럼 제거 가능성을 먼저 확인 요청.
- 실무에서는 이 정도 대용량 다운로드를 어떻게 처리하는지, 그리고 지금 상태로 멈추는 게 맞는지 질문.

검증 (EXPLAIN ANALYZE, 로컬 1M, 무필터 첫 배치 LIMIT 30000):

```text
-> Limit: 30000 (actual time=2.26..259 rows=30000)
  -> Nested loop left join (user_role) actual=..257
    -> Nested loop left join (user_cm)  actual=..250
      -> Nested loop inner join (users) actual=..157   ← 조인 비용 지배
        -> Index scan on u using PRIMARY (reverse) actual=0.937..27.9 rows=30000
        -> users  PK lookup loops=30000 (single-row)
      -> user_cm  PK lookup loops=30000 (single-row)
    -> user_role PK lookup loops=30000 (single-row, tiny)
```

DB 조인 floor (풀 1M, COUNT 래핑으로 클라이언트 전송 배제, 조인만 강제):

```text
SELECT COUNT(*) FROM ( <4-table join> ) x;  → real 7.17s
```

문제/검증 지점:

- 쿼리 자체는 이미 최적이다. filesort 없음(reverse PRIMARY index scan이 정렬을 대체), 전부 single-row PK 룩업.
- 남은 3개 조인(`users`/`user_cm`/`user_role`)은 모두 실제 CSV 컬럼을 공급한다(사용자ID·이름·전화=users, TS잔액=user_cm, 역할=user_role). SELECT의 나머지 12개 컬럼은 이미 NULL/0 상수라 더 뺄 것이 없다.
- 조인 floor 7.17s의 지배 요인은 `users` 조인 — 1M row를 varchar(36) UUID PK로 랜덤 조회. 캐시 비친화적 B-tree 랜덤 액세스.
- 현재 total 12.68s = DB 조인 floor 7s + 나머지 5.7s(34배치 `List<Object[]>` materialize + 1M행 JDBC 디코드 + 110MB 전송 + GC).

실무 대용량 다운로드 패턴 정리(면접 방어카드):

- 소규모(~수만): 동기 스트리밍(현재 방식, `StreamingResponseBody` + keyset). 대부분의 사내 어드민이 여기 머묾.
- 중대규모(수십만~수백만): **비동기 export job이 업계 표준**. `POST /exports`가 jobId만 즉시 반환 → 백그라운드 워커가 파일 생성 후 S3 적재 → 상태 폴링/알림 → presigned URL로 사용자가 스토리지에서 직접 다운로드. 요청/커넥션 점유를 분리해 톰캣 스레드·DB 커넥션을 오래 잡지 않고, LB/프록시 타임아웃과 무관해진다. (Stripe reports, GA export, 카드사 "이메일로 링크" 방식)
- 초대규모(수천만~): 읽기 복제본/웨어하우스(BigQuery·Redshift)로 ETL 후 Parquet export, 운영 DB 격리.
- 공통 디테일: 읽기 복제본으로 export 쿼리 격리, rate limit/큐, 조인을 미리 펼친 비정규화 flat 테이블, 대량 개인정보 추출 감사 로그.

최종 판단:

- **여기서 멈춘다.** cursor streaming(JDBC forward-only, `fetchSize=Integer.MIN_VALUE`)으로 34배치 materialize를 없애도 기대치는 12.68s → ~9-10s로 마진이 빠듯하고, DB 조인 floor 7s와 커넥션 점유(진짜 병목)는 그대로 남는다. 얻는 게 "숫자 2-3초"뿐이라 구현/롤백 리스크 대비 무의미 → 기각.
- sub-10s 또는 즉시 반응의 진짜 정답은 비동기 export job(요청/커넥션 점유 분리) + 읽기 복제본 + flat 테이블이다. 그러나 (1) 로컬에 S3 미보유(LocalStack/MinIO 목이라야 검증 가능), (2) Tesseris는 기존 팀 프로젝트이고 export는 이력서의 서브 스코프(메인은 지급/회수 정합성), (3) 마감(2026-07-08) 대비 비용 과다 → 확장 경로로만 문서화하고 구현은 보류한다.
- export 최종 상태: `EXPORT_BATCH_SIZE=30,000`, 1M 다운로드 99.92s → 12.68s, 필터 정합성 버그 수정, Hikari pending 0, heap peak 426MB. 이력서에는 batch 탐색 과정이 아니라 이 결과와 "재현→EXPLAIN→조인 경량화→재측정" 사이클을 중심으로 쓴다.

증거:

- 위 EXPLAIN ANALYZE / COUNT 래핑 실측(본 로그)
- `docs/evidence/csv-export-1m-metrics-summary.md`

### 2026-07-02: CSV export 컬럼을 그리드 기준 동적화 (registry 단일 소스)

내 입력:

- export 헤더/컬럼이 백엔드 하드코딩인데, 페이지마다 그리드가 보여주는 컬럼이 다르니 그걸 유동적으로 처리하고 싶다.
- 허용 컬럼 기준은 현재 그리드 표시 컬럼으로 한다.

AI 출력 / 설계:

- 프론트가 표시 컬럼의 field 목록(순서 = 출력 순서)을 보내고, 백엔드는 `Map<field, Column(헤더+값추출)>` registry로 해석하는 방식 제안.
- "동적"의 대상은 **컬럼 선택·순서**(프론트가 결정)이고, `field→값 추출 람다`는 네트워크로 보낼 수 없어 백엔드 코드로 남을 수밖에 없다. 이 map이 곧 허용 field 화이트리스트(보안) 역할을 한다.
- 컬럼 선택/순서/개수가 그리드와 1:1로 맞도록, 백엔드 registry가 프론트 그리드 변환을 충실히 재현한다(이메일 `@`앞 id만, 날짜 `yyyy-MM-dd`).

변경:

- 백엔드 `ExcelDownloadService`: 도메인별 registry(`ASSET_REGISTRY`/`ACCOUNT_REGISTRY`)를 **단일 소스**로. 헤더·값·화이트리스트·폴백을 이 map 하나가 담당. `resolveColumns(List<String> fields, registry)`는 요청 순서대로 조립하고 미등록 field는 skip, 비면 registry 전체로 폴백.
- 컨트롤러: `@RequestParam columns`를 받아 서비스로 전달.
- 프론트: 각 Table이 export 대상 field 배열을 `export const`로 노출, Form의 전체 다운로드 분기가 그 값을 파라미터로 전송.

문제/검증 지점 (되돌린 1차 시도):

- 처음엔 `columns`를 `[{field, header}]` **JSON 문자열**로 GET 쿼리에 실었는데, axios가 JSON의 `[ ] : ,`를 인코딩하지 않아 Tomcat이 `Invalid character found in the request target ... [`로 요청을 거부(RFC 3986 위반)했다.
- 라벨(한글 헤더)까지 URL에 실리는 것도 불필요. → 전송을 **field 키만 콤마로**(전부 ASCII: `?columns=email,name,...`) 바꾸고, 라벨은 백엔드 registry가 갖게 해 URL을 단순화하고 Tomcat 문제를 제거.
- 부수 효과: 그리드 컬럼 정의가 3곳(프론트 const + 백엔드 registry + 백엔드 하드코딩 default 리스트)에 흩어져 drift 위험이 있었는데, default 리스트와 `ColumnSpec`(JSON DTO)·ObjectMapper 파싱을 삭제하고 registry 하나로 합쳐 정의처를 1곳으로 줄였다.

최종 판단:

- export 컬럼의 **선택·순서·개수는 프론트 그리드가 결정**하고(동적), **라벨·값 추출·허용목록은 백엔드 registry가 단일 정의**(불가피한 서버 책임)한다.
- columns 미지정(직접 API 호출 등)이면 registry 전체를 순서대로 덤프(폴백).

검증 상태:

- 백엔드 `./gradlew.bat compileJava compileTestJava test` BUILD SUCCESSFUL. `CsvExportWriterTest` 2/2, `ExcelDownloadServiceTest`(순서 유지/미등록 skip/폴백/`emailId`·`dateOnly`) 4/4.
- 프론트 ESLint 0 error(기존 warning만). implementer(sonnet) 구현 → code-reviewer(opus) 정합성 리뷰(차단 0, 정합성 버그 0) → JSON→콤마 회귀 및 registry 통합은 직접 수정.
- 서버 재시작 후 브라우저에서 현황/내역 전체 다운로드 정상 동작 확인(사용자 테스트).

### 2026-07-02: CSV export 예외/엣지케이스 점검 (코드 감사)

내 입력:

- 다운로드 중 연결 끊김, 브라우저 강제 종료, 다른 페이지 이동 등 예외 상황이 어떻게 처리되는지 점검 요청.

점검 결과:

- **데이터 오염 위험 0:** `ExcelDownloadService`가 `@Transactional(readOnly = true)`. 스트리밍 전 구간이 읽기 전용이라 중간에 무엇이 터져도 롤백할 쓰기가 없다. 또한 이 읽기 tx가 34배치 keyset SELECT에 일관된 스냅샷을 제공해 배치 도중 타 쓰기와 무관하게 export 결과가 안정적이다.
- **연결 끊김/브라우저 종료:** 다음 write에서 Tomcat이 소켓 닫힘을 감지 → `OutputStream.write` IOException → `CsvExportWriter`가 전파 → 읽기 tx 종료, Hikari 커넥션 반환. 끊긴 뒤 최대 1배치만 더 fetch. 누수·오염 없음.
- **스트림 시작 前 에러(인증/파라미터/count 실패):** 응답 미커밋 → `AllExceptionHandler`가 JSON 500/401 → 프론트 `saveBlobResponse`가 content-type=json을 감지해 "다운로드 실패" 처리.
- **빈 결과:** BOM+헤더만(csv) 또는 헤더만 든 엔트리 1개(zip). 유효한 빈 파일.
- **async 타임아웃:** `spring.mvc.async.request-timeout=10m`. 1M≈13s라 여유.

알려진 한계 (희박/비치명, 확장 경로):

- **스트림 도중 예외 = 조용한 잘림:** 응답 커밋(200 text/csv) 이후 예외가 나면 `AllExceptionHandler`가 상태/바디를 못 바꿔 잘린 CSV가 200으로 전달되고, content-type이 여전히 csv라 프론트가 실패를 감지하지 못한다. 우리 extractor는 null-safe라 추출부에서 던질 일은 거의 없고 트리거는 DB/드라이버 오류 정도로 희박. 근본 해결(응답 말미 sentinel/rowcount footer 검증)은 과도 → 서버 로그 + 한계 문서화로 둔다.
- **SPA 페이지 이동 시 XHR 미취소:** 프론트에 AbortController가 없어 페이지를 떠나도 다운로드가 백그라운드로 계속되고 커넥션을 계속 점유한다. 개선안: export 요청에 AbortController를 달아 unmount 시 취소.
- **동시 다운로드 커넥션 점유:** 다운로드 1건이 Hikari 커넥션 1 + 읽기 tx 1을 전 구간 점유. 동시 N건 > 풀 크기면 대기(pending). 단건은 pending 0, 동시성 미검증 → 비동기 export job의 근거로 남김.

최종 판단:

- 현재 구조는 읽기 전용 + 연결 끊김 시 깨끗한 정리로 안전성은 확보됨. 남은 한계 3종은 희박하거나 비치명이며, 근본 해결은 비동기 export job 방향과 함께 확장 경로로 둔다.

### 2026-07-02: 남은 백로그 3종 처리 (날짜필터 / 내역 N+1 / 현황 export 1:N)

내 입력:

- 남은 작업을 날짜필터, 거래 내역 N+1, 현황 export 1:N 조인 3종으로 확정하고, 서브에이전트로 조사→구현→리뷰를 진행해 통합 요청.

진행 방식:

- 조사(explorer×3, sonnet) 병렬 → 구현(implementer, sonnet) → 리뷰(code-reviewer, opus). 셋 다 결과를 코드/EXPLAIN 근거로 검증.

#### 1. 날짜 필터 파싱 (실제 버그, 수정)

- 원인: `UserCmLogService.parseDateTime`가 strict `yyyy-MM-dd HH:mm:ss`만 파싱. 프론트 `<input type="date">`는 `yyyy-MM-dd`(시간 없음)를 보내 `DateTimeParseException` → catch 후 null 반환 → 날짜 조건절이 조용히 누락. grid 검색과 CSV/ZIP export가 같은 parser를 공유해 양쪽에서 필터가 드롭됐다.
- 수정: parser를 `parseStartDateTime`/`parseEndDateTime` + `parseDateTime(String, boolean endOfDay)`로 분리. full 포맷은 그대로, date-only는 start→`atStartOfDay()`(00:00:00) / end→`atTime(LocalTime.MAX)`(23:59:59.999999999). end를 하루 끝으로 잡아야 `<= :endDate`가 그날 전체를 포함한다(무조건 00:00:00로 하면 end 당일이 통째로 제외되는 오류). `searchUserCmLogs`/`findForExport`의 start/end 호출부를 각각 교체.
- 검증: reflection 기반 단위테스트(full/ date-only start·end 경계/null/garbage) 5개 통과. 리뷰(opus)에서 start·end 미스왑, 비교연산자 `>=`/`<=` 포함, 하위호환 확인.
- 현황(memberassetdetails)은 날짜 검색 필터 자체가 없어 무관.

#### 2. 거래 내역 N+1 (grid 없음, export 수정)

- grid 검색(`AjhUserCmLogSearchRepository.search`)은 `userIndexEventTrigger`/`Party`와 그 `usersId`(UserEntity)까지 두 홉을 `LEFT JOIN FETCH`로 다 초기화 → N+1 없음.
- export(`AjhUserCmLogRepository.findBySearchCriteriaWithLikeForExport`)는 첫 홉(`UserTesseris`)만 fetch하고 `usersId`(이메일/이름)는 미fetch → `convertToDto`가 행마다 `getUsersId().getEmail()/getName()`을 호출해 트리거/상대방 각각 lazy load = 행당 최대 2쿼리 N+1. 스트리밍 export라 행수만큼 증폭.
- 수정: export 쿼리에 `LEFT JOIN FETCH etu.usersId etuUser` + `LEFT JOIN FETCH epu.usersId epuUser` 추가하고 WHERE를 fetch 별칭(`etuUser.email` 등)으로 재작성 — grid search repo 패턴을 그대로 미러. 전부 to-one 연관이라 keyset `LIMIT` 페이지네이션과 안전.
- 검증: 리뷰(opus)에서 JPQL 유효성(별칭 선언·문법), LEFT 의미 보존(모든 fetch-별칭 WHERE 조건이 `:param IS NULL OR ...`로 가드되어 필터 부재 시 INNER로 퇴화하지 않음 → 행 누락 없음, `export rows == search totalElements` 불변식 유지), 타 쿼리 미변경 확인. JPQL은 컴파일타임 검증이 안 되므로 서버 기동/첫 호출 시 최종 확인 필요(작동 중인 search repo와 구조 동일).

#### 3. 현황 export 1:N 조인 (이미 해결, 코드 변경 없음)

- changelog "Finding A"(현황 export 키셋 + 곱셈 조인 중복행 유실 위험)는 이후 light-export-query 리팩토링에서 `store`/`suggestion_user`/`temporary_regular_master` 1:N 조인이 전부 제거되면서 코드상 소멸했다. 현재 `findMemberAssetDetailsForExport`의 조인은 `users`/`user_cm`/`user_role`뿐이고 전부 `user_index` 기준 1:1/N:1 lookup이며, 해당 컬럼들은 SELECT에서 NULL/상수 리터럴이다. `countForExport`도 유저 단위 단일 카운트라 keyset 단위와 일치한다.
- 조치: 코드 변경 없이 Finding A를 resolved로 표기.

반영 상태:

- 백엔드 `compileJava compileTestJava test` BUILD SUCCESSFUL. `UserCmLogServiceTest` 5/5, `CsvExportWriterTest` 2/2, `ExcelDownloadServiceTest` 4/4.
- 리뷰(opus) verdict clean(차단 0). 테스트 end 경계 오라클을 구현 표현(`LocalTime.MAX`) 대신 명시 상수로 강화.

라이브 검증 (서버 재시작 후 curl, 로컬 내역 100,150건):

```text
#1 날짜 검색 (POST /api/memberaccount/search)
  넓은 범위(2020-01-01..2030-01-01): HTTP 200, totalElements 100150
  불가능 범위(1990-01-01..1990-01-02): HTTP 200, totalElements 0
  필터 없음: 100150
  → date-only 필터가 실제 적용됨(예전이면 파싱 실패로 드롭돼 100150이 나왔을 범위가 0으로 나옴)

#2 내역 export (GET /api/common/exceldownload/memberaccount, columns=그리드 field)
  넓은 범위: HTTP 200, Content-Type text/csv, 데이터 100150행, 헤더=동적 컬럼(FROM 등급..발생일), JSON 에러 아님
  불가능 범위: HTTP 200, 0행
  → 재작성한 fetch-join JPQL이 런타임 파싱 통과(500 없음) = N+1 픽스 쿼리 유효

정합성: 같은 필터에서 search totalElements == export 데이터 행수 (100150 == 100150, 0 == 0)
  → LEFT JOIN FETCH가 param 가드로 INNER 퇴화하지 않아 행 누락 없음(불변식 유지)
```

- 3종 전부 코드·문서·커밋·라이브 검증 완료.

## Final Trace Snapshot (2026-07-02)

고도화 및 안정화 작업은 `재현 -> 원인 확인 -> 개선 -> 재측정 -> 문서화` 흐름으로 마감한다.

| area | before / problem | improvement | verification / result |
| --- | --- | --- | --- |
| 지급 lost update | `find -> modify -> save` 구조로 동시 지급 시 일부 증가분 유실 | UUID 기준 처리 + 원자적 UPDATE + 로그 INSERT 정리 | JMeter/DB after에서 잔액 유실 0 |
| 회수 lost update | 20건 성공/로그 20건인데 withdrawal 기대 -20000 -> 실제 -8000 | 회수도 원자적 UPDATE로 변경, 음수 허용 정책과 정합성 분리 | withdrawal -20000 정확히 반영, lost requests 0 |
| 트랜잭션 정합성 | 잔액 변경 후 로그 실패 시 부분 쓰기 위험 | 잔액 UPDATE와 로그 INSERT를 같은 `@Transactional` 경계로 유지 | 강제 실패 hook 검증: deposit/log 모두 롤백, hook 제거 |
| 멱등성 | 같은 논리 요청 재전송 시 중복 지급 가능 | `Idempotency-Key`, 별도 멱등 테이블, 요청 내용 검증값, TTL 24h | 같은 key 같은 요청은 1회 반영, 같은 key 다른 요청은 409 |
| 회원 자산 검색 | 1M 기준 count/list 병목, 불필요 조인과 무거운 count | Deferred Join/Late Materialization + QueryDSL 동적 count, `%keyword%` 정책 유지 | avg 4,887.74ms -> 21.56ms, p95 6,951ms -> 29ms |
| CSV/ZIP export | 기존 전체 다운로드 99.92s, timeout/대용량 위험, 3만건 제한 | `StreamingResponseBody`, keyset export, light query, batch 30,000, CSV/ZIP 분할 | 1M CSV 12.68s, first byte 0.79s, Hikari pending 0 |
| export 컬럼 정합성 | 백엔드 하드코딩 컬럼과 그리드 표시 컬럼 drift 위험 | 프론트는 field 순서 전달, 백엔드는 registry로 라벨/값/화이트리스트 단일화 | 현황/내역 전체 다운로드 정상, 그리드 기준 컬럼 출력 |
| 날짜 필터 | 프론트 date-only(`yyyy-MM-dd`)가 백엔드 strict parser에서 누락 | start/end parser 분리, date-only start=00:00:00/end=23:59:59.999999999 | 불가능 범위 검색/export 0행, 필터 실제 적용 확인 |
| 거래 내역 export N+1 | export 쿼리에서 `usersId` 미fetch로 행당 최대 2 lazy load 위험 | export JPQL에 두 홉 `usersId` fetch join 추가 | export 100,150행 HTTP 200, search totalElements == export rows |
| 현황 export 1:N 위험 | keyset export와 1:N 조인 곱셈 가능성 | light export query에서 `store`/`suggestion_user`/`temporary_regular_master` 제거 | 현재 조인은 `users`/`user_cm`/`user_role`만 남아 코드상 소멸 |

최종 포지셔닝:

```text
기존 팀 프로젝트의 회원 자산/거래 기능을 분석해 지급/회수 정합성, 멱등성, 조회 병목, 대용량 다운로드를 재현-개선-검증한 안정화 및 고도화 경험
```

남은 확장 경로:

- `%keyword%` 부분검색을 더 줄이려면 MySQL FULLTEXT ngram 또는 Elasticsearch 별도 설계.
- 1M export의 사용자 즉시 반응을 목표로 하면 동기 스트리밍 추가 튜닝보다 비동기 export job + 저장소/S3 + 상태조회 구조.
- 스트림 도중 예외 감지, SPA 이동 시 XHR 취소, 동시 다운로드 제한은 운영 확장 시 처리.

### 2026-07-03: 진행도 최신화

내 입력:

- 고도화 및 안정화 작업 완료 후 현재 진행도를 최신화 요청.

정리:

- `docs/member-asset-transaction-hardening-plan.md`의 Current Status를 2026-07-03 기준으로 갱신.
- `docs/evidence/README.md`의 Current Evidence Status를 2026-07-03 기준으로 갱신.
- 신규 기능 변경이나 신규 측정은 없다.
- 2026-07-02까지 완료된 구현/검증 결과를 현재 최종 상태로 유지한다.

최종 판단:

- Tesseris의 이력서/포트폴리오용 고도화 및 안정화 범위는 완료 상태다.
- 남은 항목은 구현 대상이 아니라 확장 경로(FULLTEXT/ES, 비동기 export job, 운영형 다운로드 예외 처리)로 둔다.

### 2026-10-04: 거래 내역 export 건수 조회 경로 분리

내 입력:

- export count 분리만 승인. 기존 검색 필터 정책, 지급/회수 및 멱등성은 변경하지 않는다.
- count는 목록 조회/DTO 매핑 없이 실행하고 호출자의 요청 객체를 변경하지 않아야 한다.
- 전용 `agent/export-count-query` 브랜치와 `be-export-count` worktree에서 구현/테스트/로컬 커밋만 수행한다. push/PR은 하지 않는다.

AI 출력 / 변경:

- `UserCmLogService`: 검색과 count가 기존 LIKE 정규화, 레거시 ID fallback, 날짜 시작/종료 경계를 같은 `normalizeSearchRequest`로 처리한다. `countForExport`에서 page/size 변경 및 목록 검색/DTO 매핑 호출을 제거했다.
- `AjhUserCmLogSearchRepository`: 기존 COUNT JPQL/WHERE 생성과 파라미터 바인딩을 재사용하는 count 전용 경로를 추가했다. 기존 LEFT JOIN 및 COUNT DISTINCT 구조, 양수 숫자 필터 적용 정책은 유지했다.
- `ExcelDownloadService`: count 요청 불변성 테스트 통과 후 `cloneFilter`를 제거했다. 동일 호출자 요청을 count에 전달하고 이후 배치 조회에도 원래 필터를 사용한다.
- 집중 회귀 테스트: `UserCmLogExportCountTest`, `AjhUserCmLogSearchRepositoryTest` 추가 및 `ExcelDownloadServiceTest` 확장.

문제/검증 지점:

- 변경 전 count는 `searchUserCmLogs(size=1)`를 통해 목록/참조 조회 및 DTO 변환까지 수행했고 호출자의 page/size를 변경했다.
- 변경 후 count는 repository의 COUNT 경로만 호출한다. 기존 레거시 ID fallback, 이메일 우선순위, 공백 처리, 날짜 경계, 역할/유형 인자 순서를 유지해야 한다.
- 음수 필터의 검색/export 목록 계약 차이는 이번 변경에서 수정하지 않는다. export 목록 쿼리와 배치 크기, CSV 컬럼/형식도 변경하지 않는다.

검증:

- 기본 샌드박스 실행은 Gradle wrapper 캐시 lock 디렉터리 생성 제한으로 실패했다: `Could not create parent directory for lock file ...gradle-8.12.1-bin.zip.lck`. 동일 명령의 권한 상승 실행으로 캐시 접근을 해결했다.
- 기본 Java 환경에서는 Java 17 toolchain 미탐지로 실패했다: `Cannot find a Java installation ... {languageVersion=17, ...}`. 해당 프로세스의 `JAVA_HOME=C:\jdk-17` 지정으로 해결했다. 저장소의 toolchain 설정은 변경하지 않았다.
- 1차: `compileJava compileTestJava test`에서 날짜 파서/서비스 count/repository 테스트 14개 통과 후 방어적 복제를 제거했다.
- 최종 실행 명령:

```powershell
$env:JAVA_HOME='C:\jdk-17'
.\gradlew.bat compileJava compileTestJava test --tests com.jakdang.labs.api.jihun.memberaccount.service.UserCmLogServiceTest --tests com.jakdang.labs.api.jihun.memberaccount.service.UserCmLogExportCountTest --tests com.jakdang.labs.api.jihun.memberaccount.repository.AjhUserCmLogSearchRepositoryTest --tests com.jakdang.labs.api.jihun.common.service.ExcelDownloadServiceTest --tests com.jakdang.labs.api.jihun.common.util.CsvExportWriterTest
```

- `BUILD SUCCESSFUL`. 최종 24개 테스트, 실패/오류 0: 서비스 count 5, repository 4, 기존 날짜 파서 5, 다운로드 서비스 8, CSV writer 2.
- 확인 범위: 성공/실패 시 요청 전체 필드 불변, count 경로에서 목록/참조 조회 미실행, 검색/count 정규화 인자 및 COUNT JPQL/바인딩 동등성, 기존 null/0/음수 필터 정책, CSV/ZIP 임계값, 동일 요청의 count 이후 배치 필터와 커서 전달.
- repository/도메인 조회는 mock 기반 단위 테스트다. 실제 DB의 JPQL 실행 결과나 실행 계획은 이번 검증에서 확인하지 않았다.
- 신규 1M 성능 측정, 라이브 DB/서버 검증은 하지 않았다. 목록 조회 제거는 코드 경로의 변경이며 실측 속도 개선 수치는 주장하지 않는다. 기존 1M 지표는 이번 변경의 효과를 측정한 값이 아니다.

최종 판단 / 반영 상태:

- 승인 범위인 count 책임 분리와 요청 비변경만 반영하고 관련 컴파일/집중 단위 테스트를 통과했다.
- 지급/회수, 멱등성, 음수 잔액 정책, 회원별 트랜잭션, export 목록 쿼리 최적화는 변경하지 않았다.

증거:

- `src/test/java/com/jakdang/labs/api/jihun/memberaccount/service/UserCmLogExportCountTest.java`
- `src/test/java/com/jakdang/labs/api/jihun/memberaccount/repository/AjhUserCmLogSearchRepositoryTest.java`
- `src/test/java/com/jakdang/labs/api/jihun/common/service/ExcelDownloadServiceTest.java`
- 전용 worktree의 `build/test-results/test/TEST-*.xml`, `build/reports/tests/test/index.html` (생성 결과, Git에 포함하지 않음).

### 2026-12-01: 결과 미확정 요청의 멱등 키 유지

내 입력:

- 문서는 "성공 후 키 교체"인데 코드는 실패·타임아웃에도 교체한다는 지적을 확인하고 수정 요청.

문제:

- `MemberAssetDetailsForm.jsx`가 응답 결과와 무관하게 제출 후 키를 교체했고, 모달을 열 때마다 새 키를 발급했다.
- 응답이 클라이언트에 도착하지 못했지만(연결 끊김, 게이트웨이 타임아웃 등) 서버는 커밋한 경우, 사용자가 다시 시도하면 새 키라 백엔드 멱등 검사를 통과해 중복 지급/회수가 된다.
- 첫 요청도 정상 처리라 잔액과 `user_cm_log`에 두 건이 모두 반영된다. 화면에는 첫 요청이 실패로 보여서 운영자가 내역을 확인하기 전에는 알 수 없다.

원인:

- "작업 완료"를 "응답 수신"으로 구현했다. 키 교체 기준은 "결과 확정"이어야 한다.

변경:

- 키를 모달이 아니라 결과 미확정 요청 `{signature, key}`에 묶는다. signature = 지급/회수 유형 + 요청 본문(회원 목록, 금액, 사유).
- 같은 내용으로 다시 제출하면 같은 키를 재사용한다. 내용이 다르면 별개 작업이므로 새 키를 쓴다.
- 결과 확정(성공, 409를 제외한 4xx)일 때만 키를 폐기한다. 응답 없음, 5xx, 409(처리 중)는 키를 유지하고 "같은 내용으로 다시 시도하면 중복 없이 처리" 안내를 띄운다.
- 모달이 제출 결과를 기다리고(`await`) 성공일 때만 닫힌다. 실패·미확정이면 입력과 회원 선택을 그대로 둬서, 같은 내용을 다시 입력하다 달라질 여지 없이 "지급" 버튼만 다시 누르면 된다. 처리 중에는 버튼을 비활성화한다.
- 백엔드 변경 없음. PROCESSING 선점 행은 지급과 같은 `@Transactional` 안에 있어 서버 실패 시 같이 롤백된다. 그래서 같은 키로 다시 보내도 서버가 실패했던 경우에는 재처리되고, 서버가 이미 커밋한 경우에는 "이미 처리된 요청"(SUCCEEDED)으로 흡수된다.

검증:

- `PaymentIdempotencyKey.test.jsx` 4개 추가(실제 모달로 입력·제출): 응답 없음, 502, 409 뒤에는 모달과 입력이 유지되고 재시도가 같은 키를 쓴다. 성공 시 모달이 닫히고, 성공·400 뒤 다음 제출은 새 키를 쓴다.
- 수정 전 코드에서는 재시도 3개가 실패하고 수정 후 통과한다. 기존 export 테스트를 포함해 26개 통과.
- API는 mock으로 대체했다. 실제 서버에서 타임아웃을 재현하는 검증은 하지 않았다.

### 2026-12-01: 지급/회수 코드 단순화 (동작 유지)

내 입력:

- 성능과 기능은 유지한 채 지급/회수 흐름을 단순화하고, 가능하면 성능도 개선 요청.

변경:

- 서비스(`AjgMemberAssetDetailsService`, 596 → 362줄): 거의 같은 코드였던 지급/회수 메서드 4개를 `processBulk(Operation, ...)` + `applyOne` 한 벌로 통합. `Operation` enum(PAYMENT/COLLECTION)이 거래 구분값과 잔액 방향을 정한다. enum 이름이 기존 operation_type 문자열과 같아서 저장된 멱등 기록·요청 지문과 호환된다.
- 미사용 변수(`transactionId`, `userIds`), 도달 불가 분기(결과 실패 분기, 서비스 내부 키리스 분기), 3중 예외 래핑 제거. 실패는 RuntimeException 그대로 전파되어 기존과 같이 전체 롤백된다.
- 리포지토리: 지급/회수 거래 로그 INSERT IGNORE·COUNT 쿼리를 구분값 파라미터로 통합(4개 → 2개).
- 방어 추가: SUCCEEDED 표시 UPDATE가 1행이 아니면 예외로 전체 롤백(키가 PROCESSING으로 남아 24h 재시도가 막히는 상황 방지).
- 컨트롤러(229 → 167줄): `/payment`·`/collection`의 복제된 검증/응답 코드를 `processTransaction` + `validate`로 통합. 응답 JSON 키는 유지. 실패 시 서버 로그(warn)를 남기도록 보강(기존엔 컨트롤러에서 로그 없이 400만 반환).
- 성능: 멱등 처리에서 요청당 DB 왕복 2회 감소. PROCESSING 선점 직후 엔티티 재조회(SELECT)를 없애고, 성공 표시는 엔티티 merge(SELECT + UPDATE) 대신 UNIQUE 키 조건 UPDATE 1회로 변경. 회원별 로그는 요청·사유 전체를 매번 찍던 INFO 로그를 요청당 1줄로 축소.

하지 않은 것:

- 회원별 쿼리를 묶는 set-based 일괄 INSERT/UPDATE는 하지 않았다. 관리자가 화면에서 고르는 인원 규모에서 이득이 작고, 회원별 중복 스킵/실패 판정이 복잡해져 정합성 위험이 커진다. 대량 일괄 지급이 필요해지면 검토한다.
- 전략 패턴/회원별 독립 트랜잭션은 여전히 미도입(enum 분기일 뿐 전략 패턴이 아니다).

검증:

- `AjgMemberAssetDetailsServiceTest` 15개 추가(리포지토리 mock): 지급/회수 정상 반영과 SUCCEEDED 표시, 같은 키 같은 요청 재전송 시 쓰기 없음, 같은 키 다른 요청 409, 처리 중 409, TTL 만료 재처리, 동시 선점 패배 후 재전송 처리, 회원 중복 스킵, 로그 기록 실패·잔액 갱신 실패 시 예외와 SUCCEEDED 미표시, 회수 쪽 회원 중복 스킵, 동시 선점 패배 후 재조회 실패 시 409, SUCCEEDED 표시 0행 시 예외, 요청 지문 형식 고정값 비교(기존 기록 호환), 빈 키 거부.
- 독립 코드 리뷰(opus)에서 잔액·로그·멱등·롤백 동작 차이 없음 확인. 지적 3건(성공 표시 0행 무시, 누락 분기 테스트, 지문 형식 고정 검증) 반영.
- jihun 패키지 테스트 39개 통과. 롤백 자체는 mock 테스트라 확인하지 못하고 예외 발생까지만 확인했다. 전체 컨텍스트 테스트(`NewBackendApplicationTests`)는 로컬 MySQL 미기동으로 실패하며 변경 전 코드에서도 동일하게 실패한다.
- 실제 DB에서의 SQL 실행·롤백·성능 수치는 이번에 측정하지 않았다. DB 왕복 감소는 코드 경로 기준이며 응답시간 개선 수치는 주장하지 않는다.

### 2026-12-01: 지급/회수 쿼리 실행계획 점검 + 중복 인덱스 제거

내 입력:

- 지급/회수 경로 쿼리 최적화 요청.

결과:

- 지급/회수 쿼리 5개 EXPLAIN 결과 전부 UNIQUE/PK 단건 조회(const, rows=1). 쿼리 수준 개선 여지 없음.
- 대신 `user_tesseris(user_role_index)` 중복 인덱스 발견: 엔티티 정의 `idx_user_tesseris_role`과 2026-06-29에 수동 생성한 `idx_user_role`이 같은 컬럼. 스키마 전체에서 중복은 이 1건.
- 수동 인덱스를 로컬 DB에서 제거. 인덱스 크기 97.7 → 82.2MB(−16%), 검색 실행계획·속도는 엔티티 인덱스로 동일, 2만 행 role UPDATE 237–291 → 197–229ms.
- 코드 변경 없음. 정식 인덱스는 엔티티 `@Index`가 계속 관리한다.

증거:

- `docs/evidence/2026-12-01-payment-query-explain/summary.md`
