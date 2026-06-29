SELECT 'users' AS table_name, COUNT(*) AS count FROM users
UNION ALL SELECT 'user_tesseris', COUNT(*) FROM user_tesseris
UNION ALL SELECT 'user_cm', COUNT(*) FROM user_cm
UNION ALL SELECT 'user_cm_log', COUNT(*) FROM user_cm_log;
