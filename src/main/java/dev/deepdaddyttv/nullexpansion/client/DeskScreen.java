package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.client.theme.ThemeSwitch;
import dev.deepdaddyttv.nullexpansion.desk.DeskMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

/** What the DeskNull's two screens share: a list with a row for each kind and a line between the rows. */
abstract class DeskScreen extends ShelfScreen<DeskMenu> {
    /** The colour of XP levels in vanilla. */
    protected static final int XP_COLOR = 0xFF80FF20;

    protected DeskScreen(DeskMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.width(), menu.inventoryY() + 4 * menu.layout().pitch() + (menu.layout().isLegacy() ? 5 : 7),
                1, DeskMenu.ROWS, RailTab.INFO, RailTab.THEME);
        this.inventoryLabelX = menu.inventoryX() - (legacyLayout ? 2 : 0);
        this.inventoryLabelY = menu.inventoryY() - (legacyLayout ? 11 : 10);
    }

    protected abstract int listWidth();

    protected abstract void drawRow(GuiGraphicsExtractor graphics, ShelfView view, Box row);

    protected boolean highlighted(ShelfView view) {
        return false;
    }

    protected abstract List<Component> tooltipAt(int mouseX, int mouseY);

    protected abstract List<Component> info();

    @Override
    protected boolean listView() {
        return true;
    }

    @Override
    protected int gridY() {
        return menu.gridY();
    }

    @Override
    protected Box grid() {
        return new Box(leftPos + (legacyLayout ? 8 : 7), topPos + gridY() - 1, listWidth(), DeskMenu.ROWS * menu.rowHeight() + 1);
    }

    @Override
    protected Box cell(int index) {
        Box list = grid();
        return new Box(list.x() + 1, list.y() + 1 + index * menu.rowHeight(), list.width() - 2, menu.rowHeight() - 1);
    }

    @Override
    protected Box scrollBar() {
        Box list = grid();
        return new Box(list.x() + list.width() + 2, list.y(), 8, list.height());
    }

    /** The list is dark in every theme, so that the green XP colour can be read. */
    protected int listTextColor() {
        return theme.isDark() ? theme.textColor() : 0xFFFFFFFF;
    }

    private int lineColor() {
        return theme.isLegacy() ? legacyOutline() : theme.isReimagined() ? theme.accentColor() : theme.isDark() ? theme.lineColor() : 0xFF6E6E6E;
    }

    @Override
    protected void drawList(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean showSelected) {
        drawTextField(graphics, searchField());
        drawScrollBar(graphics);
        if (theme.isDark()) {
            well(graphics, grid());
        } else {
            drawTextField(graphics, grid());
        }
        for (int i = 0; i < DeskMenu.ROWS; i++) {
            Box row = cell(i);
            if (i > 0) {
                graphics.fill(row.x(), row.y() - 1, row.x() + row.width(), row.y(), lineColor());
            }
            ShelfView view = viewIn(i);
            if (view != null) {
                if (highlighted(view)) {
                    graphics.fill(row.x(), row.y(), row.x() + row.width(), row.y() + row.height(), 0x60000000 | symbolColor() & 0xFFFFFF);
                }
                if (row.contains(mouseX, mouseY)) {
                    graphics.fill(row.x(), row.y(), row.x() + row.width(), row.y() + row.height(), 0x30FFFFFF);
                }
                drawRow(graphics, view, row);
            }
        }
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
        RailTab rail = railAt(mouseX, mouseY);
        List<Component> tooltip = rail == RailTab.INFO ? info() : rail != null ? List.of(ThemeSwitch.tooltip(theme)) : tooltipAt(mouseX, mouseY);
        if (!tooltip.isEmpty()) {
            graphics.setTooltipForNextFrame(font, tooltip.stream().flatMap(line -> font.split(line, 200).stream()).toList(), mouseX, mouseY);
        }
    }

    @Override
    protected boolean clickPart(double x, double y) {
        RailTab rail = railAt(x, y);
        if (rail == RailTab.THEME) {
            nextTheme();
            return press(DeskMenu.BUTTON_REOPEN);
        }
        return rail != null;
    }
}
