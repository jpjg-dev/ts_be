# idempotency-fingerprint-after

## Goal

지급 API에서 같은 `Idempotency-Key`를 다른 요청 내용으로 재사용할 때 충돌로 차단되는지 검증한다.

2차 멱등성 개선의 핵심은 단순 중복 지급 방지를 넘어서, 같은 key 안에서 금액, 사유, 대상 회원 등이 바뀌었는지 확인하는 것이다.

## Change Under Test

- 별도 멱등성 테이블: `asset_transaction_idempotency`
- Unique key: `admin_user_id`, `operation_type`, `idempotency_key`
- 요청 내용 검증값: `operationType`, `amount`, `reason`, `adminUserId`, 정렬된 `members[].userId`
- 상태: `PROCESSING`, `SUCCEEDED`
- TTL: 24 hours

## Scenario

- API: `POST /api/memberassetdetails/payment`
- Header: `Idempotency-Key: idem-fingerprint-after-001`
- Target member: `00000000-0000-0000-0000-000000000002`
- Start balance: `deposit=100000`, `withdrawal=0`
- Request #1: `amount=1000`, `reason=idempotency-fingerprint-after`
- Request #2: `amount=5000`, `reason=idempotency-fingerprint-after`

## Expected

```text
request #1 = HTTP 200
request #2 = HTTP 409
deposit = 101000
payment_log_count = 1
payment_log_sum = 1000
idempotency status = SUCCEEDED
request_fingerprint length = 64
ttl_active = 1
```

## Result

IDEMPOTENCY FINGERPRINT FIXED.

| metric | expected | actual |
| --- | --- | --- |
| request #1 status | 200 | 200 |
| request #2 status | 409 | 409 |
| request #1 amount | 1000 | 1000 |
| request #2 amount | 5000 | 5000 |
| same `Idempotency-Key` | yes | yes |
| deposit | 101000 | 101000 |
| payment_log_count | 1 | 1 |
| payment_log_sum | 1000 | 1000 |
| payment_key_count | 1 | 1 |
| idempotency status | SUCCEEDED | SUCCEEDED |
| request_fingerprint length | 64 | 64 |
| ttl_active | 1 | 1 |

The first request was processed and marked `SUCCEEDED`. The second request reused the same `Idempotency-Key` with a different amount, so the server rejected it with `409 Conflict`. The balance and payment log were not updated by the second request.

## Evidence Files

- `request-1.json`
- `response-1.json`
- `response-1-status.txt`
- `request-2-different-amount.json`
- `response-2-different-amount.json`
- `response-2-different-amount-status.txt`
- `verify-result.txt`
- `run-command.txt`

## Portfolio Note

사진 증거는 1차 개선의 before/after를 보여주고, 이 evidence는 2차 개선인 "같은 key + 다른 요청 내용 차단"을 보여준다.
