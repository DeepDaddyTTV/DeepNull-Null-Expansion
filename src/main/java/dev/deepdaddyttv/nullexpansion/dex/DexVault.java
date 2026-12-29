package dev.deepdaddyttv.nullexpansion.dex;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.shelf.LenientItems;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import dev.deepdaddyttv.nullexpansion.upgrade.Upgrades;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Everything one DexNull holds. It is saved with the world; the item only carries the ID. */
public final class DexVault {
    public static final Codec<DexVault> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(DexVault::id),
            StoredMob.CODEC.listOf().optionalFieldOf("mobs", List.of()).forGetter(vault -> vault.mobs),
            Codec.INT.optionalFieldOf("selected", -1).forGetter(vault -> vault.selected),
            Codec.INT.optionalFieldOf("next_entry", 0).forGetter(vault -> vault.nextEntry),
            Upgrades.CODEC.optionalFieldOf("cards").forGetter(vault -> Optional.of(vault.upgrades)),
            NetMode.CODEC.optionalFieldOf("net_mode", NetMode.STORED).forGetter(vault -> vault.netMode),
            LenientItems.CODEC.listOf().optionalFieldOf("waiting_drops", List.of()).forGetter(vault -> vault.waitingDrops)
    ).apply(instance, DexVault::new));

    private final UUID id;
    private final List<StoredMob> mobs;
    private int selected;
    private int nextEntry;
    private final Upgrades upgrades;
    private NetMode netMode;

    /** What farmed mobs dropped and no Null or container had room for yet. */
    private final List<ItemStack> waitingDrops;
    private final Map<NullUpgrade, Run> lastRun = new EnumMap<>(NullUpgrade.class);
    private int revision;

    public DexVault(UUID id) {
        this(id, List.of(), -1, 0, Optional.empty(), NetMode.STORED, List.of());
    }

    private DexVault(UUID id, List<StoredMob> mobs, int selected, int nextEntry, Optional<Upgrades> upgrades, NetMode netMode, List<ItemStack> waitingDrops) {
        this.id = id;
        this.mobs = new ArrayList<>(mobs);
        this.selected = selected;
        this.nextEntry = nextEntry;
        this.upgrades = upgrades.orElseGet(Upgrades::new);
        this.waitingDrops = new ArrayList<>(waitingDrops);
        this.netMode = netMode;
    }

    public UUID id() {
        return id;
    }

    /** Goes up with every change an open screen has to show. */
    int revision() {
        return revision;
    }

    // ---- mobs ----

    public List<StoredMob> mobs() {
        return Collections.unmodifiableList(mobs);
    }

    public @Nullable StoredMob mob(int entry) {
        for (StoredMob mob : mobs) {
            if (mob.id() == entry) {
                return mob;
            }
        }
        return null;
    }

    public @Nullable StoredMob selected() {
        StoredMob mob = mob(selected);
        return mob != null || mobs.isEmpty() ? mob : mobs.getFirst();
    }

    public void select(int entry) {
        if (selected != entry && mob(entry) != null) {
            selected = entry;
            revision++;
        }
    }

    /** Selects the next or previous kind. */
    void cycle(boolean forward) {
        StoredMob current = selected();
        if (current != null) {
            select(mobs.get(Math.floorMod(mobs.indexOf(current) + (forward ? 1 : -1), mobs.size())).id());
        }
    }

    public boolean holdsType(ResourceLocation type) {
        return mobs.stream().anyMatch(mob -> mob.typeId().equals(type));
    }

    /** How many more of this kind fit. */
    public int room(DeepNullTier tier, ResourceLocation type, CompoundTag data) {
        for (StoredMob mob : mobs) {
            if (mob.isKind(type, data)) {
                return Math.max(0, tier.perSlotCapacity() - mob.count());
            }
        }
        return mobs.size() < tier.slotCount() ? tier.perSlotCapacity() : 0;
    }

    int countOf(ResourceLocation type, CompoundTag data) {
        return mobs.stream().filter(mob -> mob.isKind(type, data)).mapToInt(StoredMob::count).sum();
    }

    /** Adds mobs of a kind that {@link #room} has room for. */
    public StoredMob add(ResourceLocation type, CompoundTag data, int count) {
        revision++;
        for (StoredMob mob : mobs) {
            if (mob.isKind(type, data)) {
                mob.add(count);
                return mob;
            }
        }
        StoredMob mob = new StoredMob(nextEntry++, type, data, count);
        mobs.add(mob);
        if (mobs.size() == 1) {
            selected = mob.id();
        }
        return mob;
    }

    /** Takes one out. When it was the last of its kind, the kind after it becomes the selected one. */
    void removeOne(StoredMob mob) {
        revision++;
        mob.add(-1);
        if (mob.count() <= 0) {
            int index = mobs.indexOf(mob);
            mobs.remove(mob);
            if (selected == mob.id() && !mobs.isEmpty()) {
                selected = mobs.get(Math.min(index, mobs.size() - 1)).id();
            }
        }
    }

    // ---- upgrades ----

    public Upgrades upgrades() {
        return upgrades;
    }

    public void setUpgrade(NullUpgrade upgrade, ItemStack stack) {
        upgrades.set(upgrade, stack);
        revision++;
    }

    public boolean has(NullUpgrade upgrade) {
        return upgrades.has(upgrade);
    }

    List<ItemStack> waitingDrops() {
        return waitingDrops;
    }

    /** For changes made to a mob's settings, which an open screen shows. */
    void changed() {
        revision++;
    }

    public NetMode netMode() {
        return netMode;
    }

    void setNetMode(NetMode mode) {
        netMode = mode;
        revision++;
    }

    /**
     * The last run of an upgrade.
     *
     * @param tried where it was tried since then, as long as none of them had anything to do
     */
    private record Run(long time, Set<Object> tried) {
    }

    /**
     * Whether an upgrade may run at a place: once per interval for all copies of the item that share this vault. When
     * one of them had nothing to do, because it has no Nulls or mobs near it, the others get their turn.
     *
     * @param place the dock or the player the copy is at
     */
    boolean isDue(NullUpgrade upgrade, long gameTime, Object place) {
        Run last = lastRun.get(upgrade);
        if (last == null || last.time > gameTime) {
            // Just loaded or just installed: wait a full interval first.
            lastRun.put(upgrade, new Run(gameTime, Set.of()));
            return false;
        }
        if (gameTime - last.time < DexWork.interval(upgrade)) {
            return !last.tried.isEmpty() && !last.tried.contains(place);
        }
        lastRun.put(upgrade, new Run(gameTime, Set.of()));
        return true;
    }

    /** Notes how a run went. */
    void ran(NullUpgrade upgrade, Object place, boolean worked) {
        Run last = lastRun.get(upgrade);
        Set<Object> tried = worked ? Set.of() : new HashSet<>(last.tried);
        if (!worked) {
            tried.add(place);
        }
        lastRun.put(upgrade, new Run(last.time, tried));
    }

    /** For tests: makes an upgrade due now instead of after its interval. */
    public void makeDue(NullUpgrade upgrade, long gameTime) {
        lastRun.put(upgrade, new Run(gameTime - DexWork.interval(upgrade), Set.of()));
    }
}
