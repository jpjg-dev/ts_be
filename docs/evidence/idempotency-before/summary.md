# idempotency-payment-before

## Goal

지급 API에서 같은 논리 요청이 중복 전송될 때 1회만 반영되는지 확인한다.

이번 정책 결정:

- 대상: 지급(`/api/memberassetdetails/payment`) 먼저 검증
- 멱등 키 전달 위치: HTTP header
- 지급/회수 멱등성은 각각 분리해서 본다
- DB 컬럼/unique index 추가 허용

## Scenario

- API: `POST /api/memberassetdetails/payment`
- Header: `Idempotency-Key: idem-payment-before-001`
- Body: `members[].userId`, `amount=1000`, `reason=idempotency-payment-before`
- Same request count: 2
- Start balance: `deposit=100000`, `withdrawal=0`

## Expected Policy

같은 `Idempotency-Key`를 가진 같은 지급 요청은 1회만 반영되어야 한다.

```text
expected deposit delta = 1000
expected payment_log_count = 1
```

## Result

IDEMPOTENCY MISSING.

| metric | expected | actual |
| --- | --- | --- |
| request count | 2 | 2 |
| same `Idempotency-Key` | yes | yes |
| HTTP 200 | 1 or 2 with duplicate response | 2 |
| deposit delta | 1000 | 2000 |
| payment_log_count | 1 | 2 |
| payment_log_sum | 1000 | 2000 |

Both requests returned success and both were applied. The current code ignores the `Idempotency-Key` header, so retry/double-click can duplicate payment.

## Capture Points

Before 캡처:

- `request-1.json`, `response-1.json`
- `request-2.json`, `response-2.json`
- `verify-result.txt` (`deposit=102000`, `payment_log_count=2`, `payment_log_sum=2000`)

After 캡처:

- 같은 키로 2회 요청했을 때 두 번째 요청이 중복 처리되지 않는 응답
- `verify-result.txt`에서 deposit delta 1000, log_count 1 확인
