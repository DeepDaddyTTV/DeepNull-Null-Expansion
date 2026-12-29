package dev.deepdaddyttv.nullexpansion.desk;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.nullexpansion.shelf.Shelf;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfHandler;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import dev.deepdaddyttv.nullexpansion.shelf.SlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Lets pipes fill a docked DeskNull that makes books: enchanted books, which it takes apart, and plain books.
 * Nothing comes out this way, since making a book costs XP. An enchanted book also has to leave its plain book behind,
 * so without room for that it is refused.
 */
final class DeskHandler extends SlotStorage<ItemVariant, DeskHandler.State> {
    private static final int ENCHANTED = 0;
    private static final int PLAIN = 1;

    record State(Map<ItemVariant, Integer> enchantments, int plainBooks) {
    }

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

    @Override
    public int getSlotCount() {
        return valid() ? 2 : 0;
    }

    @Override
    protected ItemVariant resource(int index) {
        return index == PLAIN && amount(index) > 0 ? ItemVariant.of(Items.BOOK) : ItemVariant.blank();
    }

    @Override
    protected long amount(int index) {
        return index == PLAIN && valid() ? vault.desk().plainBooks() : 0L;
    }

    @Override
    protected long capacity(int index) {
        return valid() ? item.capacity() : 0L;
    }

    private boolean isValid(int index, ItemVariant resource) {
        return valid() && !resource.isBlank() && (index == ENCHANTED ? Books.isEnchantedBook(resource.toStack(1)) : Books.isPlainBook(resource.toStack(1)));
    }

    @Override
    protected long insert(int index, ItemVariant resource, long amount, TransactionContext transaction) {
        int room = item.capacity() - vault.desk().plainBooks();
        int stored = isValid(index, resource) ? (int) Math.min(amount, room) : 0;
        if (stored <= 0) {
            return 0;
        }
        updateSnapshots(transaction);
        item.store(vault, resource.toStack(stored), stored);
        return stored;
    }

    @Override
    protected long extract(int index, ItemVariant resource, long amount, TransactionContext transaction) {
        return 0;
    }

    @Override
    protected State createSnapshot() {
        Map<ItemVariant, Integer> enchantments = new HashMap<>();
        vault.shelf().entries().forEach(entry -> enchantments.put(entry.item(), entry.count()));
        return new State(enchantments, vault.desk().plainBooks());
    }

    @Override
    protected void readSnapshot(State before) {
        for (Shelf.Entry entry : vault.shelf().entries()) {
            vault.shelf().remove(entry.item(), entry.count() - before.enchantments.getOrDefault(entry.item(), 0));
        }
        vault.desk().setPlainBooks(before.plainBooks);
    }

    @Override
    protected void onFinalCommit() {
        if (ShelfVaults.save(server, docked, vault)) {
            dock.markStoredDeepNullChanged();
        }
    }
}
