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
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Lets pipes fill a docked DeskNull that makes books: enchanted books, which it takes apart, and plain books.
 * Nothing comes out this way, since making a book costs XP. An enchanted book also has to leave its plain book behind,
 * so without room for that it is refused.
 */
final class DeskHandler extends SnapshotJournal<DeskHandler.State> implements ResourceHandler<ItemResource> {
    private static final int ENCHANTED = 0;
    private static final int PLAIN = 1;

    record State(Map<ItemResource, Integer> enchantments, int plainBooks) {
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
    public int size() {
        return valid() ? 2 : 0;
    }

    @Override
    public ItemResource getResource(int index) {
        return index == PLAIN && getAmountAsLong(index) > 0 ? ItemResource.of(Items.BOOK) : ItemResource.EMPTY;
    }

    @Override
    public long getAmountAsLong(int index) {
        return index == PLAIN && valid() ? vault.desk().plainBooks() : 0L;
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        return valid() && (resource.isEmpty() || isValid(index, resource)) ? item.capacity() : 0L;
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        return valid() && !resource.isEmpty() && (index == ENCHANTED ? Books.isEnchantedBook(resource.toStack(1)) : Books.isPlainBook(resource.toStack(1)));
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        int room = item.capacity() - vault.desk().plainBooks();
        int stored = isValid(index, resource) ? Math.min(amount, room) : 0;
        if (stored <= 0) {
            return 0;
        }
        updateSnapshots(transaction);
        item.store(vault, resource.toStack(stored), stored);
        return stored;
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        return 0;
    }

    @Override
    protected State createSnapshot() {
        Map<ItemResource, Integer> enchantments = new HashMap<>();
        vault.shelf().entries().forEach(entry -> enchantments.put(entry.item(), entry.count()));
        return new State(enchantments, vault.desk().plainBooks());
    }

    @Override
    protected void revertToSnapshot(State before) {
        for (Shelf.Entry entry : vault.shelf().entries()) {
            vault.shelf().remove(entry.item(), entry.count() - before.enchantments.getOrDefault(entry.item(), 0));
        }
        vault.desk().setPlainBooks(before.plainBooks);
    }

    @Override
    protected void onRootCommit(State before) {
        if (ShelfVaults.save(server, docked, vault)) {
            dock.markStoredDeepNullChanged();
        }
    }
}
