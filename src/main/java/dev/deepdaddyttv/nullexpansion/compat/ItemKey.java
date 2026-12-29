package dev.deepdaddyttv.nullexpansion.compat;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;

/** An item with its components and without an amount, to count equal items by. */
public final class ItemKey {
    public static final ItemKey EMPTY = new ItemKey(ItemStack.EMPTY);

    private final ItemStack stack;
    private final int hash;

    private ItemKey(ItemStack stack) {
        this.stack = stack;
        this.hash = ItemStack.hashItemAndComponents(stack);
    }

    public static ItemKey of(ItemStack stack) {
        return stack.isEmpty() ? EMPTY : new ItemKey(stack.copyWithCount(1));
    }

    public static ItemKey of(ItemLike item) {
        return of(new ItemStack(item));
    }

    public boolean isEmpty() {
        return stack.isEmpty();
    }

    public Item getItem() {
        return stack.getItem();
    }

    public boolean is(Item item) {
        return stack.is(item);
    }

    public int getMaxStackSize() {
        return stack.getMaxStackSize();
    }

    public Component getHoverName() {
        return stack.getHoverName();
    }

    /** Whether a stack holds this item, whatever its amount. */
    public boolean matches(ItemStack other) {
        return ItemStack.isSameItemSameComponents(stack, other);
    }

    public <T> @Nullable T get(DataComponentType<T> type) {
        return stack.get(type);
    }

    public ItemStack toStack(int count) {
        return stack.copyWithCount(count);
    }

    @Override
    public boolean equals(Object other) {
        return other == this || other instanceof ItemKey key && key.hash == hash && ItemStack.isSameItemSameComponents(key.stack, stack);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return stack.toString();
    }
}
