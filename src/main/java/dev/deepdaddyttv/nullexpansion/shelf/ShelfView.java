package dev.deepdaddyttv.nullexpansion.shelf;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** One kind of item as the screen shows it. A count of zero tells the client that it is gone. */
public record ShelfView(int id, ItemStack item, int count, int note) {
    public static final StreamCodec<RegistryFriendlyByteBuf, ShelfView> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShelfView::id,
            ItemStack.OPTIONAL_STREAM_CODEC, ShelfView::item,
            ByteBufCodecs.VAR_INT, ShelfView::count,
            ByteBufCodecs.VAR_INT, ShelfView::note,
            ShelfView::new);
}
