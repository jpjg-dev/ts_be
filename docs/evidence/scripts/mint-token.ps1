# Mint a local HS256 access token for JMeter / manual API calls.
# Usage:  $token = & .\mint-token.ps1
#         $token = & .\mint-token.ps1 -UserId "00000000-0000-0000-0000-000000008060" -Role ROLE_ADMIN
# Outputs the JWT string to stdout (nothing else), so it is safe to capture.
param(
    [string]$Secret = "local-test-secret-key-local-test-secret-key",  # application.yml JWT_SECRET default
    [string]$UserId = "00000000-0000-0000-0000-000000008060",         # seeded users.id that has a user_tesseris row
    [string]$Username = "perfadmin",
    [string]$Role = "ROLE_ADMIN",                                     # must be a RoleType enum name
    [string]$Email = "perfuser08060@test.local",
    [int]$TtlSeconds = 3600
)

function B64Url([byte[]]$b) {
    ([Convert]::ToBase64String($b)).TrimEnd('=').Replace('+','-').Replace([char]47,'_')
}

$now = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$exp = $now + $TtlSeconds
$header  = '{"alg":"HS256","typ":"JWT"}'
$payload = '{"category":"access","username":"' + $Username + '","role":"' + $Role + '","userId":"' + $UserId + '","email":"' + $Email + '","iat":' + $now + ',"exp":' + $exp + '}'

$h  = B64Url([Text.Encoding]::UTF8.GetBytes($header))
$p  = B64Url([Text.Encoding]::UTF8.GetBytes($payload))
$si = "$h.$p"
$hmac = [System.Security.Cryptography.HMACSHA256]::new([Text.Encoding]::UTF8.GetBytes($Secret))
$sig = B64Url($hmac.ComputeHash([Text.Encoding]::UTF8.GetBytes($si)))
Write-Output "$si.$sig"
