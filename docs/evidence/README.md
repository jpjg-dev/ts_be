# Evidence

개선 전(before) / 후(after) 측정 근거를 **항목별 폴더**로 저장한다. 폴더명: `YYYY-MM-DD-<item>-<before|after>`.

## Phase 1 Before 항목

| item | 폴더 | 상태 |
| --- | --- | --- |
| lost update (동시 지급) | `2026-06-26-payment-before` | DONE — 재현됨 (delta 20000 기대 → 16000, 4000 유실) |
| collection lost update (동시 회수) | `collection-negative-before` | DONE — 재현됨 (20건 성공/로그 20건, withdrawal -20000 기대 → -8000, 12건 유실) |
| collection lost update (동시 회수) | `2026-06-29-collection-after` | DONE — 개선 확인 (20건 성공/로그 20건, withdrawal -20000 정확히 반영, 유실 0) |
| payment idempotency (지급 중복 요청) | `idempotency-before` | DONE — 재현됨 (같은 key 2회 요청, deposit +2000, log 2건) |
| payment idempotency (지급 중복 요청) | `2026-06-29-idempotency-payment-after` | DONE — 개선 확인 (같은 key 2회 요청, deposit +1000, log 1건, key 1건) |
| payment idempotency fingerprint (같은 key 다른 요청 차단) | `2026-06-30-idempotency-fingerprint-after` | DONE — 개선 확인 (같은 key로 amount 1000 성공 후 amount 5000 재사용 시 HTTP 409, deposit 101000, log 1건, request_fingerprint 64, TTL active) |
| search bottleneck (EXPLAIN) | `search-explain-before` | DONE — 10k EXPLAIN 병목 확인 (전 조건 type=ALL, count 9-join 재실행) |
| search 1M 시드 + role 인덱스 | `2026-06-29-search-index-after` | DONE — 1M 재측정, role 인덱스 count 266→6ms(43x)/deep page 279→1.2ms(240x), 와일드카드 `%kw%` 유지 결정, suggestion/store FK 스킵(0행) |
| search count 분리 + QueryDSL 동적 count | `2026-06-29-search-count-before`, `2026-06-29-search-count-after` | DONE — 목록 List + QueryDSL 동적 count(검색어 없으면 us 조인 생략) + email 검색 500 수정. 1M JMeter role=3 동일조건: avg 4,887.74→21.56ms(227x), p95 6,951→29ms(240x), tps 1.95→28.1(14.4x), error 0%. select는 출력컬럼 고정이라 동적화 미적용 |
| member asset email prefix search | `2026-07-01-memberasset-email-prefix-before`, `2026-07-01-memberasset-email-prefix-after` | DONE — `SUBSTRING_INDEX + %kw%`를 `email prefix + 후보 id 선조회 + 상세 조회`로 분리. 1M DB 기준 후보 조회 502ms→0.149ms, count 392ms→0.0305ms. JMeter after 50건 avg 17.70ms, p95 22.9ms, error 0% |
| search factory (내역/현황 동적 WHERE + prefix + count 분리) | `2026-07-01-search-factory-after` | DONE — 4차. 내역 검색 팩토리 신설(`AjhUserCmLogSearchRepository`, 동적 WHERE·prefix·count 분리) + 현황 count 팩토리 정제. 내역 EXPLAIN count 286→6ms(48x)/목록 6.7→0.7ms(9x). JMeter after(10×5) 전 시나리오 error 0%: 선택적 검색(email/role) 15~74ms, 광범위/무조건 106~290ms. totalElements 정합 검증 |
| partial write / rollback | `2026-06-29-partial-write-rollback` | DONE — 잔액 UPDATE 후 강제 실패 시 deposit/log 모두 롤백 확인, 검증용 hook 제거 |
| excel large query | (후순위) | - |

각 폴더 표준 구성: `summary.md`, `test-plan.jmx`(JMeter면), `result.jtl`, `html-report/`, `*.sql`, `*-result.txt`, `run-command.txt`.

## 공용 스크립트 (`scripts/`)

```powershell
# 1) 멤버 기준값 리셋 (잔액 + 테스트 로그 삭제)
.\scripts\reset-member.ps1 -Member 2 -Deposit 100000 -Reasons @('jmeter-payment-before')

# 2) JMeter 실행 (토큰 자동 mint + 이전 결과 정리 + docker run, 한 프로세스)
.\scripts\run-jmeter.ps1 -Evidence "C:\Users\jipijigi\Desktop\Workspaces\Tesseris\ERP-Tesseris-springboot\docs\evidence\2026-06-26-payment-before"

# 3) 토큰만 따로 필요할 때
$token = & .\scripts\mint-token.ps1
```

토큰: 로컬 JWT secret(`local-test-secret-key-...`)로 HS256 mint. claims = category=access, role=ROLE_ADMIN, userId=시드 유저. 기본 1시간 만료. **PowerShell 변수는 호출 간 유지 안 되므로 mint와 docker run은 같은 스크립트(run-jmeter.ps1)에서 함.**

## 주의

- 재실행 전 항상 `reset-member.ps1`로 기준값 초기화 (잔액 오염 방지).
- before 측정 후 Phase 2 개선 → 같은 시나리오로 after 폴더에 재측정 → 비교.
- 토큰/DB 비번은 로컬 테스트 전용. 운영 값 아님.
