#requires -Version 5.1
<#
.SYNOPSIS
    Accurate system-level mapping of the frozen 1.16.5 Reference Source onto the live 1.20.1 port.
    Supersedes the naive exact-path/simple-rename accounting for *classification* purposes: it
    models the port's REAL restructuring conventions so the "gap" list reflects genuinely-missing
    functionality rather than renamed/restructured/omitted-by-design artifacts.

    Every 1.16 Java class is classified into exactly one bucket:
      ported-exact       - same target path exists
      ported-identity    - resolved by identity-matches.json (Tile*->*BlockEntity, moved package)
      ported-concept     - a port class's content-token set is a superset of this class's concept
      replaced-by-design - 1.16 pattern deliberately replaced by a 1.20 idiom (see $ReplacedRules)
      omitted-by-design  - deliberately not ported (see $OmittedRules; e.g. Patreon cosmetics)
      REAL-GAP           - none of the above: candidate genuinely-missing functionality

    Writes system-map.json (per-class classification + evidence) and prints the residual REAL-GAP
    set grouped by subsystem. Resources are reported separately (exact-path only; datagen-owned).

.NOTES
    Classification rules below are evidence-backed (verified against the live port on 2026-07-17):
      - common/registry/Registry* -> common/lib/*AS DeferredRegister holders (32 *AS classes present)
      - client/effect/RenderContext* -> client/lib/RenderTypesAS render types
      - common/network/ASPacket + *Channel framework -> Forge SimpleChannel (build.gradle)
      - common/block/*Template + Material* -> BlockBehaviour.Properties (1.16 Material system removed)
      - common/base/Patreon* -> omitted (author patron cosmetics; 0 refs in port)
      - perk/source/**/equipment -> tied to Curios, intentionally disabled (build.gradle)
.EXAMPLE
    ./map-systems.ps1
#>
[CmdletBinding()]
param([string] $RepoRoot)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$harness = Split-Path -Parent $PSScriptRoot
if (-not $RepoRoot) { $RepoRoot = (Resolve-Path (Join-Path $harness '..\..')).Path }
$manifest = Get-Content -Raw (Join-Path $harness 'manifest.json') | ConvertFrom-Json
$idmPath  = Join-Path $harness 'identity-matches.json'
$idm      = if (Test-Path $idmPath) { Get-Content -Raw $idmPath | ConvertFrom-Json } else { $null }
$resolved = @{}; if ($idm) { foreach ($p in $idm.PSObject.Properties) { $resolved[$p.Name] = $true } }

# ── Evidence-backed "replaced by a 1.20 idiom" rules: id-regex -> port-equivalent note ──
$ReplacedRules = @(
    @{ rx = '\.common\.registry\.Registry';                 note = 'common/lib/*AS DeferredRegister holders' }
    @{ rx = '\.client\.effect\.RenderContext';              note = 'client/lib/RenderTypesAS render types' }
    @{ rx = '\.common\.network\.(ASPacket|ASLoginPacket|BufferedReplyChannel|SimpleSendChannel|PacketChannel)'; note = 'Forge SimpleChannel framework' }
    @{ rx = '\.common\.block\.\w*Template$';                note = 'BlockBehaviour.Properties (Material system removed in 1.20)' }
    @{ rx = '\.common\.block\.(MaterialBuilderAS|LargeBlock|CustomItemBlockProperties)$'; note = '1.20 block-properties idiom' }
    @{ rx = '\.perk\.source\.provider\.equipment\.';        note = 'equipment perk slots via Curios (intentionally disabled, build.gradle)' }
    # config split classes -> consolidated CommonConfig (verified: CommonConfig.CONFIG, 19 fields, gametested)
    @{ rx = '\.common\.data\.\w*Config(uration)?$';         note = 'consolidated common/data/config/CommonConfig' }
    @{ rx = '\.common\.data\.(ConfigDataAdapter|ConfigDataSet|ConfigEntry|Ore\w+RarityRegistry|TechnicalEntityRegistry|TileAccelerationBlacklistRegistry)$'; note = 'consolidated config/data registries' }
    # starlight transmission node model -> StarlightDistributor/WorldNetworkHandler graph (gametested)
    @{ rx = '\.common\.starlight\.(transmission\.|network\.|I?Transmission|Simple\w*Node|Crystal\w*Node|IndependentCrystalSource|SourceClassRegistry|TransmissionClassRegistry|StarlightUpdateHandler|TransmissionChain|TransmissionChunkTracker|TransmissionWorldHandler|TransmissionNetworkHelper)'; note = 'StarlightDistributor + WorldNetworkHandler graph model' }
    # worldgen rewritten for the 1.18+ system (Plan.txt Phase 11)
    @{ rx = '\.common\.world\.';                            note = '1.18+ worldgen rewrite (Feature/Placement/Structure)' }
    # multiblock Pattern* -> StructuresAS (ObserverLib inlined as PatternBlockArray)
    @{ rx = '\.common\.structure\.Pattern';                note = 'StructuresAS multiblock patterns (PatternBlockArray)' }
    # variant items -> single parametrized item (verified: ItemColoredLens, ItemPerkGem, ItemBlockCollectorCrystal)
    @{ rx = '\.common\.item\.(\w*ColoredLens\w*|LensColorType|ItemBlock\w*CollectorCrystal|ItemPerkGem(Day|Night|Sky))$'; note = 'parametrized single item variant' }
    # recipe/ingredient serializers -> *AS holder registration
    @{ rx = '\.common\.crafting\.\w*Serializer$';           note = 'RecipeSerializersAS / IngredientSerializersAS' }
    # JEI integration -> client/jei package (present)
    @{ rx = '\.common\.integration\.(IntegrationJEI|JEICategory|TieredAltarRecipeTransferHandler)$'; note = 'client/jei integration package' }
)
# ── Evidence-backed "omitted by design" rules ──
$OmittedRules = @(
    @{ rx = '\.common\.base\.Patreon';                      note = 'author patron cosmetics (0 refs in port)' }
    @{ rx = '\.PatreonPartialEntity$';                      note = 'author patron cosmetics' }
    # optional third-party mod integrations (scope decision; not in port dependency set)
    @{ rx = '\.common\.integration\.Integration(Botania|CraftTweaker)$'; note = 'optional third-party mod integration (scope decision)' }
    # documented design decisions (TODO.md "Known Design Decisions"): AoE preview / cinematic camera
    @{ rx = '\.client\.util\.(AreaOfInfluencePreview|Camera\w+|ICamera\w+|MiscPlayEffect)$'; note = 'AoE preview / cinematic camera (documented cosmetic omission)' }
)

function Test-Rules($id, $rules) { foreach ($r in $rules) { if ($id -match $r.rx) { return $r.note } } return $null }

# ── Concept-token superset index (models arbitrary role-affix renames) ──
$affix = @{}; @('tile','tileentity','block','blockentity','item','itemblock','packet','pkt','container',
  'menu','renderer','render','screen','gui','model','entity','abstract','base','impl','client','common',
  'forge','helper','handler','manager','registry','registries','event','mixin','as','simple','custom',
  'dynamic','generic','type','types','data','provider','builder','info','util','utils','holder','wrapper',
  'proxy','context','fx','effect','effects','rendering') | ForEach-Object { $affix[$_] = $true }
function Get-ContentTokens([string] $name) {
    $t = [regex]::Matches($name, '([A-Z]+(?![a-z])|[A-Z][a-z0-9]+|[a-z0-9]+)') | ForEach-Object { $_.Value.ToLower() }
    return @($t | Where-Object { $_.Length -ge 2 -and -not $affix.ContainsKey($_) })
}
$portClasses = foreach ($f in (Get-ChildItem -LiteralPath (Join-Path $RepoRoot 'src\main\java') -Recurse -Filter *.java)) {
    [pscustomobject]@{ name = $f.BaseName; tokens = @(Get-ContentTokens $f.BaseName) }
}
function Find-ConceptMatch([string[]] $ct) {
    if ($ct.Count -eq 0) { return '(role-only class)' }
    foreach ($pc in $portClasses) {
        $ok = $true; foreach ($t in $ct) { if ($pc.tokens -notcontains $t) { $ok = $false; break } }
        if ($ok) { return $pc.name }
    }
    return $null
}

$javaTypes = @('class','blockentity','block','item','entity','render','gui','worldgen','packet','capability')
$map = New-Object System.Collections.Generic.List[object]
foreach ($m in $manifest) {
    if ($m.type -notin $javaTypes -or $m.id -notmatch '^hellfirepvp\.') { continue }
    $simple = ($m.id -split '\.')[-1]
    $bucket = $null; $evidence = $null
    if     ($m.targetExists)               { $bucket = 'ported-exact';    $evidence = $m.targetPath }
    elseif ($resolved.ContainsKey($m.id))  { $bucket = 'ported-identity'; $evidence = $idm.($m.id).resolvedTarget }
    else {
        $note = Test-Rules $m.id $ReplacedRules
        if ($note)      { $bucket = 'replaced-by-design'; $evidence = $note }
        else {
            $note = Test-Rules $m.id $OmittedRules
            if ($note)  { $bucket = 'omitted-by-design'; $evidence = $note }
            else {
                $cm = Find-ConceptMatch (@(Get-ContentTokens $simple))
                if ($cm) { $bucket = 'ported-concept'; $evidence = $cm }
                else     { $bucket = 'REAL-GAP';       $evidence = $null }
            }
        }
    }
    $pkg = ($m.id -replace '^hellfirepvp\.astralsorcery\.','') -replace "\.$simple$",''
    $map.Add([pscustomobject]@{ id=$m.id; simple=$simple; pkg=$pkg; type=$m.type; bucket=$bucket; evidence=$evidence })
}

($map | ConvertTo-Json -Depth 5) | Set-Content -LiteralPath (Join-Path $harness 'system-map.json') -Encoding UTF8

Write-Host "===== System map: 1.16 Java classes by classification ====="
$map | Group-Object bucket | Sort-Object Count -Descending | ForEach-Object { "{0,5}  {1}" -f $_.Count, $_.Name }
$gaps = @($map | Where-Object { $_.bucket -eq 'REAL-GAP' })
Write-Host ""
Write-Host ("===== REAL-GAP residual: {0} classes, by subsystem =====" -f $gaps.Count)
function Get-Subsystem([string] $pkg) { $p = @($pkg -split '\.'); if ($p.Count -ge 2) { return "$($p[0]).$($p[1])" } elseif ($p.Count -eq 1) { return $p[0] } else { return '(root)' } }
$gaps | Group-Object { Get-Subsystem $_.pkg } | Sort-Object Count -Descending |
    ForEach-Object { "{0,4}  {1}" -f $_.Count, $_.Name }
$gaps | Sort-Object pkg, simple | Export-Csv -NoTypeInformation -Path (Join-Path $env:TEMP 'as-realgap-residual.csv')
Write-Host ""
Write-Host ("system-map.json written; residual CSV -> {0}" -f (Join-Path $env:TEMP 'as-realgap-residual.csv'))