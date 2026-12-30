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
 * What a DrainNull holds. It is kept in the world's save by ID, and the item has a copy so that the client knows it too.
 *
 * @param millibuckets the XP as liquid XP, so that pipes with small amounts lose nothing
 * @param collect whether it picks up XP orbs
 * @param spend whether its XP is used like the player's levels
 * @param mend whether a Mend Upgrade is in it
 * @param id where it is in the world's save, or empty until something changes for the first time
 */
public record Drain(long millibuckets, boolean collect, boolean spend, boolean mend, Optional<UUID> id) {
    /** The same on NeoForge and Fabric. Fabric's own rate for {@code c:experience} fluids is half of it, see {@link LiquidXpRate}. */
    public static final int MILLIBUCKETS_PER_POINT = 20;
    public static final Drain EMPTY = new Drain(0, true, true, false, Optional.empty());

    public static final Codec<Drain> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.optionalFieldOf("millibuckets", 0L).forGetter(Drain::millibuckets),
            Codec.BOOL.optionalFieldOf("collect", true).forGetter(Drain::collect),
            Codec.BOOL.optionalFieldOf("spend", true).forGetter(Drain::spend),
            Codec.BOOL.optionalFieldOf("mend", false).forGetter(Drain::mend),
            UUIDUtil.STRING_CODEC.optionalFieldOf("id").forGetter(Drain::id)
    ).apply(instance, Drain::new));
    public static final StreamCodec<ByteBuf, Drain> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, Drain::millibuckets,
            ByteBufCodecs.BOOL, Drain::collect,
            ByteBufCodecs.BOOL, Drain::spend,
            ByteBufCodecs.BOOL, Drain::mend,
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), Drain::id,
            Drain::new);

    public Drain {
        millibuckets = Math.max(0, millibuckets);
    }

    public static Drain of(ItemStack stack) {
        Drain drain = stack.getOrDefault(ModComponents.DRAIN.get(), EMPTY);
        DrainVaults vaults = drain.id.isPresent() ? DrainVaults.get() : null;
        Drain saved = vaults == null ? null : vaults.find(drain.id.get());
        // An item from another world still has its copy.
        return saved == null ? drain : saved;
    }

    public void set(ItemStack stack) {
        DrainVaults vaults = DrainVaults.get();
        Drain drain = this;
        if (vaults != null) {
            drain = withId(id.or(() -> stack.getOrDefault(ModComponents.DRAIN.get(), EMPTY).id).orElseGet(UUID::randomUUID));
            vaults.put(drain);
        }
        stack.set(ModComponents.DRAIN.get(), drain);
    }

    /** Refreshes the item's copy after another DrainNull with the same contents changed them. True when it did. */
    static boolean refresh(ItemStack stack) {
        Drain drain = of(stack);
        if (drain.id.isEmpty() || drain.equals(stack.get(ModComponents.DRAIN.get()))) {
            return false;
        }
        stack.set(ModComponents.DRAIN.get(), drain);
        return true;
    }

    public long points() {
        return millibuckets / MILLIBUCKETS_PER_POINT;
    }

    public Drain withMillibuckets(long amount) {
        return new Drain(amount, collect, spend, mend, id);
    }

    public Drain plusPoints(long points) {
        return withMillibuckets(millibuckets + points * MILLIBUCKETS_PER_POINT);
    }

    public Drain withCollect(boolean value) {
        return new Drain(millibuckets, value, spend, mend, id);
    }

    public Drain withSpend(boolean value) {
        return new Drain(millibuckets, collect, value, mend, id);
    }

    Drain withMend(boolean value) {
        return new Drain(millibuckets, collect, spend, value, id);
    }

    Drain withId(UUID id) {
        return new Drain(millibuckets, collect, spend, mend, Optional.of(id));
    }
}
