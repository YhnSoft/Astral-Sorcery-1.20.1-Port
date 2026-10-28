#requires -Version 5.1
<#
.SYNOPSIS
    Reconciles the Coverage Ledger against the Port Manifest and all Work Orders. Enforces the
    delivery invariant: NO SILENT DROPS. Every manifest entry must be `passed` or `deferred`
    (with a justification). With -Delivery, refuses (non-zero exit) if anything is still
    pending/in_progress or deferred-without-justification.

.EXAMPLE
    ./reconcile-coverage.ps1            # write/update coverage.json + print a summary
    ./reconcile-coverage.ps1 -Delivery  # also gate delivery readiness (exit != 0 if not ready)
#>
[CmdletBinding()]
param(
    [string] $RepoRoot,
    [switch] $Delivery
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$harnessRoot  = Split-Path -Parent $PSScriptRoot
if (-not $RepoRoot) { $RepoRoot = (Resolve-Path (Join-Path $harnessRoot '..\..')).Path }
$manifestPath = Join-Path $harnessRoot 'manifest.json'
$woDir        = Join-Path $harnessRoot 'work-orders'
$outPath      = Join-Path $harnessRoot 'coverage.json'
if (-not (Test-Path $manifestPath)) { throw "manifest.json not found - run build-manifest.ps1 first." }

$manifest = Get-Content -Raw -LiteralPath $manifestPath | ConvertFrom-Json

# Optional identity-match map (manifestId -> resolvedTarget) from match-identity.ps1, so
# ported-but-renamed/moved files count as present rather than phantom 'pending'.
$idMatchPath = Join-Path $harnessRoot 'identity-matches.json'
$idMatchIds  = @{}
if (Test-Path $idMatchPath) {
    $idObj = Get-Content -Raw -LiteralPath $idMatchPath | ConvertFrom-Json
    foreach ($p in $idObj.PSObject.Properties) { $idMatchIds[$p.Name] = $true }
}

# Build manifestId -> {woStatus, woId, justification} from every real Work Order.
$byId = @{}
if (Test-Path $woDir) {
    Get-ChildItem -LiteralPath $woDir -Filter '*.json' | Where-Object { $_.BaseName -notlike '_*' } | ForEach-Object {
        $wo = Get-Content -Raw -LiteralPath $_.FullName | ConvertFrom-Json
        $just = $null
        if ($wo.PSObject.Properties.Name -contains 'justification') { $just = $wo.justification }
        foreach ($mid in @($wo.scope)) {
            $byId[$mid] = [pscustomobject]@{ woStatus = $wo.status; woId = $wo.id; justification = $just }
        }
    }
}

function Convert-WoStatusToLedger([string] $woStatus) {
    switch ($woStatus) {
        'passed'         { return 'passed' }
        'escalated'      { return 'deferred' }
        'needs_revision' { return 'in_progress' }
        'in_progress'    { return 'in_progress' }
        default          { return 'pending' }
    }
}

$ledger     = New-Object System.Collections.Generic.List[object]
$counts     = @{ passed = 0; deferred = 0; in_progress = 0; exists_unverified = 0; pending = 0 }
$violations = New-Object System.Collections.Generic.List[string]

foreach ($m in $manifest) {
    $woId = $null; $just = $null
    if ($byId.ContainsKey($m.id)) {
        $info   = $byId[$m.id]
        $status = Convert-WoStatusToLedger $info.woStatus
        $woId   = $info.woId
        $just   = $info.justification
    }
    else {
        # Not yet claimed by a Work Order: distinguish "already in the live port but unproven"
        # from "not started". Existence is NOT acceptance - only a green ladder is.
        $exists = $false
        if ($m.targetPath) { $exists = Test-Path (Join-Path $RepoRoot ([string] $m.targetPath)) }
        if (-not $exists -and $idMatchIds.ContainsKey($m.id)) { $exists = $true }   # ported under a renamed/moved file
        if ($exists) { $status = 'exists_unverified' } else { $status = 'pending' }
    }
    if ($status -eq 'deferred' -and [string]::IsNullOrWhiteSpace([string] $just)) {
        $violations.Add("DEFERRED WITHOUT JUSTIFICATION: $($m.id) (via $woId)")
    }
    $counts[$status]++
    $ledger.Add([ordered]@{ id = $m.id; type = $m.type; status = $status; workOrder = $woId; justification = $just })
}

$openCount = $counts['pending'] + $counts['in_progress'] + $counts['exists_unverified']
$report = [ordered]@{
    reconciledAt   = (Get-Date).ToString('o')
    totalArtifacts = $manifest.Count
    counts         = $counts
    deliveryReady  = (($openCount -eq 0) -and ($violations.Count -eq 0))
    violations     = @($violations)
    entries        = $ledger
}
($report | ConvertTo-Json -Depth 6) | Set-Content -LiteralPath $outPath -Encoding UTF8

Write-Host ""
Write-Host "Coverage Ledger: $outPath" -ForegroundColor White
Write-Host ("  passed={0}  deferred={1}  exists_unverified={2}  in_progress={3}  pending={4}  (total {5})" -f `
    $counts['passed'], $counts['deferred'], $counts['exists_unverified'], $counts['in_progress'], $counts['pending'], $manifest.Count)

if (-not $Delivery) { exit 0 }

# ── Delivery gate ────────────────────────────────────────────────────────────────
if ($openCount -gt 0) {
    Write-Host ("DELIVERY REFUSED: {0} unproven artifact(s) - exists_unverified={1}, in_progress={2}, pending={3}. Existence is not acceptance; only green gates count." -f `
        $openCount, $counts['exists_unverified'], $counts['in_progress'], $counts['pending']) -ForegroundColor Red
    exit 2
}
if ($violations.Count -gt 0) {
    Write-Host "DELIVERY REFUSED: deferrals without justification:" -ForegroundColor Red
    $violations | ForEach-Object { Write-Host "  - $_" -ForegroundColor Red }
    exit 3
}
Write-Host "DELIVERY READY: 100% of the manifest is passed or justified-deferred." -ForegroundColor Green
exit 0
