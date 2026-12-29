package dev.deepdaddyttv.nullexpansion.desk;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfHandler;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Lets pipes fill a docked DeskNull that makes books: enchanted books, which it takes apart, and plain books.
 * Nothing comes out this way, since making a book costs XP. An enchanted book also has to leave its plain book behind,
 * so without room for that it is refused.
 */
final class DeskHandler implements IItemHandler {
    private static final int ENCHANTED = 0;
    private static final int PLAIN = 1;

    private final DeepNullDockBlockEntity dock;
    private final MinecraftServer server;
    private final ItemStack docked;
    private final DeskNullItem item;
    private final ShelfVault vault;
    private final @Nullable Direction side;

    DeskHandler(DeepNullDockBlockEntity dock, MinecraftServer server, ItemStack docked, DeskNullItem item, ShelfVault vault, @Nullable Direction side) {
        this.dock = dock;
        this.server = server;
        this.docked = docked;
        this.item = item;
        this.vault = vault;
        this.side = side;
    }

    private boolean valid() {
        return ShelfHandler.stillDocked(dock, docked, side);
    }

    private int room() {
        return valid() ? Math.max(0, item.capacity() - vault.desk().plainBooks()) : 0;
    }

    @Override
    public int getSlots() {
        return valid() ? 2 : 0;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        int books = slot == PLAIN && valid() ? vault.desk().plainBooks() : 0;
        return books > 0 ? new ItemStack(Items.BOOK, books) : ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return valid() ? item.capacity() : 0;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return valid() && !stack.isEmpty() && (slot == ENCHANTED ? Books.isEnchantedBook(stack) : Books.isPlainBook(stack));
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        int stored = isItemValid(slot, stack) ? Math.min(stack.getCount(), room()) : 0;
        if (stored <= 0) {
            return stack;
        }
        if (!simulate) {
            item.store(vault, stack.copyWithCount(stored), stored);
            if (ShelfVaults.save(server, docked, vault)) {
                dock.markStoredDeepNullChanged();
            }
        }
        return stack.copyWithCount(stack.getCount() - stored);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }
}
