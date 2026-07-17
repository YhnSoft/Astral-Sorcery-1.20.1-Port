# Harness scenarios

Tracked master copies of in-game test-harness scenarios (`run/` is gitignored, so the live
`run/harness-scenario.json` is not tracked). To run one:

```
cp .claude/harness-scenarios/<name>.json run/harness-scenario.json
JAVA_HOME=<jdk17> ./gradlew runClientHarness --console=plain --no-daemon
# outputs -> run/harness-out/  (screenshots readable via the Read tool)
```

See `.claude/HANDOFF.md` for the full harness reference and the reported-bug target list.

- `visual-crystals.json` — creative-tab screenshots (both AS tabs) + places a collector crystal,
  celestial collector, and altar in the world and screenshots them. Confirms crystal/particle rendering.
  (Note: the altar block id is `astralsorcery:altar` — the tier is a blockstate, not `altar_discovery`.)

## Ops reference
`command <server cmd, no slash>` · `wait <ticks>` · `screenshot <name>` · `open_creative` ·
`creative_tab <items|blocks>` · `close_screen` · `dump_creative_tabs <name>` · `quit`
