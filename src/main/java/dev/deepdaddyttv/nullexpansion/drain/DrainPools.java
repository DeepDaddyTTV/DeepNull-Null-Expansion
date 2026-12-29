package dev.deepdaddyttv.nullexpansion.drain;

import com.mojang.serialization.Codec;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import dev.deepdaddyttv.deepnullreforged.compat.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The XP of DrainNulls that an Ender Upgrade was linked at, by ID, in mB. All others keep their XP on the item. */
final class DrainPools extends SavedData {
    private static final SavedDataType<DrainPools> TYPE = new SavedDataType<>(
            NullExpansion.id("drain_pools"),
            () -> new DrainPools(Map.of()),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).fieldOf("pools").codec().xmap(DrainPools::new, data -> Map.copyOf(data.pools)),
            null
    );

    private final Map<UUID, Long> pools;

    private DrainPools(Map<UUID, Long> saved) {
        pools = new HashMap<>(saved);
    }

    /** Null on the client, which only knows what the item says. */
    static @Nullable DrainPools get() {
        var server = ServerLifecycleHooks.getCurrentServer();
        return server == null || !server.isSameThread() ? null : server.overworld().getDataStorage().computeIfAbsent(TYPE);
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
