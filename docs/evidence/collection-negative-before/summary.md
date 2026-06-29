# collection-before

## Goal

기존 회수 로직의 동시 요청 lost update 여부를 확인한다.

초기 계획은 음수 잔액 방지였지만, 도메인 정책상 가상화폐/포인트의 음수 잔액은 허용될 수 있다. 따라서 이 before 테스트의 판정 기준은 "음수 여부"가 아니라 "성공 응답 수, 로그 건수, 잔액 반영 수가 일치하는지"로 둔다.

## Current Code

- API: `POST /api/memberassetdetails/collection`
- Controller: 단일 요청(`memberId`)과 다중 요청(`members[]`)을 모두 받는 호환 구조
- Service:
  - `processCollection`
  - `processBulkCollection`
  - `processBulkCollectionWithFullTransaction`
- Balance update: `findById -> currentWithdrawal - amount -> save`
- Log insert: `createCollectionLog`

## Scenario

- Member: `user_index = 2`
- Start balance: `deposit=100000`, `withdrawal=0`, `current_cm=100000`
- Threads: 20
- Ramp-up: 1s
- Loop: 1
- Amount per request: 1000
- Expected withdrawal delta: `-20000`
- Expected current_cm: `80000`
- reason: `jmeter-collection-before`

## Result

LOST UPDATE REPRODUCED.

| metric | expected | actual |
| --- | --- | --- |
| HTTP 200 | 20 | 20 |
| error | 0 | 0 |
| withdrawal delta | -20000 | -8000 |
| reflected requests | 20 | 8 |
| lost requests | 0 | 12 |
| current_cm | 80000 | 92000 |
| log_count | 20 | 20 |
| log_sum | 20000 | 20000 |
| elapsed avg | - | 258.95ms |
| p95 | - | 592.65ms |

20 success responses and 20 log rows were recorded, but the balance only reflected 8 requests. This is the same lost-update pattern as payment before: the application reads the current withdrawal value, mutates it in memory, then saves it under concurrent requests.

## Evidence Files

- `test-plan.jmx`
- `result.jtl`
- `html-report/`
- `verify.sql`
- `verify-result.txt`

## Next Fix Direction

- Keep negative balance allowed as a domain policy.
- Remove single/bulk split at the public service flow: always accept a list, where one member is just a list of size 1.
- Remove `currentCmHeld` from request processing.
- Replace `find -> modify -> save` with atomic update:

```sql
UPDATE user_cm
SET user_cm_withdrawal = COALESCE(user_cm_withdrawal, 0) - :amount
WHERE user_cm_index = :memberId
```

- After improvement, rerun the same JMeter scenario and expect `withdrawal=-20000`, `current_cm=80000`, `log_count=20`, `log_sum=20000`.
