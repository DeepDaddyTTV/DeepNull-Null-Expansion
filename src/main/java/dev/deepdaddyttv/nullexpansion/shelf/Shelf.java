package dev.deepdaddyttv.nullexpansion.shelf;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** A list of items, each kind once with a count that may be far above a stack. */
public final class Shelf {
    private record Saved(ItemStack item, int count) {
        private static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ItemStack.CODEC.fieldOf("item").forGetter(Saved::item),
                Codec.INT.fieldOf("count").forGetter(Saved::count)
        ).apply(instance, Saved::new));
    }

    // An item that can't be read (its mod was removed) is kept as raw data, so it returns with the mod.
    public static final Codec<Shelf> CODEC = Codec.either(Saved.CODEC, Codec.PASSTHROUGH).listOf().xmap(Shelf::new, Shelf::save);

    /** One kind of item. The ID stays the same while the world is loaded. */
    public static final class Entry {
        private final int id;
        private final ItemResource item;
        private int count;

        private Entry(int id, ItemResource item) {
            this.id = id;
            this.item = item;
        }

        public int id() {
            return id;
        }

        public ItemResource item() {
            return item;
        }

        public int count() {
            return count;
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private final Map<ItemResource, Entry> byItem = new HashMap<>();
    private final List<Dynamic<?>> unreadable = new ArrayList<>();
    private int nextId;
    private int total;
    private int revision;

    public Shelf() {
    }

    private Shelf(List<Either<Saved, Dynamic<?>>> saved) {
        saved.forEach(entry -> entry.ifLeft(read -> add(ItemResource.of(read.item), read.count)).ifRight(unreadable::add));
    }

    private List<Either<Saved, Dynamic<?>>> save() {
        List<Either<Saved, Dynamic<?>>> saved = new ArrayList<>();
        entries.forEach(entry -> {
            if (entry.count > 0) {
                saved.add(Either.left(new Saved(entry.item.toStack(1), entry.count)));
            }
        });
        unreadable.forEach(raw -> saved.add(Either.right(raw)));
        return saved;
    }

    /** Goes up with every change an open screen has to show. */
    public int revision() {
        return revision;
    }

    public void changed() {
        revision++;
    }

    public int total() {
        return total;
    }

    /** Every kind in the order it was first added. */
    public List<Entry> entries() {
        return entries.stream().filter(entry -> entry.count > 0).toList();
    }

    public int kinds() {
        return (int) entries.stream().filter(entry -> entry.count > 0).count();
    }

    public int count(ItemResource item) {
        Entry entry = byItem.get(item);
        return entry == null ? 0 : entry.count;
    }

    public @Nullable Entry entry(int id) {
        for (Entry entry : entries) {
            if (entry.id == id && entry.count > 0) {
                return entry;
            }
        }
        return null;
    }

    public @Nullable Entry entry(ItemResource item) {
        Entry entry = byItem.get(item);
        return entry == null || entry.count <= 0 ? null : entry;
    }

    public @Nullable Entry first(Predicate<ItemResource> wanted) {
        for (Entry entry : entries) {
            if (entry.count > 0 && wanted.test(entry.item)) {
                return entry;
            }
        }
        return null;
    }

    /** Changes a count without asking about room. Kinds that reach zero stay in place until {@link #tidy()}. */
    void change(ItemResource item, int amount) {
        if (item.isEmpty() || amount == 0) {
            return;
        }
        Entry entry = byItem.computeIfAbsent(item, added -> {
            Entry made = new Entry(nextId++, added);
            entries.add(made);
            return made;
        });
        entry.count += amount;
        total += amount;
        revision++;
    }

    public void add(ItemResource item, int amount) {
        if (amount > 0) {
            change(item, amount);
        }
    }

    /** Takes up to this many out and returns how many there were. */
    public int remove(ItemResource item, int amount) {
        int taken = Math.min(count(item), amount);
        if (taken > 0) {
            change(item, -taken);
            tidy();
        }
        return Math.max(0, taken);
    }

    /** Drops the kinds that ran out. Pipes wait with this until they are done, so their slot numbers don't move. */
    void tidy() {
        entries.removeIf(entry -> {
            if (entry.count > 0) {
                return false;
            }
            byItem.remove(entry.item);
            return true;
        });
    }

    /** Including kinds a pipe has just emptied, so that slot numbers hold while it works. */
    int slots() {
        return entries.size();
    }

    @Nullable Entry slot(int index) {
        return index >= 0 && index < entries.size() ? entries.get(index) : null;
    }
}
