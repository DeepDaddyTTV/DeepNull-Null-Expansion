package dev.deepdaddyttv.nullexpansion.shelf;

import dev.deepdaddyttv.deepnullreforged.block.DockSideMode;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Lets hoppers and pipes use a docked Null with a list: a slot for each kind, and an empty one at the end for new kinds. */
public final class ShelfHandler extends SlotStorage<ItemVariant, Integer> {
    private record Change(ItemVariant item, int amount) {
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

    public static @Nullable SlottedStorage<ItemVariant> of(DeepNullDockBlockEntity dock, @Nullable Direction side) {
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
            Storage<ItemVariant> neighbour = ItemStorage.SIDED.find(level, pos.relative(side), side.getOpposite());
            Storage<ItemVariant> shelf = neighbour == null ? null : of(dock, null);
            if (shelf == null) {
                continue;
            }
            if (mode.pulls()) {
                StorageUtil.move(neighbour, shelf, item -> true, dock.getTransferLimit(), null);
            }
            if (mode.pushes()) {
                StorageUtil.move(shelf, neighbour, item -> true, dock.getTransferLimit(), null);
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
    public int getSlotCount() {
        return valid() ? shelf().slots() + 1 : 0;
    }

    @Override
    protected ItemVariant resource(int index) {
        Shelf.Entry entry = valid() ? shelf().slot(index) : null;
        return entry == null || entry.count() <= 0 ? ItemVariant.blank() : entry.item();
    }

    @Override
    protected long amount(int index) {
        Shelf.Entry entry = valid() ? shelf().slot(index) : null;
        return entry == null ? 0L : entry.count();
    }

    @Override
    protected long capacity(int index) {
        if (!valid()) {
            return 0L;
        }
        ItemVariant resource = resource(index);
        return amount(index) + item.room(vault, resource);
    }

    private boolean isValid(int index, ItemVariant resource) {
        if (!valid() || resource.isBlank() || !item.accepts(vault, resource)) {
            return false;
        }
        Shelf.Entry entry = shelf().slot(index);
        return entry != null ? entry.item().equals(resource) : shelf().count(resource) == 0;
    }

    @Override
    protected long insert(int index, ItemVariant resource, long amount, TransactionContext transaction) {
        return isValid(index, resource) ? insert(resource, amount, transaction) : 0;
    }

    @Override
    public long insert(ItemVariant resource, long amount, TransactionContext transaction) {
        if (valid() && !resource.isBlank() && item.accepts(vault, resource) && item.destroys(vault, resource)) {
            return amount;
        }
        long stored = !valid() || resource.isBlank() || !item.accepts(vault, resource) ? 0 : Math.min(amount, item.room(vault, resource));
        return change(resource, (int) Math.max(0, stored), 1, transaction);
    }

    @Override
    protected long extract(int index, ItemVariant resource, long amount, TransactionContext transaction) {
        return resource(index).equals(resource) ? extract(resource, amount, transaction) : 0;
    }

    @Override
    public long extract(ItemVariant resource, long amount, TransactionContext transaction) {
        return change(resource, valid() ? (int) Math.max(0, Math.min(amount, shelf().count(resource))) : 0, -1, transaction);
    }

    private int change(ItemVariant resource, int amount, int sign, TransactionContext transaction) {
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
    protected void readSnapshot(Integer snapshot) {
        while (changes.size() > snapshot) {
            Change undone = changes.removeLast();
            shelf().change(undone.item, -undone.amount);
        }
        if (changes.isEmpty()) {
            shelf().tidy();
        }
    }

    @Override
    protected void onFinalCommit() {
        changes.clear();
        shelf().tidy();
        if (ShelfVaults.save(server, docked, vault)) {
            dock.markStoredDeepNullChanged();
        }
    }
}
