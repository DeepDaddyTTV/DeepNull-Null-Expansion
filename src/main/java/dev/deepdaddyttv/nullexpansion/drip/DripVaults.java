package dev.deepdaddyttv.nullexpansion.drip;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The world's DripNull contents, by ID. */
public final class DripVaults extends SavedData {
    public static final SavedDataType<DripVaults> TYPE = new SavedDataType<>(
            NullExpansion.id("drip_vaults"),
            () -> new DripVaults(List.of()),
            DripVault.CODEC.listOf().fieldOf("vaults").codec().xmap(DripVaults::new, data -> List.copyOf(data.vaults.values())),
            null
    );

    private final Map<UUID, DripVault> vaults = new HashMap<>();

    private DripVaults(List<DripVault> saved) {
        saved.forEach(vault -> vaults.put(vault.id(), vault));
    }

    public static DripVaults get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** The vault behind a DripNull, made on first use. Null when the stack isn't a DripNull. */
    public static @Nullable DripVault open(ServerPlayer player, ItemStack stack) {
        if (!(stack.getItem() instanceof DripNullItem item)) {
            return null;
        }
        DripVaults data = get(player.level().getServer());
        DripLink link = stack.get(ModComponents.DRIP_LINK.get());
        DripVault vault = data.vaults.computeIfAbsent(link == null ? UUID.randomUUID() : link.id(), DripVault::new);
        vault.prepare(item.loadouts(), player);
        save(player, stack, vault);
        return vault;
    }

    /** The vault of a DripNull that has been used, without making or changing one. */
    public static @Nullable DripVault peek(MinecraftServer server, ItemStack stack) {
        DripLink link = stack.get(ModComponents.DRIP_LINK.get());
        return link == null ? null : get(server).vaults.get(link.id());
    }

    static @Nullable DripVault byId(MinecraftServer server, UUID id) {
        return get(server).vaults.get(id);
    }

    /** The same as {@link #open(ServerPlayer, ItemStack)} without a player, for docks. */
    static DripVault open(MinecraftServer server, ItemStack stack) {
        DripLink link = stack.get(ModComponents.DRIP_LINK.get());
        DripVault vault = get(server).vaults.computeIfAbsent(link == null ? UUID.randomUUID() : link.id(), DripVault::new);
        vault.prepare(((DripNullItem) stack.getItem()).loadouts());
        save(server, stack, vault);
        return vault;
    }

    /** Marks a change for saving and refreshes what the item's tooltip shows. */
    public static void save(ServerPlayer player, ItemStack stack, DripVault vault) {
        save(player.level().getServer(), stack, vault);
    }

    static void save(MinecraftServer server, ItemStack stack, DripVault vault) {
        get(server).setDirty();
        DripLink link = DripLink.of(vault);
        if (!link.equals(stack.get(ModComponents.DRIP_LINK.get()))) {
            stack.set(ModComponents.DRIP_LINK.get(), link);
        }
    }
}
