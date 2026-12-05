package hellfirepvp.astralsorcery.common.perk;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.lib.PerkAttributeTypesAS;
import hellfirepvp.astralsorcery.common.lib.PerkCustomModifiersAS;
import hellfirepvp.astralsorcery.common.perk.modifier.ModifierType;
import hellfirepvp.astralsorcery.common.perk.modifier.PerkAttributeModifier;
import hellfirepvp.astralsorcery.common.perk.node.FocusPerk;
import hellfirepvp.astralsorcery.common.perk.node.GemSocketPerk;
import hellfirepvp.astralsorcery.common.perk.node.KeyPerk;
import hellfirepvp.astralsorcery.common.perk.node.MajorPerk;
import hellfirepvp.astralsorcery.common.perk.node.RootPerk;
import hellfirepvp.astralsorcery.common.perk.node.SmallPerk;
import hellfirepvp.astralsorcery.common.perk.node.key.KeyAddEnchantment;
import hellfirepvp.astralsorcery.common.perk.node.key.KeyGrowables;
import hellfirepvp.astralsorcery.common.perk.node.key.KeyMending;
import hellfirepvp.astralsorcery.common.perk.node.key.KeyReducedFood;
import hellfirepvp.astralsorcery.common.perk.node.key.KeySpawnLights;
import hellfirepvp.astralsorcery.common.perk.node.key.KeyStepAssist;
import hellfirepvp.astralsorcery.common.perk.type.AttributeTypeRegistry;
import hellfirepvp.astralsorcery.common.perk.type.PerkAttributeType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nonnull;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/** Loads the 417-node graph shipped by Astral Sorcery 1.14.1 for Minecraft 1.16.5. */
public final class ReferencePerkTreeData {

    private static final String DATA_PATH = "/data/astralsorcery/perks/_full_tree.json";

    private static final Map<ResourceLocation, ResourceLocation> LEGACY_KEYS = Map.ofEntries(
            alias("root_aevitas", "aevitas"), alias("root_armara", "armara"),
            alias("root_discidia", "discidia"), alias("root_evorsio", "evorsio"),
            alias("root_vicio", "vicio"),
            alias("key_area_of_effect", "core_aoe_reach_3"),
            alias("key_bleed", "discidia_outer_bleed_1"),
            alias("key_charge_balancing", "core_charge_cave_3"),
            alias("key_cheat_death", "armara_outer_revive_4"),
            alias("key_cleanse_bad_potions", "aevitas_cleanse_3"),
            alias("key_culling_attack", "discidia_outer_cull_4"),
            alias("key_damage_armor", "armara_dmgarmor_3"),
            alias("key_damage_effects", "discidia_outer_potionhit_4"),
            alias("key_dig_types", "evorsio_digtypes_3"),
            alias("key_disarm", "evorsio_inner_crit3"),
            alias("key_entity_reach", "evorsio_outer_entity_reach_3"),
            alias("key_growables", "aevitas_plant_growth_3"),
            alias("key_last_breath", "evorsio_outer_lowlife_3"),
            alias("key_lightning_arc", "discidia_outer_arc_1"),
            alias("key_magnet_drops", "vicio_outer_magnet_4"),
            alias("key_mantle_flight", "vicio_outer_flight_4"),
            alias("key_mending", "aevitas_outer_mending_4"),
            alias("key_no_armor", "armara_outer_worn_4"),
            alias("key_no_knockback", "armara_noknockback_3"),
            alias("key_projectile_distance", "discidia_distance_3"),
            alias("key_projectile_proximity", "discidia_close_range_3"),
            alias("key_rampage", "discidia_rampage_3"),
            alias("key_reduced_food", "vicio_food_reduction_3"),
            alias("key_spawn_lights", "vicio_place_lights_3"),
            alias("key_step_assist", "vicio_outer_step_4"),
            alias("key_stone_enrichment", "aevitas_outer_enrich_4"),
            alias("key_void_trash", "aevitas_outer_ttt_4"));

    private ReferencePerkTreeData() {}

    private static Map.Entry<ResourceLocation, ResourceLocation> alias(String oldKey, String newKey) {
        return Map.entry(AstralSorcery.key(oldKey), AstralSorcery.key(newKey));
    }

    @Nonnull
    public static ResourceLocation canonicalize(@Nonnull ResourceLocation key) {
        return LEGACY_KEYS.getOrDefault(key, key);
    }

    public static void buildTree() {
        PerkCustomModifiersAS.init();
        InputStream stream = ReferencePerkTreeData.class.getResourceAsStream(DATA_PATH);
        if (stream == null) {
            throw new IllegalStateException("Missing original perk tree resource: " + DATA_PATH);
        }
        JsonObject graph;
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            graph = JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("Cannot read original perk tree", ex);
        }
        if (graph.size() != 417) {
            throw new IllegalStateException("Expected 417 original perks, found " + graph.size());
        }
        PerkTree.clearForTesting();
        for (Map.Entry<String, JsonElement> entry : graph.entrySet()) {
            JsonObject node = entry.getValue().getAsJsonObject();
            ResourceLocation key = new ResourceLocation(node.get("registry_name").getAsString());
            if (!key.toString().equals(entry.getKey())) {
                throw new IllegalStateException("Perk key mismatch: " + entry.getKey());
            }
            String type = new ResourceLocation(node.get("perk_class").getAsString()).getPath();
            int x = Math.round(node.get("x").getAsFloat());
            int y = Math.round(node.get("y").getAsFloat());
            JsonObject data = node.getAsJsonObject("data");
            AbstractPerk perk = createPerk(key, type, x, y, data);
            // The bundled 1.16 language files store perk titles under the .name suffix.
            perk.setTranslationKey(node.get("name").getAsString() + ".name");
            if (data.has("neededConstellations")) {
                JsonArray needed = data.getAsJsonArray("neededConstellations");
                if (!needed.isEmpty()) {
                    perk.setRequiredConstellation(new ResourceLocation(needed.get(0).getAsString()));
                }
            }
            addModifiers(perk, data);
            PerkTree.register(perk);
        }
        for (Map.Entry<String, JsonElement> entry : graph.entrySet()) {
            ResourceLocation key = new ResourceLocation(entry.getKey());
            for (JsonElement target : entry.getValue().getAsJsonObject().getAsJsonArray("connection")) {
                ResourceLocation other = new ResourceLocation(target.getAsString());
                if (!PerkTree.isRegistered(other)) {
                    throw new IllegalStateException("Unknown adjacent perk: " + other);
                }
                PerkTree.connect(key, other);
            }
        }
        AstralSorcery.log.info("Loaded {} original Astral Sorcery perk nodes", PerkTree.size());
    }

    private static AbstractPerk createPerk(ResourceLocation key, String type, int x, int y,
                                           JsonObject data) {
        if (type.startsWith("root_")) {
            return new RootPerk(key, x, y, AstralSorcery.key(type.substring("root_".length())));
        }
        if (type.startsWith("focus_")) {
            return new FocusPerk(key, x, y, new ResourceLocation(data.get("constellation").getAsString()));
        }
        if (type.equals("gem_slot_perk")) return new GemSocketPerk(key, x, y);
        if (type.equals("modifier_perk")) return new SmallPerk(key, x, y);
        if (type.equals("major_perk") || type.equals("epiphany_perk")) return new MajorPerk(key, x, y);
        if (!type.startsWith("key_")) throw new IllegalStateException("Unknown perk class: " + type);
        if (data.has("enchantments")) {
            KeyAddEnchantment perk = new KeyAddEnchantment(key, x, y);
            for (JsonElement element : data.getAsJsonArray("enchantments")) {
                JsonObject enchantment = element.getAsJsonObject();
                if (enchantment.get("type").getAsString().equals("ADD_TO_SPECIFIC")) {
                    perk.addEnchantment(new ResourceLocation(enchantment.get("enchantment").getAsString()),
                            enchantment.get("level").getAsInt());
                }
            }
            return perk;
        }
        AbstractPerk tickDelegate = switch (type) {
            case "key_armor_mending" -> new KeyMending(x, y);
            case "key_growables" -> new KeyGrowables(x, y);
            case "key_reduced_food_need" -> new KeyReducedFood(x, y);
            case "key_spawn_lights" -> new KeySpawnLights(x, y);
            case "key_step_assist" -> new KeyStepAssist(x, y);
            default -> null;
        };
        return tickDelegate == null ? new KeyPerk(key, x, y)
                : new DelegatingKeyPerk(key, x, y, tickDelegate);
    }

    private static void addModifiers(AbstractPerk perk, JsonObject data) {
        if (!data.has("modifiers")) return;
        int index = 0;
        for (JsonElement element : data.getAsJsonArray("modifiers")) {
            JsonObject modifier = element.getAsJsonObject();
            if (modifier.has("custom")) {
                switch (new ResourceLocation(modifier.get("custom").getAsString()).getPath()) {
                    case "focus_gelu" -> perk.addModifier(PerkCustomModifiersAS.FOCUS_GELU);
                    case "focus_ulteria" -> perk.addModifier(PerkCustomModifiersAS.FOCUS_ULTERIA);
                    case "focus_vorux" -> perk.addModifier(PerkCustomModifiersAS.FOCUS_VORUX);
                    default -> throw new IllegalStateException("Unknown custom perk modifier: " + modifier);
                }
                continue;
            }
            ResourceLocation type = resolveAttribute(new ResourceLocation(modifier.get("type").getAsString()));
            ModifierType mode = ModifierType.valueOf(modifier.get("mode").getAsString());
            UUID id = UUID.nameUUIDFromBytes((perk.getKey() + "/" + index++).getBytes(StandardCharsets.UTF_8));
            perk.addModifier(new PerkAttributeModifier(id, type, mode, modifier.get("value").getAsDouble()));
        }
    }

    private static ResourceLocation resolveAttribute(ResourceLocation reference) {
        PerkAttributeType type = switch (reference.getPath()) {
            case "perkeffect" -> PerkAttributeTypesAS.ATTR_TYPE_PERK_EFFECT;
            case "expgain" -> PerkAttributeTypesAS.ATTR_TYPE_PERK_EXPERIENCE;
            case "maxhealth" -> PerkAttributeTypesAS.ATTR_TYPE_MAX_HEALTH;
            case "armor" -> PerkAttributeTypesAS.ATTR_TYPE_ARMOR;
            case "armortoughness" -> PerkAttributeTypesAS.ATTR_TYPE_ARMOR_TOUGHNESS;
            case "movespeed" -> PerkAttributeTypesAS.ATTR_TYPE_MOVEMENT_SPEED;
            case "harvestspeed" -> PerkAttributeTypesAS.ATTR_TYPE_MINING_SPEED;
            case "reach" -> PerkAttributeTypesAS.ATTR_TYPE_REACH;
            case "attackspeed" -> PerkAttributeTypesAS.ATTR_TYPE_ATTACK_SPEED;
            case "critchance" -> PerkAttributeTypesAS.ATTR_TYPE_CRIT_CHANCE;
            case "critmulti" -> PerkAttributeTypesAS.ATTR_TYPE_CRIT_MULTIPLIER;
            case "meleeattackdamage" -> PerkAttributeTypesAS.ATTR_TYPE_ATTACK_DAMAGE;
            case "allres" -> PerkAttributeTypesAS.ATTR_TYPE_ALL_ELEMENTAL_RESIST;
            case "chargecap" -> PerkAttributeTypesAS.ATTR_TYPE_ALIGNMENT_CHARGE_MAX;
            case "chargeregeneration" -> PerkAttributeTypesAS.ATTR_TYPE_ALIGNMENT_CHARGE_REGEN;
            case "lifeleech" -> PerkAttributeTypesAS.ATTR_TYPE_LIFE_STEAL;
            case "projectileattackdamage" -> PerkAttributeTypesAS.ATTR_TYPE_PROJECTILE_DAMAGE;
            case "dodge" -> PerkAttributeTypesAS.ATTR_TYPE_DODGE;
            case "liferecovery" -> PerkAttributeTypesAS.ATTR_TYPE_LIFE_RECOVERY;
            case "luck" -> PerkAttributeTypesAS.ATTR_TYPE_LUCK;
            case "projectilespeed" -> PerkAttributeTypesAS.ATTR_TYPE_PROJECTILE_SPEED;
            case "thorns" -> PerkAttributeTypesAS.ATTR_TYPE_THORNS;
            case "rangedthorns" -> PerkAttributeTypesAS.ATTR_TYPE_RANGED_THORNS;
            case "cooldown_reduction" -> PerkAttributeTypesAS.ATTR_TYPE_COOLDOWN_REDUCTION;
            case "dynenchantmenteffect" -> PerkAttributeTypesAS.ATTR_TYPE_ENCHANTMENT_EFFECT;
            case "rampageduration" -> PerkAttributeTypesAS.ATTR_TYPE_RAMPAGE_DURATION;
            case "bleedchance" -> PerkAttributeTypesAS.ATTR_TYPE_BLEED_CHANCE;
            case "bleedduration" -> PerkAttributeTypesAS.ATTR_TYPE_BLEED_DURATION;
            case "bleedamount" -> PerkAttributeTypesAS.ATTR_TYPE_BLEED_STACKS;
            case "archops" -> PerkAttributeTypesAS.ATTR_TYPE_ARC_CHAINS;
            default -> null;
        };
        if (type != null) return type.getKey();
        ResourceLocation key = AstralSorcery.key("perk.attr." + reference.getPath());
        if (!AttributeTypeRegistry.isRegistered(key)) {
            AttributeTypeRegistry.register(new PerkAttributeType(key));
        }
        return key;
    }

    private static final class DelegatingKeyPerk extends KeyPerk {
        private final AbstractPerk delegate;

        private DelegatingKeyPerk(ResourceLocation key, int x, int y, AbstractPerk delegate) {
            super(key, x, y);
            this.delegate = delegate;
        }

        @Override
        public boolean hasTickEffect() {
            return delegate.hasTickEffect();
        }

        @Override
        public void onPlayerTick(@Nonnull Player player) {
            delegate.onPlayerTick(player);
        }

        @Override
        public void onDeallocate(@Nonnull Player player) {
            delegate.onDeallocate(player);
        }
    }
}
