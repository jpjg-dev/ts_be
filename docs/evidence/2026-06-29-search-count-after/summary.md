# search count 분리 — before/after @ 1M

## 배경

MUI X DataGrid `paginationMode="server"` + `rowCount`가 총건수를 요구 → Spring `Page.getTotalElements()` → count 쿼리 강제. Spring 기본 count는 목록 쿼리의 `FROM`+`JOIN`을 통째 복사해 `COUNT(*)`만 씌움 → 총건수에 불필요한 JOIN 8개를 매번 끌고 감.

## 개선 A — 정적 countQuery 분리 (적용함)

`@Query(countQuery=...)`로 count 전용 쿼리 지정. `user_tesseris` + `users`(WHERE의 email/name/phone용)만 남기고 JOIN 7개 제거. WHERE 4조건은 목록과 동일 → totalElements 값 불변. (store/suggestion 0~1행이라 행수 안 바뀜은 검증 완료.)

```java
countQuery = """
SELECT COUNT(*)
FROM user_tesseris u
LEFT JOIN users us ON u.users_id = us.id
WHERE (:userEmail IS NULL OR SUBSTRING_INDEX(us.email,'@',1) LIKE CONCAT('%',:userEmail,'%'))
AND (:userName  IS NULL OR us.name  LIKE CONCAT('%',:userName,'%'))
AND (:userPhone IS NULL OR us.phone LIKE CONCAT('%',:userPhone,'%'))
AND (:userRoleIndex IS NULL OR u.user_role_index = :userRoleIndex)
""", nativeQuery = true
```

| count 시나리오 @1M | 시간 | plan |
| --- | --- | --- |
| before 무조건 (9-join) | 7,444ms | Table scan u(1M) + 8 JOIN |
| after 무조건 (2-table) | 2,979ms | Covering index scan u + us PK probe 1M회 |
| after role=3 (2-table + idx_user_role) | 815ms | idx_user_role lookup(5만) + us probe |

**무조건 기준 2.5x (7.4s → 3.0s).** 10k에서도 65→15ms(4.3x) 검증됨.

## 남은 병목 — `users` LEFT JOIN

정적 countQuery라 `:userName IS NULL OR us.name...` 때문에 us 조인을 **항상** 수행 → 검색어 없을 때도 1M번 PK probe(약 2.6s)가 순수 낭비. LEFT JOIN이라 행수도 안 바꾸는데 존재확인만 반복.

## 개선 B — QueryDSL 동적 count (구현 완료, 측정 전)

검색어에 us 컬럼(email/name/phone)이 없으면 us 조인 자체를 생략 → `SELECT COUNT(*) FROM user_tesseris [WHERE role=?]` ≈ 350ms 예상. 정적 `IS NULL OR`의 한계를 동적 쿼리로 푸는 사례. 전체 7.4s → 0.35s(약 21x) 목표.

적용 방식:

- 목록 조회는 기존 native query 유지
- Spring Data `Page` 자동 count를 피하기 위해 목록 쿼리는 `List<Object[]>`로 조회
- total count는 `AjgMemberAssetDetailsCountRepository`에서 QueryDSL로 별도 계산
- email/name/phone 검색어가 없으면 `users` 조인을 생략
- role 필터만 있으면 `user_tesseris.user_role_index` 조건만 사용
- blank 검색어는 서비스에서 `null`로 정규화해 목록/카운트 조건을 동일하게 맞춤

## 곁가지 — suggestion_user FK 인덱스는 트레이드오프 (안 넣음)

조인 `ON u.user_index = t5.recommendation_user_index`. 기존 복합 유니크 `(suggestion_user_index, recommendation_user_index)`는 leftmost prefix상 recommendation 단독 조회에 못 씀 → hash join.

실측(데모용 suggestion_user 50만 임시 시드 후 원복):

| 쿼리 | rec 단독 인덱스 X (hash) | rec 단독 인덱스 O | 판정 |
| --- | --- | --- | --- |
| 전체 count (1M 풀스캔 구동) | 482ms | 1,266ms | 인덱스가 **더 느림** |
| role=2 목록 (10행 구동) | 1.4ms | 0.04ms | 인덱스 **35x 빠름** |

- 구동집합 작음 → 인덱스 lookup 압승. 구동집합 = 전체 테이블 → hash join이 우위, 인덱스 있으면 옵티마이저가 1M nested-loop을 골라 오히려 느려짐.
- 결론: FK 인덱스 = 무조건 이득 아님(접근 패턴 의존). 이 앱 검색은 풀스캔성이라 count엔 독이 될 수 있고, 실제 테이블은 0행이라 더더욱 불필요 → **안 넣음.**
- 데모 데이터/인덱스는 측정 후 원복(suggestion_user=0).

## JMeter after 측정

조건:

- API: `POST /api/memberassetdetails/search`
- body: `{"searchCriteria":{"userRoleIndex":3},"paginationInfo":{"page":0,"size":25}}`
- threads: 10
- loops: 5
- ramp-up: 2s
- total requests: 50
- endpoint: `host.docker.internal:19091`

결과:

| 지표 | 값 |
| --- | --- |
| 요청 수 | 50 |
| 평균 응답시간 | 21.56ms |
| p95 | 29ms |
| min / max | 17ms / 76ms |
| throughput | 28.12 req/s |
| error rate | 0% |

## JMeter before/after 비교

비교 기준:

- before: Spring Data `Page<Object[]>` count 자동 생성 방식
- after: 목록 `List<Object[]>` + QueryDSL 동적 count 분리
- 공통 조건: `role=3`, `page=0`, `size=25`, threads 10, loops 5, total 50, DB 1M seed
- 비고: DB의 `idx_user_role`은 유지한 상태라, 이 표는 "role 인덱스 전후"가 아니라 "count 분리 전후" 앱 레벨 비교다.

| 지표 | before | after | 개선 |
| --- | ---: | ---: | ---: |
| 평균 응답시간 | 4,887.74ms | 21.56ms | 약 226.7x |
| p95 | 6,951ms | 29ms | 약 239.7x |
| min / max | 2,486ms / 7,743ms | 17ms / 76ms | - |
| throughput | 1.95 req/s | 28.12 req/s | 약 14.4x |
| error rate | 0% | 0% | 동일 |

산출물:

- `test-plan.jmx`
- `result.jtl`
- `html-report/`

## 상태

- 적용: `idx_user_role`(이전 라운드), countQuery 분리(A), QueryDSL 동적 count(B) 코드 반영.
- 검증: `./gradlew clean test`, `./gradlew test` 통과, JMeter after 50건 error rate 0%.
- 다음: SQL 레벨 동적 count 확인 또는 before 조건과 동일한 부하 강도로 추가 비교.
