# CSV Export 1M After - Timeout Extended

## Result

| metric | value |
| --- | ---: |
| http_code | 200 |
| time_starttransfer | 9.77s |
| time_total | 600.25s |
| downloaded_size | 41.75MB |
| peak_heap | 702.46MB |
| hikari_active_max | 1 |
| hikari_pending_max | 0 |

## Note

The request still reached the 10 minute timeout and produced a partial CSV. Hikari pending stayed 0, so connection pool saturation was not the bottleneck.
