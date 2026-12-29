package dev.deepdaddyttv.nullexpansion.draft;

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

/** The builds of the world's DraftNulls, by the ID of the Null. */
public final class DraftVaults extends SavedData {
    public static final SavedDataType<DraftVaults> TYPE = new SavedDataType<>(
            NullExpansion.id("draft_vaults"),
            () -> new DraftVaults(List.of()),
            DraftVault.CODEC.listOf().fieldOf("vaults").codec().xmap(DraftVaults::new, data -> List.copyOf(data.vaults.values())),
            null
    );

    private final Map<UUID, DraftVault> vaults = new HashMap<>();

    private DraftVaults(List<DraftVault> saved) {
        saved.forEach(vault -> vaults.put(vault.id(), vault));
    }

    /** The vault behind a DraftNull, made on first use. Null when the stack isn't one. */
    public static @Nullable DraftVault open(MinecraftServer server, ItemStack stack) {
        if (!(stack.getItem() instanceof DraftNullItem)) {
            return null;
        }
        DraftLink link = stack.get(ModComponents.DRAFT_LINK.get());
        UUID id = link == null ? UUID.randomUUID() : link.id();
        DraftVault vault = server.overworld().getDataStorage().computeIfAbsent(TYPE).vaults.computeIfAbsent(id, DraftVault::new);
        save(server, stack, vault);
        return vault;
    }

    /** Marks a change for saving and refreshes what the item carries. True when the item changed. */
    public static boolean save(MinecraftServer server, ItemStack stack, DraftVault vault) {
        server.overworld().getDataStorage().computeIfAbsent(TYPE).setDirty();
        DraftLink old = stack.get(ModComponents.DRAFT_LINK.get());
        DraftLink link = (old == null ? new DraftLink(vault.id()) : old).withBuilds(vault.builds());
        if (link.equals(old)) {
            return false;
        }
        stack.set(ModComponents.DRAFT_LINK.get(), link);
        return true;
    }
}
