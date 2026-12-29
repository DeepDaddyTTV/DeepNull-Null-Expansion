package dev.deepdaddyttv.nullexpansion.compat;

import com.mojang.datafixers.util.Function7;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.Vec3i;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Rotation;

import java.util.function.Function;

/** Network codecs that Minecraft has only since later versions. */
public final class MoreCodecs {
    public static final StreamCodec<ByteBuf, Vec3i> VEC3I = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Vec3i::getX,
            ByteBufCodecs.VAR_INT, Vec3i::getY,
            ByteBufCodecs.VAR_INT, Vec3i::getZ,
            Vec3i::new);
    public static final StreamCodec<ByteBuf, Rotation> ROTATION = ByteBufCodecs.idMapper(
            net.minecraft.util.ByIdMap.continuous(Rotation::ordinal, Rotation.values(), net.minecraft.util.ByIdMap.OutOfBoundsStrategy.ZERO), Rotation::ordinal);

    private MoreCodecs() {
    }

    public static <B, C, T1, T2, T3, T4, T5, T6, T7> StreamCodec<B, C> composite(
            StreamCodec<? super B, T1> codec1, Function<C, T1> getter1, StreamCodec<? super B, T2> codec2, Function<C, T2> getter2,
            StreamCodec<? super B, T3> codec3, Function<C, T3> getter3, StreamCodec<? super B, T4> codec4, Function<C, T4> getter4,
            StreamCodec<? super B, T5> codec5, Function<C, T5> getter5, StreamCodec<? super B, T6> codec6, Function<C, T6> getter6,
            StreamCodec<? super B, T7> codec7, Function<C, T7> getter7, Function7<T1, T2, T3, T4, T5, T6, T7, C> factory) {
        return new StreamCodec<>() {
            @Override
            public C decode(B buffer) {
                return factory.apply(codec1.decode(buffer), codec2.decode(buffer), codec3.decode(buffer), codec4.decode(buffer),
                        codec5.decode(buffer), codec6.decode(buffer), codec7.decode(buffer));
            }

            @Override
            public void encode(B buffer, C value) {
                codec1.encode(buffer, getter1.apply(value));
                codec2.encode(buffer, getter2.apply(value));
                codec3.encode(buffer, getter3.apply(value));
                codec4.encode(buffer, getter4.apply(value));
                codec5.encode(buffer, getter5.apply(value));
                codec6.encode(buffer, getter6.apply(value));
                codec7.encode(buffer, getter7.apply(value));
            }
        };
    }
}
