#requires -Version 5.1
<#
.SYNOPSIS
    The Convergence Controller. Runs ONE verify-and-advance iteration for a Work Order:
    invoke the Verification Ladder, then either accept (write provenance, advance the ledger)
    or record the failure and bound the loop — escalating to the Director on exhaustion.

.DESCRIPTION
    The Executor (the LLM/human) applies transforms BETWEEN iterations. This controller is the
    state machine around that: it never lets the Executor<->AST_LSP loop run unbounded, and it
    never marks anything ACCEPTED without an all-green ladder run (fail-closed).

    Workflow:
        1. Executor edits the port to satisfy WO-XXXX.
        2. ./loop.ps1 -WorkOrderId WO-XXXX        # verifies + advances state
        3. If status -> needs_revision: read flags/, revise, go to 1.
           If status -> passed: done.
           If status -> escalated: Director ruling required.

.EXAMPLE
    ./loop.ps1 -WorkOrderId WO-0001
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $WorkOrderId,
    [string] $RepoRoot,
    [int]    $MaxAttempts
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$harnessRoot = Split-Path -Parent $PSScriptRoot
if (-not $RepoRoot) { $RepoRoot = (Resolve-Path (Join-Path $harnessRoot '..\..')).Path }

$woPath = Join-Path $harnessRoot "work-orders\$WorkOrderId.json"
if (-not (Test-Path $woPath)) { throw "Work order $WorkOrderId not found at $woPath" }
$wo = Get-Content -Raw -LiteralPath $woPath | ConvertFrom-Json

if (-not $MaxAttempts) {
    $MaxAttempts = if ($wo.PSObject.Properties.Name -contains 'maxAttempts' -and $wo.maxAttempts) { [int] $wo.maxAttempts } else { 3 }
}

$relDir  = Join-Path $harnessRoot 'rel'
$provDir = Join-Path $harnessRoot 'provenance'
New-Item -ItemType Directory -Force -Path $relDir, $provDir | Out-Null

# ── Run the ladder for this Work Order's acceptance gates ────────────────────────
$runGates = Join-Path $harnessRoot 'gates\run-gates.ps1'
$gateSplat = @{ WorkOrder = $WorkOrderId }
if ($wo.acceptanceGates -and @($wo.acceptanceGates).Count -gt 0) { $gateSplat.Gates = @($wo.acceptanceGates) }
elseif ($wo.phase)                                               { $gateSplat.Phase = $wo.phase }
else { throw "Work order $WorkOrderId declares neither acceptanceGates nor phase." }

& $runGates @gateSplat
$gatesPassed = ($LASTEXITCODE -eq 0)

# ── Advance state ───────────────────────────────────────────────────────────────
if ($gatesPassed) {
    $wo.status = 'passed'

    # Provenance: resolve scope ids against the manifest and hash each target artifact.
    $manifestPath = Join-Path $harnessRoot 'manifest.json'
    $artifacts = @()
    if (Test-Path $manifestPath) {
        $manifest = Get-Content -Raw -LiteralPath $manifestPath | ConvertFrom-Json
        foreach ($mid in @($wo.scope)) {
            $entry = $manifest | Where-Object { $_.id -eq $mid } | Select-Object -First 1
            $tp    = if ($entry) { $entry.targetPath } else { $null }
            $hash  = 'UNKNOWN'
            if ($tp) {
                $full = Join-Path $RepoRoot $tp
                $hash = if (Test-Path $full) { (Get-FileHash -LiteralPath $full -Algorithm SHA256).Hash } else { 'MISSING' }
            }
            $artifacts += [ordered]@{ manifestId = $mid; targetPath = $tp; contentHash = $hash }
        }
    }

    if ($gateSplat.Keys -contains 'Gates') { $passingGateRun = @($gateSplat.Gates) } else { $passingGateRun = @($wo.phase) }
    $prov = [ordered]@{
        workOrder         = $WorkOrderId
        acceptedAt        = (Get-Date).ToString('o')
        transformsApplied = @($wo.references)
        passingGateRun    = $passingGateRun
        artifacts         = $artifacts
    }
    ($prov | ConvertTo-Json -Depth 8) | Set-Content -LiteralPath (Join-Path $provDir "$WorkOrderId.json") -Encoding UTF8

    Add-Content -LiteralPath (Join-Path $relDir 'log.md') `
        -Value ("- {0}  **{1} PASSED** - provenance written, {2} artifact(s) hashed." -f (Get-Date -Format o), $WorkOrderId, $artifacts.Count)
    Write-Host ("ACCEPTED: {0} - provenance recorded. Run reconcile-coverage.ps1 to advance the ledger." -f $WorkOrderId) -ForegroundColor Green
}
else {
    $wo.attempts = ([int] $wo.attempts) + 1

    # Append this run's flags to the WO history (Executor memory: never repeat a rejected fix).
    $lastRunPath = Join-Path $harnessRoot 'last-gate-run.json'
    if (Test-Path $lastRunPath) {
        $lastRun = Get-Content -Raw -LiteralPath $lastRunPath | ConvertFrom-Json
        $hist = @()
        if ($wo.PSObject.Properties.Name -contains 'history' -and $wo.history) { $hist = @($wo.history) }
        $wo.history = @($hist + @($lastRun.flags) | Where-Object { $_ } | Select-Object -Unique)
    }

    if ($wo.attempts -ge $MaxAttempts) {
        $wo.status = 'escalated'
        $esc = @"
## $(Get-Date -Format o) - ESCALATION: $WorkOrderId
- Exhausted $($wo.attempts)/$MaxAttempts attempts on gates [$((@($wo.acceptanceGates)) -join ', ')].
- Blocking flags: $((@($wo.history)) -join ', ')
- Director ruling required: re-scope, supply a missing reference/transform, or accept a justified deferral.

"@
        Add-Content -LiteralPath (Join-Path $relDir 'escalations.md') -Value $esc
        Write-Host ("ESCALATED: {0} after {1}/{2} attempts -> Director (see rel/escalations.md)." -f $WorkOrderId, $wo.attempts, $MaxAttempts) -ForegroundColor Red
    }
    else {
        $wo.status = 'needs_revision'
        Write-Host ("REVISE: {0} attempt {1}/{2} failed - read flags/, fix the ROOT cause, do not repeat the rejected fix." -f $WorkOrderId, $wo.attempts, $MaxAttempts) -ForegroundColor Yellow
    }
}

($wo | ConvertTo-Json -Depth 8) | Set-Content -LiteralPath $woPath -Encoding UTF8
