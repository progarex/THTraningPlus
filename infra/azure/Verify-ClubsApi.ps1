param(
    [string]$ApiUrl = 'https://func-opentraining-qyp4vgtbdj.azurewebsites.net/api/v1',
    [string]$AdminOrigin = 'https://victorious-sky-0879fb503.3.azurestaticapps.net',
    [string[]]$ExpectedClubNames = @('OpenTraining+ Madrid', 'OpenTraining+ Santiago')
)

$ErrorActionPreference = 'Stop'
function Request-Api {
    param([string]$Path, [string]$Method = 'GET', [hashtable]$Headers = @{}, [string]$Body)
    $parameters = @{
        Uri = $ApiUrl.TrimEnd('/') + $Path
        Method = $Method
        Headers = $Headers
        UseBasicParsing = $true
        TimeoutSec = 90
    }
    if ($Body) { $parameters.Body = $Body; $parameters.ContentType = 'application/json' }
    try {
        $response = Invoke-WebRequest @parameters
        return @{ Status = [int]$response.StatusCode; Headers = $response.Headers; Content = $response.Content }
    } catch [System.Net.WebException] {
        $response = $_.Exception.Response
        if (-not $response) { throw }
        $reader = New-Object System.IO.StreamReader($response.GetResponseStream())
        try { $content = $reader.ReadToEnd() } finally { $reader.Dispose() }
        return @{ Status = [int]$response.StatusCode; Headers = $response.Headers; Content = $content }
    }
}
function Assert-Api {
    param([bool]$Condition, [string]$Message)
    if (-not $Condition) { throw "FAIL: $Message" }
    Write-Output "PASS: $Message"
}
function Json-Body {
    param($Response)
    if ($Response.Headers['Content-Type'] -notmatch 'json') { throw 'API returned non-JSON instead of the contract representation.' }
    return ($Response.Content | ConvertFrom-Json)
}

$meta = Request-Api '/meta'
$metaBody = Json-Body $meta
Assert-Api ($meta.Status -eq 200 -and $metaBody.features.clubs -eq $true -and $metaBody.apiVersion -eq '1') 'Deployed SQL-free versioned API metadata with clubs enabled'
$directory = Request-Api '/clubs?limit=25' -Headers @{ Origin = $AdminOrigin }
$catalog = Json-Body $directory
Assert-Api ($directory.Status -eq 200) 'Live SQL-backed public directory'
Assert-Api ($directory.Headers['Access-Control-Allow-Origin'] -eq $AdminOrigin) 'Deployed admin origin accepted by actual API CORS'
Assert-Api (@($catalog.items).Count -ge $ExpectedClubNames.Count) 'Expected club records exist in the deployed database'
foreach ($name in $ExpectedClubNames) {
    $matches = @($catalog.items | Where-Object { $_.name -eq $name })
    Assert-Api ($matches.Count -eq 1) "Exactly one live fixture named $name"
    $club = $matches[0]
    Assert-Api ($club.isListed -and $club.status -eq 'ACTIVE' -and $club.version -and $club.timeZone) "Listed active versioned public profile: $name"
    $detail = Request-Api "/clubs/$($club.id)"
    $profile = Json-Body $detail
    Assert-Api ($detail.Status -eq 200 -and $profile.id -eq $club.id -and $profile.name -eq $name) "Real club-detail round trip: $name"
    Assert-Api (-not $profile.membership) 'Anonymous profile contains no personal membership overlay'
}
$search = Request-Api '/clubs?query=Madrid&limit=25'
$searchBody = Json-Body $search
Assert-Api ($search.Status -eq 200 -and @($searchBody.items | Where-Object { $_.name -eq 'OpenTraining+ Madrid' }).Count -eq 1 -and @($searchBody.items | Where-Object { $_.name -eq 'OpenTraining+ Santiago' }).Count -eq 0) 'Server-side search returns the correct seeded club'
$etag = $directory.Headers['ETag']
Assert-Api ([bool]$etag) 'Public directory ETag exists'
$conditional = Request-Api '/clubs?limit=25' -Headers @{ 'If-None-Match' = $etag }
Assert-Api ($conditional.Status -eq 304) 'Conditional directory request returns 304'
$missing = Request-Api '/clubs/00000000-0000-0000-0000-000000000001'
Assert-Api ($missing.Status -eq 404) 'Missing public club returns 404, not empty success'
foreach ($route in @('/me', '/admin/clubs', '/admin/users', '/admin/audit')) {
    $denied = Request-Api $route
    $problem = Json-Body $denied
    Assert-Api ($denied.Status -eq 401 -and $problem.status -eq 401 -and $problem.code -and $problem.traceId) "Anonymous protected request fails closed with a problem: $route"
}
$write = Request-Api '/admin/clubs' -Method 'POST' -Headers @{ 'Idempotency-Key' = [guid]::NewGuid().ToString() } -Body '{"name":"Unauthorized must not be created","slug":"unauthorized-must-not-exist","kind":"CLUB","city":"Madrid","country":"ES","timeZone":"Europe/Madrid","isListed":true}'
Assert-Api ($write.Status -eq 401) 'Anonymous club creation is denied without a database write'
$after = Json-Body (Request-Api '/clubs?query=unauthorized-must-not-exist')
Assert-Api (@($after.items).Count -eq 0) 'Denied admin request did not create a public record'
