# search-explain-before

## Goal

회원 자산/거래 검색 쿼리의 병목을 EXPLAIN + JMeter로 측정.

## Scenario (예정)

- API: `POST /api/memberassetdetails/search`
- 조건별 호출: 이메일 LIKE, 이름 LIKE, 전화 LIKE, role 필터, 무조건
- JMeter: threads/loop 고정, throughput / avg / p95 / error rate 수집
- DB row count 기록 (현재 user_tesseris 10000, user_cm_log 100001)

## EXPLAIN 대상

- `findMemberAssetDetails` native 쿼리:
  - `SUBSTRING_INDEX(email,'@',1) LIKE '%kw%'` (함수 + 선행 와일드카드)
  - name/phone `LIKE '%kw%'`
  - LEFT JOIN 9개 + 파생 GROUP BY 서브쿼리
  - Page count 쿼리
- 확인: `type=ALL`, 사용 `key`, `rows`, `Using temporary`, `Using filesort`

## EXPLAIN Result (2026-06-29)

시드: user_tesseris 10000 / users 10000 / user_cm 10000 / temporary_regular_master 0.
실행: `explain.sql` → `explain-result.txt` (raw vertical).

| 시나리오 | 드라이빙 | type | rows | key | filtered | Extra |
| --- | --- | --- | --- | --- | --- | --- |
| S1 무조건 | u (user_tesseris) | ALL | 9849 | NULL | 100 | - |
| S2 email `SUBSTRING_INDEX LIKE` | us (users) | ALL | 9664 | NULL | 100 | Using where |
| S3 name LIKE | us | ALL | 9664 | NULL | 11.11 | Using where |
| S4 phone LIKE | us | ALL | 9664 | NULL | 11.11 | Using where |
| S5 role=3 | u | ALL | 9849 | NULL | 10.00 | Using where |
| C1 count(무조건) | u | ALL | 9849 | NULL | 100 | - |

핵심:

1. **모든 검색 조건이 드라이빙 테이블 풀스캔(`type=ALL`)** — 사용 인덱스 0.
   - email: `SUBSTRING_INDEX(email,'@',1) LIKE '%kw%'` = 함수 + 선행 와일드카드 → 인덱스 불가, `users` 풀스캔.
   - name/phone: 선행 와일드카드 `LIKE '%kw%'` → `users` 풀스캔.
   - role: `user_role_index` 인덱스 없음 → `user_tesseris` 풀스캔(filtered 10%).
2. **`t5 suggestion_user`가 매 시나리오 `type=index` + `Using join buffer (hash join)`** — FK(`recommendation_user_index`) 인덱스 부재로 해시조인 반복.
3. **`<derived2>`(temporary_regular_master GROUP BY 서브쿼리) `type=ALL` + hash join** — 현재 0행이라 비용 0이지만, 데이터가 차면 매 조회마다 전체 GROUP BY 후 hash join.
4. **count 쿼리(C1)가 9-JOIN 전체를 다시 풀스캔** — 목록 1회 + count 1회 = 풀스캔 2회/요청.
5. `Using filesort`/`Using temporary` 미발생 — `@Query`에 ORDER BY 없음. Pageable에 sort 추가 시 filesort 발생 가능(별도 확인 대상).

판정: **조회 병목 확인됨.** 검색 조건과 무관하게 항상 1만행 풀스캔, count로 1회 더. 개선 방향 = 검색 컬럼 인덱스 / 선행 와일드카드·함수 제거(이메일 로컬파트 별도 컬럼) / FK 인덱스(suggestion_user) / count 분리.

## JMeter Result

TODO — `POST /api/memberassetdetails/search`, 조건별 throughput/avg/p95/error rate.
