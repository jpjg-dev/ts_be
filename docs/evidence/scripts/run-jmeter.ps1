# Run a JMeter test plan in Docker against the local app, with a freshly minted token.
# Mints token + cleans old result + runs docker in ONE process (PowerShell vars do not
# persist across separate shells, so token must be created in the same run as the docker call).
#
# Usage:
#   .\run-jmeter.ps1 -Evidence "C:\...\docs\evidence\2026-06-26-payment-before"
#   .\run-jmeter.ps1 -Evidence "<folder>" -Jmx "test-plan.jmx" -UserId "<users.id>"
param(
    [Parameter(Mandatory=$true)][string]$Evidence,   # absolute path to the evidence folder (mounted to /work)
    [string]$Jmx = "test-plan.jmx",
    [string]$UserId = "00000000-0000-0000-0000-000000008060",
    [string]$Role = "ROLE_ADMIN",
    [string]$Image = "justb4/jmeter:latest"
)

if (-not (Test-Path "$Evidence\$Jmx")) { throw "JMX not found: $Evidence\$Jmx" }

# clean previous results
if (Test-Path "$Evidence\result.jtl")  { Remove-Item "$Evidence\result.jtl" -Force }
if (Test-Path "$Evidence\html-report") { Remove-Item "$Evidence\html-report" -Recurse -Force }

# mint token (same process)
$token = & "$PSScriptRoot\mint-token.ps1" -UserId $UserId -Role $Role
Write-Output "token len: $($token.Length)"

# run JMeter (note the quoted -JauthToken so PowerShell expands the variable, not the literal)
docker run --rm -v "${Evidence}:/work" $Image -n -t /work/$Jmx -l /work/result.jtl -e -o /work/html-report "-JauthToken=$token" 2>&1 | Select-Object -Last 12
