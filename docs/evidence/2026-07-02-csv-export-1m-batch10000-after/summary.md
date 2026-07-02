# CSV Export 1M After - Batch 10000 Experiment

## Result

| metric | value |
| --- | ---: |
| http_code | 200 |
| csv_data_rows | 1,000,000 |
| time_starttransfer | 0.60s |
| time_total | 16.16s |
| downloaded_size | 110.10MB |
| heap_used_after | 451.57MB |
| hikari_pending_after | 0 |

## Batch Metrics

| metric | value |
| --- | ---: |
| batches | 100 |
| total_fetch_ms | 14,042ms |
| avg_fetch_ms | 140.42ms |
| max_fetch_ms | 276ms |
| total_write_ms | 1,568ms |
| avg_write_ms | 15.68ms |
| max_write_ms | 59ms |
| last_elapsed_ms | 15,736ms |

## Comparison

| batch_size | total_time | first_byte | heap | batches | judgment |
| ---: | ---: | ---: | ---: | ---: | --- |
| 10,000 | 16.16s | 0.60s | 451.57MB after | 100 | tested, not adopted |
| 30,000 | 12.68s | 0.79s | 426.12MB after | 34 | best measured |
| 50,000 | 14.35s | 0.93s | 598.65MB peak | 20 | previous best |
| 150,000 | 35.50s | 9.01s | 914.54MB peak | 7 | tested, not adopted |
| 300,000 | 14.56s | 4.35s | 1,621.93MB peak | 4 | tested, not adopted |

## Finding

Batch size 10,000 improved first-byte latency, but it increased total DB fetch time and total response time because the export required 100 keyset queries.

```text
total_fetch_ms=14,042
total_write_ms=1,568
```

Conclusion: batch size 10,000 is not better than 30,000 for the local 1M dataset.
