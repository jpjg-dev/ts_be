# CSV Export 1M After - Light Query

## Result

| metric | value |
| --- | ---: |
| http_code | 200 |
| time_starttransfer | 7.99s |
| time_total | 600.32s |
| downloaded_size | 45.39MB |
| peak_heap | 588.80MB |
| hikari_active_max | 1 |
| hikari_pending_max | 0 |

## Note

Removed part of the expensive export query path, but the request still reached the 10 minute timeout and produced a partial CSV.
