# Transform: Material removal (1.16.5 -> 1.20.1)

**Reference:** `deltas#3-blocks-and-items`
**Applies to manifest types:** `block`

## Pattern

`Material` was deleted in 1.20. A 1.16 block built from a material must be rebuilt from explicit
properties.

```java
// 1.16.5
Block.Properties.create(Material.ROCK)
    .hardnessAndResistance(1.5F, 6.0F)
    .sound(SoundType.STONE);

// 1.20.1  (Material gone -> compose MapColor + SoundType + flags explicitly)
BlockBehaviour.Properties.of()
    .mapColor(MapColor.STONE)
    .strength(1.5F, 6.0F)
    .sound(SoundType.STONE)
    .requiresCorrectToolForDrops();
```

Map each old `Material.*` to (MapColor, SoundType, flags). Verify the exact `MapColor`/`SoundType`
constants against the MDK — the compile + checkstyle rungs confirm the result.

## Gate proof

> Filled in on the FIRST acceptance that exercises this transform: record the provenance id
> (e.g. `provenance/WO-0001.json`) and the passing gate run here, so this entry is evidence-backed
> rather than speculative. Until then this is a candidate transform pending ratification.
