# CSV Export 1M After - Batch 30000 Experiment

## Result

| metric | value |
| --- | ---: |
| http_code | 200 |
| csv_data_rows | 1,000,000 |
| time_starttransfer | 0.79s |
| time_total | 12.68s |
| downloaded_size | 110.10MB |
| heap_used_after | 426.12MB |
| hikari_pending_after | 0 |

## Batch Metrics

| metric | value |
| --- | ---: |
| batches | 34 |
| total_fetch_ms | 10,878ms |
| avg_fetch_ms | 319.94ms |
| max_fetch_ms | 468ms |
| total_write_ms | 1,421ms |
| avg_write_ms | 41.79ms |
| max_write_ms | 54ms |
| last_elapsed_ms | 12,339ms |

## Comparison

| batch_size | total_time | first_byte | heap | batches | judgment |
| ---: | ---: | ---: | ---: | ---: | --- |
| 30,000 | 12.68s | 0.79s | 426.12MB after | 34 | best measured |
| 50,000 | 14.35s | 0.93s | 598.65MB peak | 20 | previous best |
| 150,000 | 35.50s | 9.01s | 914.54MB peak | 7 | tested, not adopted |
| 300,000 | 14.56s | 4.35s | 1,621.93MB peak | 4 | tested, not adopted |

## Finding

Batch size 30,000 kept each materialized `List<Object[]>` and DTO batch smaller while still avoiding too many DB round trips. In this local 1M dataset, it produced the best measured total time and first-byte latency.

The bottleneck remains DB fetch, not CSV writing:

```text
total_fetch_ms=10,878
total_write_ms=1,421
```

Conclusion: under the current local 1M test data, batch size 30,000 is the best measured setting.
