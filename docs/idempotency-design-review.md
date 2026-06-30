# Idempotency Design Review

## Context

이 문서는 `회원 자산 지급/회수` 기능의 멱등성 설계를 정리한다.

처음 목표는 관리자 화면에서 같은 지급/회수 요청이 더블클릭, 네트워크 재시도, 브라우저 재전송 등으로 중복 반영되는 문제를 막는 것이었다.

기존 검증 결과:

```text
API: POST /api/memberassetdetails/payment
Header: Idempotency-Key: idem-payment-before-001
same request count: 2
amount: 1000
start: deposit=100000
actual deposit: 102000
payment_log_count: 2
```

판단:

- 기존 구현은 `Idempotency-Key`를 사용하지 않아 같은 논리 요청이 2회 반영됐다.
- 잔액과 거래 로그가 모두 중복 생성되어 사용자 자산 정합성에 직접 영향을 줄 수 있었다.

증거:

- `docs/evidence/idempotency-before/summary.md`
- `docs/evidence/2026-06-29-idempotency-payment-after/summary.md`

## Current 1st Design

현재 1차 구현은 `user_cm_log.payment_idempotency_key`와 unique index를 사용한다.

```sql
CREATE UNIQUE INDEX uk_user_cm_log_payment_idempotency
ON user_cm_log (user_cm_log_payment_index, user_index_event_party, payment_idempotency_key);
```

처리 흐름:

```text
1. 요청에서 Idempotency-Key header를 받는다.
2. key가 있으면 거래 로그를 INSERT IGNORE로 먼저 기록한다.
3. INSERT 성공이면 잔액 atomic UPDATE를 수행한다.
4. INSERT 0건이고 기존 key 로그가 있으면 이미 처리된 요청으로 보고 잔액 UPDATE를 스킵한다.
5. 로그 INSERT와 잔액 UPDATE는 같은 @Transactional 경계 안에서 수행한다.
```

1차 검증 조건:

| 조건 | 호출 | 응답 | 로그행 | 결과 |
| --- | --- | --- | --- | --- |
| 더블클릭 | 같은 키 A 지급 2번 | 1차 처리 완료 / 2차 이미 처리된 요청 | 1행 | 1번만 반영 |
| 재지급 | 다른 키 B 지급 | 처리 완료 | 1행 | 새 지급 인정 |
| 지급 후 회수 | 키 C 지급 + 같은 키 C 회수 | 둘 다 처리 완료 | 지급/회수 각 1행 | 지급/회수 독립 처리 |

판단:

- 더블클릭/재시도 방지 목적은 1차 구현으로 달성했다.
- 지급과 회수는 `user_cm_log_payment_index`가 달라 독립 멱등성으로 처리된다.
- 로그 INSERT와 잔액 UPDATE가 같은 트랜잭션 안에 있어 잔액만 바뀌거나 로그만 남는 부분 쓰기 위험은 줄었다.

## Transaction Boundary

`processBulkPaymentWithFullTransaction`과 `processBulkCollectionWithFullTransaction`은 `@Transactional` 경계 안에서 회원별 `processPayment`/`processCollection`을 호출한다.

따라서 다음 두 작업은 같은 트랜잭션 안에 묶인다.

```text
1. user_cm_log INSERT
2. user_cm atomic UPDATE
```

중간에 예외가 발생하면 둘 다 롤백된다.

동시 요청에서 같은 key가 경합하는 경우:

```text
1. 첫 번째 요청이 unique key를 가진 log INSERT를 시도한다.
2. 두 번째 요청은 같은 unique key INSERT에서 대기하거나 실패한다.
3. 첫 번째 요청이 commit되면 두 번째 요청은 중복 요청으로 판단된다.
4. 첫 번째 요청이 rollback되면 두 번째 요청은 새 요청으로 처리될 수 있다.
```

판단:

- DB unique index가 동시성 제어의 핵심이다.
- 애플리케이션 레벨의 선조회 후 INSERT 방식보다 DB 제약을 먼저 사용하는 방식이 안전하다.

## Remaining Problem

1차 구현의 가장 큰 한계는 `Idempotency-Key`만 보고 기존 요청과 현재 요청이 같은지 판단한다는 점이다.

현재는 다음 요청들이 구분되지 않는다.

```text
key=A, amount=1000, members=[user1]
key=A, amount=5000, members=[user1]
```

둘은 다른 요청이지만 현재 구현에서는 두 번째 요청이 "이미 처리된 요청"으로 스킵될 수 있다.

핵심 문제:

```text
같은 Idempotency-Key가 들어왔을 때
기존 요청과 현재 요청의 payload가 같은지 검증하지 않는다.
```

이 문제에서 파생되는 엣지케이스:

| 엣지케이스 | 예시 | 현재 위험 |
| --- | --- | --- |
| 같은 key + 다른 금액 | 1000 지급 후 같은 key로 5000 지급 | 5000 요청이 이미 처리된 것처럼 보일 수 있음 |
| 같은 key + 다른 사유 | 이벤트 지급 후 같은 key로 보상 지급 | 요청 의도가 달라도 스킵될 수 있음 |
| 같은 key + 다른 회원 목록 | members=[A] 후 members=[A,B] | 일부 회원만 새로 처리될 수 있음 |
| bulk 일부 중복 | members=[A,B,C] 후 members=[B,C,D] | D만 새로 처리되는 혼합 결과 가능 |
| 같은 key + 다른 관리자 | admin1 지급 후 admin2가 같은 key 사용 | 같은 회원이면 충돌하거나 스킵될 수 있음 |

결론:

- 현재 구현은 "중복 클릭 방지" 수준은 만족한다.
- 하지만 이력서에서 멱등성 설계를 강조하려면 "같은 key의 다른 payload 재사용"까지 막는 것이 더 설득력 있다.

## Fingerprint Design

Fingerprint는 요청 내용을 정규화해서 만든 "요청 지문"이다.

`Idempotency-Key`는 요청을 찾기 위한 키이고, `request_fingerprint`는 그 키로 들어온 요청 내용이 실제로 같은지 확인하는 값이다.

예시 입력:

```text
operationType = PAYMENT
amount = 1000
reason = 이벤트 지급
adminUserId = admin-1
members = [user-2, user-1]
```

정규화:

```text
operationType = PAYMENT
amount = 1000
reason = 이벤트 지급
adminUserId = admin-1
members = [user-1, user-2]
```

fingerprint source:

```text
PAYMENT|1000|이벤트 지급|admin-1|user-1,user-2
```

hash:

```text
SHA-256(fingerprint source)
```

판단 규칙:

| 조건 | 처리 |
| --- | --- |
| 같은 key + 같은 fingerprint + TTL 이내 | 같은 요청 재시도. 잔액 변경 없이 기존 결과 반환 |
| 같은 key + 다른 fingerprint + TTL 이내 | 같은 key를 다른 요청에 재사용. 충돌 응답 |
| key 없음 | 정책에 따라 허용 또는 400. 현재는 하위 호환을 위해 허용 가능 |
| TTL 만료 후 같은 key | 새 요청으로 처리 가능 |

## Applied Table

`user_cm_log`만으로 멱등성을 처리하면 회원별 로그 단위로 쪼개진다. bulk 요청 전체를 하나의 논리 요청으로 다루려면 별도 멱등 요청 테이블이 더 명확하다.

```sql
CREATE TABLE asset_transaction_idempotency (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    idempotency_key VARCHAR(100) NOT NULL,
    operation_type VARCHAR(20) NOT NULL,
    admin_user_id VARCHAR(36) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL,
    response_message VARCHAR(255),
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    expires_at DATETIME NOT NULL,
    UNIQUE KEY uk_asset_tx_idempotency (
        admin_user_id,
        operation_type,
        idempotency_key
    )
);
```

적용 파일:

- `src/main/java/com/jakdang/labs/entity/AssetTransactionIdempotency.java`
- `src/main/java/com/jakdang/labs/api/jihun/memberassetdetails/repository/AssetTransactionIdempotencyRepository.java`

상태 예시:

```text
PROCESSING
SUCCEEDED
FAILED
```

현재 구현:

- 신규 key는 `PROCESSING`으로 선점한다.
- 지급/회수 처리가 성공하면 `SUCCEEDED`로 변경한다.
- 처리 실패 시 같은 트랜잭션이 롤백되므로 멱등 row도 함께 롤백된다.
- `FAILED`는 상태 모델에는 남겨둘 수 있지만 현재 1차 구현에서는 사용하지 않는다.

## Applied Flow

신규 요청:

```text
1. operationType, amount, reason, adminUserId, members를 정규화한다.
2. request_fingerprint를 생성한다.
3. asset_transaction_idempotency에 INSERT IGNORE를 시도한다.
4. INSERT 성공이면 지급/회수 처리를 진행한다.
5. 처리 성공 후 status=SUCCEEDED로 변경한다.
```

중복 요청:

```text
1. unique key 충돌이 발생한다.
2. 기존 idempotency row를 조회한다.
3. 기존 request_fingerprint와 현재 request_fingerprint를 비교한다.
4. 같으면 같은 요청 재시도로 판단한다.
5. 다르면 같은 key를 다른 요청에 재사용한 것으로 보고 충돌 응답을 반환한다.
```

권장 응답:

```text
같은 key + 같은 fingerprint + SUCCEEDED: 200 OK, 이미 처리된 요청
같은 key + 다른 fingerprint: 409 Conflict 또는 422 Unprocessable Content
같은 key + 같은 fingerprint + PROCESSING: 409 Conflict
```

IETF Idempotency-Key draft는 다른 payload에 key를 재사용한 경우 `422`, 기존 요청이 처리 중인 경우 `409`를 예시로 든다. 프로젝트 내부 API에서는 클라이언트 구현 단순성을 위해 둘 다 `409 Conflict`로 통일할 수도 있다.

현재 구현은 내부 관리자 API 단순성을 위해 다음 두 경우를 `409 Conflict`로 통일한다.

```text
1. 같은 key + 다른 fingerprint
2. 같은 key + 같은 fingerprint + PROCESSING
```

## TTL Decision

멱등성 row는 거래 감사 로그가 아니라 중복 요청 방지를 위한 임시 제어 데이터다.

`user_cm_log`는 감사/거래 이력으로 보관하고, `asset_transaction_idempotency`는 TTL 이후 정리한다.

후보:

| TTL | 장점 | 단점 |
| --- | --- | --- |
| 1시간 | 테이블 증가 최소화 | 다음날 재시도/늦은 네트워크 재전송 방어 약함 |
| 24시간 | 대부분의 재시도/더블클릭/운영자 재전송 커버, 설명 쉬움 | 하루치 key 저장 필요 |
| 72시간 | 긴 운영 재시도까지 커버 | 저장량 증가, key 재사용 제한 기간 증가 |

결정:

```text
기본 TTL은 24시간으로 둔다.
```

이유:

- 내부 관리자 지급/회수는 중복 클릭이나 네트워크 재시도가 대부분 수초~수분 안에 발생한다.
- 하루 단위로 운영자가 같은 작업을 다시 확인하거나 재시도할 가능성까지 커버할 수 있다.
- 외부 결제 승인처럼 장기 보존할 필요는 낮다.
- 감사 이력은 `user_cm_log`가 담당하므로 멱등 테이블을 오래 유지할 이유가 작다.

정리 정책:

```text
SUCCEEDED/FAILED 상태이고 expires_at < NOW()인 row는 배치로 삭제 가능.
PROCESSING 상태가 오래 남으면 장애/중단으로 보고 별도 확인 대상.
```

## Trade-Offs

### user_cm_log unique만 사용하는 방식

장점:

- 구현이 작다.
- 기존 로그 테이블만 이용한다.
- 더블클릭 방지는 빠르게 해결된다.

단점:

- bulk 요청 전체의 fingerprint를 저장하기 어렵다.
- 같은 key의 다른 payload를 구분하지 못한다.
- `INSERT IGNORE`가 중복 외 원인을 흐릴 수 있다.

### 별도 idempotency 테이블 사용하는 방식

장점:

- 요청 전체 단위로 멱등성을 다룰 수 있다.
- fingerprint, status, TTL, response를 명확히 저장할 수 있다.
- 같은 key + 다른 payload를 충돌로 막을 수 있다.
- 이력서/면접에서 설계 의도를 설명하기 쉽다.

단점:

- 테이블과 처리 흐름이 추가된다.
- 상태 전이(`PROCESSING`, `SUCCEEDED`, `FAILED`)를 관리해야 한다.
- 정리 배치가 필요하다.

최종 판단:

- 1차 구현은 `user_cm_log` unique로 더블클릭 방지까지 달성했다.
- 2차 고도화로 별도 idempotency 테이블 + fingerprint + TTL을 적용했다.
- API 실측 증거는 별도 evidence 폴더로 남겼다.

## Why This Matters

회원 자산 지급/회수는 같은 요청이 중복 반영되면 사용자 잔액과 거래 로그가 모두 틀어진다.

멱등성은 단순히 "중복을 막는 기능"이 아니라 다음을 보장하기 위한 설계다.

```text
1. 같은 요청의 재시도는 안전해야 한다.
2. 다른 요청을 같은 key로 보내면 막아야 한다.
3. 처리 도중 실패해도 잔액과 로그가 부분 반영되면 안 된다.
4. 동시 요청에서도 DB 제약으로 일관성이 유지되어야 한다.
5. key 보관 기간은 정책으로 정의되어야 한다.
```

이력서 표현 후보:

```text
관리자 회원 자산 지급/회수 API에 Idempotency-Key 기반 중복 요청 방지를 적용하고,
요청 내용 검증값과 TTL 정책을 설계해 동일 요청 재시도는 안전하게 무시하고
동일 key의 다른 요청은 충돌로 차단하도록 개선했다.
```

주의:

- 위 문장은 요청 내용 검증값/TTL 구현과 API 검증이 끝났으므로 사용할 수 있다.
- 다만 실제 현금 결제가 아니므로 "중복 결제"가 아니라 "내부 포인트 중복 지급/회수"로 표현한다.

구현 상태:

```text
code: implemented
compile/test: ./gradlew.bat test passed
api evidence: docs/evidence/2026-06-30-idempotency-fingerprint-after/summary.md
result: same key + different amount returned HTTP 409, balance/log unchanged after first request
```

## References

- Stripe Docs: Idempotent requests  
  https://docs.stripe.com/api/idempotent_requests
- IETF HTTPAPI Draft: The Idempotency-Key HTTP Header Field  
  https://datatracker.ietf.org/doc/html/draft-ietf-httpapi-idempotency-key-header-07
