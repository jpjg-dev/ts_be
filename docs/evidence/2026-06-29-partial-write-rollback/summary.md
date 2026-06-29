# partial-write-rollback

## Goal

지급 처리 중 잔액 UPDATE 이후 실패가 발생했을 때, 잔액 변경과 거래 로그가 함께 롤백되는지 확인한다.

## Local Failure Hook

검증 당시 로컬 전용 헤더를 임시로 추가했다.

```text
X-Fail-After-Balance-Update: true
```

이 헤더가 있으면 지급 처리에서 잔액 UPDATE 직후 `RuntimeException`을 발생시켰다.

검증 완료 후 해당 hook과 실행 스크립트는 코드에서 제거했다.

## Scenario

- API: `POST /api/memberassetdetails/payment`
- Header: `X-Fail-After-Balance-Update: true`
- Body: `members[].userId`, `amount=1000`, `reason=partial-write-rollback`
- Start balance: `deposit=100000`, `withdrawal=0`

## Expected

```text
request = failed
deposit = 100000
payment_log_count = 0
payment_log_sum = 0
```

## Result

```text
request = failed
deposit = 100000
withdrawal = 0
current_cm = 100000
payment_log_count = 0
payment_log_sum = 0
```

잔액 UPDATE 이후 예외가 발생해도 `user_cm` 변경과 `user_cm_log` 저장이 함께 롤백되는 것을 확인했다.

## Capture Points

- Spring Boot terminal failure log
- DB verification query: `verify.sql`
