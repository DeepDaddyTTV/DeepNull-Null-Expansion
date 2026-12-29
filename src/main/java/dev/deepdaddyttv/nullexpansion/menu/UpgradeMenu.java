package dev.deepdaddyttv.nullexpansion.menu;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.MenuOpening;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.depot.DepotMenu;
import dev.deepdaddyttv.nullexpansion.depot.DepotNullItem;
import dev.deepdaddyttv.nullexpansion.dex.DexNullItem;
import dev.deepdaddyttv.nullexpansion.dex.NetMode;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import dev.deepdaddyttv.nullexpansion.upgrade.UpgradableNull;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** The upgrades of any Null that takes some. They are read from the Null each time, since an Ender Upgrade switches what is in it. */
public class UpgradeMenu extends NullMenu {
    public static final int BUTTON_REOPEN = 0;
    public static final int BUTTON_NET = 1;
    public static final int BUTTON_LISTS = 2;
    /** The slots in a row, so that there is room for a button beside them. */
    private static final int COLUMNS = 5;

    private final Item item;
    private final List<NullUpgrade> upgrades;
    private final DataSlot netMode;

    public UpgradeMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, BuiltInRegistries.ITEM.byId(buffer.readVarInt()), buffer.readVarInt(), null, NullLayout.client());
    }

    private UpgradeMenu(int containerId, Inventory inventory, Item item, int lockedSlot, @Nullable NullPlace place, NullLayout layout) {
        super(ModMenus.UPGRADES.get(), containerId, inventory, item instanceof UpgradableNull known ? known.tier() : DeepNullTier.REDSTONE, lockedSlot, place, layout);
        this.item = item;
        this.upgrades = item instanceof UpgradableNull known ? known.shownUpgrades() : List.of();
        Container container = place == null ? new SimpleContainer(upgrades.size()) : new Installed();
        for (int slot = 0; slot < upgrades.size(); slot++) {
            addSlot(new UpgradeSlot(container, slot, layout.storageX() + slot % COLUMNS * layout.pitch(), top() + slot / COLUMNS * layout.pitch()));
        }
        addPlayerSlots(inventory, inventoryY());
        this.netMode = addDataSlot(place == null || !(item instanceof DexNullItem) ? DataSlot.standalone() : new DataSlot() {
            @Override
            public int get() {
                return DexNullItem.netMode(server(), place.stack()).ordinal();
            }

            @Override
            public void set(int value) {
            }
        });
    }

    public static void open(ServerPlayer player, NullPlace place) {
        ItemStack stack = place.stack();
        if (!(stack.getItem() instanceof UpgradableNull item)) {
            return;
        }
        // Gives a new Null its contents, so that the first upgrade has somewhere to go.
        item.contentsId(player.level().getServer(), stack);
        place.changed();
        MenuOpening.open(player, new SimpleMenuProvider((containerId, inventory, ignored) ->
                new UpgradeMenu(containerId, inventory, stack.getItem(), place.lockedSlot(), place, NullLayout.LEGACY), stack.getHoverName()), buffer -> {
            buffer.writeVarInt(BuiltInRegistries.ITEM.getId(stack.getItem()));
            buffer.writeVarInt(place.lockedSlot());
        });
    }

    // ---- layout ----

    public int top() {
        return layout().isLegacy() ? 20 : 18;
    }

    public int rows() {
        return Math.max(1, (upgrades.size() + COLUMNS - 1) / COLUMNS);
    }

    /** Where there is room beside the slots. */
    public int besideX() {
        return layout().storageX() + Math.min(COLUMNS, upgrades.size()) * layout().pitch() + 4;
    }

    public int inventoryY() {
        return top() + rows() * layout().pitch() + 12;
    }

    public int height() {
        return inventoryY() + 4 * layout().pitch() + (layout().isLegacy() ? 8 : 11);
    }

    // ---- state ----

    public List<NullUpgrade> upgrades() {
        return upgrades;
    }

    /** The Null's item, for its dock tabs. */
    public Item item() {
        return item;
    }

    @Override
    public boolean usesDockSides() {
        return usesDockSides(item);
    }

    public NetMode netMode() {
        return NetMode.values()[Math.floorMod(netMode.get(), NetMode.values().length)];
    }

    private MinecraftServer server() {
        return player.level().getServer();
    }

    private boolean isSameNull() {
        return place != null && place.stack().getItem() == item;
    }

    @Override
    public boolean clickMenuButton(Player clicker, int button) {
        if (!(clicker instanceof ServerPlayer user) || place == null || user.isSpectator() || !stillValid(user)) {
            return false;
        }
        if (button == BUTTON_REOPEN) {
            open(user, place);
        } else if (button == BUTTON_NET && item instanceof DexNullItem && has(NullUpgrade.NET)) {
            DexNullItem.nextNetMode(server(), place.stack());
            place.changed();
        } else if (button == BUTTON_LISTS && item instanceof DepotNullItem && (has(NullUpgrade.FILTER) || has(NullUpgrade.FUZZY))) {
            DepotMenu.open(user, place, DepotMenu.View.LISTS);
        } else {
            return false;
        }
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(mover)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem().copy();
        ItemStack original = stack.copy();
        boolean moved = index < upgrades.size() ? moveItemStackTo(stack, upgrades.size(), slots.size(), false) : moveItemStackTo(stack, 0, upgrades.size(), false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack, original);
        return original;
    }

    @Override
    public boolean stillValid(Player user) {
        return place == null || user.isAlive() && isSameNull() && place.reachable(user);
    }

    public final class UpgradeSlot extends Slot {
        private UpgradeSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y, Section.CONTAINER);
        }

        public NullUpgrade upgrade() {
            return upgrades.get(getContainerSlot());
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return ((UpgradableNull) item).takes(upgrade(), stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    /** The installed cards, straight from the Null. */
    private final class Installed extends VaultContainer {
        private Installed() {
            super(upgrades.size(), () -> {
            });
        }

        @Override
        public ItemStack getItem(int slot) {
            return isSameNull() ? ((UpgradableNull) item).upgrade(server(), place.stack(), upgrades.get(slot)) : ItemStack.EMPTY;
        }

        /** The card in here may be a copy, so taking some of it must go through {@link #setItem}. */
        @Override
        public ItemStack removeItem(int slot, int count) {
            return count <= 0 ? ItemStack.EMPTY : removeItemNoUpdate(slot);
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack taken = getItem(slot).copy();
            if (!taken.isEmpty()) {
                setItem(slot, ItemStack.EMPTY);
            }
            return taken;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (!isSameNull()) {
                // The Null is gone, so a card that was on its way in goes back to the player.
                player.getInventory().placeItemBackInInventory(stack.copy(), Prediction.SERVER_ONLY);
                return;
            }
            ((UpgradableNull) item).setUpgrade(server(), place.stack(), upgrades.get(slot), stack);
            place.changed();
            if (place instanceof NullPlace.Docked docked) {
                docked.dock().invalidateCapabilities();
            }
        }
    }
}
