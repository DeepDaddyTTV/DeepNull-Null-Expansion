package dev.deepdaddyttv.nullexpansion.shelf;

import dev.deepdaddyttv.deepnullreforged.block.DockSideMode;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlockEntities;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Lets hoppers and pipes use a docked Null with a list: a slot for each kind, and an empty one at the end for new kinds. */
public final class ShelfHandler extends SnapshotJournal<Integer> implements ResourceHandler<ItemResource> {
    private record Change(ItemResource item, int amount) {
    }

    private final DeepNullDockBlockEntity dock;
    private final MinecraftServer server;
    private final ItemStack docked;
    private final ShelfNullItem item;
    private final ShelfVault vault;
    private final @Nullable Direction side;
    /** What this transaction did so far, to undo it. */
    private final List<Change> changes = new ArrayList<>();

    ShelfHandler(DeepNullDockBlockEntity dock, MinecraftServer server, ItemStack docked, ShelfVault vault, @Nullable Direction side) {
        this.dock = dock;
        this.server = server;
        this.docked = docked;
        this.item = (ShelfNullItem) docked.getItem();
        this.vault = vault;
        this.side = side;
    }

    /** Runs before DeepNull registers its own dock storage, which is empty for the Nulls of other mods. */
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModBlockEntities.DEEP_NULL_DOCK.get(), ShelfHandler::of);
    }

    public static @Nullable ResourceHandler<ItemResource> of(DeepNullDockBlockEntity dock, @Nullable Direction side) {
        ItemStack docked = dock.getStoredDeepNull();
        if (!(dock.getLevel() instanceof ServerLevel level) || !(docked.getItem() instanceof ShelfNullItem) || side != null && !dock.getSideMode(side).isOpen()) {
            return null;
        }
        boolean isNew = !docked.has(ModComponents.SHELF_LINK.get());
        ShelfVault vault = ShelfVaults.open(level.getServer(), docked);
        if (isNew) {
            dock.markStoredDeepNullChanged();
        }
        return ((ShelfNullItem) docked.getItem()).dockHandler(dock, level, docked, vault, side);
    }

    /** The dock's Push and Pull sides, which DeepNull only runs for its own Nulls. */
    static void runDockSides(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock) {
        if (!dock.isAutoExportEnabled()) {
            return;
        }
        for (Direction side : Direction.values()) {
            DockSideMode mode = dock.getSideMode(side);
            if (!mode.pulls() && !mode.pushes()) {
                continue;
            }
            ResourceHandler<ItemResource> neighbour = level.getCapability(Capabilities.Item.BLOCK, pos.relative(side), side.getOpposite());
            ResourceHandler<ItemResource> shelf = neighbour == null ? null : of(dock, null);
            if (shelf == null) {
                continue;
            }
            if (mode.pulls()) {
                ResourceHandlerUtil.move(neighbour, shelf, item -> true, dock.getTransferLimit(), null);
            }
            if (mode.pushes()) {
                ResourceHandlerUtil.move(shelf, neighbour, item -> true, dock.getTransferLimit(), null);
            }
        }
    }

    /** False once the Null has left the dock or the side was closed, for pipes that keep the old handler. */
    private boolean valid() {
        ShelfLink link = docked.get(ModComponents.SHELF_LINK.get());
        return stillDocked(dock, docked, side) && link != null && link.id().equals(vault.id());
    }

    public static boolean stillDocked(DeepNullDockBlockEntity dock, ItemStack docked, @Nullable Direction side) {
        return !dock.isRemoved() && dock.getStoredDeepNull() == docked && (side == null || dock.getSideMode(side).isOpen());
    }

    private Shelf shelf() {
        return vault.shelf();
    }

    @Override
    public int size() {
        return valid() ? shelf().slots() + 1 : 0;
    }

    @Override
    public ItemResource getResource(int index) {
        Shelf.Entry entry = valid() ? shelf().slot(index) : null;
        return entry == null || entry.count() <= 0 ? ItemResource.EMPTY : entry.item();
    }

    @Override
    public long getAmountAsLong(int index) {
        Shelf.Entry entry = valid() ? shelf().slot(index) : null;
        return entry == null ? 0L : entry.count();
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        if (!valid()) {
            return 0L;
        }
        if (resource.isEmpty()) {
            return item.room(vault, resource);
        }
        return isValid(index, resource) ? getAmountAsLong(index) + item.room(vault, resource) : 0L;
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        if (!valid() || resource.isEmpty() || !item.accepts(vault, resource)) {
            return false;
        }
        Shelf.Entry entry = shelf().slot(index);
        return entry != null ? entry.item().equals(resource) : shelf().count(resource) == 0;
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        return isValid(index, resource) ? insert(resource, amount, transaction) : 0;
    }

    @Override
    public int insert(ItemResource resource, int amount, TransactionContext transaction) {
        if (valid() && !resource.isEmpty() && item.accepts(vault, resource) && item.destroys(vault, resource)) {
            return amount;
        }
        int stored = !valid() || resource.isEmpty() || !item.accepts(vault, resource) ? 0 : Math.min(amount, item.room(vault, resource));
        return change(resource, Math.max(0, stored), 1, transaction);
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        return getResource(index).equals(resource) ? extract(resource, amount, transaction) : 0;
    }

    @Override
    public int extract(ItemResource resource, int amount, TransactionContext transaction) {
        return change(resource, valid() ? Math.max(0, Math.min(amount, shelf().count(resource))) : 0, -1, transaction);
    }

    private int change(ItemResource resource, int amount, int sign, TransactionContext transaction) {
        if (amount > 0) {
            updateSnapshots(transaction);
            shelf().change(resource, sign * amount);
            changes.add(new Change(resource, sign * amount));
        }
        return amount;
    }

    @Override
    protected Integer createSnapshot() {
        return changes.size();
    }

    @Override
    protected void revertToSnapshot(Integer snapshot) {
        while (changes.size() > snapshot) {
            Change undone = changes.removeLast();
            shelf().change(undone.item, -undone.amount);
        }
        if (changes.isEmpty()) {
            shelf().tidy();
        }
    }

    @Override
    protected void onRootCommit(Integer original) {
        changes.clear();
        shelf().tidy();
        if (ShelfVaults.save(server, docked, vault)) {
            dock.markStoredDeepNullChanged();
        }
    }
}
