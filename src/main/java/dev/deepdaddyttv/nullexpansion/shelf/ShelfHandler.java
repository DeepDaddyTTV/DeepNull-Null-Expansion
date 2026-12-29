package dev.deepdaddyttv.nullexpansion.shelf;

import dev.deepdaddyttv.deepnullreforged.block.DockSideMode;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlockEntities;
import dev.deepdaddyttv.nullexpansion.compat.ItemKey;
import dev.deepdaddyttv.nullexpansion.compat.Transfers;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/** Lets hoppers and pipes use a docked Null with a list: a slot for each kind, and an empty one at the end for new kinds. */
public final class ShelfHandler implements IItemHandler {
    private final DeepNullDockBlockEntity dock;
    private final MinecraftServer server;
    private final ItemStack docked;
    private final ShelfNullItem item;
    private final ShelfVault vault;
    private final @Nullable Direction side;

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
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.DEEP_NULL_DOCK.get(), ShelfHandler::of);
    }

    public static @Nullable IItemHandler of(DeepNullDockBlockEntity dock, @Nullable Direction side) {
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
        ShelfVault docked = ShelfVaults.peek(level.getServer(), dock.getStoredDeepNull());
        if (docked != null) {
            docked.shelf().tidy();
        }
        if (!dock.isAutoExportEnabled()) {
            return;
        }
        for (Direction side : Direction.values()) {
            DockSideMode mode = dock.getSideMode(side);
            if (!mode.pulls() && !mode.pushes()) {
                continue;
            }
            IItemHandler neighbour = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.relative(side), side.getOpposite());
            IItemHandler shelf = neighbour == null ? null : of(dock, null);
            if (shelf == null) {
                continue;
            }
            if (mode.pulls()) {
                Transfers.move(neighbour, shelf, dock.getTransferLimit());
            }
            if (mode.pushes()) {
                Transfers.move(shelf, neighbour, dock.getTransferLimit());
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
    public int getSlots() {
        return valid() ? shelf().slots() + 1 : 0;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        Shelf.Entry entry = valid() ? shelf().slot(slot) : null;
        return entry == null || entry.count() <= 0 ? ItemStack.EMPTY : entry.item().toStack(entry.count());
    }

    @Override
    public int getSlotLimit(int slot) {
        if (!valid()) {
            return 0;
        }
        Shelf.Entry entry = shelf().slot(slot);
        return entry == null ? item.room(vault, ItemKey.EMPTY) : entry.count() + item.room(vault, entry.item());
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        ItemKey key = ItemKey.of(stack);
        if (!valid() || key.isEmpty() || !item.accepts(vault, key)) {
            return false;
        }
        Shelf.Entry entry = shelf().slot(slot);
        return entry != null ? entry.item().equals(key) : shelf().count(key) == 0;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return isItemValid(slot, stack) ? insert(stack, simulate) : stack;
    }

    /** Puts a stack where its kind belongs. Returns what doesn't fit. */
    public ItemStack insert(ItemStack stack, boolean simulate) {
        ItemKey key = ItemKey.of(stack);
        if (!valid() || key.isEmpty() || !item.accepts(vault, key)) {
            return stack;
        }
        if (item.destroys(vault, key)) {
            return ItemStack.EMPTY;
        }
        int stored = Math.max(0, Math.min(stack.getCount(), item.room(vault, key)));
        if (stored > 0 && !simulate) {
            change(key, stored);
        }
        return stored == 0 ? stack : stack.copyWithCount(stack.getCount() - stored);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        Shelf.Entry entry = valid() ? shelf().slot(slot) : null;
        if (entry == null) {
            return ItemStack.EMPTY;
        }
        ItemKey key = entry.item();
        int taken = Math.min(Math.min(amount, entry.count()), key.toStack(1).getMaxStackSize());
        if (taken <= 0) {
            return ItemStack.EMPTY;
        }
        if (!simulate) {
            change(key, -taken);
        }
        return key.toStack(taken);
    }

    /** A kind that runs out keeps its slot until the dock's next tick, so slot numbers hold while a pipe works through them. */
    private void change(ItemKey key, int amount) {
        shelf().change(key, amount);
        if (ShelfVaults.save(server, docked, vault)) {
            dock.markStoredDeepNullChanged();
        }
    }
}
