/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 *
 * All rights reserved.
 * The source code is available on github: https://github.com/HellFirePvP/AstralSorcery
 * For further details, see the License file there.
 ******************************************************************************/
package hellfirepvp.astralsorcery.common.network.play.server;

import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.starlight.ClientStarlightNetworkCache;
import hellfirepvp.astralsorcery.common.starlight.transmission.TransmissionLink;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server -> Client packet that syncs starlight network topology for rendering
 * beam effects. Clients need to know the source position, directed links,
 * and current starlight level to render transmission beams.
 *
 * <p>1.16 -> 1.20 changes:
 * PacketBuffer -> FriendlyByteBuf,
 * BlockPos read/write unchanged</p>
 */
public class PktSyncStarlightNetwork {

    @Nonnull
    private final BlockPos source;
    @Nonnull
    private final List<TransmissionLink> links;
    private final double starlight;

    /**
     * @param source           the starlight source block position
     * @param links            actual links reachable from the source
     * @param starlight        current starlight level at the source
     */
    public PktSyncStarlightNetwork(@Nonnull BlockPos source,
                                   @Nonnull List<TransmissionLink> links,
                                   double starlight) {
        this.source = source;
        this.links = List.copyOf(links);
        this.starlight = starlight;
    }

    @Nonnull
    public BlockPos getSource() {
        return source;
    }

    @Nonnull
    public List<TransmissionLink> getLinks() {
        return links;
    }

    public double getStarlight() {
        return starlight;
    }

    public static void encode(@Nonnull PktSyncStarlightNetwork msg, @Nonnull FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.source);
        buf.writeDouble(msg.starlight);
        buf.writeVarInt(msg.links.size());
        for (TransmissionLink link : msg.links) {
            buf.writeBlockPos(link.getFrom());
            buf.writeBlockPos(link.getTo());
        }
    }

    @Nonnull
    public static PktSyncStarlightNetwork decode(@Nonnull FriendlyByteBuf buf) {
        BlockPos source = buf.readBlockPos();
        double starlight = buf.readDouble();
        int count = buf.readVarInt();
        if (count < 0 || count > buf.readableBytes() / (2 * Long.BYTES)) {
            throw new DecoderException("Invalid starlight link count: " + count);
        }
        List<TransmissionLink> links = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            links.add(new TransmissionLink(buf.readBlockPos(), buf.readBlockPos()));
        }
        return new PktSyncStarlightNetwork(source, links, starlight);
    }

    public static void handle(@Nonnull PktSyncStarlightNetwork msg,
                              @Nonnull Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> handleClient(msg));
        ctx.setPacketHandled(true);
    }

    private static void handleClient(@Nonnull PktSyncStarlightNetwork msg) {
        ClientStarlightNetworkCache.updateSource(msg.source, msg.links, msg.starlight);
        AstralSorcery.log.debug("Synced starlight network: source={}, links={}, starlight={}",
                msg.source.toShortString(), msg.links.size(), msg.starlight);
    }
}
