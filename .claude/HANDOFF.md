# HANDOFF — Astral Sorcery Port debugging & in-game test harness
*Session date: 2026-07-17. Read this first if you are picking up this work in a new terminal.*

## TL;DR — where things stand

- The port is a ~90%-complete Astral Sorcery **1.16.5 → Forge 1.20.1** port. It compiles clean and
  passes the full gate ladder: **compile · checkstyle · spotbugs · 27 GameTests · client-boot-into-world**.
- The Director reported real, **runtime/visual** bugs from playing the mod (creative tabs, collector
  crystals missing in menu & structures, loot chests, **light beams**, **linking broken**, particles).
  These are NOT things the gate ladder exercises — that is the blind spot.
- **A new in-game test harness was built this session** to drive the real client and capture
  screenshots + state dumps (see below). It works. Use it to reproduce/verify the visual bugs.
- **Key discovery:** the jar installed in the Director's CurseForge instance was **stale** (2026-06-08
  07:43), predating the WorldNetworkHandler decomposition + StarlightGraph StackOverflow fix + link/beam
  commits. A **fresh jar from HEAD was built and installed** into the instance (old one backed up).
  Much of the reported list may have been staleness — must be re-tested on the fresh jar.
- Triage so far (on current source, via harness): **collector crystals render fine** in menu and
  in-world; particles emit. "Missing crystals" did NOT reproduce on current code.

## The in-game test harness (the main deliverable) — HOW TO USE

**What it is:** a dev-only companion in `src/main/java/hellfirepvp/astralsorcery/test/harness/`
(`AstralTestHarness` = flag-gated bootstrap; `HarnessRunner` = client-tick scenario engine). It is
**inert unless `-Dastralsorcery.harness=true`** (the `runClientHarness` Gradle run sets it), so a normal
client/server run never touches it. Excluded from Checkstyle (`build.gradle`) and SpotBugs
(`config/spotbugs/exclude.xml` already excludes `test.*`).

**Run it:**
```
JAVA_HOME=<jdk17>  ./gradlew runClientHarness --console=plain --no-daemon
```
- Boots the real client, quick-plays into the `run/saves/Test` world (`--quickPlaySingleplayer Test`
  is wired into the run), runs the scenario, then **quits itself** (so the Gradle task returns).
- Wrap with `timeout 420` as a safety net in case a world never loads.
- JDK 17 is required (Forge 1.20.1). Toolchain JDK: `~/.gradle/jdks/eclipse_adoptium-17-amd64-windows/jdk-17.0.19+10`.

**Scenario:** reads `run/harness-scenario.json` (a JSON array of `{"op","arg"}` steps). Tracked master
copies live in `.claude/harness-scenarios/` — copy one to `run/harness-scenario.json` before running.
Supported ops: `command <server cmd, no slash>`, `wait <ticks>`, `screenshot <name>`,
`open_creative`, `creative_tab <items|blocks>`, `close_screen`, `dump_creative_tabs <name>`, `quit`.

**Outputs** (in `run/harness-out/`, which is gitignored):
- `screenshots/shot_*.png` — **readable via the Read tool** (this is the "eyes on the game").
- `creative-tabs_*.txt` — full dumped tab contents (item ids, counts, or the exception that truncates).
- `harness.log` — per-step execution log.

**Extending it:** add a `case "<op>"` in `HarnessRunner.execute(...)`. Next ops to add for the
linking/beam triage: `dump_network` (read `WorldNetworkHandler.getOrCreate(serverLevel)` graph state)
and a way to establish a link (place two linkable BEs and drive the link server-side), then screenshot
for beams. `LightbeamRenderHelper` (client) draws beams from `ClientStarlightNetworkCache.getAllSources()`,
which is populated by `PktSyncStarlightNetwork`, sent from `WorldNetworkHandler.syncDirtySources()`.

## The reported bug list (the target) + status

| # | Reported symptom | Status on current source | Notes / where to look |
|---|---|---|---|
| 1 | Missing collector crystals in **menu** | **Not reproduced** — render fine (harness screenshots) | `CreativeTabsAS`; dump shows all 12. Likely was stale jar. |
| 2 | Missing collector crystals in **structures** | Unverified | Shrine placement: `common/world/structure/AncientShrineStructure` etc. — does it place an attuned crystal? |
| 3 | Creative tab **item sorting** | Unverified visually | Dump order looks intentional; screenshot the tab and compare to 1.16. |
| 4 | **Loot chests missing** | Unverified | Loot tables exist (64 vs 65 ref). Check shrine/chest loot wiring + `loot_modifiers`. |
| 5 | **No light beams** | Unverified on fresh jar | Pipe is fully wired (handler registered, packet sent, cache updated). Bug likely in graph dirty-marking / reachable-targets. Stale jar lacked the fixes. |
| 6 | **Linking broken** | Unverified on fresh jar | `LinkHandler` → `BlockEntityCollectorCrystal.tryLinkBlock` → `StarlightGraph.addLink`. Git log shows this was actively debugged AFTER the stale jar. |
| 7 | Missing items / particles | Partially — particles DO emit (screenshot) | Item models load with no missing-texture warnings at boot. |

**Do not trust the harness `coverage.json`/`map-systems.ps1` gap counts as "missing functionality"** —
see `.claude/port-harness/SYSTEM-MAP.md`: the 322-class "REAL-GAP" residual is ~95% restructuring the
naive matcher can't see (Registry*→*AS, config→CommonConfig, RenderContext→RenderTypesAS, etc.).

## Stale-jar fix (done, reversible)

- Instance mods dir: `C:\Users\Bulkl\curseforge\minecraft\Instances\Astral Sorcery Port\mods\`
- Stale jar backed up: `astralsorcery-1.20.1-1.0.0.0.jar.stale-2026-06-08.bak` (non-`.jar`, Forge won't load it).
- Fresh jar (built from HEAD, Jul 17) installed as `astralsorcery-1.20.1-1.0.0.0.jar`.
- Rebuild+reinstall loop: `./gradlew build -x test` → copy `build/libs/astralsorcery-1.20.1-1.0.0.0.jar`
  over the instance jar. (The jar currently contains the inert harness code — harmless; exclude later if desired.)

## Git state

- Branch `main`, remote `origin` (github.com/MrWizard94-Compile/Astral-Sorcery-1.20.1-Port). **Nothing pushed this session.**
- Committed this session: `62d6b58` (expanded GameTests + link diagnostics), `0ba4b20` (verification-log doc),
  plus the harness commit made at handoff (see `git log`).
- **Untracked, left as-is (standing Director decision):** `.claude/port-harness/` (contains this session's
  `map-systems.ps1` + `SYSTEM-MAP.md` — valuable, decide whether to track) and `.claude/Astral_Sorcery_Port.code-workspace`.
- `run/` is gitignored (scenarios + screenshots there are not tracked; masters are in `.claude/harness-scenarios/`).

## Recommended next steps (prioritized)

1. **Director re-tests the fresh jar** in the instance — which of bugs #1–#7 still misbehave? That
   separates "was stale" from "current-source defect." Highest-signal input.
2. **Linking/beam reproduction** (autonomous): a GameTest that places collectors + exercises
   `link → StarlightGraph.addLink → dirty-mark → computeReachableTargets`, asserting the network wires
   up; plus a harness scenario that builds a linked network and screenshots for beams. Most-emphasized bug.
3. **Structure crystal placement** (#2): read the shrine structure classes; confirm an attuned collector
   is placed. Harness: generate/locate a shrine and screenshot.
4. **Loot chests** (#4): trace shrine chest loot tables + `loot_modifiers`.

## Open questions for the Director

- After re-testing the fresh jar: which symptoms remain?
- Chase the **dev source** (what `runClientHarness` runs) or the **installed jar**? Same commit today;
  will diverge once code changes. Keep them in sync via the rebuild+reinstall loop above.

## Wider context (other threads in the originating conversation, not this repo)

The conversation that produced this work also covered an unrelated, now-shelved project: **YumNom**, a
Walmart meal-planner app at `C:\WPAI\Software\YumNom` — abandoned because Walmart's affiliate terms pay
0% on product sales (see that repo's git history + the YumNom memory). Not relevant to the port.
