package dev.deepdaddyttv.nullexpansion.depot;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.MenuOpening;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.menu.VaultContainer;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A DepotNull's screens: what it holds, and the lists of its Filter and Fuzzy Upgrades. */
public class DepotMenu extends ShelfMenu {
    public enum View { ITEMS, LISTS }

    public static final int BUTTON_VIEW = 0;
    public static final int ROWS = 4;

    private final View view;
    private final int capacity;
    /** The lists shown: 0 is allowed, 1 blocked and 2 destroyed. */
    private final List<Integer> lists;
    private final int ownSlots;

    public DepotMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readEnum(View.class), DeepNullTier.byId(buffer.readVarInt()), buffer.readVarInt(), buffer.readVarInt(),
                buffer.readBoolean(), buffer.readBoolean(), null, null, NullLayout.client());
    }

    private DepotMenu(int containerId, Inventory inventory, View view, DeepNullTier tier, int lockedSlot, int capacity, boolean filter, boolean fuzzy, @Nullable NullPlace place,
                      @Nullable ShelfVault vault, NullLayout layout) {
        super(ModMenus.DEPOT_NULL.get(), containerId, inventory, tier, lockedSlot, place, vault, layout);
        this.view = view;
        this.capacity = capacity;
        this.lists = view == View.ITEMS ? List.of() : filter ? fuzzy ? List.of(0, 1, 2) : List.of(0, 1) : List.of(2);
        Container items = vault == null ? new SimpleContainer(3 * ShelfVault.FILTER_SLOTS) : new ListContainer();
        for (int row = 0; row < lists.size(); row++) {
            for (int slot = 0; slot < ShelfVault.FILTER_SLOTS; slot++) {
                addSlot(new ListSlot(items, lists.get(row) * ShelfVault.FILTER_SLOTS + slot, layout.storageX() + slot * layout.pitch(), listY(row)));
            }
        }
        this.ownSlots = slots.size();
        addPlayerSlots(inventory, inventoryY());
    }

    public static void open(ServerPlayer player, NullPlace place, View view) {
        ItemStack stack = place.stack();
        if (!(stack.getItem() instanceof DepotNullItem item)) {
            return;
        }
        ShelfVault vault = ShelfVaults.open(player.level().getServer(), stack);
        place.changed();
        boolean filter = item.supports(NullUpgrade.FILTER) && vault.upgrades().has(NullUpgrade.FILTER);
        boolean fuzzy = item.supports(NullUpgrade.FUZZY) && vault.upgrades().has(NullUpgrade.FUZZY);
        if (view == View.LISTS && !filter && !fuzzy) {
            return;
        }
        int capacity = NullExpansionConfig.DEPOT_CAPACITY.of(item.tier());
        MenuOpening.open(player, new SimpleMenuProvider((containerId, inventory, ignored) ->
                new DepotMenu(containerId, inventory, view, item.tier(), place.lockedSlot(), capacity, filter, fuzzy, place, vault, NullLayout.LEGACY),
                stack.getHoverName()), buffer -> {
            buffer.writeEnum(view);
            buffer.writeVarInt(item.tier().ordinalId());
            buffer.writeVarInt(place.lockedSlot());
            buffer.writeVarInt(capacity);
            buffer.writeBoolean(filter);
            buffer.writeBoolean(fuzzy);
        });
    }

    // ---- layout ----

    private int top() {
        return layout().isLegacy() ? 20 : 18;
    }

    /** Where the list's first row starts, below the search box. */
    public int gridY() {
        return layout().isLegacy() ? 38 : 35;
    }

    /** Where the row of a list starts; its name goes above it. */
    public int listY(int row) {
        return top() + 12 + row * (layout().pitch() + 13);
    }

    public int inventoryY() {
        return switch (view) {
            case ITEMS -> gridY() + ROWS * layout().pitch() + 14;
            case LISTS -> listY(lists.size() - 1) + layout().pitch() + 14;
        };
    }

    // ---- state ----

    public View view() {
        return view;
    }

    /** How many items this DepotNull holds in total, from the server's config. */
    public int capacity() {
        return capacity;
    }

    @Override
    protected boolean showsList() {
        return view == View.ITEMS;
    }

    public List<Integer> lists() {
        return lists;
    }

    // ---- actions ----

    @Override
    public boolean clickMenuButton(Player clicker, int button) {
        if (clicker instanceof ServerPlayer serverPlayer && vault != null && button >= BUTTON_VIEW && button < BUTTON_VIEW + View.values().length) {
            open(serverPlayer, place, View.values()[button - BUTTON_VIEW]);
            return true;
        }
        return false;
    }

    /** The lists only note an item; the player keeps it. */
    @Override
    public void clicked(int slotIndex, int button, ContainerInput input, Player clicker) {
        if (slotIndex >= 0 && slotIndex < slots.size() && slots.get(slotIndex) instanceof ListSlot slot) {
            if (input == ContainerInput.PICKUP) {
                slot.set(button == 1 ? ItemStack.EMPTY : getCarried().copyWithCount(Math.min(1, getCarried().getCount())));
            }
            return;
        }
        super.clicked(slotIndex, button, input, clicker);
    }

    @Override
    protected int playerSlotsStart() {
        return ownSlots;
    }

    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        if (view == View.ITEMS) {
            return super.quickMoveStack(mover, index);
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(mover)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        // Shift-click adds the item to the first list.
        if (slots.subList(0, ownSlots).stream().noneMatch(entry -> ItemStack.isSameItem(entry.getItem(), stack))) {
            slots.subList(0, ShelfVault.FILTER_SLOTS).stream().filter(entry -> !entry.hasItem()).findFirst().ifPresent(entry -> entry.set(stack.copyWithCount(1)));
        }
        return ItemStack.EMPTY;
    }

    public static final class ListSlot extends Slot {
        private ListSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y, Section.CONTAINER);
        }

        /** 0 is allowed, 1 blocked and 2 destroyed. */
        public int list() {
            return getContainerSlot() / ShelfVault.FILTER_SLOTS;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player user) {
            return false;
        }
    }

    private final class ListContainer extends VaultContainer {
        private ListContainer() {
            super(3 * ShelfVault.FILTER_SLOTS, DepotMenu.this::save);
        }

        private List<ItemStack> list(int slot) {
            return switch (slot / ShelfVault.FILTER_SLOTS) {
                case 0 -> vault.allowed();
                case 1 -> vault.blocked();
                default -> vault.destroyed();
            };
        }

        @Override
        public ItemStack getItem(int slot) {
            return list(slot).get(slot % ShelfVault.FILTER_SLOTS);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            list(slot).set(slot % ShelfVault.FILTER_SLOTS, stack);
            setChanged();
        }
    }
}
