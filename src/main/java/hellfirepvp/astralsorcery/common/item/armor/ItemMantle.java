/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 ******************************************************************************/
package hellfirepvp.astralsorcery.common.item.armor;

import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.constellation.IWeakConstellation;
import hellfirepvp.astralsorcery.common.constellation.ConstellationRegistry;
import hellfirepvp.astralsorcery.common.constellation.IConstellation;
import hellfirepvp.astralsorcery.common.constellation.mantle.MantleEffect;
import hellfirepvp.astralsorcery.common.constellation.mantle.MantleEffectRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Constellation Mantle — a chestplate-slot armor piece infused with a
 * specific constellation's power. Each mantle provides:
 * <ul>
 *   <li>Base armor protection (7, equivalent to diamond chestplate)</li>
 *   <li>A passive constellation-specific effect while worn</li>
 *   <li>Enhanced effect at night or under open sky</li>
 * </ul>
 *
 * <p>Mantles are created via liquid infusion of a diamond chestplate
 * with a specific constellation focus.</p>
 *
 * <p>1.16 → 1.20: ArmorItem constructor signature changed. ArmorMaterial
 * is now an interface that must be implemented inline or as a class.
 * The old IArmorMaterial interface was renamed to ArmorMaterial.</p>
 */
public class ItemMantle extends ArmorItem {

    @Nonnull
    private static final String CONSTELLATION_TAG = "astralsorcery:mantle_constellation";
    @Nullable
    private final ResourceLocation constellation;

    public ItemMantle() {
        this(null);
    }

    public ItemMantle(@Nullable ResourceLocation constellation) {
        super(MantleArmorMaterial.INSTANCE, Type.CHESTPLATE,
                new Properties().stacksTo(1).durability(528));
        this.constellation = constellation;
    }

    /**
     * Returns the constellation this mantle is attuned to.
     */
    @Nullable
    public ResourceLocation getConstellation() {
        return constellation;
    }

    @Nullable
    public IConstellation getConstellation(@Nonnull ItemStack stack) {
        ResourceLocation id = constellation;
        if (id == null && stack.hasTag() && stack.getTag().contains(CONSTELLATION_TAG)) {
            id = ResourceLocation.tryParse(stack.getTag().getString(CONSTELLATION_TAG));
        }
        return id == null ? null : ConstellationRegistry.getConstellation(id);
    }

    public boolean setConstellation(@Nonnull ItemStack stack, @Nullable IWeakConstellation value) {
        if (constellation != null || stack.isEmpty()) {
            return false;
        }
        if (value == null) {
            if (stack.hasTag()) {
                stack.getTag().remove(CONSTELLATION_TAG);
            }
        } else {
            stack.getOrCreateTag().putString(CONSTELLATION_TAG, value.getRegistryName().toString());
        }
        return true;
    }

    /**
     * Returns the {@link MantleEffect} for the given constellation if the entity
     * is wearing a mantle attuned to it, or {@code null} otherwise.
     * Used by mantle effect event handlers to gate their logic.
     */
    @Nullable
    @SuppressWarnings("unchecked")
    public static <T extends MantleEffect> T getEffect(
            @Nullable net.minecraft.world.entity.LivingEntity entity,
            @Nullable IWeakConstellation constellation) {
        if (entity == null) return null;
        net.minecraft.world.item.ItemStack chest =
                entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        if (chest.isEmpty() || !(chest.getItem() instanceof ItemMantle mantle)) return null;
        IConstellation attunement = mantle.getConstellation(chest);
        if (!(attunement instanceof IWeakConstellation weak)) return null;
        if (constellation != null && !weak.getRegistryName().equals(constellation.getRegistryName())) return null;
        return (T) MantleEffectRegistry.getEffect(weak);
    }

    @Override
    public Component getName(@Nonnull ItemStack stack) {
        IConstellation attunement = getConstellation(stack);
        return attunement == null
                ? super.getName(stack)
                : Component.translatable(getDescriptionId(stack)).append(" ").append(attunement.getConstellationName());
    }

    @Nullable
    @Override
    public String getArmorTexture(ItemStack stack, Entity entity,
                                   EquipmentSlot slot, @Nullable String type) {
        return AstralSorcery.MODID + ":textures/model/armor/mantle.png";
    }

    /**
     * Called once per second when the mantle is worn by a player on the server.
     * Override in concrete mantle subclasses to apply per-tick effects.
     * Driven by {@link EventHandlerMantleTick#onPlayerTickForItem} instead of the
     * deprecated {@code IForgeItem.onArmorTick}.
     */
    public void onMantleTick(@Nonnull ItemStack stack, @Nonnull Level level,
                             @Nonnull Player player) {
        // Base mantle has no special effect — subclasses override
    }

    @Override
    @net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
    public void initializeClient(@Nonnull java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @javax.annotation.Nullable
            private hellfirepvp.astralsorcery.client.model.armor.ModelArmorMantle armorModel;

            @Override
            public net.minecraft.client.model.HumanoidModel<?> getHumanoidArmorModel(
                    net.minecraft.world.entity.LivingEntity entity,
                    net.minecraft.world.item.ItemStack stack,
                    net.minecraft.world.entity.EquipmentSlot slot,
                    net.minecraft.client.model.HumanoidModel<?> original) {
                hellfirepvp.astralsorcery.client.model.armor.ModelArmorMantle model = armorModel;
                if (model == null) {
                    model = new hellfirepvp.astralsorcery.client.model.armor.ModelArmorMantle(
                            net.minecraft.client.Minecraft.getInstance().getEntityModels()
                                    .bakeLayer(hellfirepvp.astralsorcery.client.model.armor.ModelArmorMantle.LAYER));
                    armorModel = model;
                }
                model.attackTime = original.attackTime;
                model.riding     = original.riding;
                model.young      = original.young;
                return model;
            }
        });
    }

    /**
     * Checks if the player is under open sky (for enhanced night effects).
     */
    protected boolean isUnderOpenSky(@Nonnull Player player) {
        return player.level().canSeeSky(player.blockPosition().above());
    }

    /**
     * Checks if it's currently nighttime in the player's dimension.
     */
    protected boolean isNighttime(@Nonnull Level level) {
        long dayTime = level.getDayTime() % 24000;
        return dayTime >= 13000 && dayTime <= 23000;
    }

    /**
     * Custom armor material for constellation mantles.
     * Equivalent to diamond armor for the chestplate slot.
     */
    public enum MantleArmorMaterial implements ArmorMaterial {
        INSTANCE;

        private static final int[] DURABILITY_PER_SLOT = {13, 15, 16, 11}; // feet, legs, chest, head
        private static final int[] DEFENSE_PER_SLOT = {3, 6, 7, 3};

        @Override
        public int getDurabilityForType(@Nonnull Type type) {
            return DURABILITY_PER_SLOT[type.getSlot().getIndex()] * 33;
        }

        @Override
        public int getDefenseForType(@Nonnull Type type) {
            return DEFENSE_PER_SLOT[type.getSlot().getIndex()];
        }

        @Override
        public int getEnchantmentValue() {
            return 15;
        }

        @Nonnull
        @Override
        public net.minecraft.sounds.SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_DIAMOND;
        }

        @Nonnull
        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.EMPTY; // Mantles are not repairable via crafting
        }

        @Nonnull
        @Override
        public String getName() {
            return AstralSorcery.MODID + ":mantle";
        }

        @Override
        public float getToughness() {
            return 2.0f;
        }

        @Override
        public float getKnockbackResistance() {
            return 0.0f;
        }
    }
}
