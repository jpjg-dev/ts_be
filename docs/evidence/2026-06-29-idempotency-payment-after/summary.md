# idempotency-payment-after

## Goal

지급 API에 header 기반 idempotency key를 적용한 뒤, 같은 논리 요청이 중복 반영되지 않는지 검증한다.

## Change Under Test

- Header: `Idempotency-Key`
- DB: `user_cm_log.payment_idempotency_key`
- Unique index:

```sql
CREATE UNIQUE INDEX uk_user_cm_log_payment_idempotency
ON user_cm_log (user_cm_log_payment_index, user_index_event_party, payment_idempotency_key);
```

- 지급 처리 순서:
  1. idempotency key가 있으면 로그를 `INSERT IGNORE`
  2. 이미 같은 키의 지급 로그가 있으면 잔액 UPDATE 스킵
  3. 새 키면 잔액 atomic UPDATE 수행

## Scenario

- API: `POST /api/memberassetdetails/payment`
- Header: `Idempotency-Key: idem-payment-after-001`
- Body: `members[].userId`, `amount=1000`, `reason=idempotency-payment-after`
- Same request count: 2
- Start balance: `deposit=100000`, `withdrawal=0`

## Expected

```text
deposit = 101000
payment_log_count = 1
payment_log_sum = 1000
key_count = 1
```

## Result

IDEMPOTENCY FIXED.

| metric | expected | actual |
| --- | --- | --- |
| request count | 2 | 2 |
| same `Idempotency-Key` | yes | yes |
| HTTP 200 | 2 | 2 |
| first response | 처리 완료 | 처리 완료 |
| second response | 이미 처리된 요청 | 이미 처리된 요청 |
| deposit | 101000 | 101000 |
| payment_log_count | 1 | 1 |
| payment_log_sum | 1000 | 1000 |
| key_count | 1 | 1 |

The first request created the payment log and updated the balance. The second request used the same `Idempotency-Key`, found the existing log, and skipped the balance update.

## Capture Points

- `request-1.json`, `response-1.json`
- `request-2.json`, `response-2.json`
- `verify-result.txt`
