package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A Null screen with a searchable, scrolling grid of what it holds. */
abstract class ShelfScreen<T extends ShelfMenu> extends NullScreen<T> {
    protected static final int BACK_HEIGHT = 18;

    protected final int pitch;
    private final int columns;
    private final int rows;
    private @Nullable EditBox searchBox;
    private String search = "";
    private int scrollRow;
    private boolean draggingBar;
    private boolean swallowRelease;
    private List<ShelfView> shown = List.of();
    private int shownRevision = -1;

    protected ShelfScreen(T menu, Inventory inventory, Component title, int width, int height, int columns, int rows, RailTab... railTabs) {
        super(menu, inventory, title, width, height, railTabs);
        this.pitch = menu.layout().pitch();
        this.columns = columns;
        this.rows = rows;
    }

    /** Whether this view of the screen has the grid. */
    protected abstract boolean listView();

    /** Where the first item goes, from the panel's top edge. */
    protected abstract int gridY();

    protected abstract Box searchField();

    /** The kinds to show, sorted, from those that match the search. */
    protected abstract List<ShelfView> arrange(List<ShelfView> found);

    protected abstract void clickEntry(@Nullable ShelfView view, int button, boolean shift);

    @Override
    protected void init() {
        super.init();
        if (!listView()) {
            // Leave room for the Back button above the panel.
            topPos = Math.max(topPos, Math.min(BACK_HEIGHT + 4, height - imageHeight - 2));
            return;
        }
        Box box = searchField();
        Component hint = Component.translatable("nullexpansion.dex.search");
        searchBox = addRenderableWidget(new EditBox(font, box.x() + 4, box.y() + (box.height() - 7) / 2, box.width() - 8, 10, hint));
        searchBox.setBordered(false);
        searchBox.setTextShadow(false);
        searchBox.setTextColor(vanillaTextField() ? 0xFFFFFFFF : theme.textColor());
        searchBox.setHint(hint.copy().withColor(vanillaTextField() ? 0xA0A0A0 : hintColor() & 0xFFFFFF));
        searchBox.setValue(search);
        searchBox.setResponder(text -> {
            search = text;
            refresh(true);
        });
    }

    protected void refresh(boolean toTop) {
        shownRevision = -1;
        if (toTop) {
            scrollRow = 0;
        }
    }

    // ---- the list ----

    protected List<ShelfView> shown() {
        if (shownRevision != menu.revision()) {
            shownRevision = menu.revision();
            String wanted = search.strip().toLowerCase(Locale.ROOT);
            List<ShelfView> found = new ArrayList<>(menu.views());
            if (!wanted.isEmpty()) {
                // The tooltip too, so that enchantments and effects can be searched.
                found.removeIf(view -> getTooltipFromItem(minecraft, view.item()).stream()
                        .noneMatch(line -> line.getString().toLowerCase(Locale.ROOT).contains(wanted)));
            }
            shown = arrange(found);
            scrollRow = Math.min(scrollRow, maxScroll());
        }
        return shown;
    }

    private int maxScroll() {
        return Math.max(0, Mth.positiveCeilDiv(shown.size(), columns) - rows);
    }

    private int gridX() {
        return menu.layout().storageX();
    }

    /** A place in the visible grid, as big as its slot. */
    protected Box cell(int index) {
        int inset = legacyLayout ? 1 : 0;
        return new Box(leftPos + gridX() + index % columns * pitch - inset, topPos + gridY() + index / columns * pitch - inset,
                16 + 2 * inset, 16 + 2 * inset);
    }

    protected Box grid() {
        return new Box(leftPos + gridX() - 1, topPos + gridY() - 1, columns * pitch, rows * pitch);
    }

    protected Box scrollBar() {
        return new Box(leftPos + gridX() + columns * pitch + 1, topPos + gridY() - 1, 8, rows * pitch - (legacyLayout ? 3 : 0));
    }

    private int thumbHeight(Box bar) {
        return Math.max(8, (bar.height() - 2) * rows / (rows + maxScroll()));
    }

    private void scrollTo(double mouseY) {
        Box bar = scrollBar();
        int thumb = thumbHeight(bar);
        double part = (mouseY - bar.y() - 1 - thumb / 2.0D) / Math.max(1, bar.height() - 2 - thumb);
        scrollRow = Mth.clamp((int) Math.round(part * maxScroll()), 0, maxScroll());
    }

    protected @Nullable ShelfView entryAt(double x, double y) {
        if (!listView()) {
            return null;
        }
        List<ShelfView> views = shown();
        for (int i = 0; i < columns * rows; i++) {
            int index = scrollRow * columns + i;
            if (index < views.size() && cell(i).contains(x, y)) {
                return views.get(index);
            }
        }
        return null;
    }

    // ---- drawing ----

    protected void drawScrollBar(GuiGraphicsExtractor graphics) {
        Box bar = scrollBar();
        well(graphics, bar);
        int thumb = thumbHeight(bar);
        int top = bar.y() + 1 + (maxScroll() == 0 ? 0 : (bar.height() - 2 - thumb) * scrollRow / maxScroll());
        graphics.fill(bar.x() + 2, top + 1, bar.x() + bar.width() - 2, top + thumb - 1, maxScroll() == 0 ? hintColor() : symbolColor());
    }

    /** The kind shown in a place of the visible list, or null. */
    protected @Nullable ShelfView viewIn(int cell) {
        int index = scrollRow * columns + cell;
        return index < shown().size() ? shown().get(index) : null;
    }

    /** Extra marks on a kind in the grid. */
    protected void drawMark(GuiGraphicsExtractor graphics, ShelfView view, Box cell) {
    }

    /** A small square in the corner of a kind. */
    protected void cornerMark(GuiGraphicsExtractor graphics, Box cell) {
        int inset = legacyLayout ? 1 : 0;
        graphics.fill(cell.x() + inset, cell.y() + inset, cell.x() + inset + 5, cell.y() + inset + 5, 0xFF000000);
        graphics.fill(cell.x() + inset + 1, cell.y() + inset + 1, cell.x() + inset + 4, cell.y() + inset + 4, theme.isDark() ? symbolColor() : 0xFFFFFFFF);
    }

    /** Draws the search box, the grid and its scroll bar. */
    protected void drawList(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean showSelected) {
        List<ShelfView> views = shown();
        drawTextField(graphics, searchField());

        drawScrollBar(graphics);

        int inset = legacyLayout ? 1 : 0;
        for (int i = 0; i < columns * rows; i++) {
            Box cell = cell(i);
            drawSlot(graphics, cell.x() + inset - leftPos, cell.y() + inset - topPos);
            int index = scrollRow * columns + i;
            if (index < views.size()) {
                ItemStack stack = views.get(index).item();
                graphics.item(stack, cell.x() + inset, cell.y() + inset, i);
                graphics.itemDecorations(font, stack, cell.x() + inset, cell.y() + inset);
            }
        }
        // Over the items, which are drawn on the layer below.
        graphics.nextStratum();
        for (int i = 0; i < columns * rows; i++) {
            Box cell = cell(i);
            if (cell.contains(mouseX, mouseY)) {
                graphics.fill(cell.x(), cell.y(), cell.x() + cell.width(), cell.y() + cell.height(), 0x40FFFFFF);
            }
            int index = scrollRow * columns + i;
            if (index >= views.size()) {
                continue;
            }
            ShelfView view = views.get(index);
            if (showSelected && view == menu.selected()) {
                graphics.outline(cell.x() - inset, cell.y() - inset, cell.width() + 2 * inset, cell.height() + 2 * inset, 0xFFFFFFFF);
            }
            drawMark(graphics, view, cell);
            if (view.count() > 1) {
                drawCount(graphics, view.count(), cell);
            }
        }
    }

    protected void drawEntryTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        ShelfView view = menu.getCarried().isEmpty() ? entryAt(mouseX, mouseY) : null;
        if (view != null) {
            List<Component> lines = new ArrayList<>(getTooltipFromItem(minecraft, view.item()));
            if (view.count() > 1) {
                lines.add(1, Component.translatable("nullexpansion.dex.stored", DeepNullCountFormatter.formatExact(view.count())).withColor(0xAAAAAA));
            }
            graphics.setTooltipForNextFrame(font, lines, view.item().getTooltipImage(), view.item(), mouseX, mouseY);
        }
    }

    // ---- input ----

    protected void send(@Nullable ShelfView view, ShelfMenu.Click click) {
        ClientPacketDistributor.sendToServer(new ModPayloads.ClickShelf(menu.containerId, view == null ? -1 : view.id(), click));
    }

    protected boolean press(int button) {
        clickSound();
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        return true;
    }

    /** A left click on anything but the grid and its scroll bar. True when it did something. */
    protected abstract boolean clickPart(double x, double y);

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (searchBox != null && searchBox.isFocused() && !searchField().contains(event.x(), event.y())) {
            setFocused(null);
        }
        if (event.button() == 0 && clickPart(event.x(), event.y())) {
            swallowRelease = true;
            return true;
        }
        if (listView() && event.button() == 0 && scrollBar().contains(event.x(), event.y())) {
            swallowRelease = true;
            draggingBar = maxScroll() > 0;
            scrollTo(event.y());
            return true;
        }
        if (listView() && event.button() <= 1 && grid().contains(event.x(), event.y())) {
            swallowRelease = true;
            clickEntry(entryAt(event.x(), event.y()), event.button(), event.hasShiftDown());
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingBar) {
            scrollTo(event.y());
            return true;
        }
        return swallowRelease || super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingBar = false;
        if (swallowRelease) {
            swallowRelease = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (listView() && maxScroll() > 0 && (grid().contains(x, y) || scrollBar().contains(x, y))) {
            scrollRow = Mth.clamp(scrollRow - (int) Math.signum(scrollY), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return railAt(mouseX, mouseY) == null && super.hasClickedOutside(mouseX, mouseY, left, top);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (searchBox != null && searchBox.isFocused()) {
            if (event.isEscape() || event.isConfirmation()) {
                setFocused(null);
            } else {
                searchBox.keyPressed(event);
            }
            // Typing a search must not close the screen.
            return true;
        }
        return super.keyPressed(event);
    }
}
