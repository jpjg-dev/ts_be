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
- 남은 항목을 거래 내역 N+1 확인, 날짜 필터 파싱, 현황 export 1:N 조인 안정화, 부분매칭 검색 확장 경로로 분리.
- `docs/evidence/README.md`에 현재 evidence 상태와 후속 evidence 후보를 추가.

최종 판단:

- 현재 이력서/포트폴리오 메인 주제는 `회원 자산/거래 기능 안정화 및 고도화`로 유지한다.
- 검증 완료 항목은 이력서 후보에 포함 가능하다.
- 거래 내역 N+1, 날짜 필터, 현황 export 1:N 조인 안정화는 아직 검증 전 또는 후속 백로그로 둔다.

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
