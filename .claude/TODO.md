# Astral Sorcery Port — Master TODO
*Last updated: 2026-12-05*

## 1.16.5 reference comparison

The comparison uses the bundled Astral Sorcery 1.14.1 JAR for Minecraft 1.16.5 and the 1.16 source at commit `3599b4819dba3553896f87c0505ccd84bafb0550`. The reference JAR SHA-256 is `6b72f8ba1610ba0129ee70b360afa590b8ff685fb61b42140cea6eca9ef6130a`.

| System | Alignment and remaining differences |
|---|---|
| Transmutation | All ten reference conversions are available. The linking tool can target transmutable blocks, including ore variants from the iron tag. The Forge regression test exercises deepslate iron ore turning into starmetal ore via a collector link. |
| Liquid interaction | The six reference recipes use their original fluid amounts, weights, consumption probabilities, and outputs. The Forge regression test verifies the two-chalice water and starlight reaction, including consumption. |
| Infusion | The 26 reference recipes match the original ingredients, outputs, durations, and pool consumption rules. The designed multiblock and its liquid pool work with the resonating wand, alongside the port's legacy basin. Forge tests verify resuming basin crafting from NBT and crafting a crystal tool with its original data in the pool. Chalice acceleration and every individual recipe still need a playthrough. |
| Lightwell | The eleven reference catalysts have their original fluids, production coefficients, catalyst multipliers, and colors. The Forge port retains its configurable base production rate. |
| Starlight and gateways | The client receives directed beam segments through relays and prisms. A Forge client smoke test showed the collector-to-Lightwell beam in a test world. The original gateway pattern validates, and Forge tests cover rejecting an incomplete destination without paying and reaching a completed destination in the same dimension. Cross-dimension travel still needs a gameplay check. |
| Equipment and the resonator | Mantles use the shipped armor texture. The generic Mantle of Stars item stores its attuned weak constellation and resolves its effect. The original 25-slot trait altar recipe and four relay ingredients are registered. The creative tab includes unattuned and weak-constellation mantle variants. An in-game craft with relays still needs verification. The Domic Resonator can select a tree beacon or ritual pedestal and preview its operating area. |
| Perk tree | The shipped original graph now loads all 417 nodes and 500 edges with its positions, names, modifiers, requirements, and enchantment nodes. Old 157-node save allocations are refunded while experience and the attuned root are retained. Original modifier consumers now cover vanilla stats, projectile damage and speed, dodge charge, healing, resistances, thorns, cooldowns, enchantment strength, perk XP, bleed, rampage, and lightning chains. Mining-size, swim speed, potion duration, ranged thorns and every legacy key effect still need parity review; the four focus constellation converters also remain unimplemented. |
| Altars, rituals and progression | Altar crafting requires the original multiblock for the current tier and the full recipe starlight threshold. Discovery needs no structure, and higher tiers speed up lower-tier recipes. Higher-tier menus now expose all 13/21/25 recipe slots. Relay ingredient recipes require distinct nearby relays and consume each relay item on completion. Observatory discovery, ritual routing and effects, advancement equivalence, and a survival playthrough remain to be checked against the reference. |
| Altar recipe parity | All 117 reference altar recipe names have a port counterpart, including seven renamed paths. The 35 directly mappable Discovery recipes and the reference higher-tier patterns, durations, starlight, fluid/crystal ingredients, and relay inputs were synced. Special subclasses are now retained across recipe network serialization; tests cover constellation paper, fluid input, and Mantle NBT. Remaining custom recipe subclass output behavior and in-game crafting need verification. |
| World generation and resources | The 1.20.1 structure templates and biome generation use the newer APIs. Placement, shrine loot, and exact model and appearance parity still need review. All 429 original texture paths are present, with 342 textures and all 40 sound files matching byte for byte. |
| Localization and tags | English, Simplified Chinese, and Russian cover the same 1,120 keys. The packaged resource set includes the generated marble, crystal, aquamarine, and beacon payment tags. |
| Astral Tome structures | All ten structure pages use the port's live multiblock patterns. A Forge client smoke test opened every page, and screenshots confirmed the structures render. The view includes rotation, a size readout, and layer selection. Structure parity for the observatory, attunement altar, and other structures is tracked separately from page rendering. |
| Integrations and tooling | JEI categories need visual and query testing. Curios runtime, Botania and CraftTweaker integrations, and the disabled recipe, model, and loot datagen providers remain incomplete. |

---

## Verification Log

**2026-12-05** — Imported the original 417-node/500-edge perk graph and synced 74 higher-tier and upgrade altar recipe paths (seven reference names use port aliases). Higher altar menus expose 13/21/25 slots. Added old-tree save migration and runtime consumers for the original perk attributes. The server loaded the graph and recipe set without parsing errors; all 37 required Forge GameTests passed. Full `gradlew build` passed JUnit, Checkstyle, SpotBugs, and reobfuscation.

**2026-07-17** — Full autonomous gate ladder re-run green on the current working tree
(which carries the uncommitted `LinkHandler` link-diagnostic log + the expanded
`AstralGameTests` suite). Toolchain: Gradle 8.8, Adoptium JDK 17.0.19.
- `compileJava` — SUCCESS (920 source files; deprecation notes only, no errors)
- `checkstyleMain` — SUCCESS
- `spotbugsMain` — SUCCESS
- `runGameTestServer` — **All 27 required tests passed** (batch `defaultBatch:1`)
- `runClient` (client_boot) — **PASS**: booted through mod load → LWJGL/OpenAL/sound
  → resource reload → loaded into a world (`Handshake complete!`, `ID Map collection
  complete`), survived the 180s smoke window. 0 ERROR lines; 0 AS-specific missing
  models/textures/registry warnings; all 84 WARNs are benign vanilla/dev noise.
Heavy gate still not run (deferred by design, TODO §5): `runData` (datagen).
Spike note: the June-2 collector-crystal BER crash
("Not filled all elements of the vertex") is confirmed fixed by commit `0601ce6`
and present in HEAD — not an open issue.

---

## Port State Summary

All 70 gameplay systems have code present (blocks, items, tile entities, renderers, recipes, network packets registered and wired). The 212-issue infrastructure and code-quality audit is fully resolved. All 19 CommonConfig fields are confirmed wired to their respective systems (verified 2026-06-08). Direct inspection of tick() and logic methods confirmed that most core gameplay systems have substantive server-side logic implemented.

What remains is: a handful of partial/delegated systems that need verification, known gameplay bugs discovered during testing, and full end-to-end progression testing.

---

## 1 — Config Fields — ALL WIRED ✓

All 19 fields confirmed wired as of 2026-06-08 inspection:

| Field | Wired In |
|---|---|
| `maxNodeConnections` | `WorldNetworkHandler.addLink()` |
| `transmissionLossPerBlock` | `WorldNetworkHandler.distributeFromSource()` |
| `maxCrystalSize` | `CrystalProperties.grow()` |
| `crystalGrowthChance` | `BlockEntityCelestialCrystals.grow()` |
| `celestialPurityThreshold` | `FormCelestialCrystalClusterRecipe.matches()` |
| `perksWorkInAllDimensions` | `PerkAttributeHelper.collectModifiers()` |
| `infusionCostMultiplier` | `BlockEntityInfuser.tryFindInfusionRecipe()` |
| `infusionConsumesLiquid` | `BlockEntityInfuser.tickInfusion()` + `completeInfusion()` |
| `wellBaseProduction` | `BlockEntityWell.tick()` |
| `wellMaxStorage` | `BlockEntityWell.onFirstTick()` |
| `wellCatalystConsumptionChance` | `BlockEntityWell.tick()` |
| `rockCrystalVeinSize` | `RockCrystalFeature.place()` |
| `rockCrystalMinY` | `AstralConfigHeightPlacement.getPositions()` |
| `rockCrystalMaxY` | `AstralConfigHeightPlacement.getPositions()` |
| `rockCrystalAttemptsPerChunk` | `AstralConfigCountPlacement.getPositions()` |
| `marbleVeinSize` | `MarbleVeinFeature.place()` |
| `aquamarineFrequency` | `AstralConfigCountPlacement.getPositions()` |
| `generateShrines` | `AncientShrineStructure`, `DesertShrineStructure`, `SmallShrineStructure.findGenerationPoint()` |
| `gatewayCostPerBlock` | `PktGatewayTeleport.performTeleport()` |

---

## 2 — Known Gameplay Bugs

Bugs discovered through `runClient` testing. Fix before calling any system "done".

| # | Bug | Root Cause | Status |
|---|-----|-----------|--------|
| B1 | Attuned crystal variants missing from creative menu and ancient shrines | Model JSONs had no `tintindex` on `#texture` faces → color handlers never fired | **FIXED 2026-06-08** |
| B2 | Resonating Wand: linking non-functional, no ore particles, shrine→altar broken | EventHandlerInteract cancelled event on client; Block.use() intercepted before Item.useOn() | **FIXED 2026-06-08** |
| B3 | Collector crystal starlight beam invisible | `starlightCollected` only in `writeSaveNBT`, never synced to client → `isCollecting()` always false | **FIXED** (prior session) |
| B4 | Fosic Resonator non-functional | Starlight mode particles need night-time + ~5s seed round-trip. Needs re-test in `runClient` | **Needs verification** |
| B5 | Crystal tinting shows on baked model only; BESR crystal body renders plain | `CrystalModelRenderer` uses procedural geometry without constellation tint | **Known/accepted** — glow and beam ARE constellation-colored; body tint would require geometry changes |

---

## 3 — Partial / Delegated Systems Needing Verification

Systems where the block entity logic is intentionally delegated to a handler or entity, but the full path has not been tested end-to-end.

### 3.1 Prism — Beam Splitting
- **Server verified 2026-12-04:** `testPrismLinksAndSplitsStarlight` uses the linking tool to connect a collector through a lens and prism to two gateways. It checks directional links, equal delivery after distance and transmission losses, immediate efficiency changes when swapping crystals, and removal of one or all outgoing links.
- **Still to verify in the client:** Beam appearance at the prism and colored lens effects on both branches.

### 3.2 Observatory — Constellation Recording
- `BlockEntityObservatory` manages `EntityObservatoryHelper` lifecycle; actual sky scanning and constellation-position recording lives in the entity
- **Verify:** Player enters observatory, observes sky, constellation positions are recorded and persist
- **Files:** `common/tile/BlockEntityObservatory.java`, `common/entity/EntityObservatoryHelper.java`

### 3.3 Telescope — Passive Discovery
- `BlockEntityTelescope` has no tick override; player interaction handled via `ScreenTelescope` and right-click
- **Verify:** Player uses telescope at night, can discover/track constellations visible in current sky
- **Files:** `common/tile/BlockEntityTelescope.java`, `client/screen/ScreenTelescope.java`

### 3.4 Gateway — Teleportation
- **Server verified 2026-12-04:** The reference 7×7 gateway accepts its original pattern, charges only after destination validation, and teleports to a complete gateway in the same dimension.
- **Verify:** Cross-dimension travel and gateway effects in a real client.
- **Files:** `common/tile/BlockEntityGateway.java`, `common/network/play/client/PktGatewayTeleport.java`, `common/data/world/GatewayHandler.java`

### 3.5 Chalice — Liquid Interaction Recipes
- **Server verified 2026-12-04:** Two chalices containing 10 mB each of water and liquid starlight make ice and consume both inputs.
- **Verify:** Passive fluid transfer, balancing, and the other weighted reactions during a playthrough.
- **Files:** `common/tile/BlockEntityChalice.java`

### 3.6 AltarRecipeTypeHandler
- `init()` is called from `CommonProxy.onCommonSetup()` per the fix log, but verify all 11 constellation recipe subtypes are actually reachable and fire correctly in-game
- **Verify:** Craft a constellation-specific altar recipe (e.g., ConstellationCopyStatsRecipe), confirm it executes
- **Files:** `common/crafting/recipe/altar/AltarRecipeTypeHandler.java`

---

## 4 — Full Progression Path — End-to-End Testing

Not yet fully tested. Each step gates the next. Test in order.

### 4.1 World Generation
- [ ] Ancient shrines spawn correctly; crystal is attuned to a major constellation
- [ ] Rock crystal ore generates at the correct Y range with correct vein size
- [ ] Marble veins generate in correct biomes with correct size
- [ ] Aquamarine ore generates in correct underwater locations
- [ ] Desert shrines and small shrines spawn and have correct loot

### 4.2 Early Game — Getting Started
- [ ] Resonating Wand: right-click rock crystal ore shows white END_ROD particles at night
- [ ] Resonating Wand: right-click crafting table under shrine crystal → Discovery Altar placed
- [ ] Discovery Altar: GUI opens, starlight gauge fills, basic recipe executes
- [ ] Hand Telescope: equip at night, look at sky → constellations visible
- [ ] Constellation Paper: crafted and drawn using hand telescope
- [ ] Journal: pages unlock as player discovers constellations and crafts items

### 4.3 Mid Game — Progression
- [ ] Starlight Infusion table (Tier 2 altar): upgrade from Discovery → Attunement
- [ ] Collector Crystal: placed under open sky, collects starlight, beam visible at night
- [ ] Linking Tool: links collector crystal to altar → altar receives starlight
- [ ] Spectral Relay: placed in relay chain, boosts altar starlight
- [ ] Attunement Altar: structure built correctly, player attuned to a constellation
- [ ] Telescope (block): placed and used for detailed sky observation
- [ ] Refraction Table: crystal engraved with constellation, glass consumed

### 4.4 Ritual System
- [ ] Ritual Pedestal: multiblock built, attuned crystal placed, ritual activates
- [ ] Each of the 5 major constellation rituals produces expected effects (Aevitas heals, Discidia boosts damage, etc.)
- [ ] Ritual range scales correctly with crystal attributes

### 4.5 Infuser, Well, Fountain
- [ ] Infuser: multiblock built, liquid starlight consumed, item infused
- [ ] Lightwell: placed under sky, produces liquid starlight, catalyst degradation works
- [ ] Chalice: fills from lightwell, balances between adjacent chalices
- [ ] Fountain: fountain structure built, fountain effect executes

### 4.6 Wands
- [ ] Blink Wand: right-click teleports player to aimed location, alignment charge consumed
- [ ] Architect Wand: selects fill/copy region, places blocks
- [ ] Exchange Wand: swaps blocks in region with held block
- [ ] Grapple Wand: hook fires, player pulled toward target
- [ ] Illumination Wand: places illuminator blocks through solid walls

### 4.7 Late Game
- [ ] Perks: player gains constellation XP, allocates perk tree points, effects apply
- [ ] Mantle armor: crafted, attuned, passive bonuses active
- [ ] Shifting Star: crafted, de-allocates constellation, XP refunded
- [ ] Celestial Gateway: two gateways built, linked, teleportation works
- [ ] Crystal tools: crafted with rock crystal, correct tier, fortune/efficiency from crystal properties
- [ ] Spectral Tool entity: spawned via Pelotrio ritual, mines autonomously

### 4.8 Constellation Effects
- [ ] All 12 constellation effects fire when corresponding ritual is active and sky condition met
- [ ] Potency scales with crystal quality
- [ ] Effects respect biome/player range limits

---

## 5 — Datagen Providers (Disabled — Complete Before Re-enabling)

All datagen providers are disabled to prevent overwriting handwritten JSONs. Complete before re-enabling `src/generated/resources` in `build.gradle`.

| Provider | Status | What's missing |
|---|---|---|
| `AstralBlockStateProvider` | Disabled | Covers 16 of 60+ blocks — needs all complex multi-state blocks |
| `AstralRecipeProvider` | Disabled | Covers 8 of full vanilla recipe set |
| `AstralItemModelProvider` | Disabled | Covers 27 of 142+ items |
| `AstralLootTableProvider` | Disabled | Was previously dangerously incomplete; hand-written tables are correct — complete provider to match |

**Re-enable procedure:** Run `./gradlew runData`, diff `src/generated/` against `src/main/resources/`, verify correctness, remove superseded handwritten files, uncomment the `srcDir` line in `build.gradle`.

---

## 6 — Code Quality Items Still Open

Items from the old audit not yet closed, or discovered since.

| # | Severity | Description | File |
|---|---|---|---|
| CQ1 | ~~MED~~ | ~~BlockEntityTelescope no tick~~ | **CLOSED 2026-06-08** — `ScreenTelescope.attemptDiscovery()` sends `PktDiscoverConstellation` C→S; server validates night/sky/visible/progress and calls `ConstellationDiscoveryHandler.grantDiscovery` |
| CQ2 | ~~MED~~ | ~~`AmuletRandomizeHelper` static Random~~ | **FIXED 2026-06-08** — switched to `ThreadLocalRandom.current()` |
| CQ3 | ~~LOW~~ | ~~BOM in rock_crystal_ore.json~~ | **CLOSED 2026-06-08** — file starts with `7B 0A`, no BOM present |
| CQ4 | ~~LOW~~ | ~~BlockEntityPrism NPE risk in recalculateEfficiency~~ | **CLOSED 2026-06-08** — `heldCrystal` is `@Nonnull` initialized to `ItemStack.EMPTY`; isEmpty() check at top of method |
| CQ5 | ~~LOW~~ | ~~GameRulesAS.IGNORE_SKYLIGHT_CHECK_RULE~~ | **CLOSED 2026-06-08** — rule registered in `CommonProxy.onCommonSetup()`; `doesSeeSky()` checks `GameRulesAS.IGNORE_SKYLIGHT_CHECK_RULE != null && level.getGameRules().getBoolean(...)` — null guard handles pre-setup calls |
| CQ6 | ~~WARN~~ | ~~ItemWand doInteract/useOn duplication~~ | **CLOSED 2026-06-08** — comment block at line 155 documents the intentional pattern: `doInteract` runs via `EventHandlerInteract` first (cancels block GUI); `useOn` is the explicit fallback when event is skipped |

---

## 7 — JEI Integration

JEI plugin classes exist (`client/jei/`). Verify each category renders correctly with current recipe data.

- [ ] Altar recipes (all 4 tiers) show correctly in JEI with constellation requirements
- [ ] Liquid infusion recipes show fluid + item + output
- [ ] Liquid interaction recipes show
- [ ] Block transmutation recipes show
- [ ] Well liquefaction recipes show
- [ ] Starlight crafting recipes (InfusedWood, crystal growth, merging) show

---

## 8 — Lang / Localization Gaps — CLEAN ✓

Verified 2026-06-08: all previously-flagged keys are present in `en_us.json`:
- `astralsorcery.observatory.observing` ✓ (line 156)
- `container.astralsorcery.altar_discovery` ✓
- All JEI category keys (`jei.category.astralsorcery.*`) ✓

No missing keys known at this time.

---

## 9 — Known Design Decisions (Not Bugs)

Things that look incomplete but are intentional.

| Item | Decision |
|---|---|
| Crystal BESR body color not tinted to constellation | Body color changes would require geometry modification of `CrystalModelRenderer`. Glow ring and starlight beam ARE constellation-colored. Accepted as-is. |
| `ItemResonator` AREA_SIZE mode shows a wireframe | The selected tree beacon or ritual pedestal displays its operating bounds. The 1.16 animated effect remains a visual parity item. |
| `BlockEntityCelestialCrystals` reverts star metal to iron ore | Original 1.16 target was configurable. 1.20 port hardcodes iron ore for simplicity. Documented. |
| `CollisionManager.register()` has no callers | Shell is load-bearing (referenced by `CollisionHelper`). Kept as placeholder for a future system. |

---

## Priority Order for Next Sessions

1. ~~**Wire the 19 config fields**~~ — **DONE** (all 19 confirmed wired 2026-06-08)
2. **Verify Fosic Resonator** (B4) — confirmed partially broken, needs `runClient` test
3. **End-to-end progression test** (Section 4) — in order, find what's actually broken vs what works
4. **Close partial systems** (Section 3) — Prism beam splitting, Observatory recording, Gateway teleport
5. **JEI integration** (Section 7) — visual verification
6. **Datagen providers** (Section 5) — last, after everything else is stable

**2026-12-05** — Restored tier structure and starlight requirements for altar crafting, corrected the starlight cost to the recipe's specified total, and added the reference structures to the Astral Tome pages. Forge GameTests passed (35 required, 35 passed; JUnit 522 passed). A Forge client harness opened and captured all 10 structure pages. The final reobfuscated build passed.


**2026-12-05** — Added the generic Mantle of Stars item, saved weak-constellation attunement on its item stack, and route its equipped effect through the attuned constellation. Java compilation and reobfuscated JAR build succeeded with tests excluded. Trait altar crafting and runtime mantle behavior remain unverified.

**2026-12-05** — Added relay ingredient serialization and matching to altar recipes, plus the original Mantle of Stars pattern and material tags. Existing Forge GameTests passed (35 required). The reobfuscated JAR, Checkstyle, and SpotBugs built successfully after the mantle event handler used the item stack for constellation lookup. A complete survival craft remains unverified.

**2026-12-05** — Added weak-constellation mantle variants to the creative tab and matched the reference lightwell and crystal pickaxe recipes. Reobfuscated build, Checkstyle, and SpotBugs passed. The resource-load GameTest server passed all 35 required tests.

**2026-12-05** — Compared all reference Discovery altar recipes by output. Aligned 32 differing recipes that map directly to the port's 3×3 grid. The reobfuscated build and static checks passed; server resource loading was checked separately.
