package dev.deepdaddyttv.nullexpansion.shelf;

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

/** The contents of the world's Nulls that hold a list of items, by ID. */
public final class ShelfVaults extends SavedData {
    public static final SavedDataType<ShelfVaults> TYPE = new SavedDataType<>(
            NullExpansion.id("shelf_vaults"),
            () -> new ShelfVaults(List.of()),
            ShelfVault.CODEC.listOf().fieldOf("vaults").codec().xmap(ShelfVaults::new, data -> List.copyOf(data.vaults.values())),
            null
    );

    private final Map<UUID, ShelfVault> vaults = new HashMap<>();

    private ShelfVaults(List<ShelfVault> saved) {
        saved.forEach(vault -> vaults.put(vault.id(), vault));
    }

    public static ShelfVaults get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** The vault behind a Null, made on first use. Null when the stack isn't one of these Nulls. */
    public static @Nullable ShelfVault open(MinecraftServer server, ItemStack stack) {
        if (!(stack.getItem() instanceof ShelfNullItem)) {
            return null;
        }
        ((ShelfNullItem) stack.getItem()).checkEnder(server, stack);
        ShelfLink link = stack.get(ModComponents.SHELF_LINK.get());
        ShelfVault vault = get(server).vaults.computeIfAbsent(link == null ? UUID.randomUUID() : link.id(), ShelfVault::new);
        ((ShelfNullItem) stack.getItem()).opened(vault);
        save(server, stack, vault);
        return vault;
    }

    /** The vault of a Null that has been used, without making one. */
    public static @Nullable ShelfVault peek(MinecraftServer server, ItemStack stack) {
        ShelfLink link = stack.get(ModComponents.SHELF_LINK.get());
        return link == null ? null : get(server).vaults.get(link.id());
    }

    public static @Nullable ShelfVault byId(MinecraftServer server, UUID id) {
        return get(server).vaults.get(id);
    }

    /** Marks a change for saving and refreshes what the item's tooltip shows. True when the item changed. */
    public static boolean save(MinecraftServer server, ItemStack stack, ShelfVault vault) {
        get(server).setDirty();
        return refresh(stack, vault);
    }

    /** Refreshes what the item's tooltip shows. */
    static boolean refresh(ItemStack stack, ShelfVault vault) {
        ShelfLink link = ((ShelfNullItem) stack.getItem()).link(vault);
        if (link.equals(stack.get(ModComponents.SHELF_LINK.get()))) {
            return false;
        }
        stack.set(ModComponents.SHELF_LINK.get(), link);
        return true;
    }
}
