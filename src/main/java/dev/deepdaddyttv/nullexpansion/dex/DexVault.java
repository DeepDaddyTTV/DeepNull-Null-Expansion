package dev.deepdaddyttv.nullexpansion.dex;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Everything one DexNull holds. It is saved with the world; the item only carries the ID. */
public final class DexVault {
    public static final Codec<DexVault> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(DexVault::id),
            StoredMob.CODEC.listOf().optionalFieldOf("mobs", List.of()).forGetter(vault -> vault.mobs),
            Codec.INT.optionalFieldOf("selected", -1).forGetter(vault -> vault.selected),
            Codec.INT.optionalFieldOf("next_entry", 0).forGetter(vault -> vault.nextEntry),
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("upgrades", List.of()).forGetter(vault -> vault.upgrades),
            NetMode.CODEC.optionalFieldOf("net_mode", NetMode.STORED).forGetter(vault -> vault.netMode)
    ).apply(instance, DexVault::new));

    private final UUID id;
    private final List<StoredMob> mobs;
    private int selected;
    private int nextEntry;
    private final List<ItemStack> upgrades;
    private NetMode netMode;

    private final long[] lastRun = new long[DexUpgrade.values().length];
    private int revision;

    public DexVault(UUID id) {
        this(id, List.of(), -1, 0, List.of(), NetMode.STORED);
    }

    private DexVault(UUID id, List<StoredMob> mobs, int selected, int nextEntry, List<ItemStack> upgrades, NetMode netMode) {
        this.id = id;
        this.mobs = new ArrayList<>(mobs);
        this.selected = selected;
        this.nextEntry = nextEntry;
        this.upgrades = new ArrayList<>(upgrades);
        while (this.upgrades.size() < DexUpgrade.values().length) {
            this.upgrades.add(ItemStack.EMPTY);
        }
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

    public boolean holdsType(Identifier type) {
        return mobs.stream().anyMatch(mob -> mob.typeId().equals(type));
    }

    /** How many more of this kind fit. */
    public int room(DeepNullTier tier, Identifier type, CompoundTag data) {
        for (StoredMob mob : mobs) {
            if (mob.isKind(type, data)) {
                return Math.max(0, tier.perSlotCapacity() - mob.count());
            }
        }
        return mobs.size() < tier.slotCount() ? tier.perSlotCapacity() : 0;
    }

    /** Adds mobs of a kind that {@link #room} has room for. */
    public StoredMob add(Identifier type, CompoundTag data, int count) {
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

    public ItemStack upgrade(DexUpgrade upgrade) {
        return upgrades.get(upgrade.ordinal());
    }

    public void setUpgrade(DexUpgrade upgrade, ItemStack stack) {
        upgrades.set(upgrade.ordinal(), stack);
        revision++;
    }

    public boolean has(DexUpgrade upgrade) {
        return upgrade.matches(upgrade(upgrade));
    }

    public NetMode netMode() {
        return netMode;
    }

    void setNetMode(NetMode mode) {
        netMode = mode;
        revision++;
    }

    /** True once per interval, also when copies of the item share this vault. */
    boolean isDue(DexUpgrade upgrade, long gameTime) {
        long last = lastRun[upgrade.ordinal()];
        if (last == 0L || last > gameTime) {
            // Just loaded or just installed: wait a full interval first.
            lastRun[upgrade.ordinal()] = Math.max(1L, gameTime);
            return false;
        }
        if (gameTime - last < upgrade.interval()) {
            return false;
        }
        lastRun[upgrade.ordinal()] = gameTime;
        return true;
    }

    /** For tests: makes an upgrade due now instead of after its interval. */
    public void makeDue(DexUpgrade upgrade, long gameTime) {
        lastRun[upgrade.ordinal()] = Math.min(-1L, gameTime - upgrade.interval());
    }
}
