package dev.deepdaddyttv.nullexpansion.depot;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.menu.VaultContainer;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** A DepotNull's screens: what it holds, its Filter Upgrade, and with that installed the filter's lists. */
public class DepotMenu extends ShelfMenu {
    public enum View { ITEMS, UPGRADE, FILTER }

    public static final int BUTTON_VIEW = 0;
    public static final int ROWS = 4;

    private final View view;
    private final int capacity;
    private final int ownSlots;

    public DepotMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readEnum(View.class), DeepNullTier.byId(buffer.readVarInt()), buffer.readVarInt(), buffer.readVarInt(),
                null, null, NullLayout.client());
    }

    private DepotMenu(int containerId, Inventory inventory, View view, DeepNullTier tier, int lockedSlot, int capacity, @Nullable NullPlace place,
                      @Nullable ShelfVault vault, NullLayout layout) {
        super(ModMenus.DEPOT_NULL.get(), containerId, inventory, tier, lockedSlot, place, vault, layout);
        this.view = view;
        this.capacity = capacity;
        int x = layout.storageX();
        if (view == View.UPGRADE) {
            addSlot(new UpgradeSlot(vault == null ? new SimpleContainer(1) : new UpgradeContainer(), x, top()));
        } else if (view == View.FILTER) {
            Container lists = vault == null ? new SimpleContainer(2 * ShelfVault.FILTER_SLOTS) : new FilterContainer();
            for (int slot = 0; slot < 2 * ShelfVault.FILTER_SLOTS; slot++) {
                addSlot(new FilterSlot(lists, slot, x + slot % ShelfVault.FILTER_SLOTS * layout.pitch(), listY(slot / ShelfVault.FILTER_SLOTS)));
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
        int capacity = NullExpansionConfig.DEPOT_CAPACITY.of(item.tier());
        player.openMenu(new SimpleMenuProvider((containerId, inventory, ignored) ->
                new DepotMenu(containerId, inventory, view, item.tier(), place.lockedSlot(), capacity, place, vault, NullLayout.LEGACY),
                stack.getHoverName()), buffer -> {
            buffer.writeEnum(view);
            buffer.writeVarInt(item.tier().ordinalId());
            buffer.writeVarInt(place.lockedSlot());
            buffer.writeVarInt(capacity);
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

    /** Where a filter list's row starts; its name goes above it. */
    public int listY(int list) {
        return top() + 12 + list * (layout().pitch() + 13);
    }

    public int inventoryY() {
        return switch (view) {
            case ITEMS -> gridY() + ROWS * layout().pitch() + 14;
            case UPGRADE -> top() + layout().pitch() + 12;
            case FILTER -> listY(1) + layout().pitch() + 14;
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

    public boolean hasFilter() {
        return view == View.FILTER || view == View.UPGRADE && getSlot(0).hasItem();
    }

    // ---- actions ----

    @Override
    public boolean clickMenuButton(Player clicker, int button) {
        if (clicker instanceof ServerPlayer serverPlayer && vault != null && button >= BUTTON_VIEW && button < BUTTON_VIEW + View.values().length) {
            View next = View.values()[button - BUTTON_VIEW];
            if (next != View.FILTER || DepotRules.isFilterUpgrade(vault.filterUpgrade())) {
                open(serverPlayer, place, next);
                return true;
            }
        }
        return false;
    }

    /** The filter's spaces only note an item; the player keeps it. */
    @Override
    public void clicked(int slotIndex, int button, ContainerInput input, Player clicker) {
        if (slotIndex >= 0 && slotIndex < slots.size() && slots.get(slotIndex) instanceof FilterSlot slot) {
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
        if (view == View.FILTER) {
            // Shift-click adds the item to Allowed.
            if (slots.subList(0, ownSlots).stream().noneMatch(entry -> ItemStack.isSameItem(entry.getItem(), stack))) {
                slots.subList(0, ShelfVault.FILTER_SLOTS).stream().filter(entry -> !entry.hasItem()).findFirst().ifPresent(entry -> entry.set(stack.copyWithCount(1)));
            }
            return ItemStack.EMPTY;
        }
        ItemStack original = stack.copy();
        if (!(index < ownSlots ? moveItemStackTo(stack, ownSlots, slots.size(), false) : moveItemStackTo(stack, 0, ownSlots, false))) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY, original);
        } else {
            slot.setChanged();
        }
        return original;
    }

    private final class UpgradeSlot extends Slot {
        private UpgradeSlot(Container container, int x, int y) {
            super(container, 0, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return DepotRules.isFilterUpgrade(stack) && tier().supportsFilterUpgrade();
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    public static final class FilterSlot extends Slot {
        private FilterSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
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

    private final class UpgradeContainer extends VaultContainer {
        private UpgradeContainer() {
            super(1, DepotMenu.this::save);
        }

        @Override
        public ItemStack getItem(int slot) {
            return vault.filterUpgrade();
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            vault.setFilterUpgrade(stack);
            setChanged();
        }
    }

    private final class FilterContainer extends VaultContainer {
        private FilterContainer() {
            super(2 * ShelfVault.FILTER_SLOTS, DepotMenu.this::save);
        }

        @Override
        public ItemStack getItem(int slot) {
            return (slot < ShelfVault.FILTER_SLOTS ? vault.allowed() : vault.blocked()).get(slot % ShelfVault.FILTER_SLOTS);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            (slot < ShelfVault.FILTER_SLOTS ? vault.allowed() : vault.blocked()).set(slot % ShelfVault.FILTER_SLOTS, stack);
            setChanged();
        }
    }
}
