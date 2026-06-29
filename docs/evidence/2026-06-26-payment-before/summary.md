# payment-before

## Goal

기존 회원 자산 지급 로직의 동시 요청 lost update 여부를 확인한다.

## Scenario

- API: `POST /api/memberassetdetails/payment`
- Member: `user_index = 2`
- Threads: 20
- Ramp-up: 1 second
- Loop: 1
- Amount per request: 1000
- Expected deposit delta: 20000

## Environment

- Spring Boot: local host, port 19091
- MySQL: Docker `tesseris-mysql`, host port 33006
- JMeter: Docker CLI

## Before Baseline

```text
user_cm_index=2
user_cm_deposit=100000
user_cm_withdrawal=0
current_cm=100000
```

## Result

LOST UPDATE REPRODUCED (re-run 2026-06-26 after token fix).

| metric | expected | actual |
| --- | --- | --- |
| HTTP 200 | 20 | 20 |
| error | 0 | 0 |
| deposit delta | 20000 | 16000 |
| lost | 0 | 4000 (4 updates) |
| log_count | 20 | 20 |
| log_sum | 20000 | 20000 |

before: deposit=100000 / after: deposit=116000.

20 success responses and 20 log rows (sum 20000), but balance only +16000. The
log-vs-balance mismatch is the lost-update signature. Cause: `find -> modify ->
save` across 20 concurrent transactions with no atomic UPDATE / locking. Fix
target = Phase 2 atomic UPDATE.

### First attempt (failed)

First Docker JMeter attempt returned 401 for all 20 requests because the
`authToken` JMeter property was passed as the literal string `$token`. Fixed by
quoting `-JauthToken=$token` in PowerShell and minting a real HS256 access token
(claims: category=access, role=ROLE_ADMIN, userId of a seeded user) signed with
the local JWT secret.

## Evidence Files

- `test-plan.jmx`
- `result.jtl`
- `html-report/`
- `run-command.txt`
- `row-count.sql`
- `row-count-result.txt`
- `verify.sql`
- `verify-result.txt`
