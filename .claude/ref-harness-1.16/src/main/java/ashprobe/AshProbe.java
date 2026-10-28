package ashprobe;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.MainMenuScreen;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/**
 * Dev-only harness for the AstralSorcery 1.16.5 reference.
 *
 * <p>Phase 1 (this file): once the client settles on the main menu, enumerate every creative
 * {@link ItemGroup} and the items each one contributes, and write the result to
 * {@code run/harness-out-1.16/creative-tabs.txt}. That gives an authoritative text inventory of the
 * reference's tabs/items. Screenshots of the live creative GUI are added in phase 2 once the exact
 * 1.16.5 world-load API is confirmed against the decompiled sources.
 */
@Mod("ashprobe")
public final class AshProbe {

    private static final Logger LOG = LogManager.getLogger("ashprobe");

    private final boolean enabled = Boolean.getBoolean("ashprobe.harness");
    private int menuTicks = 0;
    private boolean dumped = false;

    public AshProbe() {
        if (!enabled) {
            return;
        }
        LOG.info("[ashprobe] harness ACTIVE (ashprobe.harness=true)");
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (!enabled || dumped || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // Wait until we are sitting on the main menu (all mods loaded, registries frozen).
        if (!(mc.currentScreen instanceof MainMenuScreen)) {
            menuTicks = 0;
            return;
        }
        if (++menuTicks < 60) {
            return;
        }
        dumped = true;
        try {
            dumpCreativeTabs();
        } catch (Throwable t) {
            LOG.error("[ashprobe] creative-tab dump FAILED", t);
        }
    }

    private void dumpCreativeTabs() throws IOException {
        File outDir = new File("harness-out-1.16");
        if (!outDir.exists() && !outDir.mkdirs()) {
            LOG.warn("[ashprobe] could not create {}", outDir.getAbsolutePath());
        }
        File out = new File(outDir, "creative-tabs.txt");
        try (PrintWriter w = new PrintWriter(out, StandardCharsets.UTF_8.name())) {
            ItemGroup[] groups = ItemGroup.GROUPS;
            w.println("# AstralSorcery 1.16.5 reference - creative tab inventory");
            w.println("# total creative tabs: " + groups.length);
            w.println();
            for (ItemGroup group : groups) {
                if (group == null) {
                    continue;
                }
                NonNullList<ItemStack> items = NonNullList.create();
                try {
                    group.fill(items);
                } catch (Throwable t) {
                    w.println("== tab '" + group.getTabLabel() + "' :: fill() FAILED: " + t + " ==");
                    continue;
                }
                w.println("== tab '" + group.getTabLabel() + "' :: " + items.size() + " items ==");
                for (ItemStack stack : items) {
                    ResourceLocation id = stack.getItem().getRegistryName();
                    w.println("  " + (id == null ? "<null>" : id.toString()));
                }
                w.println();
            }
        }
        LOG.info("[ashprobe] creative-tab dump written -> {}", out.getAbsolutePath());
    }
}
