/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 ******************************************************************************/
package hellfirepvp.astralsorcery.test.harness;

import hellfirepvp.astralsorcery.AstralSorcery;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Dev-only in-game test harness bootstrap.
 *
 * <p>Boots the real Minecraft client, auto-runs a scripted scenario (open GUIs, place and
 * link blocks, generate structures, drive the camera), captures screenshots and machine-readable
 * state dumps to {@code run/harness-out/}, then quits. This gives an automated agent "eyes" on the
 * running game so runtime/visual bugs — creative-tab contents, starlight beams, particles, linking
 * feedback — can be reproduced and verified, which headless GameTests cannot observe.</p>
 *
 * <p><b>Inert by default.</b> This class is compiled into the mod but does nothing unless the
 * system property {@code -Dastralsorcery.harness=true} is set (the {@code runClientHarness} Gradle
 * run sets it). A normal client/server run never touches the harness. It is excluded from
 * Checkstyle/SpotBugs as dev tooling, mirroring the project's stance on test code.</p>
 *
 * <p>Activate: {@code ./gradlew runClientHarness}. Scenario file:
 * {@code -Dastralsorcery.harness.scenario=<path>} (defaults to {@code run/harness-scenario.json}).</p>
 */
@Mod.EventBusSubscriber(modid = AstralSorcery.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AstralTestHarness {

    /** System property that gates the entire harness. */
    public static final String FLAG = "astralsorcery.harness";
    /** System property naming the scenario JSON file to run. */
    public static final String SCENARIO_PROP = "astralsorcery.harness.scenario";

    private AstralTestHarness() {}

    /** Returns true when the harness has been explicitly enabled for this run. */
    public static boolean isEnabled() {
        return Boolean.getBoolean(FLAG);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        if (!isEnabled()) {
            return;
        }
        String scenario = System.getProperty(SCENARIO_PROP, "run/harness-scenario.json");
        AstralSorcery.log.info("[harness] enabled — scenario: {}", scenario);
        event.enqueueWork(() -> {
            HarnessRunner runner = new HarnessRunner(scenario);
            MinecraftForge.EVENT_BUS.register(runner);
            MinecraftForge.EVENT_BUS.register(new HarnessChatCommands(runner));
        });
    }
}
