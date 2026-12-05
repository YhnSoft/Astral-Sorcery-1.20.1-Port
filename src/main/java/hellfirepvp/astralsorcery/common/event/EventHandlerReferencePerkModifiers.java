package hellfirepvp.astralsorcery.common.event;

import hellfirepvp.astralsorcery.common.capability.PlayerProgressHelper;
import hellfirepvp.astralsorcery.common.data.research.PlayerProgress;
import hellfirepvp.astralsorcery.common.lib.PerkAttributeTypesAS;
import hellfirepvp.astralsorcery.common.perk.effect.PerkAttributeHelper;
import hellfirepvp.astralsorcery.common.perk.modifier.PerkAttributeModifier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Set;

/** Gameplay consumers for the original perk attributes beyond vanilla stats. */
public class EventHandlerReferencePerkModifiers {

    private static final ThreadLocal<Boolean> REFLECTING = ThreadLocal.withInitial(() -> false);

    @SubscribeEvent
    public void onProjectileSpawn(@Nonnull EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof AbstractArrow arrow)
                || !(arrow.getOwner() instanceof ServerPlayer player)) return;
        PlayerProgress progress = PlayerProgressHelper.getProgress(player);
        if (progress == null) {
            return;
        }
        List<PerkAttributeModifier> mods = modifiers(player, progress,
                PerkAttributeTypesAS.ATTR_TYPE_PROJECTILE_SPEED.getKey());
        if (mods.isEmpty()) {
            return;
        }
        double multiplier = Math.max(0.0, Math.min(4.0,
                PerkAttributeHelper.applyModifiers(1.0, mods)));
        Vec3 velocity = arrow.getDeltaMovement().scale(multiplier);
        if (velocity.lengthSqr() > 16.0) velocity = velocity.normalize().scale(4.0);
        arrow.setDeltaMovement(velocity);
    }

    @SubscribeEvent
    public void onCooldownSet(@Nonnull CooldownSetEvent event) {
        Player player = event.getPlayer();
        if (!(player instanceof ServerPlayer)) {
            return;
        }
        PlayerProgress progress = PlayerProgressHelper.getProgress(player);
        if (progress == null) {
            return;
        }
        List<PerkAttributeModifier> mods = modifiers(player, progress,
                PerkAttributeTypesAS.ATTR_TYPE_COOLDOWN_REDUCTION.getKey());
        if (mods.isEmpty()) {
            return;
        }
        double increase = PerkAttributeHelper.applyModifiers(1.0, mods) - 1.0;
        double reduction = Math.max(0.0, Math.min(0.8, increase));
        event.setCooldown((int) Math.round(event.getResultCooldown() * (1.0 - reduction)));
    }

    @SubscribeEvent
    public void onDynamicEnchantmentModify(@Nonnull DynamicEnchantmentEvent.Modify event) {
        Player player = event.getResolvedPlayer();
        if (!(player instanceof ServerPlayer)) {
            return;
        }
        PlayerProgress progress = PlayerProgressHelper.getProgress(player);
        if (progress == null) {
            return;
        }
        List<PerkAttributeModifier> mods = modifiers(player, progress,
                PerkAttributeTypesAS.ATTR_TYPE_ENCHANTMENT_EFFECT.getKey());
        if (mods.isEmpty()) {
            return;
        }
        double factor = PerkAttributeHelper.applyModifiers(1.0, mods);
        event.getEnchantmentsToApply().forEach(enchantment -> enchantment.setLevelAddition(
                (int) Math.round(enchantment.getLevelAddition() * factor)));
    }

    @SubscribeEvent
    public void onThorns(@Nonnull LivingHurtEvent event) {
        if (REFLECTING.get() || !(event.getEntity() instanceof ServerPlayer player)
                || !(event.getSource().getEntity() instanceof LivingEntity attacker)
                || attacker == player || !attacker.isAlive()) return;
        if (attacker instanceof Player other && !player.canHarmPlayer(other)) {
            return;
        }
        PlayerProgress progress = PlayerProgressHelper.getProgress(player);
        if (progress == null) {
            return;
        }
        List<PerkAttributeModifier> mods = modifiers(player, progress,
                PerkAttributeTypesAS.ATTR_TYPE_THORNS.getKey());
        if (mods.isEmpty()) {
            return;
        }
        boolean ranged = event.getSource().getDirectEntity() != attacker;
        if (ranged && modifiers(player, progress,
                PerkAttributeTypesAS.ATTR_TYPE_RANGED_THORNS.getKey()).isEmpty()) {
            return;
        }
        double fraction = Math.max(0.0, Math.min(1.0,
                PerkAttributeHelper.applyModifiers(0.0, mods) / 100.0));
        if (fraction <= 0) {
            return;
        }
        REFLECTING.set(true);
        try {
            attacker.hurt(player.damageSources().thorns(player), (float) (event.getAmount() * fraction));
        } finally {
            REFLECTING.set(false);
        }
    }

    private static List<PerkAttributeModifier> modifiers(Player player, PlayerProgress progress,
                                                          ResourceLocation type) {
        Set<ResourceLocation> allocated = progress.getAllocatedPerks();
        return allocated.isEmpty() ? List.of()
                : PerkAttributeHelper.collectModifiers(player, allocated, type);
    }
}
