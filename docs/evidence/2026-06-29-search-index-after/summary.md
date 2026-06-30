# search-index (role index) — before/after @ 1M

## 라운드 범위

조회(검색) read-path 1차: **인덱스 + 와일드카드 정책 결정**. count 분리는 다음 라운드.

데이터: `users` / `user_tesseris` / `user_cm` 각 **1,000,000행** 시드(기존 10000 → 990000 추가, role 분포 약 1=94%/3=5%/2=1%, deposit=100000). `suggestion_user`·`store`는 0행.

측정: `EXPLAIN ANALYZE` actual time (SQL 레벨). 도커 MySQL 8.

## 결정 1 — 와일드카드 `LIKE '%kw%'`는 유지

- name/phone 부분검색은 **중간 단어 검색이 비즈니스 요구** → `%kw%` 정책 유지.
- B-Tree 인덱스는 선행 와일드카드를 탈 수 없음(앞글자 미상 → 정렬 무용). 1M에서 풀스캔 측정값:

| 검색 | 시간 | 스캔 |
| --- | --- | --- |
| name `%kw%` (매치 0건) | 797ms | users 1,000,000 풀스캔 |
| email substring `%kw%` | 650ms | 1,000,000 풀스캔 |
| phone `%kw%` | 527ms | 1,000,000 풀스캔 |

- 대안(접두검색/FULLTEXT ngram/검색엔진)은 **이번에 채택 안 함**. "기능(자유 중간검색) 유지 = 풀스캔 수용"이라는 트레이드오프를 명시적으로 기록하는 것이 산출물.
- 이메일 `SUBSTRING_INDEX(email,'@',1)` 함수검색 개선도 이번 제외.

## 결정 2 — suggestion_user / store FK 인덱스 = 스킵

- 두 테이블 모두 **0행**. t5(suggestion_user) hash join은 빈 해시 빌드라 이미 비용 0.
- FK 인덱스 추가해도 측정 가능한 이득 없음 → 정직하게 스킵. (데이터가 차면 재검토)

## 개선 — `user_tesseris.user_role_index` B-Tree 인덱스

기존 인덱스 없음 → role 조건은 1M 풀스캔. 인덱스 추가:

```sql
CREATE INDEX idx_user_role ON user_tesseris(user_role_index);
```

| 시나리오 | BEFORE | AFTER | 배수 | plan 변화 |
| --- | --- | --- | --- | --- |
| role=3 count | 266ms | 6.2ms | **43x** | Table scan(1M) → Covering index lookup on idx_user_role |
| role=2 deep page (offset 9990) | 279ms | 1.2ms | **240x** | Table scan(1M) → Covering index lookup |

- role 단독 count/정렬/깊은 페이지에서 풀스캔 제거.
- LIMIT-10 첫 페이지 목록은 원래 조기종료(~2.8ms)라 이득 미미 — 인덱스 효과는 **집계·깊은 오프셋·정렬**에 집중됨(정직한 한계).

## 다음 라운드 헤드라인 (count 분리)

무조건 count(9-join, 1M) = **7,444ms (7.4초)**. LIMIT 없어 1M 전체를 9조인 통과.
→ countQuery를 `user_tesseris`+`users` 2-table로 분리 시 동일값 유지하며 대폭 단축 예상(10k에서 65→15ms=4.3x 검증됨, 1M은 격차 더 큼). 별도 라운드로 측정.

## 재현 메모

- 시드/측정 모두 SQL 레벨. 앱(JMeter) 레벨 재측정은 별도.
- `idx_user_role`는 현재 DB에 적용됨. 운영 반영 시 마이그레이션 DDL로 관리 필요(현재는 수동 DDL).
