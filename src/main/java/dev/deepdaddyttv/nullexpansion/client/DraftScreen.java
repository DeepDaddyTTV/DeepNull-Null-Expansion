package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.client.EditBoxTextShadow;
import dev.deepdaddyttv.deepnullreforged.client.gui.GuiGraphicsExtractor;
import dev.deepdaddyttv.deepnullreforged.client.gui.KeyEvent;
import dev.deepdaddyttv.deepnullreforged.client.gui.MouseButtonEvent;
import dev.deepdaddyttv.nullexpansion.draft.BuildRef;
import dev.deepdaddyttv.nullexpansion.draft.DraftMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.Rotation;
import org.jetbrains.annotations.Nullable;

/** What the DraftNull's list and its screen for swapping blocks share: the picture of the build, lists with scroll bars, and messages. */
abstract class DraftScreen extends NullScreen<DraftMenu> {
    protected static final int SHORT_COLOR = 0xFFFF6B6B;
    protected static final int ENOUGH_COLOR = 0xFF80FF20;
    private static final int COMPACT_WIDTH = 300;
    private static final long MESSAGE_MILLIS = 6000L;

    /** A list, how many of its rows are seen, and the bar beside it. */
    protected final class ScrollList {
        private final Box area;
        private final Box bar;
        private final int visible;
        private final IntSupplier rows;
        private int first;

        private ScrollList(Box area, int barX, int visible, IntSupplier rows) {
            this.area = area;
            this.bar = new Box(barX, area.y(), 8, area.height());
            this.visible = visible;
            this.rows = rows;
        }

        Box area() {
            return area;
        }

        int first() {
            return first = Mth.clamp(first, 0, most());
        }

        private int most() {
            return Math.max(0, rows.getAsInt() - visible);
        }

        /** Scrolls no further than it takes to see a row. */
        void show(int row) {
            first = Mth.clamp(first, row - visible + 1, row);
        }

        private int thumb() {
            return Math.max(8, (bar.height() - 2) * visible / (visible + most()));
        }

        private void dragTo(double mouseY) {
            double part = (mouseY - bar.y() - 1 - thumb() / 2.0D) / Math.max(1, bar.height() - 2 - thumb());
            first = Mth.clamp((int) Math.round(part * most()), 0, most());
        }

        private void draw(GuiGraphicsExtractor graphics) {
            well(graphics, bar);
            int top = bar.y() + 1 + (most() == 0 ? 0 : (bar.height() - 2 - thumb()) * first() / most());
            graphics.fill(bar.x() + 2, top + 1, bar.x() + bar.width() - 2, top + thumb() - 1, most() == 0 ? hintColor() : symbolColor());
        }
    }

    private final List<ScrollList> lists = new ArrayList<>();
    private @Nullable ScrollList dragged;
    private boolean turning;
    private boolean swallowRelease;
    private float turn = BuildPicture.TURN;
    private float tilt = BuildPicture.TILT;
    private @Nullable BuildMesh mesh;
    protected @Nullable EditBox searchBox;
    protected String search = "";
    private Component message = Component.empty();
    private long messageUntil;
    private int seenNotices;
    private boolean resizing;

    protected DraftScreen(DraftMenu menu, Inventory inventory, Component title, int height) {
        super(menu, inventory, title, menu.width(), height, RailTab.INFO, RailTab.THEME);
        this.seenNotices = menu.notices();
    }

    /** Where the build is shown. */
    protected abstract Box preview();

    protected abstract Component headerRight();

    protected abstract List<Component> info();

    protected abstract List<Component> tooltipAt(int mouseX, int mouseY);

    /** A left click on anything but the scroll bars and the preview. True when it did something. */
    protected abstract boolean clickPart(double x, double y);

    /** Opens the menu again on the same screen. */
    protected abstract void reopen();

    /** In a narrow window the picture is narrower, and all that is right of it moves left. */
    protected int shift() {
        return menu.width() - DraftMenu.WIDTH;
    }

    /** The width to open the screen with, so that its side tabs stay inside the window. */
    static int fittingWidth() {
        return Minecraft.getInstance().getWindow().getGuiScaledWidth() < DraftMenu.WIDTH + 20 ? COMPACT_WIDTH : DraftMenu.WIDTH;
    }

    protected Box at(int x, int y, int width, int height) {
        return new Box(leftPos + x, topPos + y, width, height);
    }

    @Override
    protected void init() {
        super.init();
        lists.clear();
        if (menu.width() != fittingWidth() && !resizing) {
            // The slots have to move too, so the menu is opened again.
            resizing = true;
            reopen();
        }
    }

    protected ScrollList scrollList(Box area, int barX, int visible, IntSupplier rows) {
        ScrollList list = new ScrollList(area, leftPos + barX, visible, rows);
        lists.add(list);
        return list;
    }

    protected EditBox textBox(Box box, Component hint, String value, Consumer<String> responder) {
        EditBox edit = addRenderableWidget(new EditBox(font, box.x() + 4, box.y() + (box.height() - 7) / 2, box.width() - 8, 10, hint));
        edit.setBordered(false);
        EditBoxTextShadow.set(edit, false);
        edit.setTextColor(vanillaTextField() ? 0xFFFFFFFF : theme.textColor());
        edit.setHint(hint.copy().withColor(vanillaTextField() ? 0xA0A0A0 : hintColor() & 0xFFFFFF));
        edit.setMaxLength(100);
        edit.setValue(value);
        edit.setResponder(responder);
        return edit;
    }

    protected void addSearch(Box box) {
        searchBox = textBox(box, Component.translatable("nullexpansion.dex.search"), search, text -> {
            search = text;
            searched();
        });
    }

    protected abstract void searched();

    // ---- messages ----

    protected void say(Component text) {
        message = text;
        messageUntil = Util.getMillis() + MESSAGE_MILLIS;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (seenNotices != menu.notices()) {
            seenNotices = menu.notices();
            say(menu.notice());
        }
    }

    // ---- drawing ----

    /** Lists are dark in every theme, so that red and green can be read. */
    protected void listWell(GuiGraphicsExtractor graphics, Box box) {
        if (theme.isDark()) {
            well(graphics, box);
        } else {
            drawTextField(graphics, box);
        }
    }

    protected int listTextColor() {
        return theme.isDark() ? theme.textColor() : 0xFFFFFFFF;
    }

    /** The background of a row, with a line above all but the first. */
    protected void row(GuiGraphicsExtractor graphics, Box row, boolean first, boolean selected, boolean hovered) {
        if (!first) {
            int line = theme.isLegacy() ? legacyOutline() : theme.isReimagined() ? theme.accentColor() : theme.isDark() ? theme.lineColor() : 0xFF6E6E6E;
            graphics.fill(row.x(), row.y() - 1, row.x() + row.width(), row.y(), line);
        }
        if (selected) {
            int color = theme.isDark() ? (theme.isLegacy() ? 0x40000000 : 0x60000000) | symbolColor() & 0xFFFFFF : 0x50FFFFFF;
            graphics.fill(row.x(), row.y(), row.x() + row.width(), row.y() + row.height(), color);
        }
        if (hovered) {
            graphics.fill(row.x(), row.y(), row.x() + row.width(), row.y() + row.height(), 0x30FFFFFF);
        }
    }

    /** What stands for a block of a mod that isn't there. */
    protected static void missingIcon(GuiGraphicsExtractor graphics, int x, int y) {
        graphics.fill(x + 1, y + 1, x + 15, y + 15, 0xFF000000);
        graphics.fill(x + 1, y + 1, x + 8, y + 8, 0xFFF800F8);
        graphics.fill(x + 8, y + 8, x + 15, y + 15, 0xFFF800F8);
    }

    /** The frame, the picture of the selected build, and the scroll bars. */
    protected void drawShared(GuiGraphicsExtractor graphics) {
        drawFrame(graphics, false);
        lists.forEach(list -> list.draw(graphics));
        Box box = preview();
        listWell(graphics, box);
        BuildRef build = menu.selected();
        BuildMesh current = build == null ? null : BuildMesh.get(build.id(), Rotation.NONE, false);
        // While a build with swapped blocks is on its way, the old one stays.
        mesh = current != null ? current : build == null || mesh == null || mesh.isClosed() || !mesh.size().equals(build.size()) ? null : mesh;
        if (mesh != null) {
            BuildPicture.fitting(mesh, turn, tilt, box.x() + 4, box.y() + 4, box.x() + box.width() - 4, box.y() + box.height() - 4).draw(graphics);
        }
    }

    private void drawMessage(GuiGraphicsExtractor graphics) {
        if (Util.getMillis() > messageUntil) {
            return;
        }
        Box box = preview();
        List<FormattedCharSequence> lines = font.split(message, box.width() - 8);
        int top = box.y() + box.height() - 5 - lines.size() * 10;
        graphics.nextStratum();
        graphics.fill(box.x() + 1, top, box.x() + box.width() - 1, box.y() + box.height() - 1, 0xE0101418);
        for (int i = 0; i < lines.size(); i++) {
            graphics.text(font, lines.get(i), box.x() + 5, top + 3 + i * 10, 0xFFFFFFFF, false);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, shownTitle(), titleLabelX, titleLabelY, theme.titleColor(), false);
        int left = titleLabelX + font.width(shownTitle()) + 8;
        fitted(graphics, headerRight(), left, titleLabelY, imageWidth - 9 - left, true, theme.titleColor());
    }

    @Override
    protected void drawTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawMessage(graphics);
        RailTab rail = railAt(mouseX, mouseY);
        List<Component> tooltip = rail == RailTab.INFO ? info()
                : menu.getCarried().isEmpty() ? tooltipAt(mouseX, mouseY) : List.of();
        if (!tooltip.isEmpty()) {
            showTooltip(graphics, tooltip, mouseX, mouseY);
        }
    }

    // ---- input ----

    protected boolean press(int button) {
        clickSound();
        send(button);
        return true;
    }

    protected void send(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override
    protected boolean click(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        if (getFocused() instanceof EditBox box && !box.isMouseOver(x, y)) {
            leaveTextBox(box);
        }
        if (event.button() != 0) {
            return super.click(event, doubleClick);
        }
        RailTab rail = railAt(x, y);
        dragged = lists.stream().filter(list -> list.bar.contains(x, y)).findFirst().orElse(null);
        turning = preview().contains(x, y) && menu.getCarried().isEmpty();
        if (rail == RailTab.THEME) {
            clickSound();
            nextTheme();
            reopen();
        } else if (dragged != null) {
            dragged.dragTo(y);
        } else if (rail == null && !turning && !clickPart(x, y)) {
            return super.click(event, doubleClick);
        }
        swallowRelease = true;
        return true;
    }

    protected void leaveTextBox(EditBox box) {
        setFocused(null);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragged != null) {
            dragged.dragTo(event.y());
        } else if (turning) {
            turn = Mth.wrapDegrees(turn + (float) dragX * 2.0F);
            tilt = Mth.clamp(tilt + (float) dragY * 2.0F, -90.0F, 90.0F);
        } else if (!swallowRelease) {
            return super.mouseDragged(event, dragX, dragY);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragged = null;
        turning = false;
        if (swallowRelease) {
            swallowRelease = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        for (ScrollList list : lists) {
            if (list.area.contains(x, y) || list.bar.contains(x, y)) {
                list.first = Mth.clamp(list.first - (int) Math.signum(scrollY), 0, list.most());
                return true;
            }
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (getFocused() instanceof EditBox box) {
            if (event.isEscape() || event.isConfirmation()) {
                leaveTextBox(box);
            } else {
                box.keyPressed(event.key(), event.scancode(), event.modifiers());
            }
            // Typing must not close the screen.
            return true;
        }
        return super.keyPressed(event);
    }
}
