-- search-explain-before
-- findMemberAssetDetails native 쿼리의 조건별 EXPLAIN.
-- 5 시나리오: 무조건 / email LIKE / name LIKE / phone LIKE / role 필터.
-- 각 시나리오마다 (1) 목록 쿼리 (2) Spring Page count 쿼리.
-- 시드: user_tesseris 10000 / users 10000 / user_cm 10000 / temporary_regular_master 0.

-- ===== 베이스 목록 쿼리 (WHERE만 시나리오별로 치환) =====
-- 컬럼 SELECT는 EXPLAIN row/type/key에 영향 없으므로 동일 유지.

-- (S1) 무조건 (전체 조회, param 모두 NULL)
EXPLAIN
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
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash FROM temporary_regular_master GROUP BY store_user_index) t7 ON u.user_index = t7.store_user_index
LIMIT 10;

-- (S2) email LIKE (SUBSTRING_INDEX + 선행 와일드카드)
EXPLAIN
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
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash FROM temporary_regular_master GROUP BY store_user_index) t7 ON u.user_index = t7.store_user_index
WHERE SUBSTRING_INDEX(us.email, '@', 1) LIKE CONCAT('%', 'perfuser0001', '%')
LIMIT 10;

-- (S3) name LIKE (선행 와일드카드)
EXPLAIN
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
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash FROM temporary_regular_master GROUP BY store_user_index) t7 ON u.user_index = t7.store_user_index
WHERE us.name LIKE CONCAT('%', '성능테스트회원0001', '%')
LIMIT 10;

-- (S4) phone LIKE (선행 와일드카드)
EXPLAIN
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
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash FROM temporary_regular_master GROUP BY store_user_index) t7 ON u.user_index = t7.store_user_index
WHERE us.phone LIKE CONCAT('%', '0100000001', '%')
LIMIT 10;

-- (S5) role 필터 (등호 조건, 인덱스 기대 가능)
EXPLAIN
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
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash FROM temporary_regular_master GROUP BY store_user_index) t7 ON u.user_index = t7.store_user_index
WHERE u.user_role_index = 3
LIMIT 10;

-- (C1) Spring Page count 쿼리 (목록과 동일 JOIN/WHERE를 COUNT로 재실행, 무조건 기준)
EXPLAIN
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
LEFT JOIN (SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash FROM temporary_regular_master GROUP BY store_user_index) t7 ON u.user_index = t7.store_user_index;
