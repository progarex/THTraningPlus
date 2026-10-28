$ErrorActionPreference = 'Stop'
$root = Split-Path (Split-Path $PSScriptRoot)
$output = Join-Path $root 'apps\android\core\domain\src\main\resources\content'
New-Item -ItemType Directory -Force $output | Out-Null
$workouts = [ordered]@{}
$programs = [ordered]@{}
function Workout($w) {
    $fields = [ordered]@{ name = $w.name }
    if ($w.description) { $fields.description = $w.description }
    for ($i = 0; $i -lt $w.blocks.Count; $i++) {
        $b = $w.blocks[$i]
        foreach ($key in @('label', 'note')) {
            if ($b.$key) { $fields["blocks.$i.$key"] = $b.$key }
        }
        for ($j = 0; $j -lt $b.items.Count; $j++) {
            if ($b.items[$j].note) { $fields["blocks.$i.items.$j.note"] = $b.items[$j].note }
        }
    }
    $workouts[$w.id] = $fields
}
$seed = Get-Content (Join-Path $root 'assets\opentraining_workout_library.json') -Raw -Encoding UTF8 | ConvertFrom-Json
foreach ($w in $seed.workouts) { Workout $w }
Get-ChildItem (Join-Path $root 'apps\android\app\src\main\assets\programs\*.json') | Sort-Object Name | ForEach-Object {
    $bundle = Get-Content $_.FullName -Raw -Encoding UTF8 | ConvertFrom-Json
    foreach ($w in $bundle.contents.workouts) { Workout $w }
    foreach ($p in $bundle.contents.programs) {
        $fields = [ordered]@{ name = $p.name; description = $p.description }
        foreach ($s in $p.sessions) {
            if ($s.title) { $fields["sessions.$($s.id).title"] = $s.title }
            if ($s.notes) { $fields["sessions.$($s.id).notes"] = $s.notes }
        }
        $programs[$p.id] = $fields
    }
}
$catalog = [ordered]@{ version = 1; workouts = $workouts; programs = $programs }
$utf8 = New-Object System.Text.UTF8Encoding($false)
[IO.File]::WriteAllText((Join-Path $output 'originals.json'), ($catalog | ConvertTo-Json -Depth 30), $utf8)
foreach ($file in @('phrases.tsv', 'templates.tsv')) {
    [IO.File]::WriteAllText((Join-Path $output $file), [IO.File]::ReadAllText((Join-Path $PSScriptRoot $file)), $utf8)
}
$modelOutput = Join-Path $root 'apps\android\core\model\src\main\resources\content'
New-Item -ItemType Directory -Force $modelOutput | Out-Null
$movementSources = @{}
foreach ($m in $seed.movements) { $movementSources[$m.key] = @($m.nameEn, $m.nameEs) }
foreach ($file in @('ExpansionMovements.kt', 'GymMovements.kt')) {
    $source = [IO.File]::ReadAllText((Join-Path $root "apps\android\core\domain\src\main\kotlin\dev\trainingplus\core\domain\$file"))
    $pattern = if ($file -eq 'GymMovements.kt') { 'gym\(\s*\w+,\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)"' } else { 'move\(\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)"' }
    foreach ($match in [regex]::Matches($source, $pattern)) {
        $movementSources[$match.Groups[1].Value] = @([regex]::Unescape($match.Groups[2].Value), [regex]::Unescape($match.Groups[3].Value))
    }
}
$movementTranslations = @{}
Get-Content (Join-Path $PSScriptRoot 'movements.tsv') -Encoding UTF8 | Where-Object { $_ -and -not $_.StartsWith('#') } | ForEach-Object {
    $columns = $_.Split('|')
    if ($columns.Count -ne 3) { throw "Invalid movement translation: $_" }
    $movementTranslations[$columns[0]] = @($columns[1], $columns[2])
}
$movementRows = foreach ($key in ($movementSources.Keys | Sort-Object)) {
    $translated = $movementTranslations[$key]
    "$key|$($movementSources[$key][0])|$($movementSources[$key][1])|$($translated -join '|')"
}
[IO.File]::WriteAllLines((Join-Path $modelOutput 'movement-names.tsv'), [string[]]$movementRows, $utf8)
[IO.File]::WriteAllText((Join-Path $modelOutput 'movement-extra.tsv'), [IO.File]::ReadAllText((Join-Path $PSScriptRoot 'movements.tsv')), $utf8)
Write-Output "Generated overlay v1: $($workouts.Count) workouts, $($programs.Count) programs."
