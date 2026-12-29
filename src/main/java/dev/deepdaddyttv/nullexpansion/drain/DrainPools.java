package dev.deepdaddyttv.nullexpansion.drain;

import com.mojang.serialization.Codec;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.compat.WorldData;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

import org.jetbrains.annotations.Nullable;

/** The XP of DrainNulls that an Ender Upgrade was linked at, by ID, in mB. All others keep their XP on the item. */
final class DrainPools extends WorldData<DrainPools> {
    private static final Type<DrainPools> TYPE = new Type<>(
            NullExpansion.MODID + "_drain_pools",
            () -> new DrainPools(Map.of()),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).fieldOf("pools").codec().xmap(DrainPools::new, data -> Map.copyOf(data.pools))
    );

    private final Map<UUID, Long> pools;

    @Override
    protected Type<DrainPools> type() {
        return TYPE;
    }

    private DrainPools(Map<UUID, Long> saved) {
        pools = new HashMap<>(saved);
    }

    /** Null on the client, which only knows what the item says. */
    static @Nullable DrainPools get() {
        var server = ServerLifecycleHooks.getCurrentServer();
        return server == null || !server.isSameThread() ? null : TYPE.get(server);
    }

    @Nullable Long amount(UUID id) {
        return pools.get(id);
    }

    void set(UUID id, long amount) {
        if (!Long.valueOf(amount).equals(pools.put(id, amount))) {
            setDirty();
        }
    }
}
