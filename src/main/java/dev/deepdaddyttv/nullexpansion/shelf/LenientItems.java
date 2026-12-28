package dev.deepdaddyttv.nullexpansion.shelf;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.world.item.ItemStack;

/** Reads the item of a removed mod as nothing, so that it doesn't make everything saved with it unreadable. */
public final class LenientItems {
    public static final Codec<ItemStack> CODEC = Codec.either(ItemStack.OPTIONAL_CODEC, Codec.PASSTHROUGH)
            .xmap(read -> read.left().orElse(ItemStack.EMPTY), Either::left);

    private LenientItems() {
    }
}
