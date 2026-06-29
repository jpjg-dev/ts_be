# Hardening Record Policy

이 문서는 `회원 자산/거래 기능 안정화 및 고도화` 작업에서 기록을 남기는 정책을 정의한다.

목적은 작업을 많이 기록하는 것이 아니라, 나중에 문제 원인과 판단 과정을 추적할 수 있게 하는 것이다.

## Record Goals

기록의 목표:

- 어떤 문제를 왜 검증했는지 남긴다.
- AI가 어떤 후보를 제안했고, 어떤 부분이 맞거나 틀렸는지 남긴다.
- 최종 판단이 코드, DB, 부하 테스트 중 무엇으로 검증됐는지 남긴다.
- 개선 전후를 같은 조건으로 비교할 수 있게 한다.
- 이력서/포트폴리오에 쓸 수 있는 수치와 근거를 남긴다.

기록의 목표가 아닌 것:

- 모든 대화를 그대로 보관
- 모든 명령어를 빠짐없이 기록
- 검증 없이 `개선됨`이라고 주장
- AI 출력만 근거로 삼기

## Record Types

### Decision Record

위치:

```text
docs/hardening-change-history.md
```

남길 내용:

- 이력서 방향
- 범위 포함/제외
- 가설 채택/기각
- AI 제안 채택/기각
- 구현 방식 결정
- 테스트 기준 결정

### Evidence Record

위치:

```text
docs/evidence/
```

남길 내용:

- JMeter `.jmx`
- JMeter `.jtl`
- JMeter HTML report
- DB 검증 SQL
- DB 검증 결과
- EXPLAIN 결과
- before/after summary
- 필요한 캡처

### Implementation Record

위치:

```text
commit message
docs/hardening-change-history.md
```

남길 내용:

- 어떤 파일을 왜 바꿨는지
- 어떤 위험을 줄이려는 변경인지
- 검증 전인지 검증 완료인지
- 관련 evidence 경로

## When To Record

매 대화마다 남기지 않는다. 아래 이벤트가 있을 때만 기록한다.

### 1. 작업 시작 전

남길 것:

- 오늘의 목표
- 검증할 가설
- AI에게 요청한 도움
- 성공 기준

예:

```text
목표: 지급 동시 요청 lost update 재현
가설: find-modify-save 구조라 최종 잔액이 기대값보다 작을 수 있음
성공 기준: 기대 잔액과 실제 잔액 불일치 여부 확인
```

### 2. 가설이 생겼을 때

남길 것:

- 문제 후보
- 근거 코드/쿼리
- 아직 확정이 아니라는 상태
- 검증 방법

예:

```text
가설: processCollection은 잔액 부족 검사가 없어 음수 잔액 가능
근거: 보유액 비교 없이 withdrawal 값을 변경
검증 예정: 보유액 초과 회수 1건과 동시 회수 N건 실행
```

### 3. AI 제안을 채택하거나 기각할 때

남길 것:

- AI 제안
- 채택/기각 여부
- 이유
- 추가 검증 필요 여부

예:

```text
AI 제안: 비관적 락 적용
판단: 기각
이유: 단순 누적값 갱신에는 원자적 UPDATE가 더 작고 명확함
```

### 4. 테스트 직후

남길 것:

- 테스트 이름
- 실행 조건
- DB row count
- 결과 파일 위치
- 핵심 결과
- 재현 성공/실패

예:

```text
테스트: payment-before
조건: threads=20, amount=1000, same_user=1
결과: expected_delta=20000, actual_delta=?
증거: docs/evidence/2026-06-26-payment-before/
```

### 5. 코드 수정 직후

남길 것:

- 변경 파일
- 변경 의도
- 줄인 위험
- 검증 상태

예:

```text
변경: find-modify-save를 atomic UPDATE 호출로 교체
의도: 동시 지급 lost update 제거
상태: 구현 완료, 재측정 전
```

### 6. 개선 후 재측정 직후

남길 것:

- before 결과
- after 결과
- 같은 조건으로 비교했는지
- 이력서 근거로 사용 가능한지

예:

```text
Before: 최종 잔액 불일치 발생
After: 최종 잔액 불일치 0
판단: 이력서 근거로 사용 가능
```

### 7. 하루 작업 마무리

남길 것:

- 완료한 것
- 남은 위험
- 다음 작업
- 아직 이력서에 쓰면 안 되는 문장

## Record Quality Rules

좋은 기록:

- 수치가 있다.
- 파일 경로가 있다.
- before/after 조건이 같다.
- AI 출력과 최종 판단이 구분된다.
- 채택하지 않은 선택지도 이유와 함께 남긴다.
- `검증 전`, `검증 완료` 상태가 분리되어 있다.

나쁜 기록:

- `성능 개선함`처럼 결과만 적는다.
- 수치 없이 `빠름`, `느림`이라고 쓴다.
- 캡처만 있고 원본 `.jtl`, SQL 결과가 없다.
- AI가 말한 내용을 검증 없이 결론으로 쓴다.
- 대화 전체를 붙여서 핵심 판단을 찾기 어렵게 만든다.

## AI Record Rules

AI 사용 기록은 다음 관점으로 남긴다.

```text
내 입력:
AI 출력:
문제/검증 지점:
검증:
최종 판단:
반영 상태:
증거:
```

반드시 구분할 것:

- AI가 제안한 것
- 내가 채택한 것
- 내가 기각한 것
- 실제 코드/DB/테스트로 확인된 것

AI 출력이 틀렸거나 부족했던 경우도 남긴다. 이 기록은 실패가 아니라 검증 과정의 증거다.

## Evidence Naming Rules

폴더명:

```text
YYYY-MM-DD-scenario-before
YYYY-MM-DD-scenario-after
```

예:

```text
2026-06-26-payment-before
2026-06-26-payment-after
2026-06-26-collection-before
2026-06-26-memberaccount-query-before
```

파일명:

```text
run-command.txt
summary.md
result.jtl
test-plan.jmx
row-count.sql
row-count-result.txt
verify.sql
verify-result.txt
explain.sql
explain-result.txt
```

## Minimum Evidence Set

### 동시성/정합성 테스트

필수:

- JMeter 실행 조건
- 성공 응답 수
- 기대 잔액
- 실제 잔액
- 거래 로그 건수
- DB 검증 SQL

### 조회 성능 테스트

필수:

- JMeter 실행 조건
- DB row count
- throughput
- average
- p95
- error rate
- EXPLAIN 결과

### 코드 변경

필수:

- 변경 의도
- 변경 파일
- 관련 테스트 결과
- before/after 비교

## Resume Rule

이력서 문장은 다음 조건을 만족한 뒤에만 확정한다.

- 개선 전 문제가 재현됐다.
- 개선 후 같은 조건으로 재측정했다.
- 수치가 있다.
- 증거 파일 경로가 있다.
- 과장 표현이 없다.

수치가 없으면 이력서에는 `개선 예정`, `분석`, `검토` 수준으로만 표현한다.

