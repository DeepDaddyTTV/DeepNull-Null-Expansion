package dev.deepdaddyttv.nullexpansion.menu;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A screen of a carried or docked Null. A carried one can't leave its inventory slot while the screen is open. */
public abstract class NullMenu extends AbstractContainerMenu {
    protected final Player player;
    private final DeepNullTier tier;
    private final int lockedSlot;
    private final NullLayout layout;

    protected NullMenu(MenuType<?> type, int containerId, Inventory inventory, DeepNullTier tier, int lockedSlot, NullLayout layout) {
        super(type, containerId);
        this.player = inventory.player;
        this.tier = tier;
        this.lockedSlot = lockedSlot;
        this.layout = layout;
    }

    public NullLayout layout() {
        return layout;
    }

    public DeepNullTier tier() {
        return tier;
    }

    /** The player inventory slot of a carried Null, or -1. */
    protected int lockedSlot() {
        return lockedSlot;
    }

    /** Adds the player's inventory and hotbar, in that order. */
    protected void addPlayerSlots(Inventory inventory, int y) {
        addPlayerSlots(inventory, layout.storageX(), y);
    }

    protected void addPlayerSlots(Inventory inventory, int x, int y) {
        int pitch = layout.pitch();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new PlayerSlot(inventory, 9 + row * 9 + column, x + column * pitch, y + row * pitch));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new PlayerSlot(inventory, column, x + column * pitch, y + 3 * pitch + 4));
        }
    }

    /** Client side: a view without slots can hide them. */
    protected boolean showsSlots() {
        return true;
    }

    @Override
    public void clicked(int slotIndex, int button, ContainerInput input, Player clicker) {
        if (input == ContainerInput.SWAP && button == lockedSlot) {
            return;
        }
        super.clicked(slotIndex, button, input, clicker);
    }

    private final class PlayerSlot extends Slot {
        private PlayerSlot(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isActive() {
            return showsSlots();
        }

        @Override
        public boolean mayPickup(Player user) {
            return getContainerSlot() != lockedSlot;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return getContainerSlot() != lockedSlot;
        }
    }
}
