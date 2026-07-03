# Resume Summary — Tesseris 회원 자산/거래 기능 안정화 및 고도화

이력서 작성용 정리본. 아래 문장은 전부 근거(코드/JMeter/curl/DB)가 있는 것만 담았다.
수치는 **로컬 1M 더미 데이터 재현 기준**이며, 상세 전제는 `member-asset-transaction-hardening-plan.md`의 "측정 환경 및 전제" 절을 따른다.

## 한 줄 포지셔닝

```
기존 팀 프로젝트(ERP)의 회원 자산 지급/회수·거래 조회 기능을 분석해
동시성 lost update·정합성 위험·조회 병목·대용량 다운로드를
재현 → 개선 → 재측정한 안정화 및 고도화 경험
```

- **프레이밍 원칙:** "구축"이 아니라 "기존 코드 분석·안정화". 강점은 남의 코드에서 위험을 재현하고 정합성을 검증한 방법론.

## 핵심 성과 (이력서 불릿 후보)

각 불릿: [무엇] — [결과/수치(로컬 재현)] — [근거 위치]

1. **지급 lost update 제거**
   - `find→modify→save` 누적 갱신을 원자적 `UPDATE`로 바꿔 동시 지급 시 잔액 손실 제거.
   - 결과: 동일 회원 동시 지급 20건 재현에서 잔액 불일치 → 0, 성공 응답 수 = 로그 건수 = 잔액 반영 수 일치.
   - 근거: `docs/evidence/2026-06-26-payment-before|after/`, change-history 2026-06-29.

2. **회수 lost update 제거 (음수 허용 정책 유지)**
   - 회수도 원자적 `UPDATE`(`withdrawal - amount`)로 전환. 음수 잔액은 도메인 정책상 허용하되 요청 수만큼 정확 반영.
   - 결과: 동시 회수 20건에서 lost 12 → 0, 최종 withdrawal 정확 반영.
   - 근거: `docs/evidence/collection-negative-before/`, `docs/evidence/2026-06-29-collection-after/`.

3. **멱등성 설계 (중복 지급/회수 차단)**
   - `Idempotency-Key` + 요청 내용 fingerprint + 상태머신(PROCESSING/SUCCEEDED) + TTL 24h. 별도 멱등 테이블.
   - 결과: 같은 key 중복 요청은 1회만 반영, 같은 key + 다른 요청 내용은 `409 Conflict` 차단.
   - 근거: `docs/idempotency-design-review.md`, `docs/evidence/2026-06-30-idempotency-fingerprint-after/`.
   - **면접 방어카드 (설계 이유, 이력서 문장엔 안 씀):**
     - **key와 fingerprint는 역할이 다르다.** key=클라이언트가 발급하는 불투명 토큰(내용과 무관, "이 제출 시도"의 신원). fingerprint=서버가 요청 내용(금액·사유·회원목록 등)을 SHA-256 해시한 값("그 시도의 내용"). 키를 내용의 해시로 만들면 관리자가 **의도적으로 같은 내용을 또 보내는 정당한 케이스**(같은 금액을 같은 대상에게 재지급)까지 중복으로 막혀버려 안 됨. 의도적/비의도적 재요청은 내용이 아니라 "같은 클릭이냐"로만 구분 가능 — 그게 key의 역할.
     - **유니크 제약은 key만 걸고, fingerprint는 절대 복합 유니크에 넣지 않는다.** `(admin, operationType, idempotencyKey)`가 유니크라 같은 key 재사용은 DB 레벨에서 무조건 감지되고, 그 다음 애플리케이션 코드가 fingerprint를 대조해 내용까지 같은지 판정한다. 만약 fingerprint를 유니크에 포함시키면(`key+fingerprint` 복합), 같은 key라도 내용을 1바이트만 바꾸면 조합이 달라져 유니크 위반이 발생하지 않고 **그냥 새 row로 정상 삽입**된다 — "같은 key 재사용" 감지 자체가 깨져서, 매크로로 같은 key에 내용만 바꿔가며 반복 전송하면 매번 새 지급이 통과하는 **멱등성 완전 무력화(우회 공격)**로 이어진다. 유니크 축에는 공격자가 재사용을 강제당하는 값(key)만 둬야 하고, 공격자가 매번 바꿀 수 있는 값(fingerprint)을 넣으면 그 축 자체가 회피 가능해진다.

4. **잔액-거래 로그 트랜잭션 정합성**
   - 잔액 변경과 로그 저장을 단일 `@Transactional`로 묶어 중간 실패 시 부분 쓰기 방지.
   - 결과: 잔액 UPDATE 직후 강제 예외에도 잔액·로그 함께 롤백(부분 쓰기 0).
   - 근거: `docs/evidence/2026-06-29-partial-write-rollback/`.

5. **회원 자산 검색 병목 개선**
   - `%keyword%` 부분매칭 정책은 유지하되, 사용자 후보 선조회 후 상세 조인(수동 Deferred Join) + QueryDSL 동적 count로 불필요 조인/카운트 제거.
   - 결과(로컬 1M): 검색 avg 4,887.74ms → 21.56ms, p95 6,951ms → 29ms, error rate 0.
   - 근거: change-history 2026-07-01, EXPLAIN 기록.

6. **대용량 다운로드 CSV/ZIP 스트리밍**
   - XLSX/전량 적재 대신 `StreamingResponseBody` + export 전용 키셋(커서) 페이징으로 메모리 O(batch) 고정. 100만 행 초과 시 ZIP 고정행수 분할. 3만 건 하드캡 제거.
   - 미선택 전체 다운로드가 검색 필터를 무시하던 버그 수정(검색 결과 = export 행수 일치).
   - 결과(로컬 1M): 99.92s → 12.68s, first byte 9.22s → 0.79s, Hikari pending 0, heap peak ~426MB.
   - 부가: export 컬럼을 프론트 그리드 기준으로 동적화(registry 단일 소스).
   - 근거: change-history 2026-07-01·07-02, `docs/evidence/csv-export-1m-metrics-summary.md`.

7. **거래 내역 날짜 필터 정합성 + export N+1 제거** (보조 근거)
   - 프론트 `yyyy-MM-dd`와 백엔드 파서(`yyyy-MM-dd HH:mm:ss`) 불일치로 날짜 필터가 조용히 드롭되던 버그를 재현·수정(파서가 date-only 허용, start/end 경계 처리).
   - export 전용 쿼리의 연관 엔티티 N+1(행당 lazy load)을 fetch join으로 제거.
   - 결과: 라이브 curl에서 불가능 날짜 범위 → 0(필터 실제 적용), 검색 `totalElements` = export 행수(정합성).
   - 근거: change-history 2026-07-02.

## 기술 키워드 (면접 대비)

동시성 lost update / 원자적 UPDATE / 트랜잭션 경계 / 멱등성(Idempotency-Key·fingerprint·TTL) / 잔액-로그 정합성 / 키셋(커서) 페이징 vs OFFSET / Deferred Join·Late Materialization / sargable / StreamingResponseBody·ZipOutputStream / N+1·fetch join / EXPLAIN·reverse index scan / JMeter 재현.

## 쓰지 말 것 (안 한 것 / 과장 금지)

- **전략 패턴(AssetTransaction) 분리, 회원별 독립 트랜잭션** — 의도적 후속으로 미구현. "SOLID 전략패턴 리팩토링" 문구 금지(코드에 없음).
- **프로덕션 스케일 성능** — 전부 로컬 단일 노드 재현. "운영/대규모 트래픽" 주장 금지. 수치는 "로컬 1M 재현 기준"으로 명시.
- **비동기 export job / S3, FULLTEXT·ES** — 미도입. 확장 경로로만 언급 가능("도입하면 이렇게" 수준).
- **N+1 "쿼리 N→1" 숫자** — before/after 쿼리 수를 측정하지 않았으므로 "fetch join으로 N+1 제거"까지만. 숫자 넣으려면 `show_sql`로 재측정 필요.

## 참고 문서

- 전체 계획·상태: `docs/member-asset-transaction-hardening-plan.md`
- 의사결정·검증 로그: `docs/hardening-change-history.md`
- 측정 환경 전제: 위 계획 문서 "측정 환경 및 전제" 절
- evidence: `docs/evidence/` (before/after 캡처·수치)
