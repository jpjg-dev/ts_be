# Member Asset Email Prefix Search Before

## Context

- Date: 2026-07-01
- DB: local Docker MySQL `tesseris-mysql`
- Row count: `users` 1,000,000
- Search input: `perfuser00001`
- Current UX target: prefix search. `perfuser` should match `perfuser00001@test.local`, `perfuser00002@test.local`, ...

## Existing Data Shape

```text
perfuser00001@test.local
perfuser00002@test.local
perfuser00003@test.local
...
```

## Existing Indexes

```text
users: PRIMARY(id)
email index: none
```

## Before Query Pattern

The existing member asset search applies a function and a leading wildcard:

```sql
SUBSTRING_INDEX(us.email, '@', 1) LIKE CONCAT('%', :userEmail, '%')
```

This prevents normal B-Tree index usage and scans the full `users` table.

## EXPLAIN ANALYZE Result

### Candidate prefix lookup without email index

```sql
SELECT us.id
FROM users us
JOIN user_tesseris u ON u.users_id = us.id
WHERE us.email LIKE 'perfuser00001%'
ORDER BY us.email
LIMIT 25;
```

```text
actual time=502..502 rows=1
Table scan on us actual rows=1e+6
```

### Count without email index

```sql
SELECT COUNT(*)
FROM users us
JOIN user_tesseris u ON u.users_id = us.id
WHERE us.email LIKE 'perfuser00001%';
```

```text
actual time=392..392 rows=1
Table scan on us actual rows=1e+6
```

### Existing heavy detail query

```text
actual time=4.17..547 rows=1
Table scan on us actual rows=1e+6
Filter: substring_index(us.email,'@',1) like '%perfuser00001%'
```

## Finding

`perfuser00001` returns only one member, but the DB still scans 1,000,000 `users` rows.

## Planned Fix

1. Add `users.email` index.
2. Replace email local-part substring search with email prefix search:

```sql
us.email LIKE CONCAT(:userEmail, '%')
```

3. Split member asset search when `userEmail` exists:
   - Step 1: find candidate `users.id` values by indexed email prefix.
   - Step 2: run the heavy detail joins only for those page candidate ids.
   - Count: count with only `users + user_tesseris`, not all detail joins.
