package dev.deepdaddyttv.nullexpansion.dex;

import dev.deepdaddyttv.nullexpansion.compat.MoreCodecs;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * What the DexNull screen shows for one stored kind.
 *
 * @param look   the data that changes how the mob looks, for its picture
 * @param limits what the Farm and Duplicator Upgrades do with it
 */
public record MobView(int id, ResourceLocation type, int count, Component name, List<Row> rows, CompoundTag look, Limits limits) {
    /**
     * @param farmAbove how many Farm leaves, 0 for off
     * @param copyUpTo  how many Duplicator makes, 0 for off
     * @param farms     whether it drops anything
     * @param copies    whether it is a mob that can be copied
     */
    public record Limits(int farmAbove, int copyUpTo, boolean farms, boolean copies) {
        static final Limits NONE = new Limits(0, 0, false, false);
        private static final StreamCodec<RegistryFriendlyByteBuf, Limits> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Limits::farmAbove,
                ByteBufCodecs.VAR_INT, Limits::copyUpTo,
                ByteBufCodecs.BOOL, Limits::farms,
                ByteBufCodecs.BOOL, Limits::copies,
                Limits::new);
    }

    public record Row(Component label, Component value) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC, Row::label,
                ComponentSerialization.STREAM_CODEC, Row::value,
                Row::new);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, MobView> STREAM_CODEC = MoreCodecs.composite(
            ByteBufCodecs.VAR_INT, MobView::id,
            ResourceLocation.STREAM_CODEC, MobView::type,
            ByteBufCodecs.VAR_INT, MobView::count,
            ComponentSerialization.STREAM_CODEC, MobView::name,
            Row.STREAM_CODEC.apply(ByteBufCodecs.list()), MobView::rows,
            ByteBufCodecs.TRUSTED_COMPOUND_TAG, MobView::look,
            Limits.STREAM_CODEC, MobView::limits,
            MobView::new);

    MobView with(int newCount, Limits newLimits) {
        return new MobView(id, type, newCount, name, rows, look, newLimits);
    }
}
