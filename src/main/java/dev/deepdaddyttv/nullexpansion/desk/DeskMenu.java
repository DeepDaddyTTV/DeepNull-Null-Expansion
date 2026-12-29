package dev.deepdaddyttv.nullexpansion.desk;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.MenuOpening;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.menu.VaultContainer;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import dev.deepdaddyttv.nullexpansion.shelf.Shelf;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** A DeskNull's screen: the books it holds up to Gold, and from Diamond its enchantments and the next book to make from them. */
public class DeskMenu extends ShelfMenu {
    public static final int BUTTON_REOPEN = 0;
    public static final int BUTTON_WITHDRAW = 1;
    public static final int ROWS = 5;
    private static final int MAX_CHOICES = 10;
    private static final int PLAIN = 0;
    private static final int FINISHED = 1;

    private final int capacity;
    private final int costPerLevel;

    public DeskMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, DeepNullTier.byId(buffer.readVarInt()), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                null, null, NullLayout.client());
    }

    private DeskMenu(int containerId, Inventory inventory, DeepNullTier tier, int lockedSlot, int capacity, int costPerLevel, @Nullable NullPlace place,
                     @Nullable ShelfVault vault, NullLayout layout) {
        super(ModMenus.DESK_NULL.get(), containerId, inventory, tier, lockedSlot, place, vault, layout);
        this.capacity = capacity;
        this.costPerLevel = costPerLevel;
        if (makesBooks()) {
            Container books = vault == null ? new ClientBooks() : new VaultBooks();
            addSlot(new PlainSlot(books, detailX() + 1, slotY()));
            addSlot(new FinishedSlot(books, detailX() + (layout.isLegacy() ? 47 : 43), slotY()));
        }
        addPlayerSlots(inventory, inventoryX(), inventoryY());
    }

    static void open(ServerPlayer player, NullPlace place) {
        ItemStack stack = place.stack();
        if (!(stack.getItem() instanceof DeskNullItem item)) {
            return;
        }
        ShelfVault vault = ShelfVaults.open(player.level().getServer(), stack);
        place.changed();
        int cost = NullExpansionConfig.DESK_COST.get();
        MenuOpening.open(player, new SimpleMenuProvider((containerId, inventory, ignored) ->
                new DeskMenu(containerId, inventory, item.tier(), place.lockedSlot(), item.capacity(), cost, place, vault, NullLayout.LEGACY),
                stack.getHoverName()), buffer -> {
            buffer.writeVarInt(item.tier().ordinalId());
            buffer.writeVarInt(place.lockedSlot());
            buffer.writeVarInt(item.capacity());
            buffer.writeVarInt(cost);
        });
    }

    public boolean makesBooks() {
        return DeskNullItem.makesBooks(tier());
    }

    // ---- layout ----

    public int width() {
        return makesBooks() ? layout().isLegacy() ? 288 : 256 : layout().width(false) + (layout().isLegacy() ? 13 : 12);
    }

    /** Where the list's first row starts, below the search box. */
    public int gridY() {
        return layout().isLegacy() ? 38 : 35;
    }

    public int rowHeight() {
        return !makesBooks() ? 18 : layout().isLegacy() ? 21 : 19;
    }

    /** Where the side for the new book starts. */
    public int detailX() {
        return layout().isLegacy() ? 168 : 149;
    }

    public int slotY() {
        return layout().isLegacy() ? 101 : 91;
    }

    public int inventoryX() {
        return !makesBooks() ? layout().storageX() : layout().isLegacy() ? 51 : 47;
    }

    public int inventoryY() {
        return gridY() + ROWS * rowHeight() + 14;
    }

    // ---- state ----

    /** Enchanted books up to Gold, plain books from Diamond. */
    public int capacity() {
        return capacity;
    }

    /** An enchantment on the new book. */
    public record Choice(ShelfView view, Holder<Enchantment> enchantment, int level) {
    }

    /** The client learns the choices from each enchantment's note: the place in the list, and the level in the lowest 8 bits. */
    @Override
    protected int note(Shelf.Entry entry) {
        if (!makesBooks()) {
            return 0;
        }
        int level = vault.desk().chosen().getOrDefault(entry.item(), 0);
        return level == 0 ? 0 : new ArrayList<>(vault.desk().chosen().keySet()).indexOf(entry.item()) << 8 | level;
    }

    public List<Choice> choices() {
        return views().stream().filter(view -> view.note() != 0).sorted(Comparator.comparingInt(ShelfView::note))
                .map(view -> new Choice(view, Books.enchantment(view.item()), view.note() & 0xFF)).toList();
    }

    /** Making a book is about the chosen enchantments. */
    @Override
    protected int subject() {
        int chosen = 0;
        if (vault == null) {
            for (Choice choice : choices()) {
                chosen = 31 * chosen + choice.view.id() * 256 + choice.level;
            }
        } else {
            for (var choice : vault.desk().chosen().entrySet()) {
                Shelf.Entry entry = vault.shelf().entry(choice.getKey());
                chosen = entry == null ? chosen : 31 * chosen + entry.id() * 256 + choice.getValue();
            }
        }
        return chosen;
    }

    public long cost() {
        return choices().stream().mapToLong(choice -> Books.cost(choice.enchantment, choice.level, costPerLevel)).sum();
    }

    // ---- actions ----

    @Override
    public void click(int entryId, Click click) {
        if (!makesBooks()) {
            if (click != Click.RAISE && click != Click.LOWER) {
                super.click(entryId, click);
            }
            return;
        }
        boolean deposit = click == Click.PICKUP || click == Click.PICKUP_HALF;
        if (deposit) {
            if (!getCarried().isEmpty()) {
                super.click(-1, click);
                handBackBooks();
            }
            return;
        }
        Shelf.Entry entry = vault == null || !stillValid(player) || player.isSpectator() ? null : vault.shelf().entry(entryId);
        if (entry == null) {
            return;
        }
        var chosen = vault.desk().chosen();
        Holder<Enchantment> enchantment = Books.enchantment(entry.item().toStack(1));
        int highest = Books.highestLevel(enchantment, entry.count());
        int level = chosen.getOrDefault(entry.item(), 0);
        if (click == Click.RAISE && level > 0) {
            chosen.put(entry.item(), Math.min(highest, level + 1));
        } else if (click == Click.LOWER && level > 1) {
            chosen.put(entry.item(), level - 1);
        } else if (level > 0) {
            if (click != Click.RAISE) {
                chosen.remove(entry.item());
            }
        } else if (click == Click.SELECT && chosen.size() < MAX_CHOICES
                && Books.clash(enchantment, chosen.keySet().stream().map(key -> Books.enchantment(key.toStack(1)))) == null) {
            chosen.put(entry.item(), highest);
        }
        vault.shelf().changed();
    }

    /** The plain books of enchanted books that no longer fit go to the player. */
    private void handBackBooks() {
        int extra = vault == null ? 0 : vault.desk().plainBooks() - capacity;
        if (extra > 0) {
            vault.desk().setPlainBooks(capacity);
            for (int left = extra; left > 0; left -= 64) {
                player.getInventory().placeItemBackInInventory(new ItemStack(Items.BOOK, Math.min(64, left)), Prediction.SERVER_ONLY);
            }
            save();
        }
    }

    @Override
    public boolean clickMenuButton(Player clicker, int sent) {
        if (!(clicker instanceof ServerPlayer serverPlayer) || vault == null || serverPlayer.isSpectator() || !stillValid(clicker)) {
            return false;
        }
        int button = button(sent);
        if (button == BUTTON_REOPEN) {
            open(serverPlayer, place);
            return true;
        }
        return button == BUTTON_WITHDRAW && isCurrent(sent) && makesBooks() && withdraw(serverPlayer);
    }

    private boolean withdraw(ServerPlayer payer) {
        Desk desk = vault.desk();
        desk.fitChoices(vault.shelf());
        if (desk.chosen().isEmpty() || desk.plainBooks() < 1 || !desk.finished().isEmpty()) {
            return false;
        }
        ItemEnchantments.Mutable enchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        long cost = 0;
        for (var choice : desk.chosen().entrySet()) {
            Holder<Enchantment> enchantment = Books.enchantment(choice.getKey().toStack(1));
            enchantments.set(enchantment, choice.getValue());
            cost += Books.cost(enchantment, choice.getValue(), costPerLevel);
        }
        if (!CarriedXp.spend(payer, cost)) {
            return false;
        }
        desk.chosen().forEach((key, level) -> vault.shelf().remove(key, Books.worth(level)));
        desk.setPlainBooks(desk.plainBooks() - 1);
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        EnchantmentHelper.setEnchantments(book, enchantments.toImmutable());
        desk.setFinished(book);
        desk.fitChoices(vault.shelf());
        vault.shelf().changed();
        save();
        return true;
    }

    @Override
    protected boolean showsList() {
        return true;
    }

    @Override
    protected int playerSlotsStart() {
        return makesBooks() ? 2 : 0;
    }

    @Override
    public void clicked(int slotIndex, int button, ContainerInput input, Player clicker) {
        if (makesBooks() && slotIndex == PLAIN) {
            // The slot holds more than a stack, which swapping and dropping all don't expect.
            if (input == ContainerInput.SWAP || input == ContainerInput.THROW && button != 0) {
                return;
            }
            // An enchanted book put in here is stored like any other.
            if (input == ContainerInput.PICKUP && getCarried().is(Items.ENCHANTED_BOOK)) {
                click(-1, button == 0 ? Click.PICKUP : Click.PICKUP_HALF);
                return;
            }
        }
        super.clicked(slotIndex, button, input, clicker);
    }

    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        if (index >= playerSlotsStart()) {
            super.quickMoveStack(mover, index);
            if (makesBooks()) {
                handBackBooks();
            }
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem().copyWithCount(Math.min(64, slot.getItem().getCount()));
        int before = stack.getCount();
        if (stillValid(mover) && moveItemStackTo(stack, playerSlotsStart(), slots.size(), true)) {
            slot.remove(before - stack.getCount());
        }
        return ItemStack.EMPTY;
    }

    private final class PlainSlot extends Slot {
        private PlainSlot(Container container, int x, int y) {
            super(container, PLAIN, x, y, Section.INPUT);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return Books.isPlainBook(stack);
        }

        @Override
        public int getMaxStackSize() {
            return capacity;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return capacity;
        }

        /** One stack at a time, whatever is asked for. */
        @Override
        public ItemStack remove(int amount) {
            return super.remove(Math.min(amount, 64));
        }
    }

    private static final class FinishedSlot extends Slot {
        private FinishedSlot(Container container, int x, int y) {
            super(container, FINISHED, x, y, Section.RESULT);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    /** The client's copy of the two slots. */
    private static final class ClientBooks extends SimpleContainer {
        private ClientBooks() {
            super(2);
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return Integer.MAX_VALUE;
        }
    }

    private final class VaultBooks extends VaultContainer {
        private VaultBooks() {
            super(2, DeskMenu.this::save);
        }

        @Override
        public ItemStack getItem(int slot) {
            return slot == FINISHED ? vault.desk().finished() : vault.desk().plainBooks() == 0 ? ItemStack.EMPTY : new ItemStack(Items.BOOK, vault.desk().plainBooks());
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot == FINISHED) {
                vault.desk().setFinished(stack);
            } else {
                vault.desk().setPlainBooks(stack.getCount());
            }
            setChanged();
        }

        @Override
        public ItemStack removeItem(int slot, int count) {
            if (slot == FINISHED) {
                return super.removeItem(slot, count);
            }
            int taken = Math.min(count, vault.desk().plainBooks());
            vault.desk().setPlainBooks(vault.desk().plainBooks() - taken);
            setChanged();
            return taken <= 0 ? ItemStack.EMPTY : new ItemStack(Items.BOOK, taken);
        }
    }
}
