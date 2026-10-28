$ErrorActionPreference = 'Stop'
$phrases = @{}
$templates = @()
Get-Content (Join-Path $PSScriptRoot 'phrases.tsv') -Encoding UTF8 | Where-Object { $_ -and -not $_.StartsWith('#') } | ForEach-Object {
    $columns = $_.Split('|')
    if ($columns.Count -ne 3) { throw "Invalid phrase: $_" }
    if (-not $columns[1] -or -not $columns[2]) { throw "Empty translation: $_" }
    $phrases[$columns[0]] = 1
}
Get-Content (Join-Path $PSScriptRoot 'templates.tsv') -Encoding UTF8 | Where-Object { $_ -and -not $_.StartsWith('#') } | ForEach-Object {
    $columns = $_.Split('|')
    if ($columns.Count -ne 3) { throw "Invalid template: $_" }
    $parts = [regex]::Split($columns[0], '\{\d+\}')
    $templates += '^' + (($parts | ForEach-Object { [regex]::Escape($_) }) -join '(\d+(?:\.\d+)?)') + '$'
}
function Covered([string]$text) {
    if ($phrases.ContainsKey($text)) { return $true }
    foreach ($pattern in $templates) { if ([regex]::IsMatch($text, $pattern)) { return $true } }
    $middle = [char]0x00B7
    if ($text -match "^(.+) $middle Week \d+$") { return (Covered $Matches[1]) }
    foreach ($separator in @(" $middle ", '. ')) {
        if ($text.Contains($separator)) {
            $ok = $true
            foreach ($part in ($text -split [regex]::Escape($separator))) {
                if (-not (Covered $part) -and -not ($separator -eq '. ' -and (Covered "$part."))) { $ok = $false; break }
            }
            if ($ok) { return $true }
        }
    }
    return $false
}
$root = Split-Path (Split-Path $PSScriptRoot)
$catalog = Get-Content (Join-Path $root 'apps\android\core\domain\src\main\resources\content\originals.json') -Raw -Encoding UTF8 | ConvertFrom-Json
$missing = @{}
$count = 0
foreach ($group in @($catalog.workouts, $catalog.programs)) {
    foreach ($owner in $group.PSObject.Properties) {
        foreach ($field in $owner.Value.PSObject.Properties) {
            $text = $field.Value
            if ($text -match ' / ') { continue } # Legacy bilingual strings are tested by Kotlin's canonicalizer.
            if ($owner.Name -notlike 'prog-*' -and $field.Name -eq 'name') { continue } # Named benchmarks are immutable.
            $count++
            if (-not (Covered $text)) { $missing[$text] = 1 }
        }
    }
}
Write-Output "Guarded fields checked: $count; missing unique phrases: $($missing.Count)"
$missing.Keys | Sort-Object
if ($missing.Count) { exit 1 }
