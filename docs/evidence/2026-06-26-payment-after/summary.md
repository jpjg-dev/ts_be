# payment-after

## Goal

지급 로직을 atomic UPDATE로 개선한 뒤, before와 같은 조건으로 동시 요청 lost update가 사라졌는지 검증한다.

## Change Under Test

- `processPayment`: `find -> modify -> save` 제거, atomic `increaseCmDepositByUserId`
  (`UPDATE user_cm ... SET deposit = deposit + :amount WHERE users_id = :userId`) + `insertPaymentLog`.
- `updatedRows != 1` 이면 예외 throw.
- 요청 body 계약 변경: `members[].userId`(UUID) 사용 (이전 `memberId` 숫자 → 폐기).

## Scenario

- API: `POST /api/memberassetdetails/payment`
- Member: `user_index = 2` (userId `00000000-0000-0000-0000-000000000002`)
- Threads: 20, Ramp-up: 1s, Loop: 1, Amount: 1000
- Expected deposit delta: 20000
- reason: `jmeter-payment-after`

## Environment

- Spring Boot: local host, port 19091 (개선 코드 반영 후 재기동)
- MySQL: Docker `tesseris-mysql`, host port 33006
- JMeter: Docker CLI (`justb4/jmeter`)
- Token: HS256 mint (`scripts/mint-token.ps1`)

## Result

LOST UPDATE FIXED.

| metric | before | after |
| --- | --- | --- |
| HTTP 200 | 20 | 20 |
| error | 0 | 0 |
| deposit delta | 16000 | 20000 |
| lost | 4000 | 0 |
| log_count | 20 | 20 |
| log_sum | 20000 | 20000 |
| elapsed avg | 68ms | 28ms |

before: 100000 → 120000 (delta 정확히 20000, 유실 0). atomic UPDATE가 read-modify-save
구간을 없애 동시 20건이 모두 반영됨. 부수효과로 요청당 쿼리 감소 → avg 68ms → 28ms.

## Evidence Files

- `test-plan.jmx`
- `result.jtl`
- `html-report/`
- `verify-result.txt`

## Compare

- before: `../2026-06-26-payment-before/`
