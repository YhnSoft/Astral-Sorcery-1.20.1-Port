/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 ******************************************************************************/
package hellfirepvp.astralsorcery.test.harness;

import hellfirepvp.astralsorcery.AstralSorcery;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nonnull;

/**
 * Live, interactive playtest triggers: typing a {@code !}-prefixed command in chat runs a harness
 * probe immediately and emits {@code [PLAYTEST_METRIC]} lines — the same metrics scenarios produce,
 * but on demand while playing (or when driven by an external actor). The chat message is cancelled so
 * it is never sent to the server as chat.
 *
 * <p>Registered only when the harness is enabled ({@link AstralTestHarness}). Commands:</p>
 * <ul>
 *   <li>{@code !check_tabs}      — dump both Astral Sorcery creative tabs' counts + collector counts</li>
 *   <li>{@code !check_models}    — count AS items/blocks whose baked model is the missing-model</li>
 *   <li>{@code !dump_network}    — server graph + client render-cache sizes</li>
 *   <li>{@code !metric K=V}      — emit an arbitrary metric</li>
 *   <li>{@code !shot <name>}     — capture a screenshot</li>
 * </ul>
 */
public final class HarnessChatCommands {

    private final HarnessRunner runner;

    HarnessChatCommands(@Nonnull HarnessRunner runner) {
        this.runner = runner;
    }

    @SubscribeEvent
    public void onClientChat(@Nonnull ClientChatEvent event) {
        String msg = event.getMessage().trim();
        if (!msg.startsWith("!")) {
            return;
        }
        event.setCanceled(true); // do not send the trigger to the server as chat
        String[] parts = msg.substring(1).split("\\s+", 2);
        String cmd = parts[0];
        String arg = parts.length > 1 ? parts[1] : "";
        AstralSorcery.log.info("[harness] chat trigger: {} {}", cmd, arg);
        switch (cmd) {
            case "check_tabs" -> runner.runProbe("dump_creative_tabs", arg.isEmpty() ? "chat" : arg);
            case "check_models" -> runner.runProbe("check_models", arg.isEmpty() ? "chat" : arg);
            case "dump_network" -> runner.runProbe("dump_network", arg.isEmpty() ? "chat" : arg);
            case "metric" -> runner.runProbe("metric", arg);
            case "shot" -> runner.runProbe("screenshot", arg.isEmpty() ? "chat" : arg);
            default -> AstralSorcery.log.info("[harness] unknown chat trigger: !{}", cmd);
        }
    }
}
