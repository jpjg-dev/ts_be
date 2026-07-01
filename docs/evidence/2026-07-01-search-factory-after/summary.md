# 검색 팩토리(동적 WHERE + prefix + count 분리) — AFTER @ 1M

## 배경 (4차 개선)

내역/현황 검색을 **동적 쿼리 팩토리**로 재작성했다. 핵심 3가지:

1. **동적 WHERE (불필요한 OR 제거)** — 기존 `(:x IS NULL OR col = :x)`를 매 조건마다 SQL에 심던 방식 → 실제 들어온 조건만 WHERE에 추가. 미입력 조건은 SQL에 아예 없음.
2. **prefix LIKE** — `LIKE '%kw%'`(선행 와일드카드, 인덱스 불가) → `LIKE 'kw%'`(인덱스 range scan 가능).
3. **count 분리** — 목록(JOIN FETCH)과 별도로 `COUNT(DISTINCT ...)` 전용 쿼리. Spring `Page` 자동 count가 fetch-join 쿼리를 통째로 복사하던 낭비 제거.

적용 파일:

- 현황: `AjgMemberAssetDetailsCountRepository`(QueryDSL BooleanBuilder — `startsWith` + 검색어 없으면 `users` 조인 생략) + `AjgMemberAssetDetailsRepository`(목록).
- 내역: `AjhUserCmLogSearchRepository`(신규 — EntityManager JPQL 동적 조립, prefix, count 분리) ← `UserCmLogService.searchUserCmLogs`가 위임.

## 케이스 매트릭스 → 처리 방향

| 페이지 | 조건 | 처리 방향 | JMeter 라벨 |
| --- | --- | --- | --- |
| 현황 | email/name/phone 중 하나 | `users` 인덱스로 후보 축소 후 상세 조회 | H1 |
| 현황 | role만 | `user_tesseris.user_role_index` | H2 |
| 현황 | 조건 없음 | 기존 페이징 조회 | H3 |
| 내역 | trigger/party email 또는 id | `users.email/id LIKE 'kw%'` | A1, A2 |
| 내역 | party name | `users.name LIKE 'kw%'` | (EXPLAIN, 아래) |
| 내역 | 날짜/타입 | `user_cm_log` 복합 인덱스 대상 | A3 |
| 내역 | 여러 조건 조합 | 실제 조건만 WHERE 추가(OR 제거) | A4 |

## 환경

- DB: local Docker MySQL `tesseris-mysql`. `users` = 1,000,000 / `user_tesseris` = 1,000,000 / `user_cm_log` = 100,149.
- 앱: `localhost:19091`. JMeter: `justb4/jmeter` docker, endpoint `host.docker.internal:19091`.
- 부하: threads 10 × loops 5. (현황 3샘플러 = 150요청, 내역 4샘플러 = 200요청)

## 쿼리 레벨 before/after — 내역 검색 (EXPLAIN ANALYZE)

`trigger email = perfuser00001`, 내역 검색. before = `%kw%` contains + fetch-join 자동 count, after = `kw%` prefix + count 분리.

| 쿼리 | before (contains) | after (prefix) | 개선 |
| --- | ---: | ---: | ---: |
| COUNT | 286 ms | 5.99 ms | 약 48x |
| 목록(LIMIT 25) | 6.71 ms | 0.72 ms | 약 9x |

- before COUNT: `Table scan on ucl`(100k) → 매 행 `users` 조인 → `%kw%` 필터(인덱스 불가). 286ms.
- after COUNT: `idx_users_email` prefix range scan으로 후보 user 선점 → `idx_ucl_trigger_log`(user_cm_log 복합 인덱스)로 로그 조인. 6ms.
- 즉 "구동 테이블이 100k 전체 → 소수 후보"로 바뀌면서 count의 낭비가 사라짐. (기존 라운드에서 현황 email이 502→0.149ms로 개선된 것과 같은 원리를 내역에 확장.)

## JMeter AFTER (부하) — 시나리오별

| 라벨 | 조건 | n | avg | p95 | min | max | err |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| H1 | 현황 email prefix `perfuser00001` | 50 | 14.8 ms | 21 ms | 10 | 64 | 0 |
| H2 | 현황 role=3 | 50 | 19.6 ms | 26 ms | 14 | 27 | 0 |
| H3 | 현황 무조건 페이징 | 50 | 105.7 ms | 139 ms | 89 | 149 | 0 |
| A1 | 내역 trigger email `perfuser00001` | 50 | 73.7 ms | 122 ms | 48 | 171 | 0 |
| A2 | 내역 party email `perfuser00002` | 50 | 37.3 ms | 48 ms | 27 | 53 | 0 |
| A3 | 내역 날짜범위 + txnType=2 | 50 | 176.4 ms | 258 ms | 100 | 288 | 0 |
| A4 | 내역 combo(광범위 email+type+date) | 50 | 289.5 ms | 411 ms | 160 | 421 | 0 |

- **전 시나리오 error 0%.**
- **선택적 조건(H1/H2/A1/A2)** = 15~74ms: prefix 인덱스가 후보를 좁혀 빠름.
- **비선택/광범위(H3/A3/A4)** = 106~290ms: 필터 자체가 넓다(H3 무조건 1M 페이징 / A3 txnType=2는 전체의 33% / A4 `perfuser` prefix는 전 유저 매치). 설계 문제가 아니라 매칭 대상이 큰 것. 그래도 10동시 부하에서 sub-second + 무에러.

## 정확성 스모크 (totalElements 검증)

| 케이스 | totalElements | 기대 |
| --- | ---: | --- |
| H1 현황 email `perfuser00001` | 1 | 정확 1건 |
| H2 현황 role=3 | 50,000 | role 분포와 일치 |
| A1 내역 trigger `perfuser00001` | 1,001 | EXPLAIN rows=1001과 일치 |
| A3 내역 date+txnType=2 | 33,423 | txnType 분포와 일치 |

## 산출물

- `memberassetdetails.jmx`, `memberaccount.jmx`
- `mad-result.jtl`, `ma-result.jtl`
- `mad-report/`, `ma-report/` (JMeter HTML dashboard)
