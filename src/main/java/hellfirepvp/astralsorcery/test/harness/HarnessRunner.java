/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 ******************************************************************************/
package hellfirepvp.astralsorcery.test.harness;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectManager;
import hellfirepvp.astralsorcery.client.screen.journal.ScreenJournalPages;
import hellfirepvp.astralsorcery.common.data.journal.JournalPageStructure;
import hellfirepvp.astralsorcery.common.data.research.ResearchNode;
import hellfirepvp.astralsorcery.common.data.research.ResearchProgression;
import hellfirepvp.astralsorcery.common.lib.CreativeTabsAS;
import hellfirepvp.astralsorcery.common.starlight.ClientStarlightNetworkCache;
import hellfirepvp.astralsorcery.common.starlight.WorldNetworkHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.Minecraft;

import java.awt.Color;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nonnull;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Client-tick-driven scenario engine for the in-game test harness. Waits for a loaded world, then
 * walks a list of {@link Step}s one per tick (with explicit waits), driving the real client and
 * writing screenshots + state dumps to {@code run/harness-out/}. See {@link AstralTestHarness}.
 *
 * <p>Scenario JSON: a top-level array of {@code {"op": "...", "arg": "..."}} objects. Supported ops:
 * {@code wait <ticks>}, {@code command <server cmd, no slash>}, {@code screenshot <name>},
 * {@code open_creative}, {@code open_structure_page <research key>}, {@code close_screen},
 * {@code dump_creative_tabs <name>}, {@code quit}.
 * A built-in default scenario (creative-tab triage) runs if the file is absent.</p>
 */
public final class HarnessRunner {

    private static final int SETTLE_TICKS = 3;

    private final String scenarioPath;
    private final List<Step> steps = new ArrayList<>();
    private final File outDir;

    private boolean loaded;
    private boolean done;
    private int idx;
    private int tick;
    private int resumeAtTick;

    // Multi-frame recording state (for the 'record' step / GIF capture).
    private String recName;
    private int recFramesLeft;
    private int recInterval;
    private int recNextTick;
    private int recFrameIndex;

    HarnessRunner(String scenarioPath) {
        this.scenarioPath = scenarioPath;
        this.outDir = new File(Minecraft.getInstance().gameDirectory, "harness-out");
        //noinspection ResultOfMethodCallIgnored
        this.outDir.mkdirs();
    }

    private record Step(String op, String arg) {}

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || done) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return; // wait for the world to load
        }
        tick++;
        if (!loaded) {
            loadScenario();
            loaded = true;
            log("=== harness start (world loaded at tick " + tick + ") ===");
            resumeAtTick = tick + 20; // let the world settle before the first step
            return;
        }
        if (recName != null) {
            captureRecordingFrame(mc);
            return; // hold step processing until the frame sequence completes
        }
        if (tick < resumeAtTick) {
            return;
        }
        if (idx >= steps.size()) {
            finish(mc);
            return;
        }
        Step step = steps.get(idx++);
        try {
            execute(mc, step);
        } catch (Exception ex) {
            log("STEP ERROR [" + step.op() + " " + step.arg() + "]: " + ex);
            AstralSorcery.log.error("[harness] step {} failed", step.op(), ex);
        }
        resumeAtTick = tick + SETTLE_TICKS;
    }

    private void execute(Minecraft mc, Step step) {
        switch (step.op()) {
            case "wait" -> resumeAtTick = tick + parseInt(step.arg(), 20);
            case "command" -> {
                if (mc.player != null && mc.player.connection != null) {
                    mc.player.connection.sendCommand(step.arg());
                    log("command: /" + step.arg());
                }
            }
            case "screenshot" -> screenshot(mc, step.arg());
            case "open_creative" -> {
                mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.level.enabledFeatures(), true));
                log("opened creative inventory screen");
            }
            case "creative_tab" -> openCreativeOnTab(mc, step.arg());
            case "open_structure_page" -> openStructurePage(mc, step.arg());
            case "close_screen" -> {
                mc.setScreen(null);
                log("closed screen");
            }
            case "dump_creative_tabs" -> dumpCreativeTabs(mc, step.arg());
            case "check_models" -> checkModels(mc, step.arg());
            case "dump_network" -> dumpNetwork(mc, step.arg());
            case "spawn_test_beam" -> spawnTestBeam(mc);
            case "metric" -> emitMetricLiteral(step.arg());
            case "record" -> startRecording(step.arg());
            case "quit" -> finish(mc);
            default -> log("unknown op: " + step.op());
        }
    }

    private void openStructurePage(Minecraft mc, String researchKey) {
        ResearchNode node = ResearchProgression.findNode(researchKey);
        if (node == null) {
            throw new IllegalArgumentException("Unknown research node " + researchKey);
        }
        var pages = node.getPages();
        for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i) instanceof JournalPageStructure) {
                mc.setScreen(new ScreenJournalPages(mc.screen, node, i));
                log("opened structure page for " + researchKey);
                return;
            }
        }
        throw new IllegalArgumentException("Research node has no structure page: " + researchKey);
    }

    /**
     * Runs one probe op immediately, for live chat-triggered checks ({@link HarnessChatCommands}).
     * Restricted to read-only probes so a stray chat message can't quit the client or mutate state.
     */
    public void runProbe(@Nonnull String op, @Nonnull String arg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        switch (op) {
            case "check_models", "dump_network", "dump_creative_tabs", "metric", "screenshot" -> {
                try {
                    execute(mc, new Step(op, arg));
                } catch (Exception ex) {
                    log("probe " + op + " failed: " + ex);
                }
            }
            default -> log("ignored non-probe chat op: " + op);
        }
    }

    /**
     * Opens the creative inventory already switched to an Astral Sorcery tab so the screenshot
     * shows what the player sees — the actual rendered item/block icons, revealing missing models
     * or broken textures that the content dump (which only lists ids) cannot. Sets the creative
     * screen's static selected-tab field by reflection (dev tooling; robust to field renames by
     * matching type). arg: "items" or "blocks".
     */
    private void openCreativeOnTab(Minecraft mc, String which) {
        CreativeModeTab target = "blocks".equalsIgnoreCase(which)
                ? CreativeTabsAS.ASTRAL_SORCERY_BLOCKS_TAB.get()
                : CreativeTabsAS.ASTRAL_SORCERY_TAB.get();
        try {
            java.lang.reflect.Field sel = null;
            for (java.lang.reflect.Field f : CreativeModeInventoryScreen.class.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getType() == CreativeModeTab.class) {
                    sel = f;
                    break;
                }
            }
            if (sel != null) {
                sel.setAccessible(true);
                sel.set(null, target);
            }
        } catch (ReflectiveOperationException ex) {
            log("creative_tab reflection failed: " + ex);
        }
        mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.level.enabledFeatures(), true));
        log("opened creative on AS " + which + " tab");
    }

    /**
     * Programmatic render check: for every astralsorcery item and block, resolve the baked model
     * and report which fall back to the missing-model placeholder (= renders as the black/purple
     * "missing texture" or an empty icon). This removes subjective screenshot reading — a model
     * that equals the ModelManager's missing model is definitively broken. Writes a report listing
     * every offender so the exact broken items/blocks are named.
     */
    private void checkModels(Minecraft mc, String name) {
        BakedModel missing = mc.getModelManager().getMissingModel();
        StringBuilder sb = new StringBuilder();

        List<String> badItems = new ArrayList<>();
        int itemCount = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (!"astralsorcery".equals(id.getNamespace())) {
                continue;
            }
            itemCount++;
            ItemStack stack = new ItemStack(item);
            BakedModel model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
            if (model == missing) {
                badItems.add(id.getPath());
            }
        }

        List<String> badBlocks = new ArrayList<>();
        int blockCount = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!"astralsorcery".equals(id.getNamespace())) {
                continue;
            }
            blockCount++;
            BlockState state = block.defaultBlockState();
            BakedModel model = mc.getBlockRenderer().getBlockModelShaper().getBlockModel(state);
            if (model == missing) {
                badBlocks.add(id.getPath());
            }
        }

        sb.append("=== AS ITEM MODELS: ").append(badItems.size()).append(" of ").append(itemCount)
                .append(" use the MISSING model ===\n");
        badItems.forEach(s -> sb.append("  MISSING  astralsorcery:").append(s).append('\n'));
        sb.append("\n=== AS BLOCK MODELS: ").append(badBlocks.size()).append(" of ").append(blockCount)
                .append(" use the MISSING model ===\n");
        badBlocks.forEach(s -> sb.append("  MISSING  astralsorcery:").append(s).append('\n'));

        writeFile("model-check_" + pad(name) + ".txt", sb.toString());
        metric("AS_ITEM_COUNT", itemCount);
        metric("AS_BLOCK_COUNT", blockCount);
        metric("ITEM_MODELS_MISSING", badItems.size());
        metric("BLOCK_MODELS_MISSING", badBlocks.size());
        log("model check: " + badItems.size() + "/" + itemCount + " items, "
                + badBlocks.size() + "/" + blockCount + " blocks use MISSING model");
    }

    /**
     * Dumps the starlight network state on BOTH sides to pinpoint where the beam pipeline breaks:
     * the integrated server's graph (sources + their outgoing targets + link count) and the client
     * render cache the beam renderer reads from. Server-has-targets + empty-client-cache = the
     * server→client sync is broken; populated-client-cache + no visible beam = the renderer is broken.
     */
    private void dumpNetwork(Minecraft mc, String name) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== SERVER graph ===\n");
        if (mc.getSingleplayerServer() == null) {
            sb.append("(no integrated server)\n");
            metric("SERVER_SOURCES", -1);
            metric("SERVER_LINKS", -1);
        } else {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            WorldNetworkHandler handler = WorldNetworkHandler.getOrCreate(level);
            sb.append("sources=").append(handler.getSourcePositions().size())
                    .append("  links=").append(handler.getLinkCount()).append('\n');
            for (BlockPos src : handler.getSourcePositions()) {
                sb.append("  source ").append(src.toShortString())
                        .append(" -> outgoing ").append(handler.getOutgoingTargets(src)).append('\n');
            }
            metric("SERVER_SOURCES", handler.getSourcePositions().size());
            metric("SERVER_LINKS", handler.getLinkCount());
        }
        sb.append("\n=== CLIENT render cache (what the beam renderer reads) ===\n");
        var sources = ClientStarlightNetworkCache.getAllSources();
        sb.append("cached sources=").append(sources.size()).append('\n');
        metric("CLIENT_CACHE_SOURCES", sources.size());
        sources.forEach((pos, data) ->
                sb.append("  ").append(pos.toShortString())
                        .append(" links=").append(data.links()).append('\n'));
        writeFile("network_" + pad(name) + ".txt", sb.toString());
        log("dumped network: server sources="
                + (mc.getSingleplayerServer() == null ? "?" :
                   WorldNetworkHandler.getOrCreate(mc.getSingleplayerServer().overworld()).getSourcePositions().size())
                + ", client cache=" + sources.size());
    }

    /**
     * Directly spawns a bright light beam and a particle at a fixed offset in front of the player,
     * bypassing LightbeamRenderHelper entirely. This isolates the RENDER path from the SPAWN path:
     * if this beam is visible, EntityVisualFX rendering works and the bug is upstream (the network
     * beam never gets spawned); if it is NOT visible, the render path itself is broken. Logs the
     * live EffectManager count so we also know whether effects are being integrated at all.
     */
    private void spawnTestBeam(Minecraft mc) {
        Vec3 p = mc.player.position();
        // A vertical beam 3 blocks ahead of the player (along +Z, which the scenario faces).
        Vec3 from = new Vec3(p.x, p.y + 2.5, p.z + 3);
        Vec3 to = new Vec3(p.x, p.y - 1.5, p.z + 3);
        EffectHelper.lightbeam(from, to, new Color(255, 80, 80), 0.25f, 200);
        EffectHelper.sparkle(new Vec3(p.x, p.y + 1, p.z + 2), new Color(80, 255, 80), 1.5f, 200);
        log("spawned TEST beam " + from + "->" + to + "; EffectManager active="
                + EffectManager.getInstance().getActiveEffectCount());
    }

    /**
     * Emits a machine-readable metric line to stdout (and the run log) in the form
     * {@code [PLAYTEST_METRIC] KEY=VALUE}. The Python orchestrator streams these from the client's
     * console/latest.log to evaluate scenarios and decide whether a gated repair pass is needed.
     */
    private void metric(String key, Object value) {
        String line = "[PLAYTEST_METRIC] " + key + "=" + value;
        System.out.println(line);
        AstralSorcery.log.info("[harness] {}", line);
    }

    /** The {@code metric} step: emit a scenario-authored {@code KEY=VALUE} marker verbatim. */
    private void emitMetricLiteral(String arg) {
        int eq = arg.indexOf('=');
        if (eq > 0) {
            metric(arg.substring(0, eq).trim(), arg.substring(eq + 1).trim());
        } else {
            metric(arg.trim(), "1");
        }
    }

    /** The {@code record} step: begin a frame sequence. Arg format: {@code name:frames:interval}. */
    private void startRecording(String arg) {
        String[] parts = arg.split(":");
        recName = parts.length > 0 && !parts[0].isEmpty() ? pad(parts[0]) : "clip";
        recFramesLeft = parts.length > 1 ? Math.max(1, parseInt(parts[1], 12)) : 12;
        recInterval = parts.length > 2 ? Math.max(1, parseInt(parts[2], 3)) : 3;
        recFrameIndex = 0;
        recNextTick = tick; // capture the first frame immediately
        log("recording " + recName + ": " + recFramesLeft + " frames every " + recInterval + " ticks");
    }

    /** Captures the next frame of an in-progress {@code record} sequence, or ends it. */
    private void captureRecordingFrame(Minecraft mc) {
        if (tick < recNextTick) {
            return;
        }
        String file = "clip_" + recName + "_" + String.format("%03d", recFrameIndex) + ".png";
        Screenshot.grab(outDir, file, mc.getMainRenderTarget(), component -> { });
        recFrameIndex++;
        recFramesLeft--;
        recNextTick = tick + recInterval;
        if (recFramesLeft <= 0) {
            metric("RECORDING_" + recName.toUpperCase(java.util.Locale.ROOT) + "_FRAMES", recFrameIndex);
            log("recording " + recName + " complete: " + recFrameIndex + " frames -> harness-out/screenshots/");
            recName = null;
            resumeAtTick = tick + SETTLE_TICKS;
        }
    }

    private void screenshot(Minecraft mc, String name) {
        String file = "shot_" + pad(name) + ".png";
        Screenshot.grab(outDir, file, mc.getMainRenderTarget(),
                component -> log("screenshot -> harness-out/screenshots/" + file));
    }

    /**
     * The key creative-tab triage: builds each Astral Sorcery tab's contents server-agnostically
     * and dumps the full item list (or the exception that truncates it) so missing entries, a
     * throwing populate callback, or an empty constellation set are all directly visible.
     */
    private void dumpCreativeTabs(Minecraft mc, String name) {
        StringBuilder sb = new StringBuilder();
        CreativeModeTab.ItemDisplayParameters params = new CreativeModeTab.ItemDisplayParameters(
                mc.level.enabledFeatures(), true, mc.level.registryAccess());
        dumpOneTab(sb, "ASTRAL_SORCERY (items)", CreativeTabsAS.ASTRAL_SORCERY_TAB.get(), params);
        dumpOneTab(sb, "ASTRAL_SORCERY_BLOCKS", CreativeTabsAS.ASTRAL_SORCERY_BLOCKS_TAB.get(), params);
        writeFile("creative-tabs_" + pad(name) + ".txt", sb.toString());
        log("dumped creative tabs -> creative-tabs_" + pad(name) + ".txt");
    }

    private void dumpOneTab(StringBuilder sb, String label, CreativeModeTab tab,
                            CreativeModeTab.ItemDisplayParameters params) {
        sb.append("=== ").append(label).append(" ===\n");
        String key = label.replaceAll("[^A-Za-z0-9]+", "_").replaceAll("_+$", "")
                .toUpperCase(java.util.Locale.ROOT);
        try {
            tab.buildContents(params);
            Collection<ItemStack> items = tab.getDisplayItems();
            sb.append("item count: ").append(items.size()).append('\n');
            int collectors = 0;
            for (ItemStack stack : items) {
                String id = String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem()));
                if (id.contains("collector_crystal")) {
                    collectors++;
                }
                sb.append("  ").append(id);
                if (stack.hasTag()) {
                    sb.append("  nbt=").append(stack.getTag());
                }
                sb.append('\n');
            }
            sb.append("collector_crystal entries: ").append(collectors).append('\n');
            metric("CREATIVE_" + key + "_COUNT", items.size());
            metric("CREATIVE_" + key + "_COLLECTORS", collectors);
        } catch (Exception ex) {
            sb.append("!! buildContents THREW (tab truncated at this point): ").append(ex).append('\n');
            for (StackTraceElement el : ex.getStackTrace()) {
                sb.append("     at ").append(el).append('\n');
                if (String.valueOf(el).contains("astralsorcery")) {
                    break;
                }
            }
            metric("CREATIVE_" + key + "_COUNT", -1); // -1 = buildContents threw (truncated)
        }
        sb.append('\n');
    }

    private void finish(Minecraft mc) {
        if (done) {
            return;
        }
        done = true;
        log("=== harness done (tick " + tick + ") ===");
        AstralSorcery.log.info("[harness] scenario complete — see run/harness-out/");
        mc.execute(mc::stop);
    }

    private void loadScenario() {
        Path path = new File(scenarioPath).toPath();
        try {
            if (Files.exists(path)) {
                String json = Files.readString(path, StandardCharsets.UTF_8);
                JsonArray arr = JsonParser.parseString(json).getAsJsonArray();
                for (JsonElement el : arr) {
                    JsonObject obj = el.getAsJsonObject();
                    String op = obj.get("op").getAsString();
                    String arg = obj.has("arg") ? obj.get("arg").getAsString() : "";
                    steps.add(new Step(op, arg));
                }
                log("loaded " + steps.size() + " steps from " + scenarioPath);
                return;
            }
        } catch (Exception ex) {
            log("scenario load failed (" + ex + ") — using built-in default");
        }
        // Built-in default: creative-tab triage.
        steps.add(new Step("command", "gamemode creative"));
        steps.add(new Step("wait", "20"));
        steps.add(new Step("dump_creative_tabs", "default"));
        steps.add(new Step("open_creative", ""));
        steps.add(new Step("wait", "10"));
        steps.add(new Step("screenshot", "creative_items"));
        steps.add(new Step("close_screen", ""));
        steps.add(new Step("quit", ""));
        log("using built-in default scenario (" + steps.size() + " steps)");
    }

    // ── small helpers ─────────────────────────────────────────────────────────
    private static int parseInt(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static String pad(String name) {
        return (name == null || name.isEmpty()) ? "0" : name.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    private void writeFile(String name, String content) {
        try {
            Files.writeString(new File(outDir, name).toPath(), content, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            AstralSorcery.log.error("[harness] write {} failed", name, ex);
        }
    }

    private void log(String line) {
        AstralSorcery.log.info("[harness] {}", line);
        try {
            Files.writeString(new File(outDir, "harness.log").toPath(),
                    "[" + tick + "] " + line + System.lineSeparator(),
                    StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            // logging to file is best-effort
        }
    }
}
