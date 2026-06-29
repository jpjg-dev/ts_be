# Hardening Evidence Guide

이 문서는 `회원 자산/거래 기능 안정화 및 고도화` 작업에서 어떤 증거를 언제, 어떤 기준으로 남길지 정의한다.

## Evidence Principle

기록을 남기는 시점과 품질 기준은 `docs/hardening-record-policy.md`를 따른다.

캡처는 보조 증거다. 원본 산출물이 메인이다.

우선순위:

1. 원본 결과 파일
2. 실행 명령어
3. 테스트 조건
4. DB 검증 SQL과 결과
5. 캡처 이미지
6. 해석 문서

## Directory Structure

```text
docs/
  member-asset-transaction-hardening-plan.md
  hardening-change-history.md
  evidence-guide.md
  evidence/
    2026-06-25-seed-data/
    2026-06-26-payment-before/
    2026-06-26-payment-after/
    2026-06-26-collection-before/
    2026-06-26-collection-after/
    2026-06-26-memberaccount-query-before/
    2026-06-26-memberaccount-query-after/
```

## Common Metadata

모든 evidence 폴더에는 가능하면 아래 정보를 남긴다.

```text
date:
target:
environment:
api_port:
db_port:
git_commit:
db_row_count:
test_tool:
scenario:
before_or_after:
```

## JMeter Evidence

JMeter는 GUI로 시나리오를 만들고 CLI(non-GUI)로 부하를 실행한다.

남길 파일:

```text
test-plan.jmx
result.jtl
html-report/
run-command.txt
summary.md
```

남길 조건:

```text
threads:
ramp_up_seconds:
loop_count_or_duration:
target_api:
request_payload:
auth_condition:
db_row_count:
```

주요 지표:

```text
throughput
average
p95
p99
error_rate
min
max
```

캡처 기준:

- JMeter HTML Report의 summary가 보여야 한다.
- scenario 이름이 보여야 한다.
- before/after가 구분되어야 한다.
- throughput, average, p95, error rate가 보여야 한다.

## DB Evidence

남길 파일:

```text
row-count.sql
row-count-result.txt
verify-before.sql
verify-before-result.txt
verify-after.sql
verify-after-result.txt
explain.sql
explain-result.txt
index-ddl.sql
```

검증 기준:

- 동시 지급/회수: 기대 잔액과 실제 잔액 비교
- 거래 로그: 성공 응답 수와 로그 건수 비교
- 회수: 음수 잔액 여부 확인
- 멱등성: 동일 idempotency key 중복 요청 시 1회만 반영되는지 확인
- 조회: `EXPLAIN`의 `type`, `key`, `rows`, `filtered`, `Extra` 비교

캡처 기준:

- DBeaver 또는 MySQL CLI 결과에 실행 SQL과 결과가 같이 보여야 한다.
- before/after를 같은 SQL로 비교해야 한다.

## Spring Metrics Evidence

Actuator metrics를 사용할 경우 남길 후보:

```text
http.server.requests
hikaricp.connections.active
hikaricp.connections.pending
hikaricp.connections.acquire
jvm.memory.used
process.cpu.usage
system.cpu.usage
```

1차 작업에서는 JMeter와 DB 검증을 우선한다. Actuator는 병목 원인이 서버 자원인지 커넥션 풀인지 분리해야 할 때 추가한다.

## Screenshot Rules

캡처는 다음 조건을 만족할 때만 남긴다.

- 수치가 보인다.
- 테스트 이름이 보인다.
- before/after가 구분된다.
- 같은 조건으로 비교했다는 설명이 있다.
- 원본 파일 위치를 같이 기록한다.

캡처만 있고 원본 결과 파일이 없으면 증거로 약하다.

## AI Usage Evidence

AI 사용은 다음 형식으로 `hardening-change-history.md`에 남긴다.

```text
날짜:
주제:

내 입력:

AI 출력:

문제/검증 지점:

검증:

최종 판단:

반영 상태:

증거:
```

좋은 AI 사용 기록:

- AI가 제안한 후보를 그대로 쓰지 않고 검증 기준을 세운 기록
- 코드와 맞지 않아 기각한 제안
- 처음 판단이 바뀐 이유
- 테스트 결과로 최종 결정한 내용

나쁜 AI 사용 기록:

- 대화 전체를 그대로 복사
- AI가 제안했다는 사실만 기록
- 검증 없이 결론처럼 기록
- 수치 없이 `개선됨`이라고만 기록

## Before/After Summary Template

```text
# Scenario

## Goal

## Environment

## Data Volume

## Before

## Change

## After

## Comparison

| metric | before | after | change |
| --- | ---: | ---: | ---: |
| throughput | | | |
| average | | | |
| p95 | | | |
| error rate | | | |

## Decision

## Evidence Files
```
