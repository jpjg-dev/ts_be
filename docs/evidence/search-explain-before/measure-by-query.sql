-- search-explain-before : 쿼리로 직접 실측 (JMeter 없이)
-- EXPLAIN ANALYZE = 실제 실행 + 실측 시간(actual time / rows / loops).
-- 같은 블록을 2~3회 반복 실행해서 첫 실행(콜드) vs 이후(웜) 비교 권장.
--
-- 실행법:
--   docker exec -i tesseris-mysql mysql -utesseris -pa123456789 tesseris < measure-by-query.sql
-- 또는 mysql 접속 후 한 블록씩 복붙.
--
-- 읽는 법: 맨 윗줄 "(actual time=시작..끝 rows=N loops=L)" 의 끝 시간이 그 단계 누적 ms.
--   풀스캔이면 "Table scan on us  (rows=9664)" 처럼 인덱스 없이 전체 훑는 게 보임.

-- ===== S1. 무조건 (전체 조회) =====
EXPLAIN ANALYZE
SELECT u.user_index, us.id, us.name, us.phone, us.email,
       (c.user_cm_deposit - c.user_cm_withdrawal) AS userCmCurrent
FROM user_tesseris u
LEFT JOIN users us ON u.users_id = us.id
LEFT JOIN user_cm c ON u.user_index = c.user_cm_index
LEFT JOIN user_role r ON u.user_role_index = r.user_role_index
LEFT JOIN store s ON u.user_index = s.user_index
LEFT JOIN user_bank t4 ON u.user_bank_index = t4.user_bank_index
LEFT JOIN suggestion_user t5 ON u.user_index = t5.recommendation_user_index
LEFT JOIN user_tesseris t6 ON t5.suggestion_user_index = t6.user_index
LEFT JOIN users t6_us ON t6.users_id = t6_us.id
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash
          FROM temporary_regular_master GROUP BY store_user_index) t7
       ON u.user_index = t7.store_user_index
LIMIT 10;

-- ===== S2. email LIKE (SUBSTRING_INDEX + 선행 와일드카드) =====
EXPLAIN ANALYZE
SELECT u.user_index, us.id, us.name, us.phone, us.email
FROM user_tesseris u
LEFT JOIN users us ON u.users_id = us.id
LEFT JOIN user_cm c ON u.user_index = c.user_cm_index
LEFT JOIN user_role r ON u.user_role_index = r.user_role_index
LEFT JOIN store s ON u.user_index = s.user_index
LEFT JOIN user_bank t4 ON u.user_bank_index = t4.user_bank_index
LEFT JOIN suggestion_user t5 ON u.user_index = t5.recommendation_user_index
LEFT JOIN user_tesseris t6 ON t5.suggestion_user_index = t6.user_index
LEFT JOIN users t6_us ON t6.users_id = t6_us.id
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash
          FROM temporary_regular_master GROUP BY store_user_index) t7
       ON u.user_index = t7.store_user_index
WHERE SUBSTRING_INDEX(us.email, '@', 1) LIKE CONCAT('%', 'perfuser0001', '%')
LIMIT 10;

-- ===== S3. name LIKE (선행 와일드카드) =====
EXPLAIN ANALYZE
SELECT u.user_index, us.id, us.name, us.phone, us.email
FROM user_tesseris u
LEFT JOIN users us ON u.users_id = us.id
LEFT JOIN user_cm c ON u.user_index = c.user_cm_index
LEFT JOIN user_role r ON u.user_role_index = r.user_role_index
LEFT JOIN store s ON u.user_index = s.user_index
LEFT JOIN user_bank t4 ON u.user_bank_index = t4.user_bank_index
LEFT JOIN suggestion_user t5 ON u.user_index = t5.recommendation_user_index
LEFT JOIN user_tesseris t6 ON t5.suggestion_user_index = t6.user_index
LEFT JOIN users t6_us ON t6.users_id = t6_us.id
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash
          FROM temporary_regular_master GROUP BY store_user_index) t7
       ON u.user_index = t7.store_user_index
WHERE us.name LIKE CONCAT('%', '성능테스트회원0001', '%')
LIMIT 10;

-- ===== S4. phone LIKE (선행 와일드카드) =====
EXPLAIN ANALYZE
SELECT u.user_index, us.id, us.name, us.phone, us.email
FROM user_tesseris u
LEFT JOIN users us ON u.users_id = us.id
LEFT JOIN user_cm c ON u.user_index = c.user_cm_index
LEFT JOIN user_role r ON u.user_role_index = r.user_role_index
LEFT JOIN store s ON u.user_index = s.user_index
LEFT JOIN user_bank t4 ON u.user_bank_index = t4.user_bank_index
LEFT JOIN suggestion_user t5 ON u.user_index = t5.recommendation_user_index
LEFT JOIN user_tesseris t6 ON t5.suggestion_user_index = t6.user_index
LEFT JOIN users t6_us ON t6.users_id = t6_us.id
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash
          FROM temporary_regular_master GROUP BY store_user_index) t7
       ON u.user_index = t7.store_user_index
WHERE us.phone LIKE CONCAT('%', '0100000001', '%')
LIMIT 10;

-- ===== S5. role 필터 (등호, 인덱스 없음) =====
EXPLAIN ANALYZE
SELECT u.user_index, us.id, us.name, us.phone, us.email
FROM user_tesseris u
LEFT JOIN users us ON u.users_id = us.id
LEFT JOIN user_cm c ON u.user_index = c.user_cm_index
LEFT JOIN user_role r ON u.user_role_index = r.user_role_index
LEFT JOIN store s ON u.user_index = s.user_index
LEFT JOIN user_bank t4 ON u.user_bank_index = t4.user_bank_index
LEFT JOIN suggestion_user t5 ON u.user_index = t5.recommendation_user_index
LEFT JOIN user_tesseris t6 ON t5.suggestion_user_index = t6.user_index
LEFT JOIN users t6_us ON t6.users_id = t6_us.id
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash
          FROM temporary_regular_master GROUP BY store_user_index) t7
       ON u.user_index = t7.store_user_index
WHERE u.user_role_index = 3
LIMIT 10;

-- ===== C1. Page count 쿼리 (목록과 동일 JOIN을 COUNT로 재실행) =====
EXPLAIN ANALYZE
SELECT COUNT(*)
FROM user_tesseris u
LEFT JOIN users us ON u.users_id = us.id
LEFT JOIN user_cm c ON u.user_index = c.user_cm_index
LEFT JOIN user_role r ON u.user_role_index = r.user_role_index
LEFT JOIN store s ON u.user_index = s.user_index
LEFT JOIN user_bank t4 ON u.user_bank_index = t4.user_bank_index
LEFT JOIN suggestion_user t5 ON u.user_index = t5.recommendation_user_index
LEFT JOIN user_tesseris t6 ON t5.suggestion_user_index = t6.user_index
LEFT JOIN users t6_us ON t6.users_id = t6_us.id
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash
          FROM temporary_regular_master GROUP BY store_user_index) t7
       ON u.user_index = t7.store_user_index;
