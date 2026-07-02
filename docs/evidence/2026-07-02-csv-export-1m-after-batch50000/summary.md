# CSV Export 1M After - Batch 50000

## Result

| metric | value |
| --- | ---: |
| http_code | 200 |
| csv_data_rows | 1,000,000 |
| time_starttransfer | 9.22s |
| time_total | 99.92s |
| downloaded_size | 105.00MB |
| peak_heap | 627.29MB |
| hikari_active_max | 1 |
| hikari_pending_max | 0 |

## Note

Removed the remaining store lookup from the export path and increased export batch size from 5,000 to 50,000. The full 1M CSV completed successfully. CSV artifact is kept locally and excluded from Git.
