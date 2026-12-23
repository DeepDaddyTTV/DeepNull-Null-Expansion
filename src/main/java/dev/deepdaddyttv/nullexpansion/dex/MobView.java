package dev.deepdaddyttv.nullexpansion.dex;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * What the DexNull screen shows for one stored kind.
 *
 * @param look the data that changes how the mob looks, for its picture
 */
public record MobView(int id, Identifier type, int count, Component name, List<Row> rows, CompoundTag look) {
    public record Row(Component label, Component value) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC, Row::label,
                ComponentSerialization.STREAM_CODEC, Row::value,
                Row::new);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, MobView> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MobView::id,
            Identifier.STREAM_CODEC, MobView::type,
            ByteBufCodecs.VAR_INT, MobView::count,
            ComponentSerialization.STREAM_CODEC, MobView::name,
            Row.STREAM_CODEC.apply(ByteBufCodecs.list()), MobView::rows,
            ByteBufCodecs.TRUSTED_COMPOUND_TAG, MobView::look,
            MobView::new);

    MobView withCount(int newCount) {
        return new MobView(id, type, newCount, name, rows, look);
    }
}
