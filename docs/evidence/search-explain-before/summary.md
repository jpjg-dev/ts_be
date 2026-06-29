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

## Result

TODO
