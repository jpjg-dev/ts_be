# CSV Export 1M After - Initial Streaming

## Result

| metric | value |
| --- | ---: |
| http_code | 200 |
| time_starttransfer | 8.35s |
| time_total | 30.42s |
| downloaded_size | 1.36MB |
| peak_heap | 613.50MB |
| hikari_active_max | 1 |
| hikari_pending_max | 0 |

## Note

This run exposed that the response ended early with a partial CSV under the initial timeout condition. The CSV artifact is kept locally and excluded from Git.
