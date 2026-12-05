package hellfirepvp.astralsorcery.common.auxiliary.link;

import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.auxiliary.TransmutationHelper;
import hellfirepvp.astralsorcery.common.starlight.IStarlightReceiver;
import hellfirepvp.astralsorcery.common.starlight.IStarlightSource;
import hellfirepvp.astralsorcery.common.starlight.IStarlightTransmission;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manages the linking state for players using linking tools.
 * Tracks which tile entity was selected first (the "source") so the
 * second click can complete the link between source and target.
 *
 * <p>1.16 -> 1.20 changes:
 * World -> Level, PlayerEntity -> Player,
 * TileEntity -> BlockEntity, BlockRayTraceResult -> BlockHitResult,
 * player.isSneaking() -> player.isShiftKeyDown(),
 * ITextComponent -> Component</p>
 */
public class LinkHandler {

    private static final Map<UUID, LinkSession> activeSessions = new HashMap<>();

    private LinkHandler() {}

    /**
     * Handle a right-click interaction from a linking tool.
     *
     * @param level  the level
     * @param player the player
     * @param hand   the hand used
     * @param stack  the item stack (must be a linking tool)
     * @param hit    the block hit result
     * @return the interaction result
     */
    @Nonnull
    public static InteractionResult handleInteraction(@Nonnull Level level,
                                                      @Nonnull Player player,
                                                      @Nonnull InteractionHand hand,
                                                      @Nonnull ItemStack stack,
                                                      @Nonnull BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        BlockPos pos = hit.getBlockPos();
        BlockEntity be = level.getBlockEntity(pos);
        UUID playerId = player.getUUID();
        LinkSession session = activeSessions.get(playerId);

        if (session == null) {
            if (!(be instanceof LinkableTileEntity linkable)) {
                return InteractionResult.PASS;
            }
            if (player.isShiftKeyDown()) {
                for (BlockPos linkedPos : List.copyOf(linkable.getLinkedPositions())) {
                    linkable.tryUnlink(player, linkedPos);
                }
                return InteractionResult.SUCCESS;
            }
            if (!linkable.onSelect(player)) {
                return InteractionResult.FAIL;
            }
            activeSessions.put(playerId, new LinkSession(level.dimension(), pos));
            return InteractionResult.SUCCESS;
        }

        if (!player.isShiftKeyDown() && !(be instanceof LinkableTileEntity)
                && !(be instanceof IStarlightReceiver) && !TransmutationHelper.canTransmute(level, pos)) {
            return InteractionResult.PASS;
        }
        clearSession(playerId);
        if (!session.dimension().equals(level.dimension())) {
            return InteractionResult.FAIL;
        }

        BlockPos sourcePos = session.sourcePos();
        BlockEntity sourceBe = level.getBlockEntity(sourcePos);

        if (!(sourceBe instanceof LinkableTileEntity sourceLinkable)) {
            return InteractionResult.FAIL;
        }

        if (player.isShiftKeyDown()) {
            return sourceLinkable.tryUnlink(player, pos) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }
        if (sourcePos.equals(pos)) {
            // Clicking same block — deselect
            return InteractionResult.SUCCESS;
        }

        boolean sourceLinked = sourceLinkable.tryLinkBlock(player, pos);
        // The click order determines the direction of starlight flow.
        boolean carriesStarlight = sourceBe instanceof IStarlightSource || sourceBe instanceof IStarlightTransmission;
        boolean targetLinked = false;
        if (!carriesStarlight && be instanceof LinkableTileEntity targetLinkable) {
            targetLinked = targetLinkable.tryLinkBlock(player, sourcePos);
            if (targetLinked) {
                targetLinkable.onBlockLinkCreate(player, sourcePos);
            }
        }

        // Diagnostic logging for linking attempts
        AstralSorcery.log.debug("Link attempt: player={}, source={}, target={}, sourceLinked={}, targetLinked={}",
                player.getName().getString(), sourcePos, pos, sourceLinked, targetLinked);

        if (sourceLinked) {
            sourceLinkable.onBlockLinkCreate(player, pos);
        }
        return (sourceLinked || targetLinked) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
    }

    /**
     * Handle a right-click interaction on an entity from a linking tool.
     *
     * @param level  the level
     * @param player the player
     * @param entity the targeted entity
     * @return the interaction result
     */
    @Nonnull
    public static InteractionResult handleEntityInteraction(@Nonnull Level level,
                                                            @Nonnull Player player,
                                                            @Nonnull Entity entity) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        UUID playerId = player.getUUID();
        LinkSession session = activeSessions.get(playerId);

        if (session == null) {
            return InteractionResult.PASS;
        }

        if (!session.dimension().equals(level.dimension())) {
            clearSession(playerId);
            return InteractionResult.FAIL;
        }

        BlockPos sourcePos = session.sourcePos();
        BlockEntity sourceBe = level.getBlockEntity(sourcePos);

        if (!(sourceBe instanceof LinkableTileEntity sourceLinkable)) {
            clearSession(playerId);
            return InteractionResult.FAIL;
        }

        boolean linked = sourceLinkable.tryLinkEntity(player, entity);
        if (linked) {
            sourceLinkable.onEntityLinkCreate(player, entity);
        }

        clearSession(playerId);
        return linked ? InteractionResult.SUCCESS : InteractionResult.FAIL;
    }

    /**
     * Get the currently selected source position for a player, if any.
     *
     * @param player the player
     * @return the session, or null if no link is in progress
     */
    @Nullable
    public static LinkSession getSession(@Nonnull Player player) {
        return activeSessions.get(player.getUUID());
    }

    /**
     * Clear any active linking session for the given player.
     *
     * @param playerId the player's UUID
     */
    public static void clearSession(@Nonnull UUID playerId) {
        activeSessions.remove(playerId);
    }

    /**
     * Clear all sessions (e.g., on server stop).
     */
    public static void clearAll() {
        activeSessions.clear();
    }

    /**
     * A linking session holds the dimension and position of the first-selected tile.
     */
    public record LinkSession(@Nonnull net.minecraft.resources.ResourceKey<Level> dimension,
                              @Nonnull BlockPos sourcePos) {
    }
}
