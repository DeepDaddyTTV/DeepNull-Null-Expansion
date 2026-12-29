package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.menu.UpgradeMenu;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The Upgrades page of any Null that takes some. */
public class UpgradeScreen extends NullScreen<UpgradeMenu> {
    private static final int BACK_HEIGHT = 18;

    public UpgradeScreen(UpgradeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.layout().width(false), menu.height(), RailTab.INFO, RailTab.UPGRADE, RailTab.THEME);
        this.inventoryLabelX = menu.layout().storageX() - (legacyLayout ? 2 : 0);
        this.inventoryLabelY = menu.inventoryY() - (legacyLayout ? 11 : 10);
    }

    // ---- positions ----

    @Override
    protected int abovePanel() {
        return BACK_HEIGHT + 3;
    }

    private Box back() {
        return new Box(panelX(), topPos - BACK_HEIGHT - 2, 40, BACK_HEIGHT);
    }

    /** What an installed upgrade can be set to, beside the slots. */
    private Box setting() {
        int x = menu.besideX();
        return new Box(leftPos + x, topPos + menu.top() - 1, imageWidth - x - (legacyLayout ? 6 : 8), 18);
    }

    private boolean hasSetting() {
        return menu.has(NullUpgrade.NET) || listsItems();
    }

    private boolean listsItems() {
        return menu.has(NullUpgrade.FILTER) || menu.has(NullUpgrade.FUZZY);
    }

    @Override
    protected void addOutside(List<Box> boxes) {
        boxes.add(back());
    }

    // ---- drawing ----

    @Override
    protected Component shownTitle() {
        return Component.translatable("nullexpansion.upgrades");
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawFrame(graphics, true);
        menu.slots.forEach(slot -> drawSlot(graphics, slot.x, slot.y));
        button(graphics, back(), Component.translatable("dn.back.desc"), mouseX, mouseY, true);
        if (hasSetting()) {
            button(graphics, setting(), listsItems() ? Component.translatable("dn.configure_filter.desc")
                    : Component.translatable("nullexpansion.dex.net", menu.netMode().label()), mouseX, mouseY, true);
        }
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, shownTitle(), titleLabelX, titleLabelY, theme.titleColor(), false);
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, theme.titleColor(), false);
    }

    /** An empty slot shows, faded, the upgrade that goes in it. */
    @Override
    protected void extractSlots(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractSlots(graphics, mouseX, mouseY);
        List<Slot> empty = menu.slots.stream().filter(slot -> slot instanceof UpgradeMenu.UpgradeSlot && !slot.hasItem()).toList();
        for (Slot slot : empty) {
            graphics.fakeItem(icon(((UpgradeMenu.UpgradeSlot) slot).upgrade()), slot.x, slot.y);
        }
        // Items are drawn over anything else on their layer, so the fade needs the next one.
        graphics.nextStratum();
        for (Slot slot : empty) {
            graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, theme.panelFillColor() & 0xFFFFFF | 0xB0000000);
        }
    }

    private static ItemStack icon(NullUpgrade upgrade) {
        return new ItemStack(upgrade.item());
    }

    @Override
    protected void drawTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        showTooltip(graphics, tooltipAt(mouseX, mouseY), mouseX, mouseY);
    }

    private List<Component> tooltipAt(int mouseX, int mouseY) {
        if (railAt(mouseX, mouseY) == RailTab.INFO) {
            return List.of(Component.translatable("nullexpansion.upgrades.info"));
        }
        if (hasSetting() && !listsItems() && setting().contains(mouseX, mouseY)) {
            return List.of(Component.translatable("nullexpansion.dex.net." + menu.netMode().getSerializedName() + ".tooltip"));
        }
        if (hoveredSlot instanceof UpgradeMenu.UpgradeSlot slot && !slot.hasItem() && menu.getCarried().isEmpty()) {
            ItemStack icon = icon(slot.upgrade());
            return List.of(icon.getHoverName(), Component.translatable(icon.getItem().getDescriptionId() + ".desc").withColor(0xAAAAAA));
        }
        return List.of();
    }

    // ---- input ----

    @Override
    protected boolean click(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            RailTab tab = railAt(x, y);
            if (tab == RailTab.THEME) {
                nextTheme();
                return press(UpgradeMenu.BUTTON_REOPEN);
            }
            if (tab != null) {
                return true;
            }
            if (back().contains(x, y)) {
                act(NullMenu.Action.OPEN, 0);
                return true;
            }
            if (hasSetting() && setting().contains(x, y)) {
                return press(listsItems() ? UpgradeMenu.BUTTON_LISTS : UpgradeMenu.BUTTON_NET);
            }
        }
        return super.click(event, doubleClick);
    }

    private boolean press(int button) {
        clickSound();
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        return true;
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top) && !back().contains(mouseX, mouseY);
    }
}
