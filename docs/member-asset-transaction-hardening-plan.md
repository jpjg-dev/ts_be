# Member Asset / Transaction Hardening Plan

## Goal

Tesseris ERP의 회원 자산/거래 기능을 이력서에 쓸 수 있는 수준으로 고도화한다.

핵심은 기능 추가가 아니라 기존 구현의 위험을 재현하고, 개선 후 같은 조건으로 다시 검증하는 것이다.

## Scope

대상:
- `api/jihun/memberassetdetails`: 회원 자산 현황, 지급/회수
- `api/jihun/memberaccount`: 회원 거래 내역 조회
- `api/jihun/common`: 엑셀 다운로드용 조회 API

제외:
- 프론트엔드
- 채팅
- 토스 충전 승인
- AWS/S3, SNS 로그인, 외부 파일/Post 서비스

## Environment

- Spring Boot: local profile
- DB: local Docker MySQL
- Load tool: JMeter
- API port: `19091`
- DB port example: `33006 -> 3306`

JMeter는 GUI로 시나리오를 만들고, 부하 실행은 CLI(non-GUI)로 수행한다. Apache JMeter 공식 문서도 부하 테스트는 GUI가 아니라 CLI 모드를 사용하라고 안내한다.

## Current Status (2026-07-03)

2026-07-03 기준 추가 기능 변경 없이 문서/증거 상태만 최신화했다. 고도화 및 안정화 구현은 2026-07-02에 완료된 상태다.

진행도 요약:

| area | status | evidence |
| --- | --- | --- |
| 지급 lost update | DONE | before/after JMeter + DB 검증 |
| 회수 lost update | DONE | before/after JMeter + DB 검증 |
| 지급/회수 API 구조 통합 | DONE | `members[]`, `amount`, `reason` 기반 |
| 잔액/거래 로그 트랜잭션 정합성 | DONE | 강제 실패 hook 검증 후 제거 |
| 멱등성 1차/2차 | DONE | idempotency key, 요청 내용 검증값, TTL 24h |
| 회원 자산 현황 검색 병목 | DONE | 1M 기준 JMeter/EXPLAIN 기반 개선 |
| 검색 정책 정리 | DONE | `%keyword%` 유지, Deferred Join/count 분리 적용 |
| 대용량 다운로드(CSV/ZIP 스트리밍) | DONE | 키셋 export, 필터 정합성, 1M 99.92s→12.68s |
| 대용량 다운로드 컬럼 동적화 | DONE | 그리드가 컬럼 선택·순서 결정, registry 단일 소스(라벨·값·화이트리스트) |
| 다운로드 예외/엣지케이스 점검 | DONE | 읽기전용 안전성 + 연결끊김 정리 확인, 한계 3종 문서화 |
| 다운로드 추가 성능최적화 | STOPPED(문서화) | DB 조인 floor 7.17s 실측, sub-10s는 비동기 job이 정답 → 확장경로 |
| 날짜 필터 파싱 | DONE | parser가 date-only 허용(start=00:00:00/end=23:59:59.999999999), grid+export 공통 수정 |
| 거래 내역 N+1 | DONE | grid=fetch join으로 N+1 없음, export 쿼리에 `usersId` fetch join 추가로 제거 |
| 현황 export 1:N 조인 중복 위험 | RESOLVED | light-query가 store/suggestion/temp 조인 제거 → 코드상 소멸(코드 변경 없음) |

완료:

- 지급 lost update 재현 및 개선 완료.
- 회수 lost update 재현 및 개선 완료.
- 지급/회수 요청 구조를 `members[]`, `amount`, `reason` 기반으로 통합.
- 지급/회수 잔액 변경을 원자적 UPDATE로 변경.
- 지급 중복 요청 1차 개선 완료: 같은 `Idempotency-Key` 재전송 시 1회만 반영.
- 멱등성 2차 개선 완료: 별도 멱등성 테이블, 요청 내용 검증값, `PROCESSING/SUCCEEDED`, TTL 24시간 적용.
- 같은 key로 다른 금액을 재사용하는 요청은 HTTP 409로 차단됨을 API/DB로 검증.
- 잔액 UPDATE 이후 실패 시 잔액/로그가 함께 롤백되는지 검증.
- 회원 자산 검색 count 병목 개선 완료: 1M JMeter 기준 avg 4,887.74ms -> 21.56ms, p95 6,951ms -> 29ms.
- 대용량 엑셀 다운로드는 XLSX 생성 대신 CSV/ZIP 스트리밍 방식으로 개선 완료.
- 미선택 전체 다운로드가 현재 검색 필터를 무시하던 문제를 수정하고, 현황/내역 모두 검색 결과 건수와 export 데이터 행 수 일치 확인.
- export 컬럼을 프론트 그리드 기준으로 동적화: 프론트가 표시 컬럼 field 순서를 보내고 백엔드 registry가 라벨·값·화이트리스트를 단일 정의. 하드코딩 default 리스트/JSON DTO를 제거해 정의처를 1곳으로 축소.
- 다운로드 추가 성능최적화는 EXPLAIN/COUNT 실측(DB 조인 floor 7.17s)으로 상한을 확인하고 중단 결정. sub-10s는 비동기 export job 방향이라 확장경로로 문서화.
- 다운로드 예외/엣지케이스 코드 감사 완료: 읽기전용 tx라 데이터 오염 0, 연결 끊김/브라우저 종료 시 커넥션 정상 반환. 남은 한계 3종(스트림 도중 예외 시 조용한 잘림 / SPA 이동 시 XHR 미취소 / 동시 다운로드 커넥션 점유)은 희박·비치명으로 문서화.

확정 스코프 3종 — 전부 완료 (2026-07-02):

1. **날짜 필터 파싱** — DONE. 백엔드 parser를 date-only 허용으로 수정(start=`atStartOfDay`, end=`LocalTime.MAX`). 단일 shared parser라 grid 검색과 export가 동시 해결. 단위테스트 5개 통과, opus 리뷰 clean.
2. **거래 내역 N+1** — DONE. grid 검색은 두 홉 `LEFT JOIN FETCH`로 이미 N+1 없음; export 쿼리(`findBySearchCriteriaWithLikeForExport`)만 `usersId` fetch가 빠져 행당 2 lazy load가 있었음 → fetch join 추가(grid repo 패턴 미러)로 제거. LEFT 의미(param 가드)·행수 불변식 리뷰 확인.
3. **현황 export 1:N 조인** — RESOLVED(코드 변경 없음). light-export-query 리팩토링이 `store`/`suggestion_user`/`temporary_regular_master` 1:N 조인을 이미 제거해 Finding A 리스크가 코드상 소멸. changelog에 resolved 표기.

라이브 검증(서버 재시작 후 curl, 로컬 100,150건): 날짜 검색·export 모두 HTTP 200, 불가능 범위→0(필터 실제 적용), export JPQL 런타임 파싱 통과(500 없음), search 행수==export 행수(정합성). 상세는 changelog "2026-07-02: 남은 백로그 3종 처리".

스코프 제외 (이 포트폴리오에서 진행하지 않음):

- 다운로드 예외 한계 완화(AbortController, 스트림 도중 예외 센티널): 비치명 → 제외.
- 비동기 export job + S3, FULLTEXT ngram/Elasticsearch: 확장 경로로만 문서화, 도입 안 함.

현재 evidence 색인은 `docs/evidence/README.md`를 기준으로 한다.

## Evidence To Collect First

개선 전 반드시 남길 것:
- 동시 지급/회수 요청 시 최종 잔액과 거래 로그 건수
- 검색 API의 JMeter 결과: throughput, average, p95, error rate
- 검색 쿼리의 MySQL `EXPLAIN` 결과: `type`, `key`, `rows`, `filtered`, `Extra`
- 대용량 엑셀 조회 API의 응답 시간과 실패 여부
- 테스트 조건: thread count, loop count, ramp-up, DB row count

### AI 사용 기록

작업 근거로 AI(Claude) 사용 기록을 함께 남긴다.
- 남길 것: 발견한 문제, 근거(`파일:라인`), 선택한 설계와 이유, 기각한 대안.
- 목적: 의사결정 추적 — 이력서/면접에서 "왜 이렇게 했는지" 설명 가능하게.
- 위치: `docs/evidence/`에 날짜별 기록(예: `2026-06-26-payment-refactor.md`).

## Phase 1. Baseline Reproduction

### 1. Lost Update 확인

현재 위험:
- 지급/회수 로직이 `find -> modify -> save` 형태로 누적값을 갱신한다.
- 동일 회원에 동시 요청이 들어오면 마지막 커밋이 이전 업데이트를 덮어쓸 수 있다.

검증:
- 동일 회원 1명 생성
- 시작 잔액 고정
- JMeter로 같은 회원에게 지급 요청 N건 동시 전송
- 기대값과 실제 `user_cm` 잔액 비교
- `user_cm_log` 건수와 성공 응답 수 비교

기록 형식:
```text
threads=20, amount=1000
expected_delta=20000
actual_delta=?
success_response_count=?
log_count=?
result=lost update reproduced / not reproduced
```

### 2. 거래 로그 정합성 확인

현재 위험:
- 잔액 변경과 로그 저장 중간에 실패하면 데이터 불일치가 생길 수 있다.

검증:
- 로그 저장 실패를 유도할 수 있는 입력 또는 테스트 hook 확인
- 실패 시 `user_cm` 변경과 `user_cm_log` 저장이 함께 롤백되는지 확인

### 3. 조회 쿼리 병목 확인

현재 위험:
- `LIKE '%keyword%'`
- `SUBSTRING_INDEX(email)`
- 다중 `LEFT JOIN`
- `Page` count query
- `ORDER BY`

검증:
- 회원 자산 현황 검색 API
- 회원 거래 내역 검색 API
- 주요 조건별 `EXPLAIN` 수집

확인할 항목:
- `type=ALL` 여부
- 사용 인덱스 `key`
- 예상 row 수 `rows`
- `Using temporary`, `Using filesort`

검색 쿼리 현황(`AjgMemberAssetDetailsRepository.findMemberAssetDetails`):
- `SUBSTRING_INDEX(email,'@',1) LIKE '%kw%'` (함수 + 선행 와일드카드 = 인덱스 불가)
- name/phone `LIKE '%kw%'` (선행 와일드카드)
- LEFT JOIN 9개 + 파생 테이블 `GROUP BY` 서브쿼리(`temporary_regular_master`)
- `Page` count 쿼리가 위 전체를 다시 셈

### 4. 회수 동시성 / 음수 정책 확인

현재 위험:
- 도메인 정책상 가상화폐/포인트 잔액은 음수를 허용할 수 있다.
- 따라서 문제는 음수 자체가 아니라 동시 회수 요청에서 성공 응답/로그/잔액 반영 수가 불일치하는 것이다.
- 기존 `processCollection`은 `find -> modify -> save`라 지급과 같은 lost update가 발생할 수 있다.
- 서비스는 `withdrawal - amount`, 미사용 atomic 쿼리는 `withdrawal + amount`로 부호도 불일치한다.

검증:
- 잔액 고정 회원에 동일 회원 동시 회수 N건
- 성공 응답 수, `user_cm_log` 건수/합계, 최종 `user_cm_withdrawal` 변화량 비교
- 음수 잔액은 허용하되, 요청 수만큼 정확히 반영되는지 확인

### 5. 중복 요청(멱등성) 확인

현재 위험:
- 지급/회수에 멱등 키가 없다. 더블클릭/재시도/네트워크 재전송 시 같은 요청이 두 번 반영된다.

검증:
- 동일 논리 요청을 같은 페이로드로 2회 전송
- `user_cm` 잔액과 `user_cm_log` 건수가 1회분인지 2회분인지 확인

### 6. 부분 쓰기 / 트랜잭션 경계 확인

현재 위험:
- 잔액 변경과 거래 로그 저장이 같은 트랜잭션에 묶이지 않으면 중간 실패 시 부분 쓰기가 남을 수 있다.
- 실패를 `return false`로 삼키면 롤백이 일어나지 않아 잔액/로그 정합성이 깨질 수 있다.

검증:
- 로컬 전용 실패 hook으로 잔액 UPDATE 직후 예외를 발생시킨 뒤 `user_cm`과 `user_cm_log`가 함께 롤백되는지 확인
- 검증 완료 후 실패 hook은 제거

## Phase 2. Improvements

실행 순서: Phase 1(baseline) 측정 후 → **쓰기 경로(A. 1~5) 먼저, 읽기 경로(B. 6~8) 다음.** A의 쿼리 변경(atomic/가드)은 구조 개선과 한 작업으로 진행한다. 기존의 엉망 메서드를 먼저 부분 수정하지 말고, 재구조화하면서 올바른 쿼리를 새 클래스에 바로 넣는다.

### A. 쓰기 경로 (지급/회수)

#### 1. 구조 리팩토링 (SOLID)

상태: 부분 적용.

- 실제 적용은 대규모 전략 패턴 분리까지 가지 않고, 기존 서비스 안에서 요청 구조와 쿼리 경로를 정리하는 방식으로 진행했다.
- 단건/다건 분기는 제거하고 `members` 배열 하나로 통합했다.
- 원자적 UPDATE, 로그 INSERT, 멱등성 선점 흐름을 우선 적용했다.
- 별도 `AssetTransaction` 전략 분리는 후속 리팩토링 후보로 남긴다.

- 지급/회수를 전략으로 분리: `interface AssetTransaction { TxResult applyOne(memberId, amount, reason, idempotencyKey); }`
  - `PointCredit`(지급), `PointDebit`(회수, 잔액 가드 포함). 각각 `@Service` + `@Transactional applyOne`.
- 공유 로직은 추출해 주입(중복 방지): `PointBalanceRepository`(atomic update), `TransactionLogService`(로그 + 멱등).
- 구현 차이만: 방향(deposit+ / withdrawal+), 회수 가드, 로그 코드(payment/transaction/value type index).
- 디스패치: Spring이 `Map<String, AssetTransaction>` 자동 주입(팩토리 불필요).
- single/bulk 메서드 통합: 입력은 항상 리스트(1명 = size 1). 기존 6개 중복 메서드 제거.

#### 2. 트랜잭션 경계 = 회원별 개별 트랜잭션 + 결과 리스트

상태: 계획 수정.

- 현재 구현은 bulk 요청 전체가 하나의 트랜잭션 경계 안에서 처리된다.
- 부분 쓰기 검증에서는 잔액 UPDATE와 거래 로그가 함께 롤백됨을 확인했다.
- 회원별 독립 트랜잭션은 일부 회원 실패 시 나머지를 계속 처리해야 할 요구가 생기면 후속 개선으로 검토한다.

- 오케스트레이터(`@Transactional` 아님)가 회원 루프, 각 회원 `applyOne` 호출.
- `applyOne`은 별도 빈이라 프록시 적용 → **개별 tx**. 실패 시 throw → 그 회원만 롤백. (self-invocation 문제 소멸)
- try-catch는 **루프(tx 밖)** 에. catch에서 로그 + 결과 리스트에 실패 사유 수집(나머지 계속).
- 롤백 기준은 `RuntimeException`(기본). checked면 `rollbackFor` 지정.
- 독립 지급이라 한 명 실패가 나머지를 막지 않음. 멱등 키로 실패 건만 안전 재처리.

#### 3. Lost Update + 회수 atomic UPDATE

find-modify-save 제거, 단일 atomic UPDATE 사용. 지급/회수 UPDATE는 `AjgUserCmRepository`에 둔다.

지급:
```sql
UPDATE user_cm
SET user_cm_deposit = COALESCE(user_cm_deposit, 0) + :amount
WHERE user_cm_index = :userIndex
```
회수(음수 허용 정책):
```sql
UPDATE user_cm
SET user_cm_withdrawal = COALESCE(user_cm_withdrawal, 0) - :amount
WHERE user_cm_index = :userIndex
```
- affected rows = 0 이면 회원/잔액 row 없음으로 예외 처리.
- 부호 정책 통일(회수 = withdrawal 감소, current_cm = deposit + withdrawal 기준).
- 락 선택: 단순 누적은 원자적 update가 최소. `@Version`은 재시도 정책 필요, 비관적 락은 대기 증가로 후순위.

#### 4. 멱등성

상태: 완료.

- 1차: `user_cm_log.payment_idempotency_key` + unique index로 같은 key 중복 지급을 1회만 반영하도록 개선.
- 2차: `asset_transaction_idempotency` 테이블로 요청 단위 멱등성을 선점하고, 요청 내용 검증값과 TTL 24시간을 저장.
- 같은 key + 같은 요청 내용은 재시도로 처리한다.
- 같은 key + 다른 금액/회원/사유는 HTTP 409로 차단한다.
- 클라이언트는 새 사용자 지급/회수 액션마다 새 `Idempotency-Key`를 발급해야 한다.

- `user_cm_log`에 `payment_idempotency_key VARCHAR(100)` + UNIQUE.
- 키는 HTTP header `Idempotency-Key`로 받는다.
- 지급/회수는 각각 독립 멱등성으로 본다. 지급 1차 구현은 `user_cm_log_payment_index=1` 기준.
- unique 기준은 `(user_cm_log_payment_index, user_index_event_party, payment_idempotency_key)`.
- 로그 INSERT(키 포함) 시도 → 이미 처리된 키면 잔액 갱신 스킵.
- 잔액 UPDATE와 로그 INSERT는 같은 트랜잭션 안에서 처리한다.

#### 5. 쓰기 경로 쿼리 최적화

- find-modify-save의 불필요 SELECT 제거(atomic UPDATE가 곧 해결).
- 레퍼런스 데이터(payment/transaction/value type index)는 enum/상수/캐시 — 매 건 조회 금지.
- 관리자 user_index는 요청당 1회 조회해 루프 밖에서 재사용.
- 목표: 단건 약 8쿼리 → 2쿼리(atomic UPDATE + 로그 INSERT), bulk는 상수 조회를 루프 밖으로.

### B. 읽기 경로 (조회/엑셀)

#### 6. 검색 쿼리 / 인덱스 개선

상태: 완료.

- 1M 데이터 기준 회원 자산 검색 count 병목을 JMeter로 before/after 측정했다.
- 목록 조회와 count를 분리하고, QueryDSL 동적 count로 검색어가 없을 때 불필요한 `users` 조인을 생략했다.
- 회원 자산 현황 목록은 검색 조건으로 사용자 식별자 후보를 먼저 조회한 뒤 상세 조인을 수행하는 수동 Deferred Join/Late Materialization 패턴을 적용했다.
- role index 적용 후 count/deep page 쿼리도 개선했다.
- `%keyword%` 검색은 의도적으로 유지했고, 선행 와일드카드 특성상 일반 B-Tree 인덱스 기대 대상에서 제외했다.

1. EXPLAIN으로 실제 병목 확인
2. 날짜/거래유형/회원 FK 조건부터 인덱스 검토
3. `LIKE '%keyword%'`는 인덱스 기대하지 않는다
4. 이메일 로컬파트 검색은 `SUBSTRING_INDEX` 함수 대신 별도 컬럼 또는 검색 정책 변경
5. count query가 비싸면 목록 query와 count query 분리

#### 7. N+1 / fetch join

상태: 완료 (2026-07-02).

- 회원 자산 검색은 단일 native 쿼리 중심이라 N+1 대상이 아니다.
- 거래 내역 조회(`memberaccount`) grid 검색(`AjhUserCmLogSearchRepository.search`)은 두 홉 `LEFT JOIN FETCH`로 이미 N+1이 없음을 코드로 확인했다.
- export 전용 쿼리(`findBySearchCriteriaWithLikeForExport`)만 `usersId`(UserEntity: 이메일/이름) fetch가 빠져 `convertToDto`가 행당 최대 2 lazy load를 유발 → fetch join 추가(grid repo 패턴 미러)로 제거했다.
- to-one 연관만 fetch-join이라 keyset `LIMIT` 페이지네이션과 안전하고, WHERE param 가드로 LEFT 의미를 보존해 행 누락이 없다(라이브 curl에서 search totalElements == export 행수 확인).

#### 8. 엑셀 조회 안정화

상태: 완료.

- XLSX/POI 방식이 아니라 CSV/ZIP 스트리밍 방식으로 개선했다.
- `StreamingResponseBody`와 재사용 CSV writer를 사용해 전체 데이터를 메모리에 적재하지 않고 배치 단위로 내려보낸다.
- export 전용 키셋 페이징 쿼리로 깊은 OFFSET 스캔을 피한다.
- 총건수가 파일당 한계(100만 행)를 넘으면 ZIP 안에 `part_1.csv`, `part_2.csv`처럼 고정행수로 분할한다.
- 기존 3만 건 하드캡을 제거했다.
- 미선택 전체 다운로드가 그리드 검색 필터를 무시하던 문제를 수정했다.
- 현황/내역 모두 검색 결과 `totalElements`와 export CSV 데이터 행 수가 일치함을 curl로 확인했다.
- 회원 자산 현황 1M CSV 기준으로 export 전용 쿼리 경량화와 batch size 30,000 조정 후 `99.92s -> 12.68s`, first byte `9.22s -> 0.79s`를 확인했다.

- CSV 선택 이유: 1M+ 다운로드의 핵심은 셀 서식이 아니라 스트리밍 안정성이며, 신규 의존성 없이 구현 가능하다.
- 10초 이하 또는 즉시 반응이 필요하면 단순 batch size 조정보다 DB fetch 경로 추가 축소, JDBC cursor streaming, 또는 비동기 export job + 오브젝트 스토리지 방식이 다음 확장 경로다.

추가 최적화 상한 실측(중단 근거):
- 무필터 첫 배치(30k) EXPLAIN ANALYZE = 259ms, 전부 single-row PK 룩업 + reverse PRIMARY index scan(filesort 없음) → 쿼리 자체는 이미 최적.
- 풀 1M 조인 floor(COUNT 래핑, 전송 배제) = 7.17s. 지배 요인은 `users`(varchar(36) UUID PK) 랜덤 조회. 이 조인 비용이 못 내리는 바닥.
- cursor streaming 기대치 ~9-10s(마진 빠듯) + 커넥션 점유 문제 잔존 → 비용 대비 무의미로 기각. sub-10s의 정답은 비동기 export job(요청/커넥션 점유 분리)이며 S3 미보유·서브 스코프·마감 고려해 확장경로로 보류.

export 컬럼 동적화(그리드 미러):
- 프론트가 그리드 표시 컬럼의 field 목록(순서=출력 순서)을 콤마 문자열로 전송(ASCII → Tomcat 안전; JSON 배열은 `[`/`]` 미인코딩으로 거부됨).
- 백엔드 `Map<field, Column(헤더+값추출)>` registry가 라벨·값 변환(이메일 `@`앞, 날짜 `yyyy-MM-dd`)·허용목록을 단일 정의. 요청 순서 유지, 미등록 field skip, 미지정 시 registry 전체 폴백.
- "동적"의 대상은 컬럼 선택·순서(프론트)이고, field→값 람다는 전송 불가라 백엔드 코드로 남는다(=화이트리스트). 하드코딩 default 리스트/`ColumnSpec` JSON DTO 제거로 정의처 3곳→1곳.

예외/엣지케이스 감사:
- `@Transactional(readOnly=true)` 전 구간 → 중간 실패해도 롤백할 쓰기 없음(데이터 오염 0), 34배치 keyset에 일관된 스냅샷 제공.
- 연결 끊김/브라우저 종료 → 다음 write에서 IOException 전파 → tx 종료·커넥션 반환(끊긴 뒤 최대 1배치만 더 fetch).
- 스트림 前 에러는 `AllExceptionHandler`가 JSON으로 반환 → 프론트 content-type 가드가 실패 처리.
- 알려진 한계(희박/비치명): 스트림 도중 예외 시 커밋된 200에 잘린 CSV(조용한 잘림), SPA 이동 시 XHR 미취소(백그라운드 지속·커넥션 점유), 동시 다운로드 커넥션 점유 → 비동기 job 근거.

#### 9. 후속 백로그

상태: 3종 완료(2026-07-02), 1종 확장경로.

- 거래 내역 조회 N+1: DONE. grid는 N+1 없음(fetch join), export 쿼리에 `usersId` fetch join 추가로 제거. 라이브 검증.
- 날짜 필터 파싱: DONE. 백엔드 parser가 date-only 허용(start=00:00:00 / end=23:59:59.999999999). grid/export 공통 해결, 라이브 검증(불가능 범위 → 0).
- 현황 export 1:N 조인 안정화: RESOLVED. light-export-query 리팩토링이 `store`/`suggestion_user`/`temporary_regular_master` 조인을 이미 제거해 코드상 소멸(코드 변경 없음).
- 부분매칭 검색 고도화: `%keyword%` 정책을 유지하면서 더 빠른 검색이 필요하면 MySQL FULLTEXT ngram 또는 Elasticsearch 도입을 별도 설계로 검토한다. (미도입, 확장 경로)

## Phase 3. Re-Test

개선 전과 같은 조건으로 다시 측정한다.

필수 비교:
- 동시 지급/회수 최종 잔액 불일치 여부
- 성공 응답 수와 로그 건수 일치 여부
- 검색 API p95
- 검색 API throughput
- error rate
- 주요 쿼리 EXPLAIN 변화

합격 기준:
- 동일 회원 동시 지급 테스트에서 최종 잔액 불일치 0
- 성공 응답 수와 거래 로그 건수 일치
- 동일 회원 동시 회수 테스트에서 성공 응답 수, 로그 건수, 최종 withdrawal 반영 수 일치
- 동일 멱등 키 중복 요청이 1회분만 반영
- 로그 저장 실패 시 잔액 변경까지 롤백 (부분 쓰기 0)
- 검색 API error rate 0
- 조회 병목 원인이 문서화됨

## 측정 환경 및 전제 (이력서 수치의 컨텍스트)

아래 이력서 후보의 모든 성능 수치는 **로컬 재현 환경 기준**이다. 운영 트래픽/하드웨어가 아니다. 이력서·면접에서 수치를 말할 때 이 전제를 함께 밝힌다("로컬 1M 더미 데이터 재현 기준").

- **인프라:** 로컬 Docker MySQL 8 단일 노드(`33006 -> 3306`), Spring Boot local profile 단일 인스턴스(port `19091`), 애플리케이션·DB 동일 머신. read replica/캐시/LB 없음.
- **데이터:** 합성 시드. `users`/`user_tesseris`/`user_cm` 각 1,000,000, `user_cm_log` 100,000~1,000,000, 참조 테이블(role/bank/type 등) 소량. FK 무결성 확인 후 사용. 실제 운영 데이터 분포 아님.
- **부하 도구/조건:** JMeter CLI(non-GUI). 동시성 재현은 소규모 스레드(예: thread 20, ramp-up 1s, loop 1) — "동시 요청에서 lost update가 재현/제거됨"을 보이는 목적이지 대규모 부하 벤치가 아님.
- **성능 측정:** 검색은 JMeter avg/p95, 다운로드는 curl `time_total`/`time_starttransfer` + Actuator(heap, Hikari) + batch fetch/write 계측. 단일 요청·저동시성 기준.
- **정합성 검증:** JMeter/curl 응답 수 = DB 로그 건수 = 잔액 반영 수 비교, export 행수 = 검색 `totalElements` 비교(라이브 curl).
- **따라서 방어선:** 수치는 "이 로컬 재현에서 병목을 드러내고 개선 전후를 같은 조건으로 재측정한 결과"다. 프로덕션 스케일·처리량을 주장하지 않는다. 강점은 절대 성능이 아니라 **재현→개선→재측정 방법론과 정합성 검증**이다.

## Resume Output Target

개선 완료 후 이력서 문장 후보:

```text
- 기존 회원 자산 지급/회수 로직의 동시 요청 lost update 위험을 JMeter로 재현하고, 원자적 UPDATE 기반 누적 처리로 개선해 최종 잔액 불일치 0 확인
- 회수도 원자적 UPDATE 기반 누적 처리로 바꿔 동시 회수 시 성공 응답/로그/잔액 반영 수 일치 확인
- Idempotency-Key, 요청 내용 검증값, TTL 기반 멱등 설계를 적용해 같은 key 중복 지급은 1회만 반영하고, 같은 key의 다른 요청 재사용은 HTTP 409로 차단
- 잔액 변경과 거래 로그 저장을 단일 트랜잭션으로 묶어 잔액 UPDATE 이후 예외 발생 시 부분 쓰기 0 확인
- 회원 자산 검색에서 `%keyword%` 정책은 유지하되, 사용자 후보 선조회 후 상세 조인을 수행하는 Deferred Join 패턴과 QueryDSL 동적 count로 1M JMeter 기준 avg 4,887.74ms -> 21.56ms, p95 6,951ms -> 29ms 확인
- 회원 자산 현황/내역 대용량 다운로드를 CSV/ZIP 스트리밍과 export 전용 키셋 페이징으로 개선해 3만 건 제한을 제거하고, 회원 자산 현황 1M CSV 기준 99.92s -> 12.68s 단축 및 검색 필터 기준 export 행 수 일치 확인
- 거래 내역 검색/다운로드의 날짜 필터가 프론트 date-only 입력과 백엔드 파서 포맷 불일치로 조용히 무시되던 버그를 재현·수정하고, export 전용 쿼리의 연관 엔티티 N+1(행당 lazy load)을 fetch join으로 제거해 검색 결과와 export 행 수 일치를 라이브로 검증
```

거래 내역 N+1(export)과 날짜 필터는 2026-07-02에 수정·라이브 검증 완료되어 이력서 후보에 포함한다(위 마지막 문장).

## Latest Positioning

현재 이 프로젝트의 이력서/포트폴리오 메인 주제는 다음으로 정리한다.

```text
기존 팀 프로젝트의 회원 자산/거래 기능을 분석해 지급/회수 정합성, 멱등성, 조회 병목, 대용량 다운로드를 재현-개선-검증한 안정화 및 고도화 경험
```

전면에 둘 항목:

- 지급/회수 lost update 제거: 원자적 UPDATE + 트랜잭션 경계
- 멱등성 설계: Idempotency-Key + 요청 내용 검증값 + TTL
- 조회 성능 개선: `%keyword%` 정책 유지, Deferred Join, QueryDSL 동적 count
- 대용량 다운로드: CSV/ZIP 스트리밍, 키셋 export, batch 30,000, 필터 정합성, 그리드 기준 컬럼 동적화(registry 단일 소스)

보조로 둘 항목:

- 거래 내역 날짜 필터 정합성 + export N+1 제거: 수정·라이브 검증 완료(메인은 아니지만 이력서 보조 근거)

전면에 두지 않을 항목:

- FULLTEXT/ES: 도입하지 않음, 확장 경로
- 비동기 export job/S3: 도입하지 않음, 운영 확장 경로

## Official References

- Spring Boot Actuator metrics: https://docs.spring.io/spring-boot/reference/actuator/metrics.html
- Apache JMeter getting started: https://jmeter.apache.org/usermanual/get-started.html
- Apache JMeter dashboard report: https://jmeter.apache.org/usermanual/generating-dashboard.html
- MySQL EXPLAIN: https://dev.mysql.com/doc/refman/8.0/en/explain.html
