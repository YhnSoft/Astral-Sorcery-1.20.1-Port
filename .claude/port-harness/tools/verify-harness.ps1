#requires -Version 5.1
<#
.SYNOPSIS
    Non-destructive self-check of the port harness wiring. Confirms the scaffold is internally
    consistent WITHOUT launching heavy gradle tasks or touching the live port source. Run this
    before trusting the loop.

    For the full fail-safe proof (fault injection), see README.md > "Verifying the system".
#>
[CmdletBinding()]
param([string] $RepoRoot)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$harnessRoot = Split-Path -Parent $PSScriptRoot
if (-not $RepoRoot) { $RepoRoot = (Resolve-Path (Join-Path $harnessRoot '..\..')).Path }

$pass = 0; $fail = 0
function Check([string] $name, [scriptblock] $test) {
    try {
        if (& $test) { Write-Host ("  [OK]   {0}" -f $name) -ForegroundColor Green; $script:pass++ }
        else         { Write-Host ("  [FAIL] {0}" -f $name) -ForegroundColor Red;   $script:fail++ }
    }
    catch { Write-Host ("  [FAIL] {0} -> {1}" -f $name, $_.Exception.Message) -ForegroundColor Red; $script:fail++ }
}

Write-Host "Harness wiring self-check" -ForegroundColor White

Check "repo root has gradlew.bat"        { Test-Path (Join-Path $RepoRoot 'gradlew.bat') }
Check "Reference Source present"          { Test-Path (Join-Path $RepoRoot '.claude\reference\AstralSorcery-1.16') }
Check "gate-config.json parses"          { $null = Get-Content -Raw (Join-Path $harnessRoot 'gates\gate-config.json') | ConvertFrom-Json; $true }

$cfg = Get-Content -Raw (Join-Path $harnessRoot 'gates\gate-config.json') | ConvertFrom-Json
$gateIds = @($cfg.gates | ForEach-Object { $_.id })
Check "every phase references known gates" {
    $bad = @()
    foreach ($p in $cfg.phases) { foreach ($g in $p.gates) { if ($gateIds -notcontains $g) { $bad += "$($p.name):$g" } } }
    if ($bad.Count) { throw ("unknown gates -> " + ($bad -join ', ')) }
    $true
}

# Parse every harness script for syntax errors (no execution).
$scripts = Get-ChildItem -LiteralPath $harnessRoot -Recurse -Filter '*.ps1'
foreach ($s in $scripts) {
    Check ("parses: " + $s.Name) {
        $errors = $null
        [System.Management.Automation.Language.Parser]::ParseFile($s.FullName, [ref] $null, [ref] $errors) | Out-Null
        if ($errors -and $errors.Count -gt 0) { throw ($errors[0].Message) }
        $true
    }
}

# Validate any present Work Orders against the gate vocabulary.
$woDir = Join-Path $harnessRoot 'work-orders'
if (Test-Path $woDir) {
    Get-ChildItem -LiteralPath $woDir -Filter '*.json' | Where-Object { $_.BaseName -notlike '_*' } | ForEach-Object {
        $woFile = $_
        Check ("work order valid: " + $woFile.Name) {
            $wo = Get-Content -Raw -LiteralPath $woFile.FullName | ConvertFrom-Json
            if (-not $wo.id) { throw 'missing id' }
            foreach ($g in @($wo.acceptanceGates)) { if ($gateIds -notcontains $g) { throw "unknown gate $g" } }
            $true
        }
    }
}

Write-Host ""
if ($fail -eq 0) { Write-Host ("WIRING OK ({0} checks passed)" -f $pass) -ForegroundColor Green; exit 0 }
Write-Host ("WIRING PROBLEMS: {0} failed, {1} passed" -f $fail, $pass) -ForegroundColor Red; exit 1
