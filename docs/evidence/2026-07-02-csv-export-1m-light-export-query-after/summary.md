# CSV Export 1M After - Light Export Query

## Result

| metric | value |
| --- | ---: |
| http_code | 200 |
| csv_data_rows | 1,000,000 |
| time_starttransfer | 0.93s |
| time_total | 14.35s |
| downloaded_size | 110.10MB |
| peak_heap | 598.65MB |
| hikari_active_max | 1 |
| hikari_pending_max | 0 |

## Batch Metrics

| metric | value |
| --- | ---: |
| batches | 20 |
| total_fetch_ms | 12,611ms |
| avg_fetch_ms | 630.55ms |
| max_fetch_ms | 850ms |
| total_write_ms | 1,356ms |
| avg_write_ms | 67.8ms |
| max_write_ms | 90ms |
| last_elapsed_ms | 13,994ms |

## Finding

The previous export query still used the heavy grid query shape and scanned/sorted 1M rows before returning 50,000 rows. The export query was reduced to the CSV-visible columns and required joins only.

```text
old explain: actual time=9805..9813ms, table scan user_tesseris rows=1,000,000, sort user_index desc
new explain: actual time=4.52..423ms, reverse PRIMARY index scan, rows=50,000
```

CSV writing was not the bottleneck. The bottleneck was DB fetch caused by unnecessary joins and full scan/sort in the export path.
