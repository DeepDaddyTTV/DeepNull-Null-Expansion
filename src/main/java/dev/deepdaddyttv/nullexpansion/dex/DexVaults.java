package dev.deepdaddyttv.nullexpansion.dex;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The world's DexNull contents, by ID. */
public final class DexVaults extends SavedData {
    public static final SavedDataType<DexVaults> TYPE = new SavedDataType<>(
            NullExpansion.id("dex_vaults"),
            () -> new DexVaults(List.of()),
            DexVault.CODEC.listOf().fieldOf("vaults").codec().xmap(DexVaults::new, data -> List.copyOf(data.vaults.values())),
            null
    );

    private final Map<UUID, DexVault> vaults = new HashMap<>();

    private DexVaults(List<DexVault> saved) {
        saved.forEach(vault -> vaults.put(vault.id(), vault));
    }

    public static DexVaults get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** The vault behind a DexNull, made on first use. Null when the stack isn't a DexNull. */
    public static @Nullable DexVault open(MinecraftServer server, ItemStack stack) {
        if (!(stack.getItem() instanceof DexNullItem)) {
            return null;
        }
        DexLink link = stack.get(ModComponents.DEX_LINK.get());
        DexVault vault = get(server).vaults.computeIfAbsent(link == null ? UUID.randomUUID() : link.id(), DexVault::new);
        save(server, stack, vault);
        return vault;
    }

    /** The vault of a DexNull that has been used, without making one. */
    static @Nullable DexVault peek(MinecraftServer server, ItemStack stack) {
        DexLink link = stack.get(ModComponents.DEX_LINK.get());
        return link == null ? null : get(server).vaults.get(link.id());
    }

    static @Nullable DexVault byId(MinecraftServer server, UUID id) {
        return get(server).vaults.get(id);
    }

    /** Marks a change for saving and refreshes what the item's tooltip shows. True when the item changed. */
    public static boolean save(MinecraftServer server, ItemStack stack, DexVault vault) {
        get(server).setDirty();
        DexLink link = DexLink.of(server, vault);
        if (link.equals(stack.get(ModComponents.DEX_LINK.get()))) {
            return false;
        }
        stack.set(ModComponents.DEX_LINK.get(), link);
        return true;
    }
}
