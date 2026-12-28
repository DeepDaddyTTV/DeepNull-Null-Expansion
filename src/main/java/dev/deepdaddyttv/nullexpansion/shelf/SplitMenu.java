package dev.deepdaddyttv.nullexpansion.shelf;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import org.jetbrains.annotations.Nullable;

/** A wide screen: the list on the left, the selected item on the right, and the player's inventory centred below. */
public abstract class SplitMenu extends ShelfMenu {
    public static final int COLUMNS = 5;
    public static final int ROWS = 4;

    protected SplitMenu(MenuType<?> type, int containerId, Inventory inventory, DeepNullTier tier, int lockedSlot, @Nullable NullPlace place,
                        @Nullable ShelfVault vault, NullLayout layout) {
        super(type, containerId, inventory, tier, lockedSlot, place, vault, layout);
        addPlayerSlots(inventory, inventoryX(), inventoryY());
    }

    @Override
    protected boolean showsList() {
        return true;
    }

    public int width() {
        return layout().isLegacy() ? 254 : 222;
    }

    /** Where the list's first row starts, below the search box. */
    public int gridY() {
        return layout().isLegacy() ? 38 : 35;
    }

    public int inventoryX() {
        return layout().isLegacy() ? 34 : 30;
    }

    public int inventoryY() {
        return gridY() + ROWS * layout().pitch() + 14;
    }
}
