param(
    [string]$SiteUrl = 'https://victorious-sky-0879fb503.3.azurestaticapps.net',
    [string]$BuildDirectory = (Join-Path $PSScriptRoot '..\..\apps\admin-web\dist')
)

$ErrorActionPreference = 'Stop'
$BuildDirectory = [System.IO.Path]::GetFullPath($BuildDirectory)
$site = $SiteUrl.TrimEnd('/')
if (([uri]$site).Scheme -ne 'https') { throw 'Verify the deployed site over HTTPS.' }
$response = Invoke-WebRequest -UseBasicParsing -Uri "$site/?verify=$([guid]::NewGuid().ToString('N'))" -TimeoutSec 90
if ($response.Content -notmatch 'OpenTraining\+' -or $response.Content -match 'Congratulations on your new site') {
    throw 'The deployed page is not the OpenTraining+ admin.'
}
$policy = $response.Headers['Content-Security-Policy']
if (-not $policy -or $policy -match 'unsafe-eval|unsafe-inline' -or $policy -notmatch "frame-ancestors 'none'") {
    throw 'Production CSP does not match the strict deployment policy.'
}
foreach ($header in @(
    @{ Name = 'X-Content-Type-Options'; Value = 'nosniff' },
    @{ Name = 'Referrer-Policy'; Value = 'no-referrer' }
)) {
    if ($response.Headers[$header.Name] -ne $header.Value) { throw "Missing production header: $($header.Name)" }
}
if (-not $response.Headers['Strict-Transport-Security']) { throw 'Missing HSTS.' }
if ($response.Headers['Cache-Control'] -notmatch 'no-cache') { throw 'Admin HTML must revalidate instead of retaining stale bundle links.' }
Write-Output 'PASS: deployed admin HTML, strict CSP, framing protection, nosniff, HSTS and referrer policy'
$assets = @([regex]::Matches($response.Content, '(?:src|href)="(/assets/[^"]+)"') | ForEach-Object { $_.Groups[1].Value.TrimStart('/') })
if ($assets.Count -lt 2) { throw 'Expected the built script and stylesheet links.' }
foreach ($file in @('release.json') + $assets) {
    $temporary = Join-Path ([System.IO.Path]::GetTempPath()) ('otadmin-verify-' + [guid]::NewGuid().ToString('N'))
    try {
        Invoke-WebRequest -UseBasicParsing -Uri "$site/$file" -OutFile $temporary -TimeoutSec 90
        $local = Join-Path $BuildDirectory ($file.Replace('/', '\'))
        if ((Get-FileHash $temporary -Algorithm SHA256).Hash -ne (Get-FileHash $local -Algorithm SHA256).Hash) {
            throw "The deployed bytes differ from this build: $file"
        }
        Write-Output "PASS: deployed SHA256 matches local production build: $file"
    } finally {
        if (Test-Path -LiteralPath $temporary) { Remove-Item -LiteralPath $temporary -Force }
    }
}
