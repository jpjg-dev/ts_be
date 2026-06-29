SELECT
  user_cm_index,
  user_cm_deposit,
  user_cm_withdrawal,
  COALESCE(user_cm_deposit, 0) + COALESCE(user_cm_withdrawal, 0) AS current_cm
FROM user_cm
WHERE user_cm_index = 2;

SELECT
  COUNT(*) AS payment_log_count,
  COALESCE(SUM(user_cm_log_value), 0) AS payment_log_sum
FROM user_cm_log
WHERE user_index_event_party = 2
  AND user_cm_log_reason = 'idempotency-payment-after';

SELECT
  payment_idempotency_key,
  COUNT(*) AS key_count
FROM user_cm_log
WHERE user_index_event_party = 2
  AND payment_idempotency_key = 'idem-payment-after-001'
GROUP BY payment_idempotency_key;
