package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import dev.deepdaddyttv.deepnullreforged.compat.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The contents of the world's DrainNulls, by ID. */
final class DrainVaults extends SavedData {
    private static final SavedDataType<DrainVaults> TYPE = new SavedDataType<>(
            NullExpansion.id("drain_vaults"),
            () -> new DrainVaults(List.of()),
            Drain.CODEC.listOf().fieldOf("vaults").codec().xmap(DrainVaults::new, data -> List.copyOf(data.vaults.values())),
            null
    );

    private final Map<UUID, Drain> vaults = new HashMap<>();

    private DrainVaults(List<Drain> saved) {
        saved.forEach(drain -> drain.id().ifPresent(id -> vaults.put(id, drain)));
    }

    /** Null on the client, which only knows what the item says. */
    static @Nullable DrainVaults get() {
        var server = ServerLifecycleHooks.getCurrentServer();
        return server == null || !server.isSameThread() ? null : server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    @Nullable Drain find(UUID id) {
        return vaults.get(id);
    }

    void put(Drain drain) {
        if (!drain.equals(vaults.put(drain.id().orElseThrow(), drain))) {
            setDirty();
        }
    }
}
