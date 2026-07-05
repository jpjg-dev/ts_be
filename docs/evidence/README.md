# Evidence

개선 전(before) / 후(after) 측정 근거를 **항목별 폴더**로 저장한다. 폴더명: `YYYY-MM-DD-<item>-<before|after>`.

## Current Evidence Status (2026-07-03)

2026-07-03 기준 evidence 색인만 최신화했다. 신규 측정은 없고, 2026-07-02까지 완료된 검증 결과를 현재 상태로 정리한다.

| category | status | note |
| --- | --- | --- |
| 지급/회수 동시성 | DONE | lost update 재현 및 원자적 UPDATE 개선 검증 |
| 멱등성 | DONE | 중복 요청 1회 반영, 같은 key 다른 요청 409 차단, TTL 검증 |
| 부분 쓰기 롤백 | DONE | 잔액 UPDATE 이후 실패 시 잔액/로그 동시 롤백 |
| 회원 자산 검색 | DONE | 1M 기준 before/after 수치 확보. 이후 `%keyword%` 정책 유지로 prefix evidence는 폐기 |
| CSV/ZIP export | DONE | 1M CSV 전체 다운로드 `99.92s -> 12.68s`, HTTP 200, Hikari pending 0, batch 30,000 채택 |
| 거래 내역 N+1 | DONE | grid는 N+1 없음 확인, export 전용 JPQL에 `usersId` fetch join 추가. 라이브 export 100,150행 HTTP 200 |
| 날짜 필터 파싱 | DONE | date-only 입력을 start/end 경계로 파싱. 불가능 범위 검색/export 0행 확인 |
| 현황 export 1:N 조인 위험 | RESOLVED | light export query에서 1:N 조인 제거로 코드상 소멸 |

## Phase 1 Before 항목

| item | 폴더 | 상태 |
| --- | --- | --- |
| lost update (동시 지급) | `2026-06-26-payment-before` | DONE — 재현됨 (delta 20000 기대 → 16000, 4000 유실) |
| collection lost update (동시 회수) | `collection-negative-before` | DONE — 재현됨 (20건 성공/로그 20건, withdrawal -20000 기대 → -8000, 12건 유실) |
| collection lost update (동시 회수) | `2026-06-29-collection-after` | DONE — 개선 확인 (20건 성공/로그 20건, withdrawal -20000 정확히 반영, 유실 0) |
| payment idempotency (지급 중복 요청) | `idempotency-before` | DONE — 재현됨 (같은 key 2회 요청, deposit +2000, log 2건) |
| payment idempotency (지급 중복 요청) | `2026-06-29-idempotency-payment-after` | DONE — 개선 확인 (같은 key 2회 요청, deposit +1000, log 1건, key 1건) |
| payment idempotency fingerprint (같은 key 다른 요청 차단) | `2026-06-30-idempotency-fingerprint-after` | DONE — 개선 확인 (같은 key로 amount 1000 성공 후 amount 5000 재사용 시 HTTP 409, deposit 101000, log 1건, request_fingerprint 64, TTL active) |
| partial write / rollback | `2026-06-29-partial-write-rollback` | DONE — 잔액 UPDATE 후 강제 실패 시 deposit/log 모두 롤백 확인, 검증용 hook 제거 |
| excel/csv large export | `csv-export-1m-metrics-summary.md`, `2026-07-02-csv-export-1m-batch30000-after` | DONE — CSV/ZIP 스트리밍, 키셋 export, 필터 정합성, 1M 전체 다운로드, export 쿼리 경량화, batch 30,000 채택 |
| date-only filter parsing | `hardening-change-history.md#2026-07-02-남은-백로그-3종-처리-날짜필터--내역-n1--현황-export-1n` | DONE — grid/search와 export 모두 date-only 범위 적용. 불가능 범위 0행 |
| memberaccount export N+1 | `hardening-change-history.md#2026-07-02-남은-백로그-3종-처리-날짜필터--내역-n1--현황-export-1n` | DONE — export JPQL 런타임 파싱 통과, search totalElements == export rows |

## Optimization Exploration Records

아래 항목은 최종 성과가 아니라 `EXPORT_BATCH_SIZE` 최적값을 찾기 위한 과정 기록이다.

| item | 폴더 | 판단 |
| --- | --- | --- |
| csv batch size 10,000 | `2026-07-02-csv-export-1m-batch10000-after` | TESTED_NOT_ADOPTED — 16.16s, 첫 응답은 빠르지만 batch 100회로 총 시간 악화 |
| csv batch size 30,000 | `2026-07-02-csv-export-1m-batch30000-after` | ADOPTED — 12.68s, first byte 0.79s, 1M rows |
| csv batch size 50,000 | `2026-07-02-csv-export-1m-light-export-query-after` | PREVIOUS_BEST — 14.35s |
| csv batch size 150,000 | `2026-07-02-csv-export-1m-batch150000-after` | TESTED_NOT_ADOPTED — 35.50s, heap 914.54MB로 악화 |
| csv batch size 300,000 | `2026-07-02-csv-export-1m-batch300000-after` | TESTED_NOT_ADOPTED — 14.56s로 개선 없음, heap 1.62GB로 악화 |

## Final Trace

| area | trace | current result |
| --- | --- |
| 지급/회수 정합성 | before JMeter -> atomic UPDATE -> after JMeter/DB 검증 | lost update 0, 응답/로그/잔액 반영 수 일치 |
| 멱등성 | same key 중복 -> 1차 key unique -> 2차 요청 내용 검증값/TTL | 중복 1회 반영, 같은 key 다른 요청 409 |
| 부분 쓰기 | 잔액 UPDATE 후 강제 실패 hook -> 롤백 확인 -> hook 제거 | 잔액/로그 부분 쓰기 0 |
| 회원 자산 검색 | 1M JMeter/EXPLAIN -> Deferred Join + 동적 count | avg 4,887.74ms -> 21.56ms, p95 6,951ms -> 29ms |
| CSV/ZIP export | 1M timeout/느린 다운로드 -> 스트리밍/keyset/light query/batch 30,000 | 99.92s -> 12.68s, first byte 9.22s -> 0.79s |
| export 컬럼 정합성 | 백엔드 하드코딩 -> 프론트 field 순서 + 백엔드 registry | 그리드 표시 컬럼 기준 다운로드 |
| 날짜 필터 | date-only 파싱 실패로 조건 누락 -> start/end 파서 분리 | grid/export date-only 필터 적용 |
| 거래 내역 N+1 | export 쿼리 usersId 미fetch -> fetch join 추가 | export 100,150행 정상, search/export 행수 일치 |
| 현황 export 1:N | 키셋 단위와 1:N 조인 곱셈 위험 -> light query에서 1:N 조인 제거 | 코드상 위험 소멸 |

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
