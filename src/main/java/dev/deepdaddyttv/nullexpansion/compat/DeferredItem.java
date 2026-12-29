package dev.deepdaddyttv.nullexpansion.compat;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;

import java.util.function.Supplier;

public final class DeferredItem<T extends Item> extends DeferredHolder<Item, T> implements ItemLike {
    DeferredItem(Identifier id, Supplier<? extends T> supplier) {
        super(id, supplier);
    }

    @Override
    public Item asItem() {
        return get();
    }
}
