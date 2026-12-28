package dev.deepdaddyttv.nullexpansion.drain;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * What a DrainNull holds, kept on the item itself so that the client knows it too.
 *
 * @param millibuckets the XP as liquid XP, so that pipes with small amounts lose nothing
 * @param collect whether it picks up XP orbs
 * @param spend whether its XP is used like the player's levels
 */
public record Drain(long millibuckets, boolean collect, boolean spend) {
    /** NeoForge's rate for {@code c:experience} fluids. */
    public static final int MILLIBUCKETS_PER_POINT = 20;
    public static final Drain EMPTY = new Drain(0, true, true);

    public static final Codec<Drain> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.optionalFieldOf("millibuckets", 0L).forGetter(Drain::millibuckets),
            Codec.BOOL.optionalFieldOf("collect", true).forGetter(Drain::collect),
            Codec.BOOL.optionalFieldOf("spend", true).forGetter(Drain::spend)
    ).apply(instance, Drain::new));
    public static final StreamCodec<ByteBuf, Drain> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, Drain::millibuckets,
            ByteBufCodecs.BOOL, Drain::collect,
            ByteBufCodecs.BOOL, Drain::spend,
            Drain::new);

    public Drain {
        millibuckets = Math.max(0, millibuckets);
    }

    public static Drain of(ItemStack stack) {
        return stack.getOrDefault(ModComponents.DRAIN.get(), EMPTY);
    }

    public void set(ItemStack stack) {
        stack.set(ModComponents.DRAIN.get(), this);
    }

    public long points() {
        return millibuckets / MILLIBUCKETS_PER_POINT;
    }

    public Drain withMillibuckets(long amount) {
        return new Drain(amount, collect, spend);
    }

    public Drain plusPoints(long points) {
        return withMillibuckets(millibuckets + points * MILLIBUCKETS_PER_POINT);
    }
}
