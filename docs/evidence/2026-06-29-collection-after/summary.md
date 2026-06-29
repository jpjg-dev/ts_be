# collection-after

## Goal

회수 로직을 atomic UPDATE로 개선한 뒤, before와 같은 조건으로 동시 요청 lost update가 사라졌는지 검증한다.

음수 잔액은 도메인 정책상 허용한다. 따라서 합격 기준은 음수 방지가 아니라 성공 응답 수, 로그 건수, 잔액 반영 수의 일치다.

## Change Under Test

- `/collection` 요청 구조를 `members[].userId`, `amount`, `reason`으로 통합.
- 기존 단일 요청 호환 필드인 `memberId`, `currentCmHeld` 제거.
- `processCollection`: `find -> modify -> save` 제거.
- 회수 잔액 변경을 atomic UPDATE로 변경:

```sql
UPDATE user_cm cm
JOIN user_tesseris ut ON cm.user_cm_index = ut.user_index
SET cm.user_cm_withdrawal = COALESCE(cm.user_cm_withdrawal, 0) - :amount
WHERE ut.users_id = :userId
```

- 회수 로그 저장도 native INSERT로 변경.

## Scenario

- API: `POST /api/memberassetdetails/collection`
- Member: `user_index = 2` (userId `00000000-0000-0000-0000-000000000002`)
- Start balance: `deposit=100000`, `withdrawal=0`, `current_cm=100000`
- Threads: 20
- Ramp-up: 1s
- Loop: 1
- Amount per request: 1000
- Expected withdrawal delta: `-20000`
- Expected current_cm: `80000`
- reason: `jmeter-collection-after`

## Result

LOST UPDATE FIXED.

| metric | before | after |
| --- | --- | --- |
| HTTP 200 | 20 | 20 |
| error | 0 | 0 |
| expected withdrawal | -20000 | -20000 |
| actual withdrawal | -8000 | -20000 |
| lost requests | 12 | 0 |
| current_cm | 92000 | 80000 |
| log_count | 20 | 20 |
| log_sum | 20000 | 20000 |
| elapsed avg | 258.95ms | 98.5ms |
| p95 | 592.65ms | 320.45ms |

20 success responses and 20 log rows were recorded, and the balance reflected all 20 requests. The previous log-vs-balance mismatch is gone.

## Evidence Files

- `test-plan.jmx`
- `result.jtl`
- `html-report/`
- `verify.sql`
- `verify-result.txt`

## Compare

- before: `../collection-negative-before/`
