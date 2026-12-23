package dev.deepdaddyttv.nullexpansion.drip;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A DripNull's screen. The loadout view shows one loadout at a time; while that loadout is worn its slots are the
 * player's own, so gear changed here changes on the player and the other way round.
 */
public class DripMenu extends AbstractContainerMenu {
    public enum View {
        LOADOUT(0), RETURNED(3), UPGRADE(1);

        /** Rows of storage slots above the player's inventory; the loadout view has its own arrangement. */
        private final int rows;

        View(int rows) {
            this.rows = rows;
        }
    }

    // Menu buttons
    public static final int BUTTON_SELECT = 0;
    public static final int BUTTON_PART = 10;
    public static final int BUTTON_WEAR = 20;
    public static final int BUTTON_VIEW = 30;
    public static final int BUTTON_TAKE_ALL = 40;

    // Synced values
    private static final int DATA_SELECTED = 0;
    private static final int DATA_WORN = 1;
    private static final int DATA_PARTS = 2;
    private static final int DATA_SECONDS = 3;
    private static final int DATA_INVENTORY_STACKS = 4;
    private static final int DATA_RETURNED = 5;
    private static final int DATA_EMPTY = 6;
    private static final int DATA_COUNT = 7;

    /** The loadout view's slots in order: head to feet, offhand, then the hotbar. */
    public static final int OFFHAND_SLOT = 4;
    public static final int HOTBAR_START = 5;
    public static final int LOADOUT_SLOTS = 14;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Identifier[] ARMOR_ICONS = {InventoryMenu.EMPTY_ARMOR_SLOT_HELMET, InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE,
            InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS, InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS};

    private final Player player;
    private final View view;
    private final DeepNullTier tier;
    private final int nullSlot;
    private final @Nullable DripVault vault;
    private final ContainerData data;
    private final List<String> names;
    private final NullLayout layout;
    private final int storageSlots;

    public DripMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readEnum(View.class), DeepNullTier.byId(buffer.readVarInt()), buffer.readVarInt(), null,
                buffer.readList(input -> input.readUtf()), NullLayout.client());
    }

    private DripMenu(int containerId, Inventory inventory, View view, DeepNullTier tier, int nullSlot, @Nullable DripVault vault,
                     List<String> names, NullLayout layout) {
        super(ModMenus.DRIP_NULL.get(), containerId);
        this.player = inventory.player;
        this.view = view;
        this.tier = tier;
        this.nullSlot = nullSlot;
        this.vault = vault;
        this.names = new ArrayList<>(names);
        this.layout = layout;
        this.data = vault == null ? new SimpleContainerData(DATA_COUNT) : new VaultData();
        addDataSlots(data);
        int pitch = layout.pitch();
        int x = layout.storageX();
        switch (view) {
            case LOADOUT -> {
                Container container = vault == null ? new SimpleContainer(LOADOUT_SLOTS) : new LoadoutContainer();
                for (int i = 0; i < ARMOR.length; i++) {
                    addSlot(new LoadoutSlot(container, i, x, storageY() + i * pitch));
                }
                addSlot(new LoadoutSlot(container, OFFHAND_SLOT, offhandX(), storageY() + 3 * pitch));
                for (int i = 0; i < 9; i++) {
                    addSlot(new LoadoutSlot(container, HOTBAR_START + i, x + i * pitch, storageY() + 4 * pitch + 2));
                }
            }
            case RETURNED -> {
                Container container = vault == null ? new SimpleContainer(DripVault.RETURNED_SLOTS) : new ReturnedContainer();
                for (int i = 0; i < DripVault.RETURNED_SLOTS; i++) {
                    addSlot(new Slot(container, i, x + i % 9 * pitch, storageY() + i / 9 * pitch) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return false;
                        }
                    });
                }
            }
            case UPGRADE -> addSlot(new Slot(vault == null ? new SimpleContainer(1) : new UpgradeContainer(), 0, x, storageY()) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return stack.is(ModItems.DRIP_MEND_UPGRADE.get());
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
        }
        this.storageSlots = slots.size();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new PlayerSlot(inventory, 9 + row * 9 + column, x + column * pitch, inventoryY() + row * pitch));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new PlayerSlot(inventory, column, x + column * pitch, inventoryY() + 3 * pitch + 4));
        }
    }

    public static void open(ServerPlayer player, int nullSlot, View view) {
        ItemStack stack = player.getInventory().getItem(nullSlot);
        DripVault vault = DripVaults.open(player, stack);
        if (vault == null) {
            return;
        }
        DeepNullTier tier = ((DripNullItem) stack.getItem()).tier();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < ((DripNullItem) stack.getItem()).loadouts(); i++) {
            names.add(vault.loadout(i).name());
        }
        // Slot positions only matter on the client, which picks them from its own theme.
        player.openMenu(new SimpleMenuProvider((containerId, inventory, ignored) ->
                new DripMenu(containerId, inventory, view, tier, nullSlot, vault, names, NullLayout.LEGACY), stack.getHoverName()), buffer -> {
            buffer.writeEnum(view);
            buffer.writeVarInt(tier.ordinalId());
            buffer.writeVarInt(nullSlot);
            buffer.writeCollection(names, (output, name) -> output.writeUtf(name));
        });
    }

    // ---- layout ----

    public NullLayout layout() {
        return layout;
    }

    private int storageY() {
        return layout.isLegacy() ? 20 : 18;
    }

    public int offhandX() {
        return layout.storageX() + (layout.isLegacy() ? 76 : 66);
    }

    public int inventoryY() {
        return view == View.LOADOUT ? storageY() + 5 * layout.pitch() + (layout.isLegacy() ? 14 : 15)
                : storageY() + view.rows * layout.pitch() + 12;
    }

    public int height() {
        return inventoryY() + 4 * layout.pitch() + (layout.isLegacy() ? 5 : 7);
    }

    // ---- state ----

    public View view() {
        return view;
    }

    public DeepNullTier tier() {
        return tier;
    }

    public int loadouts() {
        return names.size();
    }

    public int selected() {
        return data.get(DATA_SELECTED);
    }

    public int worn() {
        return data.get(DATA_WORN);
    }

    public int secondsLeft() {
        return data.get(DATA_SECONDS);
    }

    public int storedInventoryStacks() {
        return data.get(DATA_INVENTORY_STACKS);
    }

    public int returnedStacks() {
        return data.get(DATA_RETURNED);
    }

    /** The selected loadout holds nothing it could put on the player. */
    public boolean selectedIsEmpty() {
        return data.get(DATA_EMPTY) != 0;
    }

    public boolean covers(Loadout.Part part) {
        return (data.get(DATA_PARTS) & part.bit()) != 0;
    }

    public String name(int index) {
        return names.get(index);
    }

    public void rename(int index, String name) {
        if (index < 0 || index >= names.size()) {
            return;
        }
        names.set(index, name);
        if (vault != null) {
            vault.loadout(index).rename(name);
            save();
        }
    }

    ItemStack nullStack() {
        return player.getInventory().getItem(nullSlot);
    }

    /** True while the shown loadout's slot is the player's own slot. */
    private boolean isLive(int inventorySlot) {
        return selected() == worn() && covers(Loadout.Part.of(inventorySlot));
    }

    private void save() {
        // The slot can hold something else by the time an old screen closes; that must not get this vault's ID.
        if (player instanceof ServerPlayer serverPlayer && holdsThisVault()) {
            DripVaults.save(serverPlayer, nullStack(), vault);
        }
    }

    private boolean holdsThisVault() {
        DripLink link = nullStack().get(ModComponents.DRIP_LINK.get());
        return vault != null && link != null && link.id().equals(vault.id());
    }

    /** The player inventory slot behind one of the loadout view's slots. */
    public static int inventorySlot(int menuSlot) {
        return menuSlot < OFFHAND_SLOT ? 39 - menuSlot : menuSlot == OFFHAND_SLOT ? Inventory.SLOT_OFFHAND : menuSlot - HOTBAR_START;
    }

    // ---- actions ----

    @Override
    public boolean clickMenuButton(Player clicker, int button) {
        if (!(clicker instanceof ServerPlayer serverPlayer) || vault == null) {
            return false;
        }
        if (button >= BUTTON_SELECT && button < BUTTON_SELECT + names.size()) {
            DripTimer.cancel(clicker);
            vault.select(button - BUTTON_SELECT);
            save();
            return true;
        }
        if (button >= BUTTON_PART && button < BUTTON_PART + Loadout.Part.values().length) {
            report(serverPlayer, DripSwap.togglePart(serverPlayer, vault, vault.selected(), Loadout.Part.values()[button - BUTTON_PART]));
            save();
            return true;
        }
        if (button >= BUTTON_VIEW && button < BUTTON_VIEW + View.values().length) {
            DripTimer.cancel(clicker);
            open(serverPlayer, nullSlot, View.values()[button - BUTTON_VIEW]);
            return true;
        }
        if (button == BUTTON_TAKE_ALL) {
            DripSwap.takeAllReturned(serverPlayer, vault);
            save();
            return true;
        }
        if (button == BUTTON_WEAR) {
            if (DripTimer.cancel(clicker)) {
                return true;
            }
            if (vault.worn() < 0 && vault.loadout(vault.selected()).hasNothingToWear()) {
                // Nothing moves: the gear already on the player becomes this loadout, so there is nothing to wait for.
                report(serverPlayer, DripSwap.toggleSelected(serverPlayer, vault));
                save();
            } else {
                DripTimer.start(serverPlayer, vault, false);
            }
            return true;
        }
        return false;
    }

    private static void report(ServerPlayer player, DripSwap.Result result) {
        if (!result.message().getString().isEmpty()) {
            player.sendOverlayMessage(result.message());
        }
    }

    @Override
    public void clicked(int slotIndex, int button, ContainerInput input, Player clicker) {
        if (input == ContainerInput.SWAP && button == nullSlot) {
            return;
        }
        super.clicked(slotIndex, button, input, clicker);
    }

    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int mainEnd = storageSlots + 27;
        boolean moved;
        if (index < storageSlots) {
            // A worn loadout's hotbar slots are also the player's hotbar slots below, so those are not a destination.
            boolean live = view == View.LOADOUT && isLive(inventorySlot(index));
            moved = moveItemStackTo(stack, storageSlots, live ? mainEnd : slots.size(), false);
        } else if (view == View.LOADOUT) {
            boolean fromHotbar = index >= mainEnd;
            moved = moveItemStackTo(stack, 0, HOTBAR_START, false)
                    || !(fromHotbar && isLive(0)) && moveItemStackTo(stack, HOTBAR_START, LOADOUT_SLOTS, false)
                    || fromHotbar && moveItemStackTo(stack, storageSlots, mainEnd, false);
        } else {
            moved = moveItemStackTo(stack, 0, storageSlots, false);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY, original);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (player instanceof ServerPlayer) {
            // Armor and offhand are not among this menu's player slots; the player's own menu tells the client.
            player.inventoryMenu.broadcastChanges();
        }
    }

    @Override
    public void removed(Player closer) {
        super.removed(closer);
        save();
    }

    @Override
    public boolean stillValid(Player user) {
        return vault == null || user.isAlive() && holdsThisVault();
    }

    private final class VaultData implements ContainerData {
        @Override
        public int get(int index) {
            Loadout loadout = vault.loadout(vault.selected());
            return switch (index) {
                case DATA_SELECTED -> vault.selected();
                case DATA_WORN -> vault.worn();
                case DATA_PARTS -> loadout.parts();
                case DATA_SECONDS -> DripTimer.secondsLeft(player);
                case DATA_INVENTORY_STACKS -> loadout.storedInventoryStacks();
                case DATA_RETURNED -> vault.returnedStacks();
                case DATA_EMPTY -> loadout.hasNothingToWear() ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    }

    /** The player's inventory. The DripNull itself stays put while its screen is open. */
    private final class PlayerSlot extends Slot {
        private PlayerSlot(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean mayPickup(Player user) {
            return getContainerSlot() != nullSlot;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return getContainerSlot() != nullSlot;
        }
    }

    private final class LoadoutSlot extends Slot {
        private final int inventorySlot;

        private LoadoutSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
            this.inventorySlot = inventorySlot(index);
        }

        private @Nullable EquipmentSlot equipmentSlot() {
            return index < OFFHAND_SLOT ? ARMOR[index] : index == OFFHAND_SLOT ? EquipmentSlot.OFFHAND : null;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (!covers(Loadout.Part.of(inventorySlot)) || stack.getItem() instanceof DripNullItem || getItem().getItem() instanceof DripNullItem) {
                return false;
            }
            return index >= OFFHAND_SLOT || stack.canEquip(ARMOR[index], player);
        }

        @Override
        public boolean mayPickup(Player user) {
            return !(getItem().getItem() instanceof DripNullItem) && !(isLive(inventorySlot) && DripSwap.isBound(user, inventorySlot, getItem()));
        }

        @Override
        public int getMaxStackSize() {
            return index < OFFHAND_SLOT ? 1 : super.getMaxStackSize();
        }

        @Override
        public void setByPlayer(ItemStack stack, ItemStack previous) {
            EquipmentSlot equipment = equipmentSlot();
            if (vault != null && equipment != null && isLive(inventorySlot)) {
                player.onEquipItem(equipment, previous, stack);
            }
            super.setByPlayer(stack, previous);
        }

        @Override
        public @Nullable Identifier getNoItemIcon() {
            return index < OFFHAND_SLOT ? ARMOR_ICONS[index] : index == OFFHAND_SLOT ? InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD : null;
        }
    }

    /** Server-side storage read straight from the vault (or the player), so nothing is ever held in two places. */
    private abstract class VaultContainer implements Container {
        private final int size;

        private VaultContainer(int size) {
            this.size = size;
        }

        @Override
        public int getContainerSize() {
            return size;
        }

        @Override
        public boolean isEmpty() {
            for (int slot = 0; slot < size; slot++) {
                if (!getItem(slot).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack removeItem(int slot, int count) {
            ItemStack taken = getItem(slot).split(count);
            if (getItem(slot).isEmpty()) {
                setItem(slot, ItemStack.EMPTY);
            }
            setChanged();
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack stack = getItem(slot);
            setItem(slot, ItemStack.EMPTY);
            return stack;
        }

        @Override
        public void setChanged() {
            save();
        }

        @Override
        public boolean stillValid(Player user) {
            return true;
        }

        @Override
        public void clearContent() {
            for (int slot = 0; slot < size; slot++) {
                setItem(slot, ItemStack.EMPTY);
            }
        }
    }

    private final class LoadoutContainer extends VaultContainer {
        private LoadoutContainer() {
            super(LOADOUT_SLOTS);
        }

        @Override
        public ItemStack getItem(int slot) {
            int target = inventorySlot(slot);
            return isLive(target) ? player.getInventory().getItem(target) : vault.loadout(vault.selected()).get(target);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            int target = inventorySlot(slot);
            if (isLive(target)) {
                player.getInventory().setItem(target, stack);
            } else {
                vault.loadout(vault.selected()).set(target, stack);
            }
            setChanged();
        }
    }

    private final class ReturnedContainer extends VaultContainer {
        private ReturnedContainer() {
            super(DripVault.RETURNED_SLOTS);
        }

        @Override
        public ItemStack getItem(int slot) {
            return vault.returned(slot);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            vault.setReturned(slot, stack);
            setChanged();
        }
    }

    private final class UpgradeContainer extends VaultContainer {
        private UpgradeContainer() {
            super(1);
        }

        @Override
        public ItemStack getItem(int slot) {
            return vault.upgrade();
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            vault.setUpgrade(stack);
            setChanged();
        }
    }
}
