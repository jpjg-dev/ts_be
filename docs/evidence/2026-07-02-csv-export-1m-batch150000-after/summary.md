# CSV Export 1M After - Batch 150000 Experiment

## Result

| metric | value |
| --- | ---: |
| http_code | 200 |
| csv_data_rows | 1,000,000 |
| time_starttransfer | 9.01s |
| time_total | 35.50s |
| downloaded_size | 110.10MB |
| peak_heap | 914.54MB |
| hikari_active_max | 1 |
| hikari_pending_max | 0 |

## Batch Metrics

| batch | rows | fetch_ms | write_ms | total_rows | elapsed_ms |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 150,000 | 8,676 | 271 | 150,000 | 8,949 |
| 2 | 150,000 | 7,433 | 201 | 300,000 | 16,584 |
| 3 | 150,000 | 6,030 | 160 | 450,000 | 22,775 |
| 4 | 150,000 | 4,672 | 187 | 600,000 | 27,636 |
| 5 | 150,000 | 3,633 | 177 | 750,000 | 31,447 |
| 6 | 150,000 | 2,473 | 186 | 900,000 | 34,107 |
| 7 | 100,000 | 935 | 116 | 1,000,000 | 35,159 |

## Comparison

| batch_size | total_time | first_byte | peak_heap | batches | judgment |
| ---: | ---: | ---: | ---: | ---: | --- |
| 50,000 | 14.35s | 0.93s | 598.65MB | 20 | keep |
| 150,000 | 35.50s | 9.01s | 914.54MB | 7 | tested, not adopted |
| 300,000 | 14.56s | 4.35s | 1,621.93MB | 4 | tested, not adopted |

## Finding

Increasing the batch size to 150,000 made the first batch much slower and increased heap usage without improving total time. The export path materializes each batch as `List<Object[]>` and DTOs before writing, so larger batches increase object retention and GC/memory pressure.

Conclusion: batch size 50,000 remains the best measured setting.
