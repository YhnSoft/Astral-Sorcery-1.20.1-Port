#requires -Version 5.1
<#
.SYNOPSIS
    Builds the Port Manifest by scanning the frozen 1.16.5 Reference Source. Every source
    artifact appears exactly once, classified by type, with a coarse intra-mod dependency graph
    (from `import hellfirepvp.astralsorcery.*` lines). This is the basis for Work Order
    decomposition and Coverage Ledger accounting.

.EXAMPLE
    ./build-manifest.ps1
#>
[CmdletBinding()]
param(
    [string] $RepoRoot,
    [string] $ReferenceDir,
    [string] $OutPath
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$harnessRoot = Split-Path -Parent $PSScriptRoot
if (-not $RepoRoot)     { $RepoRoot     = (Resolve-Path (Join-Path $harnessRoot '..\..')).Path }
if (-not $ReferenceDir) { $ReferenceDir = Join-Path $RepoRoot '.claude\reference\AstralSorcery-1.16' }
if (-not $OutPath)      { $OutPath      = Join-Path $harnessRoot 'manifest.json' }
if (-not (Test-Path $ReferenceDir)) { throw "Reference Source not found: $ReferenceDir" }

function Get-JavaSubtype([string] $fullPath) {
    $txt = Get-Content -Raw -LiteralPath $fullPath -ErrorAction SilentlyContinue
    if (-not $txt) { return 'class' }
    if ($txt -match 'extends\s+\w*TileEntity|extends\s+\w*BlockEntity')           { return 'blockentity' }
    if ($txt -match 'extends\s+\w*Block\b')                                       { return 'block' }
    if ($txt -match 'extends\s+\w*Item\b')                                        { return 'item' }
    if ($txt -match 'extends\s+(TileEntityRenderer|EntityRenderer|TileEntitySpecialRenderer)') { return 'render' }
    if ($txt -match 'extends\s+\w*Entity\b')                                      { return 'entity' }
    if ($txt -match 'extends\s+(Screen|ContainerScreen)|extends\s+Container\b')   { return 'gui' }
    if ($txt -match '\bFeature<|class\s+\w*Feature\b|WorldGen')                   { return 'worldgen' }
    if ($txt -match 'SimpleChannel|registerMessage|IMessage|NetworkEvent')        { return 'packet' }
    if ($txt -match 'Capability|ICapability|LazyOptional')                        { return 'capability' }
    return 'class'
}

function Get-ArtifactType([string] $relPosix, [string] $fullPath, [bool] $isJava) {
    if ($isJava) { return (Get-JavaSubtype $fullPath) }
    switch -Regex ($relPosix) {
        '\.mixins\.json$'          { return 'mixin' }
        '/lang/.*\.json$'          { return 'lang' }
        '/models/.*\.json$'        { return 'model' }
        '/blockstates/.*\.json$'   { return 'blockstate' }
        '/textures/.*\.(png|mcmeta)$' { return 'texture' }
        '/recipes?/.*\.json$'      { return 'recipe' }
        '/loot_tables?/.*\.json$'  { return 'loot' }
        '/tags/.*\.json$'          { return 'tag' }
        '/advancements?/.*\.json$' { return 'advancement' }
        'sounds\.json$'            { return 'sound' }
        '\.cfg$'                   { return 'config' }
        default                    { return 'resource' }
    }
}

$sources = @(
    [pscustomobject]@{ Root = (Join-Path $ReferenceDir 'src\main\java');      IsJava = $true;  TargetPrefix = 'src/main/java/';      SrcPrefix = '.claude/reference/AstralSorcery-1.16/src/main/java/' },
    [pscustomobject]@{ Root = (Join-Path $ReferenceDir 'src\main\resources'); IsJava = $false; TargetPrefix = 'src/main/resources/'; SrcPrefix = '.claude/reference/AstralSorcery-1.16/src/main/resources/' }
)

$entries = New-Object System.Collections.Generic.List[object]

foreach ($s in $sources) {
    if (-not (Test-Path $s.Root)) { Write-Host "  (skip, not present: $($s.Root))" -ForegroundColor DarkGray; continue }
    $files = Get-ChildItem -LiteralPath $s.Root -Recurse -File
    foreach ($f in $files) {
        $rel       = $f.FullName.Substring($s.Root.Length).TrimStart('\', '/')
        $relPosix  = $rel -replace '\\', '/'
        $type      = Get-ArtifactType $relPosix $f.FullName $s.IsJava

        if ($s.IsJava) {
            $id = ($relPosix -replace '/', '.') -replace '\.java$', ''     # fully-qualified class name
        }
        else {
            $id = 'res:' + $relPosix
        }

        $deps = @()
        if ($s.IsJava) {
            $deps = @(
                Select-String -LiteralPath $f.FullName -Pattern '^\s*import\s+(hellfirepvp\.astralsorcery\.[^;]+);' -AllMatches |
                    ForEach-Object { $_.Matches } | ForEach-Object { $_.Groups[1].Value } |
                    Sort-Object -Unique
            )
        }

        $targetRel = $s.TargetPrefix + $relPosix
        $entries.Add([ordered]@{
            id           = $id
            type         = $type
            srcPath      = $s.SrcPrefix + $relPosix
            targetPath   = $targetRel
            targetExists = [bool](Test-Path (Join-Path $RepoRoot $targetRel))
            dependsOn    = $deps
            status       = 'pending'
            workOrder    = $null
        })
    }
}

$sorted = $entries | Sort-Object @{ Expression = { $_.type } }, @{ Expression = { $_.id } }
($sorted | ConvertTo-Json -Depth 6) | Set-Content -LiteralPath $OutPath -Encoding UTF8

Write-Host ""
Write-Host "Port Manifest written: $OutPath" -ForegroundColor Green
Write-Host ("Total artifacts: {0}" -f $sorted.Count) -ForegroundColor White
$present = @($sorted | Where-Object { $_.targetExists }).Count
Write-Host ("Targets already present in live port: {0} / {1}" -f $present, $sorted.Count) -ForegroundColor White
$sorted | Group-Object { $_.type } | Sort-Object Count -Descending | ForEach-Object {
    Write-Host ("  {0,6}  {1}" -f $_.Count, $_.Name)
}
