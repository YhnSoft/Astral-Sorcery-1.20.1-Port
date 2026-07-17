/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 ******************************************************************************/
package hellfirepvp.astralsorcery.test.harness;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.lib.CreativeTabsAS;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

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
 * {@code open_creative}, {@code close_screen}, {@code dump_creative_tabs <name>}, {@code quit}.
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
            case "close_screen" -> {
                mc.setScreen(null);
                log("closed screen");
            }
            case "dump_creative_tabs" -> dumpCreativeTabs(mc, step.arg());
            case "quit" -> finish(mc);
            default -> log("unknown op: " + step.op());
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
        } catch (Exception ex) {
            sb.append("!! buildContents THREW (tab truncated at this point): ").append(ex).append('\n');
            for (StackTraceElement el : ex.getStackTrace()) {
                sb.append("     at ").append(el).append('\n');
                if (String.valueOf(el).contains("astralsorcery")) {
                    break;
                }
            }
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
