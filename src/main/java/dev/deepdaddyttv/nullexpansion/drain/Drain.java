package dev.deepdaddyttv.nullexpansion.drain;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;
import java.util.UUID;

/**
 * What a DrainNull holds, kept on the item itself so that the client knows it too.
 *
 * @param millibuckets the XP as liquid XP, so that pipes with small amounts lose nothing
 * @param collect whether it picks up XP orbs
 * @param spend whether its XP is used like the player's levels
 * @param mend whether a Mend Upgrade is in it
 * @param pool the ID of its XP in the world's save once an Ender Upgrade was linked at it; the amount here is then a copy
 */
public record Drain(long millibuckets, boolean collect, boolean spend, boolean mend, Optional<UUID> pool) {
    /** NeoForge's rate for {@code c:experience} fluids. */
    public static final int MILLIBUCKETS_PER_POINT = 20;
    public static final Drain EMPTY = new Drain(0, true, true, false, Optional.empty());

    public static final Codec<Drain> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.optionalFieldOf("millibuckets", 0L).forGetter(Drain::millibuckets),
            Codec.BOOL.optionalFieldOf("collect", true).forGetter(Drain::collect),
            Codec.BOOL.optionalFieldOf("spend", true).forGetter(Drain::spend),
            Codec.BOOL.optionalFieldOf("mend", false).forGetter(Drain::mend),
            UUIDUtil.STRING_CODEC.optionalFieldOf("pool").forGetter(Drain::pool)
    ).apply(instance, Drain::new));
    public static final StreamCodec<ByteBuf, Drain> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, Drain::millibuckets,
            ByteBufCodecs.BOOL, Drain::collect,
            ByteBufCodecs.BOOL, Drain::spend,
            ByteBufCodecs.BOOL, Drain::mend,
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), Drain::pool,
            Drain::new);

    public Drain {
        millibuckets = Math.max(0, millibuckets);
    }

    public static Drain of(ItemStack stack) {
        Drain drain = stack.getOrDefault(ModComponents.DRAIN.get(), EMPTY);
        DrainPools pools = drain.pool.isPresent() ? DrainPools.get() : null;
        Long shared = pools == null ? null : pools.amount(drain.pool.get());
        return shared == null ? drain : drain.withMillibuckets(shared);
    }

    public void set(ItemStack stack) {
        DrainPools pools = pool.isPresent() ? DrainPools.get() : null;
        if (pools != null) {
            pools.set(pool.get(), millibuckets);
        }
        stack.set(ModComponents.DRAIN.get(), this);
    }

    /** Copies the amount to the item after another DrainNull with the same XP changed it. True when it did. */
    static boolean refresh(ItemStack stack) {
        Drain drain = of(stack);
        if (drain.pool.isEmpty() || drain.equals(stack.get(ModComponents.DRAIN.get()))) {
            return false;
        }
        stack.set(ModComponents.DRAIN.get(), drain);
        return true;
    }

    public long points() {
        return millibuckets / MILLIBUCKETS_PER_POINT;
    }

    public Drain withMillibuckets(long amount) {
        return new Drain(amount, collect, spend, mend, pool);
    }

    public Drain plusPoints(long points) {
        return withMillibuckets(millibuckets + points * MILLIBUCKETS_PER_POINT);
    }

    public Drain withCollect(boolean value) {
        return new Drain(millibuckets, value, spend, mend, pool);
    }

    public Drain withSpend(boolean value) {
        return new Drain(millibuckets, collect, value, mend, pool);
    }

    Drain withMend(boolean value) {
        return new Drain(millibuckets, collect, spend, value, pool);
    }

    Drain withPool(UUID id) {
        return new Drain(millibuckets, collect, spend, mend, Optional.of(id));
    }
}
