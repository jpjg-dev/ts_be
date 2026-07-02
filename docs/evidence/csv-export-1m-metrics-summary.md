# CSV Export 1M Metrics Summary

## 현재 결정

회원 자산 현황 CSV export의 현재 채택 기준은 다음과 같다.

```text
EXPORT_BATCH_SIZE=30,000
target=memberAssetDetails
data_rows=1,000,000
result=HTTP 200, CSV 데이터 행 1,000,000건
```

## 메인 결과

| metric | before | current |
| --- | ---: | ---: |
| csv_data_rows | 부분 파일 / timeout 위험 | 1,000,000 |
| time_total | 99.92s | 12.68s |
| time_starttransfer | 9.22s | 0.79s |
| downloaded_size | 110.10MB | 110.10MB |
| hikari_pending | 0 | 0 |
| adopted_batch_size | 50,000 초기값 | 30,000 |

## 변경 요약

| step | change | effect |
| --- | --- | --- |
| 1 | MVC async timeout 및 Actuator metrics 추가 | 1M export가 timeout으로 끊기지 않고 측정 가능 |
| 2 | 프론트 grid loading과 export loading 분리 | 다운로드 중 기존 그리드 데이터가 가려지지 않음 |
| 3 | CSV 컬럼을 화면 표시 컬럼 기준으로 축소 | 불필요한 출력 데이터 제거 |
| 4 | export 전용 쿼리에서 미사용 조인 제거 | 그리드용 무거운 쿼리 경로를 export에서 분리 |
| 5 | batch별 fetch/write 계측 추가 | DB fetch와 CSV write 병목을 분리해서 확인 |
| 6 | batch size 튜닝 | 30,000이 현재 로컬 1M 기준 최적 균형 |

## Batch Size 탐색 기록

아래 값은 최종 성과가 아니라 최적 batch size를 찾기 위한 탐색 기록이다.

| batch_size | total_time | first_byte | rows | fetch_total | write_total | judgment | evidence |
| ---: | ---: | ---: | ---: | ---: | ---: | --- | --- |
| 10,000 | 16.16s | 0.60s | 1,000,000 | 14,042ms | 1,568ms | 미채택 | `2026-07-02-csv-export-1m-batch10000-after` |
| 30,000 | 12.68s | 0.79s | 1,000,000 | 10,878ms | 1,421ms | 채택 | `2026-07-02-csv-export-1m-batch30000-after` |
| 50,000 | 14.35s | 0.93s | 1,000,000 | 12,611ms | 1,356ms | 이전 최선값 | `2026-07-02-csv-export-1m-light-export-query-after` |
| 150,000 | 35.50s | 9.01s | 1,000,000 | 33,852ms | 1,298ms | 미채택 | `2026-07-02-csv-export-1m-batch150000-after` |
| 300,000 | 14.56s | 4.35s | 1,000,000 | 12,697ms | 1,519ms | 미채택 | `2026-07-02-csv-export-1m-batch300000-after` |

## 현재 병목

CSV write가 주 병목은 아니다.

```text
batch_size=30,000
total_fetch_ms=10,878
total_write_ms=1,421
```

다음 최적화 대상은 writer 로직이나 Hikari pool size가 아니라 DB fetch 시간이다.

## 10초 이하 또는 즉시 반응을 위한 다음 선택지

| option | expected effect | trade-off |
| --- | --- | --- |
| export 쿼리 작업량 추가 축소 | 실제 다운로드 총 시간 감소 가능 | 남은 조인/컬럼/인덱스 재검토 필요 |
| `LIMIT` batch 대신 JDBC cursor streaming | 반복 쿼리 오버헤드 감소 및 메모리 사용 안정화 가능 | repository 구현 변경 폭이 큼. MySQL driver fetch 동작 검증 필요 |
| 상태 조회 가능한 비동기 export job | 사용자는 즉시 화면 조작 가능 | 총 생성 시간이 줄지는 않음. job 상태, 저장소, 정리, 재시도 규칙 필요 |
| 필터 기준 export 캐시/사전 생성 | 반복 다운로드는 빠름 | 캐시 무효화와 저장소 생명주기 설계 필요 |

현재 이력서 증거로 방어 가능한 주장은 `1M CSV 다운로드 완료`, `99.92s -> 12.68s`, `필터 정합성`, `Hikari pending 0`이다.

사용자 체감상 "즉시 반응"을 목표로 한다면 다음 설계는 비동기 export job이 더 적합하다. 이 방식은 총 생성 시간을 줄이는 접근이 아니라, 다운로드 생성과 화면 조작을 분리해 사용자 대기 방식을 바꾸는 접근이다.
