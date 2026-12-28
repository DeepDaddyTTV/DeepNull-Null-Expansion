package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import dev.deepdaddyttv.nullexpansion.shelf.SplitMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A wide screen with the list on the left and the selected kind on the right. */
abstract class SplitScreen<T extends SplitMenu> extends ShelfScreen<T> {
    protected SplitScreen(T menu, Inventory inventory, Component title, RailTab... railTabs) {
        super(menu, inventory, title, menu.width(), menu.inventoryY() + 4 * menu.layout().pitch() + (menu.layout().isLegacy() ? 5 : 7),
                SplitMenu.COLUMNS, SplitMenu.ROWS, railTabs);
        this.inventoryLabelX = menu.inventoryX() - (legacyLayout ? 2 : 0);
        this.inventoryLabelY = menu.inventoryY() - (legacyLayout ? 11 : 10);
    }

    @Override
    protected boolean listView() {
        return true;
    }

    @Override
    protected int gridY() {
        return menu.gridY();
    }

    @Override
    protected Box searchField() {
        return new Box(leftPos + (legacyLayout ? 8 : 7), topPos + (legacyLayout ? 20 : 18), SplitMenu.COLUMNS * pitch, 14);
    }

    protected int detailX() {
        return leftPos + (legacyLayout ? 129 : 113);
    }

    protected int detailWidth() {
        return legacyLayout ? 116 : 102;
    }

    /** A place on the right, as wide as that side, at its height in the 21 px and the 18 px layout. */
    protected Box detail(int legacyY, int vanillaY, int legacyHeight, int vanillaHeight) {
        return new Box(detailX(), topPos + (legacyLayout ? legacyY : vanillaY), detailWidth(), legacyLayout ? legacyHeight : vanillaHeight);
    }

    /** The name at the top of the right side, with a line under it. */
    protected void heading(GuiGraphicsExtractor graphics, Component name, Box box) {
        fitted(graphics, name, box.x(), box.y(), box.width(), false);
        int line = box.y() + 11;
        graphics.fill(box.x(), line, box.x() + box.width(), line + 1, theme.isReimagined() ? theme.accentColor() : theme.isLegacy() ? legacyOutline() : theme.lineColor());
    }

    protected void row(GuiGraphicsExtractor graphics, Component label, Component value, int y) {
        int valueWidth = Math.min(font.width(value), detailWidth() / 2);
        fitted(graphics, label, detailX(), y, detailWidth() - valueWidth - 6, false);
        fitted(graphics, value, detailX() + detailWidth() - valueWidth, y, valueWidth, true);
    }

    protected abstract void drawDetails(GuiGraphicsExtractor graphics, @Nullable ShelfView selected, int mouseX, int mouseY);

    protected abstract List<Component> tooltipAt(int mouseX, int mouseY);

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawFrame(graphics, true);
        drawList(graphics, mouseX, mouseY, true);
        drawDetails(graphics, menu.selected(), mouseX, mouseY);
        menu.slots.forEach(slot -> drawSlot(graphics, slot.x, slot.y));
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected Component shownTitle() {
        return title;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, titleLabelX, titleLabelY, theme.titleColor(), false);
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, theme.titleColor(), false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        List<Component> tooltip = tooltipAt(mouseX, mouseY);
        if (!tooltip.isEmpty()) {
            graphics.setTooltipForNextFrame(font, tooltip.stream().flatMap(line -> font.split(line, 200).stream()).toList(), mouseX, mouseY);
        } else {
            drawEntryTooltip(graphics, mouseX, mouseY);
        }
    }

    /** Click selects, Shift-click sends to the inventory and right-click picks up. With an item in the hand, a click stores it. */
    @Override
    protected void clickEntry(@Nullable ShelfView view, int button, boolean shift) {
        if (!menu.getCarried().isEmpty()) {
            send(view, button == 0 ? ShelfMenu.Click.PICKUP : ShelfMenu.Click.PICKUP_HALF);
        } else if (view != null) {
            if (!shift && button == 0) {
                clickSound();
            }
            send(view, shift ? ShelfMenu.Click.QUICK_MOVE : button == 0 ? ShelfMenu.Click.SELECT : ShelfMenu.Click.PICKUP);
        }
    }
}
