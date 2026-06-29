SELECT
  user_cm_index,
  user_cm_deposit,
  user_cm_withdrawal,
  COALESCE(user_cm_deposit, 0) + COALESCE(user_cm_withdrawal, 0) AS current_cm
FROM user_cm
WHERE user_cm_index = 2;

SELECT
  COUNT(*) AS collection_log_count,
  COALESCE(SUM(user_cm_log_value), 0) AS collection_log_sum
FROM user_cm_log
WHERE user_index_event_party = 2
  AND user_cm_log_reason = 'jmeter-collection-before';
