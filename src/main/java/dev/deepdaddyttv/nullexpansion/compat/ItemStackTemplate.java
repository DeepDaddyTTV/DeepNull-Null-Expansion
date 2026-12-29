package dev.deepdaddyttv.nullexpansion.compat;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** A stack that can't be changed, as data components need: stacks themselves have no equality. */
public final class ItemStackTemplate {
    public static final Codec<ItemStackTemplate> CODEC = ItemStack.CODEC.xmap(ItemStackTemplate::new, ItemStackTemplate::create);
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemStackTemplate> STREAM_CODEC = ItemStack.STREAM_CODEC.map(ItemStackTemplate::new, ItemStackTemplate::create);

    private final ItemStack stack;

    private ItemStackTemplate(ItemStack stack) {
        this.stack = stack.copy();
    }

    public static ItemStackTemplate fromNonEmptyStack(ItemStack stack) {
        return new ItemStackTemplate(stack);
    }

    public ItemStack create() {
        return stack.copy();
    }

    public Item item() {
        return stack.getItem();
    }

    public <T> @Nullable T get(DataComponentType<T> type) {
        return stack.get(type);
    }

    @Override
    public boolean equals(Object other) {
        return other == this || other instanceof ItemStackTemplate template && ItemStack.matches(template.stack, stack);
    }

    @Override
    public int hashCode() {
        return ItemStack.hashItemAndComponents(stack);
    }
}
