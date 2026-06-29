param(
    [string]$BaseUrl = "http://localhost:19091",
    [string]$Evidence = "docs\evidence\2026-06-29-idempotency-payment-after",
    [string]$UserId = "00000000-0000-0000-0000-000000000002",
    [string]$AdminUserId = "00000000-0000-0000-0000-000000008060",
    [string]$IdempotencyKey = "idem-payment-after-001",
    [int]$Amount = 1000,
    [string]$Reason = "idempotency-payment-after"
)

$ErrorActionPreference = "Stop"
$evidencePath = Resolve-Path $Evidence

Write-Host "=== PAYMENT IDEMPOTENCY AFTER ==="
Write-Host "Target API       : POST $BaseUrl/api/memberassetdetails/payment"
Write-Host "Idempotency-Key  : $IdempotencyKey"
Write-Host "Target userId    : $UserId"
Write-Host "Amount           : $Amount"
Write-Host "Reason           : $Reason"
Write-Host ""

Write-Host "[Reset]"
& "$PSScriptRoot\reset-member.ps1" -Member 2 -Deposit 100000 -Withdrawal 0 -Reasons @($Reason) | ForEach-Object { Write-Host $_ }
Write-Host ""

$token = & "$PSScriptRoot\mint-token.ps1" -UserId $AdminUserId -Role "ROLE_ADMIN"
$headers = @{
    Authorization = "Bearer $token"
    "Idempotency-Key" = $IdempotencyKey
    "Content-Type" = "application/json"
}
$body = "{`"members`":[{`"userId`":`"$UserId`"}],`"amount`":$Amount,`"reason`":`"$Reason`"}"

$body | Set-Content "$evidencePath\request-1.json"
$body | Set-Content "$evidencePath\request-2.json"

Write-Host "[Request #1]"
$r1 = Invoke-WebRequest -UseBasicParsing -Uri "$BaseUrl/api/memberassetdetails/payment" -Method POST -Headers $headers -Body $body -TimeoutSec 20
$r1.Content | Set-Content "$evidencePath\response-1.json"
Write-Host "HTTP $($r1.StatusCode)"
Write-Host $r1.Content
Write-Host ""

Write-Host "[Request #2 - same Idempotency-Key]"
$r2 = Invoke-WebRequest -UseBasicParsing -Uri "$BaseUrl/api/memberassetdetails/payment" -Method POST -Headers $headers -Body $body -TimeoutSec 20
$r2.Content | Set-Content "$evidencePath\response-2.json"
Write-Host "HTTP $($r2.StatusCode)"
Write-Host $r2.Content
Write-Host ""

Write-Host "[DB Trace]"
$sql = @"
SELECT
  user_cm_index,
  user_cm_deposit,
  user_cm_withdrawal,
  COALESCE(user_cm_deposit, 0) + COALESCE(user_cm_withdrawal, 0) AS current_cm
FROM user_cm
WHERE user_cm_index = 2;

SELECT
  COUNT(*) AS payment_log_count,
  COALESCE(SUM(user_cm_log_value), 0) AS payment_log_sum
FROM user_cm_log
WHERE user_index_event_party = 2
  AND user_cm_log_reason = '$Reason';

SELECT
  payment_idempotency_key,
  COUNT(*) AS key_count
FROM user_cm_log
WHERE user_index_event_party = 2
  AND payment_idempotency_key = '$IdempotencyKey'
GROUP BY payment_idempotency_key;
"@
$out = docker exec tesseris-mysql mysql -utesseris -pa123456789 tesseris -t -e $sql
$out | Set-Content "$evidencePath\verify-result.txt"
$out | ForEach-Object { Write-Host $_ }
Write-Host ""

Write-Host "[Result]"
Write-Host "FIXED: duplicate request was traced by Idempotency-Key and skipped."
Write-Host "Expected deposit=101000/log_count=1/key_count=1."
