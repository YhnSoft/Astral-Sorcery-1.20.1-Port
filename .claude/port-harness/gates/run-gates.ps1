#requires -Version 5.1
<#
.SYNOPSIS
    The Verification Ladder (AST_LSP). Runs the deterministic gate sequence against the live
    Astral Sorcery 1.20.1 port, FAIL-CLOSED: stops at the first failing rung and emits a
    structured Flag JSON. Exit 0 only when every requested rung is green.

.DESCRIPTION
    This is the ground-truth reviewer of the closed loop. It does not judge — it runs the
    compiler, the linters, the schema validator, and the game, and reports what they say.

.EXAMPLE
    ./run-gates.ps1 -Phase phase1-registration -WorkOrder WO-0001
    ./run-gates.ps1 -Gates compile,checkstyle,spotbugs
#>
[CmdletBinding()]
param(
    [string[]] $Gates,
    [string]   $Phase,
    [string]   $WorkOrder = 'UNSCOPED',
    [string]   $RepoRoot,
    [string]   $ConfigPath,
    [string]   $FlagsDir,
    [int]      $ClientBootTimeoutSec = 90,
    [switch]   $ContinueOnFail
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

# ── Resolve paths ──────────────────────────────────────────────────────────────
$harnessRoot = Split-Path -Parent $PSScriptRoot                 # ...\.claude\port-harness
if (-not $RepoRoot)   { $RepoRoot   = (Resolve-Path (Join-Path $harnessRoot '..\..')).Path }
if (-not $ConfigPath) { $ConfigPath = Join-Path $PSScriptRoot 'gate-config.json' }
if (-not $FlagsDir)   { $FlagsDir   = Join-Path $harnessRoot 'flags' }

if (-not (Test-Path $ConfigPath)) { throw "gate-config.json not found at $ConfigPath" }
$config  = Get-Content -Raw -LiteralPath $ConfigPath | ConvertFrom-Json
$gradlew = Join-Path $RepoRoot 'gradlew.bat'
if (-not (Test-Path $gradlew)) { throw "gradlew.bat not found at $gradlew (is RepoRoot correct?)" }

New-Item -ItemType Directory -Force -Path $FlagsDir | Out-Null

# ── Resolve the gate list ───────────────────────────────────────────────────────
function Get-GateDef([string] $id) {
    $g = $config.gates | Where-Object { $_.id -eq $id } | Select-Object -First 1
    if (-not $g) { throw "Unknown gate '$id' (not declared in gate-config.json)" }
    return $g
}

if     ($Gates) { $gateIds = @($Gates) }
elseif ($Phase) {
    $p = $config.phases | Where-Object { $_.name -eq $Phase } | Select-Object -First 1
    if (-not $p) { throw "Unknown phase '$Phase'" }
    $gateIds = @($p.gates)
}
else { $gateIds = @($config.gates | ForEach-Object { $_.id }) }

# ── Diagnostic classification (maps tool output to a category + Smart Library hint) ─
function Get-DiagnosticCategory([string] $text) {
    switch -Regex ($text) {
        'cannot find symbol'                              { return 'unresolved-symbol' }
        'package .* does not exist'                       { return 'moved-package' }
        'incompatible types|cannot be applied to'         { return 'signature-change' }
        'Checkstyle rule violations|Checkstyle'           { return 'style-violation' }
        'SpotBugs|bug instances|Bug type'                 { return 'static-analysis' }
        'Missing registry|registration|RegistryObject'    { return 'registry-error' }
        'JsonSyntax|Malformed|validation failed|did not validate' { return 'data-validation' }
        'GameTest|test failed|tests failed'               { return 'runtime-failure' }
        default                                           { return 'uncategorized' }
    }
}

function Get-TransformHints([string] $text) {
    $hits = @()
    if ($text -match 'TileEntity')                 { $hits += 'TileEntity -> BlockEntity (deltas section 1)' }
    if ($text -match '\bWorld\b')                  { $hits += 'World -> Level (deltas section 1)' }
    if ($text -match 'Material')                   { $hits += 'Material removed -> BlockBehaviour.Properties + MapColor/SoundType (deltas section 3)' }
    if ($text -match 'MatrixStack')                { $hits += 'MatrixStack -> PoseStack (rendering-and-gui)' }
    if ($text -match 'ItemGroup|CreativeModeTab')  { $hits += 'CreativeModeTab via BuildCreativeModeTabContentsEvent (deltas section 3)' }
    if ($text -match 'Capability|LazyOptional')    { $hits += 'RegisterCapabilitiesEvent + CapabilityToken; LazyOptional stays (deltas section 4)' }
    if ($text -match 'CompoundNBT|ListNBT')        { $hits += 'CompoundNBT -> CompoundTag (rename only; NBT stays in 1.20.1)' }
    if ($text -match 'MatrixStack|GuiGraphics|blit') { $hits += 'GUI render moved onto GuiGraphics (rendering-and-gui)' }
    if ($hits.Count -eq 0) { $hits = @('(no rule matched - consult references/ in the vault)') }
    return $hits
}

function New-FlagId {
    $max = 0
    Get-ChildItem -LiteralPath $FlagsDir -Filter 'FLAG-*.json' -ErrorAction SilentlyContinue | ForEach-Object {
        if ($_.BaseName -match 'FLAG-(\d+)') { $n = [int] $Matches[1]; if ($n -gt $max) { $max = $n } }
    }
    return ('FLAG-{0:D4}' -f ($max + 1))
}

# ── Gate execution ──────────────────────────────────────────────────────────────
function Invoke-GradleGate($gate) {
    $taskArgs = @($gate.task) + @($gate.args) + @('--console=plain', '--stacktrace')
    Write-Host ("-- Gate [{0}] gradlew {1}" -f $gate.id, ($taskArgs -join ' ')) -ForegroundColor Cyan

    if ($gate.id -eq 'client_boot') { return Invoke-ClientBootGate $gate $taskArgs }

    Push-Location $RepoRoot
    try {
        $out  = & $gradlew @taskArgs 2>&1 | Out-String
        $code = $LASTEXITCODE
    }
    finally { Pop-Location }
    return [pscustomobject]@{ ExitCode = $code; Output = $out }
}

# Client boot is special: gradlew runClient does not self-terminate. Boot it, watch for an early
# crash, and if it survives the smoke window kill the process tree and call it a pass.
function Invoke-ClientBootGate($gate, $taskArgs) {
    $log = Join-Path $env:TEMP ("as-clientboot-{0}.log" -f $PID)
    if (Test-Path $log)        { Remove-Item -LiteralPath $log -Force }
    if (Test-Path "$log.err")  { Remove-Item -LiteralPath "$log.err" -Force }

    Push-Location $RepoRoot
    try {
        $proc   = Start-Process -FilePath $gradlew -ArgumentList $taskArgs -PassThru -NoNewWindow `
                                 -RedirectStandardOutput $log -RedirectStandardError "$log.err"
        $exited = $proc.WaitForExit($ClientBootTimeoutSec * 1000)
    }
    finally { Pop-Location }

    $text = ''
    if (Test-Path $log)       { $text += (Get-Content -Raw -LiteralPath $log -ErrorAction SilentlyContinue) }
    if (Test-Path "$log.err") { $text += (Get-Content -Raw -LiteralPath "$log.err" -ErrorAction SilentlyContinue) }

    if (-not $exited) {
        # Still alive after the smoke window => no early crash. Kill the tree, report pass.
        try { $proc.Kill($true) } catch { try { $proc.Kill() } catch { } }
        $proc.WaitForExit()
        if ($text -match 'Exception in thread|FATAL|crash report|Failed to start|Mixin apply failed') {
            return [pscustomobject]@{ ExitCode = 1; Output = $text }
        }
        return [pscustomobject]@{ ExitCode = 0; Output = "client booted and survived ${ClientBootTimeoutSec}s smoke window (no crash markers)" }
    }
    # Exited on its own inside the window => almost always a crash.
    return [pscustomobject]@{ ExitCode = $proc.ExitCode; Output = $text }
}

# ── Run the ladder ──────────────────────────────────────────────────────────────
Write-Host ("== Verification Ladder for {0}: [{1}]" -f $WorkOrder, ($gateIds -join ', ')) -ForegroundColor White
$results  = @()
$flags    = @()
$anyFail  = $false

foreach ($id in $gateIds) {
    $gate = Get-GateDef $id
    $r    = Invoke-GradleGate $gate
    $pass = ($r.ExitCode -eq 0)
    $results += [ordered]@{ id = $id; passed = $pass; exitCode = $r.ExitCode }

    if ($pass) {
        Write-Host ("   PASS [{0}]" -f $id) -ForegroundColor Green
        continue
    }

    $anyFail = $true
    $flagId  = New-FlagId
    $tail    = (($r.Output -split "`r?`n") | Select-Object -Last 80) -join "`n"
    $flag    = [ordered]@{
        id                 = $flagId
        workOrder          = $WorkOrder
        gate               = $id
        severity           = 'blocking'
        exitCode           = $r.ExitCode
        command            = ("gradlew {0} {1}" -f $gate.task, ($gate.args -join ' ')).Trim()
        category           = (Get-DiagnosticCategory $tail)
        suggestedTransform = (Get-TransformHints $tail)
        rawDiagnostic      = $tail
        timestamp          = (Get-Date).ToString('o')
    }
    $flagPath = Join-Path $FlagsDir "$flagId.json"
    ($flag | ConvertTo-Json -Depth 6) | Set-Content -LiteralPath $flagPath -Encoding UTF8
    $flags += $flagId
    Write-Host ("   FAIL [{0}] -> {1} ({2})" -f $id, $flagId, $flag.category) -ForegroundColor Red

    if (-not $ContinueOnFail) { break }   # fail-fast: a fail-closed ladder stops at the first wall
}

# ── Summary ─────────────────────────────────────────────────────────────────────
$summary = [ordered]@{
    workOrder = $WorkOrder
    runAt     = (Get-Date).ToString('o')
    gates     = $results
    flags     = $flags
    allPassed = (-not $anyFail)
}
($summary | ConvertTo-Json -Depth 6) | Set-Content -LiteralPath (Join-Path $harnessRoot 'last-gate-run.json') -Encoding UTF8

if ($anyFail) {
    Write-Host ("RESULT: REJECTED (fail-closed) - flags: {0}" -f ($flags -join ', ')) -ForegroundColor Red
    exit 1
}
Write-Host "RESULT: ACCEPTED (all requested gates green)" -ForegroundColor Green
exit 0
