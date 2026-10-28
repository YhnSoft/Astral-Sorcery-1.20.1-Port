# System Map — 1.16.5 Reference → 1.20.1 Port

*Generated 2026-07-17. Authoritative mapping of every 1.16.5 Astral Sorcery system onto the
live Forge 1.20.1 port, with a verified real-gap inventory. Supersedes the raw `coverage.json`
`pending` count for interpreting completeness.*

## Executive finding

**The port has no large body of missing gameplay functionality.** It compiles clean, passes all
27 GameTests, and boots into a world with a full client↔server registry handshake and zero
missing-content warnings. The harness's automatic ledger reports 1179 `pending` / 640 "genuinely
missing java" — but that number is an **upper bound polluted by naming-convention mismatch**: the
naive matcher (`match-identity.ps1`) only models `Tile*→*BlockEntity` and `Container*→*Menu`, while
the port systematically restructured under conventions it can't see (`Registry*→*AS`,
`RenderContext*→RenderTypesAS`, config-split→`CommonConfig`, transmission-nodes→`StarlightDistributor`,
variant-classes→parametrized items/blocks, etc.).

After modelling the port's real conventions (`tools/map-systems.ps1`) and hand-verifying every major
subsystem against the live source, the accurate classification of the 1,319 reference Java artifacts is:

| Bucket | Count | Meaning |
|---|---:|---|
| ported-exact | 586 | same target path present |
| ported-concept | 192 | a port class's concept-token set is a superset (any rename) |
| ported-identity | 93 | resolved by `identity-matches.json` (Tile→BlockEntity, moved package) |
| replaced-by-design | 87 | 1.16 pattern deliberately replaced by a 1.20 idiom |
| omitted-by-design | 39 | deliberately not ported (Patreon cosmetics, optional integrations, AoE) |
| **REAL-GAP residual** | **322** | no automatic match — **but hand-verification shows this is still ~95% restructuring** |

The 322 residual is a **superset** of true gaps, not the gap set. Below, each residual subsystem is
classified from direct source inspection.

## Verified system-by-system map

| 1.16 subsystem | Residual | Verdict | Evidence in port |
|---|---:|---|---|
| `common.block` (variants) | 35 | **Ported (consolidated)** | Marble/BlackMarble/InfusedWood variants → `BlocksAS` + blockstates; `BlockCelestialGateway`→`BlocksAS.GATEWAY` (gametested); `Properties*`→`BlockBehaviour.Properties` |
| `common.perk` AttributeType/Modifier | 40 | **Ported (consolidated)** | 30 `AttributeType*` → instances in `PerkAttributeTypesAS` via `AttributeTypeRegistry`; `ModifierSource`→`PerkAttributeHelper` (tree path works) |
| `common.data` config/data | 43 | **Ported (consolidated)** | `GeneralConfig`/`PerkConfig`/`ServerConfig`… → `common/data/config/CommonConfig` (19 fields, gametested); perk data → `perk/data/`; Patreon-flare data omitted |
| `common.starlight` transmission | 18 | **Ported (restructured)** | `*TransmissionNode`/`I*` → `StarlightDistributor` + `WorldNetworkHandler` graph (7 distributor GameTests) |
| `common.world` worldgen | 15 | **Ported (rewritten)** | 1.18+ rewrite: `*Structure`, `AstralConfig*Placement`, `RockCrystalFeature`, `MarbleVeinFeature` (Plan.txt Phase 11) |
| `common.structure` `Pattern*` | 11 | **Ported (consolidated)** | Multiblock patterns → `StructuresAS` (ObserverLib inlined as `PatternBlockArray`) |
| `common.item` variants | 17 | **Ported (parametrized)** | 7 `ItemColoredLens*`→`ItemColoredLens`+`LensColorType`; `ItemPerkGem*`→`ItemPerkGem`; collector-crystal item→`ItemBlockCollectorCrystal` (gametested) |
| `common.crafting` serializers | 13 | **Ported (restructured)** | `*Serializer`→`RecipeSerializersAS`/`IngredientSerializersAS`; `AltarRecipeGrid`/recipe logic present |
| `common.tile` receivers | 11 | **Ported (merged)** | `StarlightReceiverWell`→`BlockEntityWell.receiveStarlight` (gametested); `TileCelestialGateway`→`BlockEntityGateway` |
| `common.network` packets | 23 | **Ported (framework replaced)** | `ASPacket`/`*Channel`→Forge `SimpleChannel` (14 packets registered; client-boot handshake OK). A few login-sync packets consolidated. |
| `client.effect` FX | 28 | **Mostly ported; some cosmetic-partial** | `RenderContext*`→`RenderTypesAS`; base FX present. Specific `FXOrbital*` ritual particles may be partial — cosmetic, not gametestable. |
| `client.util` OBJ/camera | 28 | **Replaced / partial (cosmetic)** | `ObjModelRender`/`WavefrontObject` deliberately replaced by procedural geometry (see `CrystalModelRenderer`); cinematic `Camera*` + `AreaOfInfluencePreview` = documented omissions (TODO "Known Design Decisions") |
| `datagen.data` / `datagen.assets` | 16 | **DOCUMENTED remaining work** | The disabled datagen providers of TODO §5 (block-state/item-model/recipe/loot). This is the one genuine, in-scope backlog. |
| `common.entity` spectral-tool goals | 6 | **Ported (restructured)** | Spectral tool entity present; AI goals restructured under 1.20 `Goal` API |
| `mixin` | 4 | **Restructured** | Port ships its own `astralsorcery.mixins.json` set (applies clean at boot); 1.16 mixins targeting changed/removed classes not needed |
| Patreon (`common.base`, data) | — | **Omitted (intentional)** | Author patron cosmetics; 0 references in port |
| `common.integration` Botania/CraftTweaker | 2 | **Omitted (scope decision)** | Optional third-party mod integrations; not in the port's dependency set |

## The genuine remaining work (not 322 — this short list)

Everything the port is actually missing, after verification, reduces to:

1. **Datagen providers (documented, in-scope).** TODO §5: complete `AstralBlockStateProvider`,
   `AstralItemModelProvider`, `AstralRecipeProvider`, `AstralLootTableProvider`; run `runData`;
   reconcile against the hand-written JSONs; re-enable the `srcDir` line in `build.gradle`. This is
   the biggest concrete, autonomously-fillable item and the main lever on delivery-readiness.
2. **Scope decisions (Director's call — each changes dependencies or is cosmetic):**
   - Botania / CraftTweaker integration (adds optional mod deps).
   - Curios-slot equipment perk sources (Curios is intentionally disabled: mixin crash on Forge 47.3.0).
   - Cinematic camera for gateway/observatory; `AreaOfInfluence` preview (documented cosmetic omissions).
   - Specific `FXOrbital*` ritual particle polish.
3. **Manual QA (needs a human).** TODO §4 progression playthrough — logic is GameTest-covered;
   look-and-feel is not.

## Using the accurate mapper

```powershell
cd .../.claude/port-harness
./tools/build-manifest.ps1        # scan reference -> manifest.json
./tools/match-identity.ps1        # naive rename resolution -> identity-matches.json
./tools/map-systems.ps1           # ACCURATE classification -> system-map.json + residual CSV
```

`map-systems.ps1` encodes the verified restructuring/omission conventions (see its header). Its
`REAL-GAP` residual is still a **superset** — treat it as "needs a human glance", not "missing".
When a residual subsystem is confirmed ported, add a rule to `$ReplacedRules`/`$OmittedRules` so the
ledger converges toward truth (the naive `coverage.json` pending count should not be read literally).

## Caveat

This map is evidence-backed by direct source inspection of every major subsystem plus the passing
gate ladder (compile/checkstyle/spotbugs/27 GameTests/client-boot-into-world). It is **not** a
line-by-line behavioral diff of all 1,319 classes; the cosmetic-partial items (FX particles, camera)
would need visual QA to confirm parity. No functional gameplay gap was found in any gametested or
boot-exercised system.
