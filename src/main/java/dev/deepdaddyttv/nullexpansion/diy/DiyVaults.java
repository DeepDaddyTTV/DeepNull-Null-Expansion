package dev.deepdaddyttv.nullexpansion.diy;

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

/** The world's DIYNull contents, by ID. */
public final class DiyVaults extends SavedData {
    public static final SavedDataType<DiyVaults> TYPE = new SavedDataType<>(
            NullExpansion.id("diy_vaults"),
            () -> new DiyVaults(List.of()),
            DiyVault.CODEC.listOf().fieldOf("vaults").codec().xmap(DiyVaults::new, data -> List.copyOf(data.vaults.values())),
            null
    );

    private final Map<UUID, DiyVault> vaults = new HashMap<>();

    private DiyVaults(List<DiyVault> saved) {
        saved.forEach(vault -> vaults.put(vault.id(), vault));
    }

    public static DiyVaults get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** The vault behind a DIYNull, made on first use. Null when the stack isn't a DIYNull. */
    public static @Nullable DiyVault open(MinecraftServer server, ItemStack stack) {
        if (!(stack.getItem() instanceof DiyNullItem)) {
            return null;
        }
        DiyLink link = stack.get(ModComponents.DIY_LINK.get());
        DiyVault vault = get(server).vaults.computeIfAbsent(link == null ? UUID.randomUUID() : link.id(), DiyVault::new);
        // The Null itself is here, so it isn't a tool anywhere else: a stack that still says so is a copy.
        vault.putBack(ItemStack.EMPTY);
        save(server, stack, vault);
        return vault;
    }

    static @Nullable DiyVault byId(MinecraftServer server, UUID id) {
        return get(server).vaults.get(id);
    }

    /** The vault of a DIYNull, or of the tool it has turned into. Null for anything else. */
    public static @Nullable DiyVault carriedBy(MinecraftServer server, ItemStack stack) {
        ToolForm form = stack.get(ModComponents.TOOL_FORM.get());
        DiyVault vault = form == null ? peek(server, stack) : byId(server, form.vault());
        return form == null || vault != null && vault.isOut(form.token()) ? vault : null;
    }

    static @Nullable DiyVault peek(MinecraftServer server, ItemStack stack) {
        DiyLink link = stack.get(ModComponents.DIY_LINK.get());
        return link == null ? null : byId(server, link.id());
    }

    /** Marks a change for saving and refreshes what the item's tooltip shows. True when the item changed. */
    public static boolean save(MinecraftServer server, ItemStack stack, DiyVault vault) {
        get(server).setDirty();
        DiyLink link = DiyLink.of(vault);
        if (link.equals(stack.get(ModComponents.DIY_LINK.get()))) {
            return false;
        }
        stack.set(ModComponents.DIY_LINK.get(), link);
        return true;
    }
}
