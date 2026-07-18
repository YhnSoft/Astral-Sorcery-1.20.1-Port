# Playtest orchestrator

Wraps the in-game test harness into an autonomous, **fail-closed** test/repair loop. It boots the
real client, runs a harness scenario, streams `[PLAYTEST_METRIC]` lines, evaluates them against an
expectations file, and — optionally — drives a gated LLM repair loop that can only accept a change
that survives the full gate ladder **and** re-passes the playtest.

## Why this shape (and not Mineflayer)

A headless bot (Mineflayer) can't observe rendering — beams, particles, models, GUIs — which is the
bug class this port actually has, and it needs an FML-handshake shim just to join a Forge server.
The harness drives the **real client** (so it sees rendering) and runs **inside the mod** (direct AS
API access), and captures the framebuffer via `Screenshot.grab` (not an OS window grab, which needs
focus and grabs chrome). Mineflayer is worth adding later only for autonomous *physical* play.

## Prerequisites

- JDK 17 (the orchestrator points `JAVA_HOME` at the Gradle-provisioned toolchain).
- Python 3.9+. Standard library only for `run`/`check`/`gates`.
- Optional: `anthropic` (for `repair`), `Pillow` (for `gif`).

## Commands

```
python .claude/playtest/orchestrator.py run    creative-and-models.json     # run, print metrics
python .claude/playtest/orchestrator.py check  creative-and-models.json     # run + evaluate vs .expect.json (exit 0/1)
python .claude/playtest/orchestrator.py gates                                # compile + checkstyle + spotbugs + 28 GameTests
python .claude/playtest/orchestrator.py repair beam-render.json \
        --files src/main/java/hellfirepvp/astralsorcery/client/effect/EffectManager.java
python .claude/playtest/orchestrator.py gif    beam                          # assemble recorded frames -> GIF
```

A bare scenario name resolves under `scenarios/`. Outputs land in `run/harness-out/`
(screenshots readable directly; dumps as `*.txt`).

## Scenario + expectations

A scenario is the harness JSON (`[{ "op": ..., "arg": ... }]`). Ops:
`command`, `wait`, `screenshot`, `open_creative`, `creative_tab`, `close_screen`,
`dump_creative_tabs`, `check_models`, `dump_network`, `spawn_test_beam`,
`metric <K=V>`, `record <name:frames:interval>`, `quit`.

Any check step emits `[PLAYTEST_METRIC] KEY=VALUE`. A `<scenario>.expect.json` sidecar asserts them:

```json
{ "ITEM_MODELS_MISSING": { "eq": 0 }, "SERVER_LINKS": { "min": 1 } }
```

Supported rule ops: `eq`, `ne`, `min`, `max`. Metrics the harness currently emits include
`ITEM_MODELS_MISSING`, `BLOCK_MODELS_MISSING`, `AS_ITEM_COUNT`, `AS_BLOCK_COUNT`,
`CREATIVE_<TAB>_COUNT`, `CREATIVE_<TAB>_COLLECTORS`, `SERVER_SOURCES`, `SERVER_LINKS`,
`CLIENT_CACHE_SOURCES` (`-1` = "the probe threw / no server").

## Live in-game triggers

With the harness enabled, type in chat: `!check_tabs`, `!check_models`, `!dump_network`,
`!metric K=V`, `!shot <name>` — each runs the probe immediately and emits metrics. Handy while
playing manually.

## The gated repair loop (the safety contract)

`repair` never ships an unverified change:

1. run scenario → evaluate. Pass → done.
2. Fail → package the failing metrics + the named source files + an **empirical** 1.20.1 reality
   brief (not assumptions) → ask the model for complete replacement files.
3. Apply → run the **full gate ladder** (checkstyle + spotbugs + 28 GameTests) → re-run the scenario.
4. Accept only if gates are green **and** the playtest now passes; otherwise `git checkout` the files.

With no `ANTHROPIC_API_KEY` (or no `anthropic` package) it writes the failure context to
`run/harness-out/repair-context.txt` and stops — a human/agent then makes the change and re-runs
`check`. Either way, the loop is reversible and fail-closed.
