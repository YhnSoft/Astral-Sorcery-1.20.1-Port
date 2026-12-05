package hellfirepvp.astralsorcery.common.data.research;

import hellfirepvp.astralsorcery.common.perk.AbstractPerk;
import hellfirepvp.astralsorcery.common.perk.PerkTree;
import hellfirepvp.astralsorcery.common.perk.ReferencePerkTreeData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Player research and progression data. Stored as a Forge capability
 * on each Player entity via {@code PlayerCapabilityProvider}.
 *
 * <p>Tracks:
 * <ul>
 *   <li>Progression tier (discovery, attunement, constellation, etc.)</li>
 *   <li>Discovered constellations</li>
 *   <li>Attuned constellation (if player is attuned)</li>
 *   <li>Perk point allocation and configuration slots</li>
 * </ul>
 *
 * <p>1.16 -> 1.20 changes:
 * CompoundNBT -> CompoundTag, ListNBT -> ListTag,
 * StringNBT -> StringTag, INBT -> Tag</p>
 */
public class PlayerProgress {

    private static final String TAG_TIER = "tierReached";
    private static final String TAG_ATTUNED = "onceAttuned";
    private static final String TAG_CONSTELLATION = "attunedConstellation";
    private static final String TAG_DISCOVERED = "discoveredConstellations";
    private static final String TAG_PERK_POINTS = "perkPoints";
    private static final String TAG_PERK_EXP = "perkExp";
    private static final String TAG_ALLOCATED_PERKS = "allocatedPerks";
    private static final String TAG_SEALED_PERKS = "sealedPerks";
    private static final String TAG_UNLOCKED_RESEARCH = "unlockedResearch";
    private static final String TAG_PERK_CONFIGS = "perkConfigs";
    private static final String TAG_ACTIVE_PERK_CONFIG = "activePerkConfig";
    private static final String TAG_PERK_TREE_VERSION = "perkTreeVersion";

    public static final int MAX_PERK_CONFIGS = 3;

    @Nonnull
    private ProgressionTier tierReached = ProgressionTier.DISCOVERY;
    private boolean onceAttuned = false;
    @Nullable
    private ResourceLocation attunedConstellation = null;
    @Nonnull
    private final Set<ResourceLocation> discoveredConstellations = new HashSet<>();

    // Perk system fields
    private int perkPoints = 0;
    private long perkExp = 0;
    @Nonnull
    private final Set<ResourceLocation> allocatedPerks = new HashSet<>();
    @Nonnull
    private final Set<ResourceLocation> sealedPerks = new HashSet<>();
    @Nonnull
    private final Set<ResourceLocation> unlockedResearch = new HashSet<>();

    // Shifting Stone configuration slots
    private int activePerkConfig = 0;
    @Nonnull
    private final List<Set<ResourceLocation>> perkConfigs = new ArrayList<>();

    // ---- Progression tier ----

    @Nonnull
    public ProgressionTier getTierReached() {
        return tierReached;
    }

    public void setTierReached(@Nonnull ProgressionTier tier) {
        this.tierReached = tier;
    }

    public boolean isAtLeast(@Nonnull ProgressionTier tier) {
        return tierReached.isThisLaterOrEqual(tier);
    }

    // ---- Attunement ----

    public boolean wasOnceAttuned() {
        return onceAttuned;
    }

    public void setOnceAttuned(boolean attuned) {
        this.onceAttuned = attuned;
    }

    @Nullable
    public ResourceLocation getAttunedConstellation() {
        return attunedConstellation;
    }

    public void setAttunedConstellation(@Nullable ResourceLocation constellation) {
        this.attunedConstellation = constellation;
        if (constellation != null) {
            this.onceAttuned = true;
        }
    }

    // ---- Constellation discovery ----

    @Nonnull
    public Set<ResourceLocation> getDiscoveredConstellations() {
        return Collections.unmodifiableSet(discoveredConstellations);
    }

    public boolean hasDiscovered(@Nonnull ResourceLocation constellation) {
        return discoveredConstellations.contains(constellation);
    }

    public boolean discoverConstellation(@Nonnull ResourceLocation constellation) {
        return discoveredConstellations.add(constellation);
    }

    public boolean undiscoverConstellation(@Nonnull ResourceLocation constellation) {
        return discoveredConstellations.remove(constellation);
    }

    public void clearDiscoveredConstellations() {
        discoveredConstellations.clear();
    }

    // ---- Perk system ----

    public int getPerkPoints() {
        return perkPoints;
    }

    public void setPerkPoints(int points) {
        this.perkPoints = Math.max(0, points);
    }

    public long getPerkExp() {
        return perkExp;
    }

    public void setPerkExp(long exp) {
        this.perkExp = Math.max(0, exp);
    }

    /**
     * Returns the set of allocated perk keys (unmodifiable view).
     */
    @Nonnull
    public Set<ResourceLocation> getAllocatedPerks() {
        return Collections.unmodifiableSet(allocatedPerks);
    }

    /**
     * Checks whether a specific perk is allocated.
     */
    public boolean hasPerkAllocated(@Nonnull ResourceLocation perkKey) {
        return allocatedPerks.contains(ReferencePerkTreeData.canonicalize(perkKey));
    }

    /**
     * Allocates a perk. Does not perform validation — use PerkTree.allocate() for validated allocation.
     */
    public void allocatePerk(@Nonnull ResourceLocation perkKey) {
        allocatedPerks.add(ReferencePerkTreeData.canonicalize(perkKey));
    }

    /**
     * Deallocates a perk. Does not perform validation — use PerkTree.deallocate() for validated deallocation.
     */
    public void deallocatePerk(@Nonnull ResourceLocation perkKey) {
        allocatedPerks.remove(ReferencePerkTreeData.canonicalize(perkKey));
    }

    /**
     * Clears all allocated perks (for full respec).
     */
    public void clearAllocatedPerks() {
        allocatedPerks.clear();
        sealedPerks.clear();
    }

    // ---- Shifting Stone configuration slots ----

    public int getActivePerkConfig() {
        return activePerkConfig;
    }

    public void setActivePerkConfig(int slot) {
        this.activePerkConfig = Math.floorMod(slot, MAX_PERK_CONFIGS);
    }

    @Nonnull
    public List<Set<ResourceLocation>> getPerkConfigs() {
        return perkConfigs;
    }

    public void savePerkConfig(int slot, @Nonnull Set<ResourceLocation> perks) {
        while (perkConfigs.size() <= slot) perkConfigs.add(new HashSet<>());
        perkConfigs.set(slot, new HashSet<>(perks));
    }

    @Nonnull
    public Set<ResourceLocation> getPerkConfig(int slot) {
        if (slot < 0 || slot >= perkConfigs.size()) return new HashSet<>();
        return perkConfigs.get(slot);
    }

    /**
     * Checks whether a specific perk is allocated by AbstractPerk reference.
     */
    public boolean hasPerkAllocated(@Nonnull AbstractPerk perk) {
        return allocatedPerks.contains(perk.getKey());
    }

    // ---- Perk sealing ----

    public void sealPerk(@Nonnull AbstractPerk perk) {
        sealedPerks.add(perk.getKey());
    }

    public void sealPerk(@Nonnull ResourceLocation perkKey) {
        sealedPerks.add(perkKey);
    }

    public void unsealPerk(@Nonnull AbstractPerk perk) {
        sealedPerks.remove(perk.getKey());
    }

    public void unsealPerk(@Nonnull ResourceLocation perkKey) {
        sealedPerks.remove(perkKey);
    }

    public boolean isPerkSealed(@Nonnull AbstractPerk perk) {
        return sealedPerks.contains(perk.getKey());
    }

    public boolean isPerkSealed(@Nonnull ResourceLocation perkKey) {
        return sealedPerks.contains(perkKey);
    }

    @Nonnull
    public Set<ResourceLocation> getSealedPerks() {
        return Collections.unmodifiableSet(sealedPerks);
    }

    // ---- Research / Knowledge ----

    @Nonnull
    public Set<ResourceLocation> getUnlockedResearch() {
        return Collections.unmodifiableSet(unlockedResearch);
    }

    public boolean hasResearch(@Nonnull ResourceLocation key) {
        return unlockedResearch.contains(key);
    }

    public boolean hasResearch(@Nonnull ResearchProgression progression) {
        return unlockedResearch.contains(progression.getRegistryKey());
    }

    @Nonnull
    public Set<ResearchProgression> getResearchProgression() {
        Set<ResearchProgression> result = new HashSet<>();
        for (ResearchProgression prog : ResearchProgression.values()) {
            if (prog != null && hasResearch(prog)) {
                result.add(prog);
            }
        }
        return result;
    }

    public void unlockResearch(@Nonnull ResourceLocation key) {
        unlockedResearch.add(key);
    }

    public void forceGainResearch(@Nonnull ResearchProgression progression) {
        unlockedResearch.add(progression.getRegistryKey());
    }

    public void setUnlockedResearch(@Nonnull Collection<ResourceLocation> keys) {
        unlockedResearch.clear();
        unlockedResearch.addAll(keys);
    }

    // ---- NBT serialization ----

    @Nonnull
    public CompoundTag writeToNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_TIER, tierReached.ordinal());
        tag.putBoolean(TAG_ATTUNED, onceAttuned);
        if (attunedConstellation != null) {
            tag.putString(TAG_CONSTELLATION, attunedConstellation.toString());
        }
        ListTag discovered = new ListTag();
        for (ResourceLocation rl : discoveredConstellations) {
            discovered.add(StringTag.valueOf(rl.toString()));
        }
        tag.put(TAG_DISCOVERED, discovered);
        tag.putInt(TAG_PERK_POINTS, perkPoints);
        tag.putLong(TAG_PERK_EXP, perkExp);
        tag.putInt(TAG_PERK_TREE_VERSION, 2);
        ListTag perkList = new ListTag();
        for (ResourceLocation rl : allocatedPerks) {
            perkList.add(StringTag.valueOf(rl.toString()));
        }
        tag.put(TAG_ALLOCATED_PERKS, perkList);
        ListTag sealedList = new ListTag();
        for (ResourceLocation rl : sealedPerks) {
            sealedList.add(StringTag.valueOf(rl.toString()));
        }
        tag.put(TAG_SEALED_PERKS, sealedList);
        ListTag researchList = new ListTag();
        for (ResourceLocation rl : unlockedResearch) {
            researchList.add(StringTag.valueOf(rl.toString()));
        }
        tag.put(TAG_UNLOCKED_RESEARCH, researchList);
        tag.putInt(TAG_ACTIVE_PERK_CONFIG, activePerkConfig);
        ListTag configsTag = new ListTag();
        for (Set<ResourceLocation> config : perkConfigs) {
            ListTag slotTag = new ListTag();
            for (ResourceLocation rl : config) {
                slotTag.add(StringTag.valueOf(rl.toString()));
            }
            configsTag.add(slotTag);
        }
        tag.put(TAG_PERK_CONFIGS, configsTag);
        return tag;
    }

    public void readFromNBT(@Nonnull CompoundTag tag) {
        int tierOrd = tag.getInt(TAG_TIER);
        ProgressionTier[] tiers = ProgressionTier.values();
        this.tierReached = (tierOrd >= 0 && tierOrd < tiers.length)
                ? tiers[tierOrd] : ProgressionTier.DISCOVERY;
        this.onceAttuned = tag.getBoolean(TAG_ATTUNED);
        this.attunedConstellation = tag.contains(TAG_CONSTELLATION)
                ? ResourceLocation.tryParse(tag.getString(TAG_CONSTELLATION))
                : null;
        this.discoveredConstellations.clear();
        if (tag.contains(TAG_DISCOVERED)) {
            ListTag list = tag.getList(TAG_DISCOVERED, Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                ResourceLocation rl = ResourceLocation.tryParse(list.getString(i));
                if (rl != null) discoveredConstellations.add(rl);
            }
        }
        this.perkPoints = tag.getInt(TAG_PERK_POINTS);
        this.perkExp = tag.getLong(TAG_PERK_EXP);
        this.allocatedPerks.clear();
        if (tag.contains(TAG_ALLOCATED_PERKS)) {
            ListTag perkList = tag.getList(TAG_ALLOCATED_PERKS, Tag.TAG_STRING);
            for (int i = 0; i < perkList.size(); i++) {
                ResourceLocation rl = ResourceLocation.tryParse(perkList.getString(i));
                if (rl != null) allocatedPerks.add(rl);
            }
        }
        this.sealedPerks.clear();
        if (tag.contains(TAG_SEALED_PERKS)) {
            ListTag sealedList = tag.getList(TAG_SEALED_PERKS, Tag.TAG_STRING);
            for (int i = 0; i < sealedList.size(); i++) {
                ResourceLocation rl = ResourceLocation.tryParse(sealedList.getString(i));
                if (rl != null) sealedPerks.add(rl);
            }
        }
        this.unlockedResearch.clear();
        if (tag.contains(TAG_UNLOCKED_RESEARCH)) {
            ListTag researchList = tag.getList(TAG_UNLOCKED_RESEARCH, Tag.TAG_STRING);
            for (int i = 0; i < researchList.size(); i++) {
                ResourceLocation rl = ResourceLocation.tryParse(researchList.getString(i));
                if (rl != null) unlockedResearch.add(rl);
            }
        }
        this.activePerkConfig = tag.getInt(TAG_ACTIVE_PERK_CONFIG);
        this.perkConfigs.clear();
        if (tag.contains(TAG_PERK_CONFIGS)) {
            ListTag configsTag = tag.getList(TAG_PERK_CONFIGS, Tag.TAG_LIST);
            for (int i = 0; i < configsTag.size(); i++) {
                ListTag slotTag = (ListTag) configsTag.get(i);
                Set<ResourceLocation> slot = new HashSet<>();
                for (int j = 0; j < slotTag.size(); j++) {
                    ResourceLocation rl = ResourceLocation.tryParse(slotTag.getString(j));
                    if (rl != null) slot.add(rl);
                }
                perkConfigs.add(slot);
            }
        }
        // The former 157-node tree used different keys and paths. Keep an
        // already selected root; refund every other point by clearing the old
        // allocations and configurations. Experience and research remain intact.
        if (tag.getInt(TAG_PERK_TREE_VERSION) < 2 && PerkTree.size() == 417
                && allocatedPerks.stream().anyMatch(key ->
                        !key.equals(ReferencePerkTreeData.canonicalize(key))
                                || (key.getNamespace().equals("astralsorcery")
                                && !PerkTree.isRegistered(key)))) {
            Set<ResourceLocation> roots = new HashSet<>();
            for (ResourceLocation key : allocatedPerks) {
                ResourceLocation canonical = ReferencePerkTreeData.canonicalize(key);
                if (PerkTree.getRootPerkKeys().contains(canonical)
                        && canonical.equals(attunedConstellation)) {
                    roots.add(canonical);
                }
            }
            allocatedPerks.clear();
            allocatedPerks.addAll(roots);
            sealedPerks.clear();
            perkConfigs.clear();
        }
    }

    /**
     * Copy all data from another PlayerProgress instance.
     * Used for syncing or cloning on death/respawn.
     */
    public void copyFrom(@Nonnull PlayerProgress other) {
        this.tierReached = other.tierReached;
        this.onceAttuned = other.onceAttuned;
        this.attunedConstellation = other.attunedConstellation;
        this.discoveredConstellations.clear();
        this.discoveredConstellations.addAll(other.discoveredConstellations);
        this.perkPoints = other.perkPoints;
        this.perkExp = other.perkExp;
        this.allocatedPerks.clear();
        this.allocatedPerks.addAll(other.allocatedPerks);
        this.activePerkConfig = other.activePerkConfig;
        this.perkConfigs.clear();
        for (Set<ResourceLocation> slot : other.perkConfigs) {
            this.perkConfigs.add(new HashSet<>(slot));
        }
    }
}
