"""Sync ordinary altar recipes from the bundled 1.16 reference source.

The port already registers Forge serializers for the original crystal and fluid
ingredients. Custom output recipe classes need separate runtime support and are
deliberately left for separate implementation.
"""

import argparse
import json
from pathlib import Path


POSITIONS = (
    ((x, y) for y in range(1, 4) for x in range(1, 4)),
    ((0, 0), (4, 0), (0, 4), (4, 4)),
    ((1, 0), (3, 0), (0, 1), (4, 1), (0, 3), (4, 3), (1, 4), (3, 4)),
    ((2, 0), (0, 2), (4, 2), (2, 4)),
)
SLOTS = tuple(POSITIONS[0]) + POSITIONS[1] + POSITIONS[2] + POSITIONS[3]
SLOT_COUNTS = (9, 13, 21, 25)
TIERS = ("discovery", "attunement", "constellation", "radiance")
ALIASES = {
    "altar_attunement": "altar_upgrade_attunement",
    "altar_constellation": "altar_upgrade_constellation",
    "altar_radiance": "altar_upgrade_radiance",
    "infuser": "starlight_infuser",
    "rock_collector_crystal": "collector_crystal",
}


def convert(source, existing):
    tier = source["altar_type"]
    upgrade = existing.get("type") == "astralsorcery:altar_upgrade"
    if (upgrade and tier not in (0, 1, 2)) or (not upgrade and tier not in (1, 2, 3)):
        return None
    if existing.get("type") not in ("astralsorcery:altar", "astralsorcery:altar_upgrade"):
        return None
    if len(source["output"]) != 1 or len(source["pattern"]) != 5:
        return None
    inputs = []
    for x, y in SLOTS[:SLOT_COUNTS[tier]]:
        symbol = source["pattern"][y][x]
        ingredient = source["key"][symbol].copy() if symbol != "_" else {}
        if ingredient.get("type") == "astralsorcery:fluid":
            ingredient["type"] = "astralsorcery:fluid_ingredient"
        inputs.append(ingredient)
    result = {
        "type": existing["type"],
        "altar_type": TIERS[tier],
        "craft_duration": source["duration"],
        "starlight_required": source["starlight"],
        "inputs": inputs,
    }
    if upgrade:
        result["target_altar_type"] = existing["target_altar_type"]
        return result
    result["output"] = source["output"][0]
    for optional in ("focus_constellation", "relay_inputs"):
        if optional in source:
            result[optional] = source[optional]
    if "recipe_class" in source:
        result["recipe_class"] = source["recipe_class"]
    if "options" in source:
        result["options"] = source["options"]
    if source["output"][0]["item"] == "astralsorcery:celestial_gateway":
        result["output"]["item"] = "astralsorcery:gateway"
    if source["output"][0]["item"] == "astralsorcery:rock_collector_crystal":
        result["output"]["item"] = "astralsorcery:collector_crystal"
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("reference", type=Path, help="reference recipes/altar directory")
    parser.add_argument("port", type=Path, help="port recipes/altar directory")
    parser.add_argument("--write", action="store_true")
    args = parser.parse_args()
    port = {p.stem: p for p in args.port.glob("*.json")}
    changed = []
    for source_path in sorted(args.reference.glob("*.json")):
        target_path = port.get(ALIASES.get(source_path.stem, source_path.stem))
        if target_path is None:
            continue
        source = json.loads(source_path.read_text(encoding="utf-8"))
        existing = json.loads(target_path.read_text(encoding="utf-8"))
        result = convert(source, existing)
        if result is None or result == existing:
            continue
        changed.append(source_path.stem)
        if args.write:
            target_path.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n",
                                   encoding="utf-8")
    print(f"{len(changed)} recipes: {', '.join(changed)}")


if __name__ == "__main__":
    main()
