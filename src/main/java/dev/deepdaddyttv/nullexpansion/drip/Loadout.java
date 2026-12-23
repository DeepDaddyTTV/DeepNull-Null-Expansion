package dev.deepdaddyttv.nullexpansion.drip;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * One set of gear. Slots use the player inventory's own numbers: 0-8 hotbar, 9-35 inventory, 36-39 armor from feet to
 * head, 40 offhand. While a loadout is worn its items are on the player, so its own slots are empty.
 */
public final class Loadout {
    public static final int SIZE = 41;
    public static final int MAX_NAME = 24;

    /** The parts of the player a loadout can cover. The order is saved as bits, so only add to the end. */
    public enum Part {
        ARMOR, OFFHAND, HOTBAR, INVENTORY;

        public int bit() {
            return 1 << ordinal();
        }

        public static Part of(int slot) {
            if (Inventory.isHotbarSlot(slot)) {
                return HOTBAR;
            }
            return slot < Inventory.INVENTORY_SIZE ? INVENTORY : slot == Inventory.SLOT_OFFHAND ? OFFHAND : ARMOR;
        }
    }

    public static final int DEFAULT_PARTS = Part.ARMOR.bit() | Part.OFFHAND.bit() | Part.HOTBAR.bit();

    private record SlotStack(int slot, ItemStack stack) {
        private static final Codec<SlotStack> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, SIZE - 1).fieldOf("slot").forGetter(SlotStack::slot),
                ItemStack.CODEC.fieldOf("item").forGetter(SlotStack::stack)
        ).apply(instance, SlotStack::new));
    }

    public static final Codec<Loadout> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("name", "").forGetter(loadout -> loadout.name),
            Codec.INT.optionalFieldOf("parts", DEFAULT_PARTS).forGetter(loadout -> loadout.parts),
            // An item that can't be read (its mod was removed) is kept as raw data, so it returns with the mod.
            Codec.either(SlotStack.CODEC, Codec.PASSTHROUGH).listOf().optionalFieldOf("items", List.of()).forGetter(Loadout::saveItems)
    ).apply(instance, Loadout::new));

    private String name;
    private int parts;
    private final NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private final List<Dynamic<?>> unreadable = new ArrayList<>();

    public Loadout() {
        this("", DEFAULT_PARTS, List.of());
    }

    private Loadout(String name, int parts, List<Either<SlotStack, Dynamic<?>>> saved) {
        this.name = name;
        this.parts = parts;
        for (Either<SlotStack, Dynamic<?>> entry : saved) {
            entry.ifLeft(item -> items.set(item.slot(), item.stack())).ifRight(unreadable::add);
        }
    }

    private List<Either<SlotStack, Dynamic<?>>> saveItems() {
        List<Either<SlotStack, Dynamic<?>>> saved = new ArrayList<>();
        for (int slot = 0; slot < SIZE; slot++) {
            if (!items.get(slot).isEmpty()) {
                saved.add(Either.left(new SlotStack(slot, items.get(slot))));
            }
        }
        unreadable.forEach(raw -> saved.add(Either.right(raw)));
        return saved;
    }

    public String name() {
        return name;
    }

    public void rename(String name) {
        String clean = name.strip();
        this.name = clean.length() > MAX_NAME ? clean.substring(0, MAX_NAME) : clean;
    }

    public int parts() {
        return parts;
    }

    public boolean covers(int slot) {
        return covers(Part.of(slot));
    }

    public boolean covers(Part part) {
        return (parts & part.bit()) != 0;
    }

    void toggle(Part part) {
        parts ^= part.bit();
    }

    public ItemStack get(int slot) {
        return items.get(slot);
    }

    public void set(int slot, ItemStack stack) {
        items.set(slot, stack);
    }

    /** True when wearing this loadout would put nothing on the player. */
    public boolean hasNothingToWear() {
        for (int slot = 0; slot < SIZE; slot++) {
            if (covers(slot) && !items.get(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Stacks stored for the main inventory, which the screen has no slots for. */
    public int storedInventoryStacks() {
        int count = 0;
        for (int slot = Inventory.getSelectionSize(); slot < Inventory.INVENTORY_SIZE; slot++) {
            if (!items.get(slot).isEmpty()) {
                count++;
            }
        }
        return count;
    }
}
