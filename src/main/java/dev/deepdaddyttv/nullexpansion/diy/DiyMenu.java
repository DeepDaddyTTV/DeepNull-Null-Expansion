package dev.deepdaddyttv.nullexpansion.diy;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.MenuOpening;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.menu.VaultContainer;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import org.jetbrains.annotations.Nullable;

/** A DIYNull's screen: its tools, and what the selected one is picked for. */
public class DiyMenu extends NullMenu {
    public static final int COLUMNS = 5;

    // Menu buttons
    public static final int BUTTON_REOPEN = 0;
    public static final int BUTTON_OWN_MOD = 1;
    public static final int BUTTON_TRANSFORM = 2;
    public static final int BUTTON_SELECT = 10;

    private static final int DATA_SELECTED = 0;
    private static final int DATA_OWN_MOD = 1;

    private final @Nullable DiyVault vault;
    private final ContainerData data;
    private final int toolSlots;
    private final int firstPlayerSlot;

    public DiyMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, DeepNullTier.byId(buffer.readVarInt()), buffer.readVarInt(), null, null, NullLayout.client());
    }

    private DiyMenu(int containerId, Inventory inventory, DeepNullTier tier, int lockedSlot, @Nullable NullPlace place, @Nullable DiyVault vault, NullLayout layout) {
        super(ModMenus.DIY_NULL.get(), containerId, inventory, tier, lockedSlot, place, layout);
        this.vault = vault;
        this.toolSlots = DiyNullItem.slots(tier);
        this.data = vault == null ? new SimpleContainerData(2) : new VaultData();
        addDataSlots(data);
        int pitch = layout.pitch();
        Container tools = vault == null ? new SimpleContainer(toolSlots) : new ToolContainer();
        for (int slot = 0; slot < toolSlots; slot++) {
            addSlot(new ToolSlot(tools, slot, layout.storageX() + slot % COLUMNS * pitch, gridY() + slot / COLUMNS * pitch));
        }
        Container blocks = vault == null ? new SimpleContainer(DiyVault.BLOCKS) : new BlockContainer();
        for (int index = 0; index < DiyVault.BLOCKS; index++) {
            addSlot(new BlockSlot(blocks, index, detailX() + 1 + index * pitch, layout.isLegacy() ? 76 : 69));
        }
        this.firstPlayerSlot = slots.size();
        addPlayerSlots(inventory, inventoryX(), inventoryY());
    }

    public static void open(ServerPlayer player, NullPlace place) {
        ItemStack stack = place.stack();
        DiyVault vault = DiyVaults.open(player.level().getServer(), stack);
        if (vault == null) {
            return;
        }
        place.changed();
        DeepNullTier tier = ((DiyNullItem) stack.getItem()).tier();
        MenuOpening.open(player, new SimpleMenuProvider((containerId, inventory, ignored) ->
                new DiyMenu(containerId, inventory, tier, place.lockedSlot(), place, vault, NullLayout.LEGACY), stack.getHoverName()), buffer -> {
            buffer.writeVarInt(tier.ordinalId());
            buffer.writeVarInt(place.lockedSlot());
        });
    }

    // ---- layout ----

    private int gridY() {
        return layout().isLegacy() ? 20 : 18;
    }

    /** Where the grid ends; the details beside it need the height of three rows. */
    public int gridEnd() {
        return gridY() + Math.max(3, Mth.positiveCeilDiv(DiyNullItem.slots(tier()), COLUMNS)) * layout().pitch();
    }

    public int detailX() {
        return layout().isLegacy() ? 121 : 106;
    }

    public int inventoryX() {
        return 30;
    }

    public int inventoryY() {
        return gridEnd() + (layout().isLegacy() ? 37 : 32);
    }

    // ---- state ----

    @Override
    public boolean usesDockSides() {
        return usesDockSides(ModItems.DIY_NULLS.get(tier()).get());
    }

    public int selected() {
        return Math.clamp(data.get(DATA_SELECTED), 0, toolSlots - 1);
    }

    @Override
    protected int subject() {
        return selected();
    }

    public ItemStack selectedTool() {
        return getSlot(selected()).getItem();
    }

    public boolean ownMod() {
        return data.get(DATA_OWN_MOD) != 0;
    }

    /** Client side: shows a selection before the server confirms it. */
    public void showSelected(int slot) {
        data.set(DATA_SELECTED, slot);
    }

    /** A docked DIYNull has no hand to be a tool in. */
    public boolean canTransform() {
        return lockedSlot() >= 0 && !selectedTool().isEmpty();
    }

    private void save() {
        if (vault != null && holdsThisVault() && DiyVaults.save(player.level().getServer(), place.stack(), vault)) {
            place.changed();
        }
    }

    private boolean holdsThisVault() {
        DiyLink link = place == null ? null : place.stack().get(ModComponents.DIY_LINK.get());
        return vault != null && link != null && link.id().equals(vault.id());
    }

    @Override
    public boolean clickMenuButton(Player clicker, int sent) {
        if (!(clicker instanceof ServerPlayer serverPlayer) || vault == null) {
            return false;
        }
        int button = button(sent);
        if (button == BUTTON_REOPEN) {
            open(serverPlayer, place);
            return true;
        }
        if (button == BUTTON_OWN_MOD && isCurrent(sent) && ToolMatch.hasOwnMod(selectedTool())) {
            vault.setOwnMod(selected(), !vault.ownMod(selected()));
            save();
            return true;
        }
        if (button == BUTTON_TRANSFORM && isCurrent(sent) && canTransform()) {
            int inventorySlot = lockedSlot();
            ItemStack diyNull = place.stack();
            int slot = selected();
            serverPlayer.closeContainer();
            ItemStack tool = DiyForms.toTool(serverPlayer.level().getServer(), diyNull, slot);
            if (tool != null) {
                serverPlayer.getInventory().setItem(inventorySlot, tool);
            }
            return true;
        }
        if (button >= BUTTON_SELECT && button < BUTTON_SELECT + toolSlots) {
            vault.select(button - BUTTON_SELECT);
            save();
            return true;
        }
        return false;
    }

    /** The block slots only show blocks: a click copies the held block in or clears the slot, and never takes an item. */
    @Override
    public void clicked(int slotIndex, int button, ContainerInput input, Player clicker) {
        if (slotIndex >= 0 && slotIndex < slots.size() && slots.get(slotIndex) instanceof BlockSlot slot) {
            if ((input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE) && slot.isActive()) {
                ItemStack carried = getCarried();
                if (carried.isEmpty() || carried.getItem() instanceof BlockItem) {
                    slot.set(carried.isEmpty() ? ItemStack.EMPTY : new ItemStack(carried.getItem()));
                }
            }
            return;
        }
        super.clicked(slotIndex, button, input, clicker);
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return !(slot instanceof BlockSlot) && super.canDragTo(slot);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
        return !(target instanceof BlockSlot) && super.canTakeItemForPickAll(carried, target);
    }

    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || slot instanceof BlockSlot || !slot.mayPickup(mover)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index < toolSlots ? moveItemStackTo(stack, firstPlayerSlot, slots.size(), false) : moveItemStackTo(stack, 0, toolSlots, false);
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
    public void removed(Player closer) {
        super.removed(closer);
        save();
    }

    @Override
    public boolean stillValid(Player user) {
        return vault == null || user.isAlive() && holdsThisVault() && place.reachable(user);
    }

    private final class VaultData implements ContainerData {
        @Override
        public int get(int index) {
            return index == DATA_SELECTED ? vault.selected() : vault.ownMod(Math.min(vault.selected(), toolSlots - 1)) ? 1 : 0;
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 2;
        }
    }

    public final class ToolSlot extends Slot {
        private ToolSlot(Container container, int index, int x, int y) {
            super(container, index, x, y, Section.CONTAINER);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return ToolMatch.isTool(stack) && (vault == null || !vault.isUnreadable(getContainerSlot()));
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    public final class BlockSlot extends Slot {
        private BlockSlot(Container container, int index, int x, int y) {
            super(container, index, x, y, Section.CONTAINER);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player user) {
            return false;
        }

        @Override
        public boolean isActive() {
            return !selectedTool().isEmpty();
        }
    }

    private final class ToolContainer extends VaultContainer {
        private ToolContainer() {
            super(toolSlots, DiyMenu.this::save);
        }

        @Override
        public ItemStack getItem(int slot) {
            return vault.tool(slot);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            vault.setTool(slot, stack);
            if (!stack.isEmpty()) {
                vault.select(slot);
            }
            setChanged();
        }
    }

    private final class BlockContainer extends VaultContainer {
        private BlockContainer() {
            super(DiyVault.BLOCKS, DiyMenu.this::save);
        }

        @Override
        public ItemStack getItem(int index) {
            Identifier block = Identifier.tryParse(vault.block(selected(), index));
            return block == null || block.getPath().isEmpty() ? ItemStack.EMPTY
                    : BuiltInRegistries.ITEM.getOptional(block).map(ItemStack::new).orElse(ItemStack.EMPTY);
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            vault.setBlock(selected(), index, stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            setChanged();
        }
    }
}
