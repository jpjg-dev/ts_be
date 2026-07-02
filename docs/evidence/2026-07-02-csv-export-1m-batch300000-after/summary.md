# CSV Export 1M After - Batch 300000 Experiment

## Result

| metric | value |
| --- | ---: |
| http_code | 200 |
| csv_data_rows | 1,000,000 |
| time_starttransfer | 4.35s |
| time_total | 14.56s |
| downloaded_size | 110.10MB |
| peak_heap | 1,621.93MB |
| hikari_active_max | 1 |
| hikari_pending_max | 0 |

## Batch Metrics

| batch | rows | fetch_ms | write_ms | total_rows | elapsed_ms |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 300,000 | 4,022 | 474 | 300,000 | 4,499 |
| 2 | 300,000 | 4,197 | 449 | 600,000 | 9,146 |
| 3 | 300,000 | 3,240 | 439 | 900,000 | 12,826 |
| 4 | 100,000 | 1,238 | 157 | 1,000,000 | 14,222 |

## Comparison

| batch_size | total_time | first_byte | peak_heap | batches | judgment |
| ---: | ---: | ---: | ---: | ---: | --- |
| 50,000 | 14.35s | 0.93s | 598.65MB | 20 | keep |
| 300,000 | 14.56s | 4.35s | 1,621.93MB | 4 | reject |

## Finding

Increasing the batch size to 300,000 did not reduce total download time and made first byte latency and heap usage much worse. The larger batch reduced query count, but each batch retained many more DTO/string objects before writing completed.

Conclusion: batch size 300,000 should not be adopted under the local 1GB heap budget.
