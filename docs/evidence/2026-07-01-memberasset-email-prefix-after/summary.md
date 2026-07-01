# Member Asset Email Prefix Search After

## Context

- Date: 2026-07-01
- DB: local Docker MySQL `tesseris-mysql`
- Row count: `users` 1,000,000
- Search input: `perfuser00001`
- Code change: email search path split into candidate id lookup + detail lookup by candidate ids.

## Applied Change

### Index

```sql
CREATE INDEX idx_users_email ON users(email);
```

The entity also declares the same index:

```java
@Table(name = "users", indexes = {
        @Index(name = "idx_users_email", columnList = "email")
})
```

### Query Policy

Before:

```sql
SUBSTRING_INDEX(us.email, '@', 1) LIKE CONCAT('%', :userEmail, '%')
```

After:

```sql
us.email LIKE CONCAT(:userEmail, '%')
```

### Search Flow

When `userEmail` exists:

1. Find page candidate ids from `users.email` prefix search.
2. Run heavy member asset detail joins only for those candidate ids.
3. Run count with only `users + user_tesseris` predicates.

## EXPLAIN ANALYZE Result

### Candidate prefix lookup

```sql
SELECT us.id
FROM users us
JOIN user_tesseris u ON u.users_id = us.id
WHERE us.email LIKE 'perfuser00001%'
ORDER BY us.email
LIMIT 25;
```

```text
Before: actual time=502..502 rows=1, Table scan on users rows=1e+6
After : actual time=0.146..0.149 rows=1, Covering index range scan on idx_users_email
```

### Count

```sql
SELECT COUNT(*)
FROM users us
JOIN user_tesseris u ON u.users_id = us.id
WHERE us.email LIKE 'perfuser00001%';
```

```text
Before: actual time=392..392 rows=1, Table scan on users rows=1e+6
After : actual time=0.0304..0.0305 rows=1, Covering index range scan on idx_users_email
```

### Detail lookup for one candidate id

```text
After: actual time=0.325..0.341 rows=1
```

The heavy joins are no longer executed across the full 1,000,000-user search space for selective email prefix searches.

## Result

| Check | Before | After |
| --- | ---: | ---: |
| Candidate lookup | 502 ms | 0.149 ms |
| Count | 392 ms | 0.0305 ms |
| Detail lookup | 547 ms full-scan detail query | 0.341 ms by candidate id |

## API Smoke Validation

### Selective prefix

Request:

```text
POST /api/memberassetdetails/search
searchCriteria.userEmail=perfuser00001
```

Result:

```text
HTTP 200
totalElements=1
numberOfElements=1
content[0].userEmail=perfuser00001@test.local
```

### Broad prefix

```text
POST /api/memberassetdetails/search
searchCriteria.userEmail=perfuser
page=0
size=3
```

Result:

```text
HTTP 200
totalElements=1000000
numberOfElements=3
content[0].userEmail=perfuser00001@test.local
content[1].userEmail=perfuser00002@test.local
content[2].userEmail=perfuser00003@test.local
```

## JMeter After Validation

Conditions:

```text
API: POST /api/memberassetdetails/search
body: {"searchCriteria":{"userEmail":"perfuser00001"},"paginationInfo":{"page":0,"size":25}}
threads: 10
loops: 5
ramp-up: 2s
total requests: 50
DB row count: users 1,000,000
```

Result:

| Metric | Value |
| --- | ---: |
| requests | 50 |
| error rate | 0% |
| average | 17.70 ms |
| p90 | 20.9 ms |
| p95 | 22.9 ms |
| min / max | 11 ms / 70 ms |
| throughput | 28.28 req/s |

Artifacts:

- `test-plan.jmx`
- `result.jtl`
- `html-report/`

`perfuser` is intentionally broad and matches all seeded users. The improvement there is that detail joins run only for the current page, while count still needs to count all matching prefix rows.
