# search count BEFORE JMeter @ 1M

## 목적

`AjgMemberAssetDetailsRepository.findMemberAssetDetails`가 Spring Data `Page<Object[]>`를 반환하던 기존 방식의 앱 레벨 성능을 같은 조건으로 측정한다.

측정 가능한 로컬 환경을 위해 `users.createdAt` 컬럼명만 로컬 DB 스키마에 맞췄고, count 분리/QueryDSL 동적 count는 적용하지 않은 상태로 실행했다.

## 조건

- API: `POST /api/memberassetdetails/search`
- body: `{"searchCriteria":{"userRoleIndex":3},"paginationInfo":{"page":0,"size":25}}`
- threads: 10
- loops: 5
- ramp-up: 2s
- total requests: 50
- endpoint: `host.docker.internal:19092`
- DB: 1M seed 유지
- 비고: 현재 DB의 `idx_user_role` 인덱스는 유지된 상태. 따라서 이 측정은 "인덱스 전"이 아니라 "count 분리 전" 앱 레벨 before다.

## 결과

| 지표 | 값 |
| --- | --- |
| 요청 수 | 50 |
| 평균 응답시간 | 4,887.74ms |
| p95 | 6,951ms |
| min / max | 2,486ms / 7,743ms |
| throughput | 1.95 req/s |
| error rate | 0% |

## 산출물

- `test-plan.jmx`
- `result.jtl`
- `html-report/`

