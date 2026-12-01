# 지급/회수 쿼리 실행계획 점검 + 중복 인덱스 제거 (2026-12-01)

환경: 로컬 Docker MySQL 8.0.46, `users`/`user_tesseris` 각 1,000,000행, `user_cm_log` 100,150행.
수치는 로컬 1M 재현 기준이며 운영 환경 수치가 아니다.

## 1. 지급/회수 경로 EXPLAIN

| 쿼리 | type | key | rows | Extra |
|---|---|---|---|---|
| 거래 로그 INSERT…SELECT (관리자/대상 회원 조회) | const ×2 | `UKin7n7023dkb5ooaay9c2515i2`(users_id) | 1 | Using index |
| 중복 확인 COUNT (기존 키) | const ×2 | users_id UK + `uk_user_cm_log_payment_idempotency` | 1 | Using index |
| 잔액 UPDATE … JOIN | const ×2 | users_id UK → `user_cm` PRIMARY | 1 | |
| 멱등 기록 조회 | const | `uk_asset_tx_idempotency` | 1 | |
| 멱등 성공 표시 UPDATE | range | `uk_asset_tx_idempotency` (3컬럼 const) | 1 | Using where |

결론: 모든 쿼리가 UNIQUE/PK 단건 조회. 쿼리 수준 개선 여지 없음.

## 2. 중복 인덱스 제거

`user_tesseris(user_role_index)`에 동일 인덱스 2개:
- `idx_user_tesseris_role` — 엔티티 `UserTesseris` `@Index`로 정의(정식)
- `idx_user_role` — 2026-06-29 검색 최적화 때 수동 생성. 이후 엔티티 인덱스와 중복

스키마 전체 중복/접두 중복 인덱스 탐색 결과 이 1건뿐.
조치: `ALTER TABLE user_tesseris DROP INDEX idx_user_role;` (로컬 DB. 코드 변경 없음, 엔티티 인덱스가 남음)

| 항목 | before | after |
|---|---|---|
| user_tesseris INDEX_LENGTH | 97.7 MB | 82.2 MB (−15.5 MB, −16%) |
| role=3 count 실행계획 | ref, idx_user_role, Using index | ref, idx_user_tesseris_role, Using index |
| role=3 count (warm 5회) | 4.6–5.2 ms | 4.5–5.4 ms (차이 없음) |
| role=2 깊은 페이지 offset 9990 (warm 5회) | 1.3–1.9 ms | 1.4–2.4 ms (노이즈 범위) |
| 2만 행 role UPDATE + ROLLBACK (3회) | 237–291 ms | 197–229 ms |

- 읽기: 옵티마이저가 엔티티 인덱스로 바꿔 타며 계획·속도 동일.
- 쓰기: 갱신할 보조 인덱스가 1개 줄어 role 변경 비용 감소. 3회 측정이라 정확한 비율은 주장하지 않는다.
- 복구: `CREATE INDEX idx_user_role ON user_tesseris(user_role_index);`
