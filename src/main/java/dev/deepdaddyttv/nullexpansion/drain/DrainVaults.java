package dev.deepdaddyttv.nullexpansion.drain;

import net.neoforged.neoforge.server.ServerLifecycleHooks;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.compat.WorldData;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

/** The contents of the world's DrainNulls, by ID. */
final class DrainVaults extends WorldData<DrainVaults> {
    private static final Type<DrainVaults> TYPE = new Type<>(
            NullExpansion.MODID + "_drain_vaults",
            () -> new DrainVaults(List.of()),
            Drain.CODEC.listOf().fieldOf("vaults").codec().xmap(DrainVaults::new, data -> List.copyOf(data.vaults.values()))
    );

    private final Map<UUID, Drain> vaults = new HashMap<>();

    @Override
    protected Type<DrainVaults> type() {
        return TYPE;
    }

    private DrainVaults(List<Drain> saved) {
        saved.forEach(drain -> drain.id().ifPresent(id -> vaults.put(id, drain)));
    }

    /** Null on the client, which only knows what the item says. */
    static @Nullable DrainVaults get() {
        var server = ServerLifecycleHooks.getCurrentServer();
        return server == null || !server.isSameThread() ? null : TYPE.get(server);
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
