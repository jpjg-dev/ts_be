# Reset a member's user_cm balance and delete its jmeter test logs (clean baseline).
# Usage:  .\reset-member.ps1                      # member 2, 100000/0, deletes jmeter-payment-before logs
#         .\reset-member.ps1 -Member 2 -Deposit 100000 -Reasons @('jmeter-payment-before','jmeter-collection-before')
param(
    [int]$Member = 2,
    [int]$Deposit = 100000,
    [int]$Withdrawal = 0,
    [string[]]$Reasons = @('jmeter-payment-before','jmeter-smoke'),
    [string]$Container = "tesseris-mysql",
    [string]$DbUser = "tesseris",
    [string]$DbPass = "a123456789",
    [string]$Db = "tesseris"
)
$reasonList = ($Reasons | ForEach-Object { "'" + $_ + "'" }) -join ","
$sql = "UPDATE user_cm SET user_cm_deposit=$Deposit, user_cm_withdrawal=$Withdrawal WHERE user_cm_index=$Member; " +
       "DELETE FROM user_cm_log WHERE user_index_event_party=$Member AND user_cm_log_reason IN ($reasonList);"
# NOTE: PowerShell does not expand `-u$DbUser` / `-p$DbPass` unquoted (passes the literal $var
# to the native exe). Must quote so the variable expands: "-u$DbUser".
$out = docker exec $Container mysql "-u$DbUser" "-p$DbPass" $Db -e $sql 2>&1
if ($LASTEXITCODE -ne 0) { Write-Error "reset failed: $out"; exit 1 }
Write-Output "reset member $Member -> deposit=$Deposit withdrawal=$Withdrawal (deleted logs: $reasonList)"
docker exec $Container mysql "-u$DbUser" "-p$DbPass" $Db -t -e "SELECT user_cm_deposit, user_cm_withdrawal FROM user_cm WHERE user_cm_index=$Member;" 2>$null
