/*******************************************************************************
 * HellFirePvP / Astral Sorcery 2024
 *
 * All rights reserved.
 * The source code is available on github: https://github.com/HellFirePvP/AstralSorcery
 * For further details, see the License file there.
 ******************************************************************************/
package hellfirepvp.astralsorcery.common.perk.type;

import hellfirepvp.astralsorcery.common.perk.modifier.ModifierType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * Defines a type of attribute that perks can modify (armor, damage, health, etc.).
 * Each type has a unique {@link ResourceLocation} key and optionally maps to
 * a vanilla {@link Attribute} for direct application.
 *
 * <p>Instances are registered in {@code AttributeTypeRegistry} and referenced
 * via constants in {@code PerkAttributeTypesAS}.</p>
 *
 * <p>Attribute types that map to vanilla attributes (e.g., armor → ARMOR)
 * will have their modifiers applied/removed from the player's attribute map
 * automatically by the perk effect system. Custom types (e.g., starlight
 * collection bonus) are queried programmatically.</p>
 *
 * <p>1.16 -> 1.20 changes: no significant API changes for Attribute</p>
 */
public class PerkAttributeType {

    @Nonnull
    private final ResourceLocation key;
    @Nullable
    private final Supplier<Attribute> vanillaAttribute;
    private final boolean isMultiplicative;

    /**
     * Creates an attribute type that maps to a vanilla attribute.
     *
     * @param key              unique registry key
     * @param vanillaAttribute supplier for the vanilla attribute (lazy for safe access)
     * @param isMultiplicative whether the base operation should be multiplicative
     */
    public PerkAttributeType(@Nonnull ResourceLocation key,
                             @Nonnull Supplier<Attribute> vanillaAttribute,
                             boolean isMultiplicative) {
        this.key = key;
        this.vanillaAttribute = vanillaAttribute;
        this.isMultiplicative = isMultiplicative;
    }

    /**
     * Creates a custom attribute type with no vanilla backing.
     * Values are computed programmatically when needed.
     *
     * @param key unique registry key
     */
    public PerkAttributeType(@Nonnull ResourceLocation key) {
        this.key = key;
        this.vanillaAttribute = null;
        this.isMultiplicative = false;
    }

    @Nonnull
    public ResourceLocation getKey() {
        return key;
    }

    /**
     * Whether this type maps to a vanilla attribute that can be
     * directly applied to a player's attribute instances.
     */
    public boolean hasVanillaAttribute() {
        return vanillaAttribute != null;
    }

    /**
     * Gets the vanilla attribute this type maps to, or null for custom types.
     */
    @Nullable
    public Attribute getVanillaAttribute() {
        return vanillaAttribute != null ? vanillaAttribute.get() : null;
    }

    /**
     * Whether the base operation for this type is multiplicative.
     * Used to determine default modifier type when no explicit type is given.
     */
    public boolean isMultiplicative() {
        return isMultiplicative;
    }

    /**
     * Converts this type's {@link ModifierType} to the vanilla
     * {@link AttributeModifier.Operation} for direct attribute application.
     */
    @Nonnull
    public static AttributeModifier.Operation toVanillaOperation(@Nonnull ModifierType type) {
        return switch (type) {
            case ADDITION -> AttributeModifier.Operation.ADDITION;
            case ADDED_MULTIPLY -> AttributeModifier.Operation.MULTIPLY_BASE;
            case STACKING_MULTIPLY -> AttributeModifier.Operation.MULTIPLY_TOTAL;
        };
    }

    /**
     * Converts a vanilla operation back to this mod's modifier type.
     */
    @Nonnull
    public static ModifierType fromVanillaOperation(@Nonnull AttributeModifier.Operation op) {
        return switch (op) {
            case ADDITION -> ModifierType.ADDITION;
            case MULTIPLY_BASE -> ModifierType.ADDED_MULTIPLY;
            case MULTIPLY_TOTAL -> ModifierType.STACKING_MULTIPLY;
        };
    }

    /**
     * Returns the unlocalized (i18n translation key) name for this attribute type.
     * Legacy Astral Sorcery attribute names are preserved so existing language files resolve.
     */
    @Nonnull
    public String getUnlocalizedName() {
        return getUnlocalizedName(key);
    }

    @Nonnull
    public static String getUnlocalizedName(@Nonnull ResourceLocation key) {
        String path = key.getPath();
        String suffix = switch (path) {
            case "perk.attr.armor" -> "armor";
            case "perk.attr.armor_toughness" -> "armortoughness";
            case "perk.attr.attack_damage" -> "meleeattackdamage";
            case "perk.attr.attack_speed" -> "attackspeed";
            case "perk.attr.max_health" -> "maxhealth";
            case "perk.attr.movement_speed" -> "movespeed";
            case "perk.attr.knockback_resistance" -> "knockbackresistance";
            case "perk.attr.crit_chance" -> "critchance";
            case "perk.attr.crit_multiplier" -> "critmulti";
            case "perk.attr.all_elemental_resist" -> "allres";
            case "perk.attr.mining_speed" -> "harvestspeed";
            case "perk.attr.perk_experience" -> "expgain";
            case "perk.attr.life_steal" -> "lifeleech";
            case "perk.attr.perk_effect" -> "perkeffect";
            case "perk.attr.projectile_damage" -> "projectileattackdamage";
            case "perk.attr.life_recovery" -> "liferecovery";
            case "perk.attr.projectile_speed" -> "projectilespeed";
            case "perk.attr.enchantment_effect" -> "dynenchantmenteffect";
            case "perk.attr.rampage_duration" -> "rampageduration";
            case "perk.attr.bleed_chance" -> "bleedchance";
            case "perk.attr.bleed_duration" -> "bleedduration";
            case "perk.attr.bleed_stacks" -> "bleedamount";
            case "perk.attr.arc_chains" -> "archops";
            case "perk.attr.alignment_charge_max" -> "chargecap";
            case "perk.attr.alignment_charge_regen" -> "chargeregeneration";
            default -> path.startsWith("perk.attr.")
                    ? path.substring("perk.attr.".length()) : path.replace('/', '.');
        };
        return "perk.attribute." + key.getNamespace() + "." + suffix + ".name";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PerkAttributeType other)) return false;
        return key.equals(other.key);
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }

    @Override
    public String toString() {
        return "PerkAttrType[" + key + "]";
    }
}
