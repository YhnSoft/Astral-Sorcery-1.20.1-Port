/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 *
 * All rights reserved.
 * The source code is available on github: https://github.com/HellFirePvP/AstralSorcery
 * For further details, see the License file there.
 ******************************************************************************/
package hellfirepvp.astralsorcery.client.event.effect;

import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.common.data.config.ClientConfig;
import hellfirepvp.astralsorcery.common.starlight.ClientStarlightNetworkCache;
import hellfirepvp.astralsorcery.common.starlight.transmission.TransmissionLink;
import hellfirepvp.astralsorcery.common.tile.BlockEntityLens;
import hellfirepvp.astralsorcery.common.tile.BlockEntityPrism;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.awt.Color;
import java.util.HashSet;
import java.util.Set;

/**
 * Every 48 client ticks, spawns {@link hellfirepvp.astralsorcery.client.effect.FXLightbeam}
 * effects on each link in the starlight network. A colored lens tints the links
 * leaving the lens or prism that holds it.
 *
 * 1.16 → 1.20: ITickHandler → @SubscribeEvent on ClientTickEvent,
 * SyncDataHolder/ClientLightConnections → ClientStarlightNetworkCache,
 * getDistanceSq → distanceToSqr, getEntityWorld → level.
 */
@OnlyIn(Dist.CLIENT)
public class LightbeamRenderHelper {

    private int ticksExisted = 0;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (Minecraft.getInstance().isPaused()) return;
        if (!ClientConfig.CONFIG.renderStarlightBeams.get()) return;

        if (++ticksExisted < 48) return;
        ticksExisted = 0;

        Minecraft mc = Minecraft.getInstance();
        Entity renderView = mc.getCameraEntity();
        if (renderView == null) renderView = mc.player;
        if (renderView == null) return;
        ClientLevel level = mc.level;
        if (level == null) return;

        double maxDistSq = ClientConfig.CONFIG.besrRenderDistance.get();
        maxDistSq = maxDistSq * maxDistSq;

        Set<TransmissionLink> drawnLinks = new HashSet<>();
        for (ClientStarlightNetworkCache.SourceRenderData source : ClientStarlightNetworkCache.getAllSources().values()) {
            for (TransmissionLink link : source.links()) {
                if (!drawnLinks.add(link)) continue;
                Vec3 from = Vec3.atCenterOf(link.getFrom());
                Vec3 to = Vec3.atCenterOf(link.getTo());
                if (renderView.distanceToSqr(from) > maxDistSq && renderView.distanceToSqr(to) > maxDistSq) continue;

                BlockEntity emitter = level.getBlockEntity(link.getFrom());
                Color beamColor = null;
                if (emitter instanceof BlockEntityLens lens) {
                    beamColor = lens.getBeamColor();
                } else if (emitter instanceof BlockEntityPrism prism) {
                    beamColor = prism.getBeamColor();
                }
                if (beamColor != null) {
                    EffectHelper.lightbeam(from, to, beamColor, 0.06f, 50);
                } else {
                    EffectHelper.lightbeamStarlight(from, to, 50);
                }
            }
        }
    }
}
