#requires -Version 5.1
<#
.SYNOPSIS
    Deflates false 'pending' in the Coverage Ledger. Exact-path matching misses artifacts that
    were ported under a renamed/moved file (the TileEntity->BlockEntity rename, package
    reorganizations, Container->Menu, etc.). This indexes the live port's Java files by simple
    class name and resolves manifest entries to their real ported target by identity, not path.

    Writes identity-matches.json (manifestId -> resolvedTarget). reconcile-coverage.ps1 consults
    it so moved/renamed artifacts count as 'exists_unverified' rather than 'pending'.

.EXAMPLE
    ./match-identity.ps1
#>
[CmdletBinding()]
param([string] $RepoRoot)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$harnessRoot  = Split-Path -Parent $PSScriptRoot
if (-not $RepoRoot) { $RepoRoot = (Resolve-Path (Join-Path $harnessRoot '..\..')).Path }
$manifestPath = Join-Path $harnessRoot 'manifest.json'
$outPath      = Join-Path $harnessRoot 'identity-matches.json'
if (-not (Test-Path $manifestPath)) { throw "manifest.json not found - run build-manifest.ps1 first." }
$manifest = Get-Content -Raw -LiteralPath $manifestPath | ConvertFrom-Json

# ── Index live port Java files: simple class name -> array of relative target paths ──
$javaRoot = Join-Path $RepoRoot 'src\main\java'
$index = @{}
if (Test-Path $javaRoot) {
    foreach ($f in (Get-ChildItem -LiteralPath $javaRoot -Recurse -Filter '*.java')) {
        $name = $f.BaseName
        $rel  = 'src/main/java/' + (($f.FullName.Substring($javaRoot.Length).TrimStart('\', '/')) -replace '\\', '/')
        if ($index.ContainsKey($name)) { $index[$name] = @($index[$name]) + $rel }
        else                           { $index[$name] = @($rel) }
    }
}

# ── Candidate names for a 1.16 simple name under 1.20.1 rename families ───────────
function Get-CandidateNames([string] $simple) {
    $c = @($simple)                                                  # same name, moved package
    if ($simple -match '^Tile(.+)$')      { $c += "$($Matches[1])BlockEntity"; $c += "$($Matches[1])Tile"; $c += $Matches[1] }
    if ($simple -match '^(.+)Tile$')      { $c += "$($Matches[1])BlockEntity" }
    if ($simple -match 'TileEntity')      { $c += ($simple -replace 'TileEntity', 'BlockEntity') }
    if ($simple -match '^Container(.+)$') { $c += "$($Matches[1])Menu"; $c += "$($Matches[1])Container" }
    if ($simple -match '^(.+)Container$') { $c += "$($Matches[1])Menu" }
    return @($c | Select-Object -Unique)
}

$javaTypes = @('class', 'blockentity', 'block', 'item', 'entity', 'render', 'gui', 'worldgen', 'packet', 'capability')
$resolved  = [ordered]@{}
$moved = 0; $renamed = 0; $missing = 0

foreach ($m in $manifest) {
    if ($m.id -notmatch '^hellfirepvp\.') { continue }              # java entries only
    if ($javaTypes -notcontains $m.type)  { continue }
    if (Test-Path (Join-Path $RepoRoot ([string] $m.targetPath))) { continue }   # exact path already present

    $simple = ($m.id -split '\.')[-1]
    $found = $null; $via = $null
    foreach ($cn in (Get-CandidateNames $simple)) {
        if ($index.ContainsKey($cn)) { $found = @($index[$cn])[0]; $via = $cn; break }
    }

    if ($found) {
        $resolved[$m.id] = [ordered]@{ resolvedTarget = $found; matchedName = $via; exactName = ($via -eq $simple) }
        if ($via -eq $simple) { $moved++ } else { $renamed++ }
    }
    else { $missing++ }
}

($resolved | ConvertTo-Json -Depth 6) | Set-Content -LiteralPath $outPath -Encoding UTF8

Write-Host ""
Write-Host "Identity matches: $outPath" -ForegroundColor Green
Write-Host ("  moved   (same name, different package): {0}" -f $moved)
Write-Host ("  renamed (Tile*->*BlockEntity, etc.):    {0}" -f $renamed)
Write-Host ("  still genuinely missing (java):         {0}" -f $missing)
Write-Host ("  resolved total: {0}" -f ($moved + $renamed))
