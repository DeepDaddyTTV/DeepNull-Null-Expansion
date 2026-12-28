package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.client.theme.ThemeSwitch;
import dev.deepdaddyttv.nullexpansion.disc.DiscMenu;
import dev.deepdaddyttv.nullexpansion.disc.Discs;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

/** The DiscNull's screen: its discs on the left, the selected one and the music controls on the right. */
public class DiscNullScreen extends SplitScreen<DiscMenu> {
    public DiscNullScreen(DiscMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, RailTab.INFO, RailTab.THEME);
    }

    // ---- positions ----

    private Box picture() {
        Box place = detail(19, 18, 36, 34);
        return new Box(place.x(), place.y(), place.height(), place.height());
    }

    private Box bar() {
        return detail(62, 55, 4, 4);
    }

    private Box skipButton(boolean forward) {
        Box row = detail(71, 62, 17, 15);
        int width = legacyLayout ? 24 : 21;
        return new Box(forward ? row.x() + row.width() - width : row.x(), row.y(), width, row.height());
    }

    private Box playButton() {
        Box before = skipButton(false);
        return new Box(before.x() + before.width() + 4, before.y(), detailWidth() - 2 * (before.width() + 4), before.height());
    }

    private Box shuffleBox() {
        Box row = detail(94, 80, 9, 9);
        return new Box(row.x(), row.y(), row.width() / 2, row.height());
    }

    private Box repeatBox() {
        Box row = detail(94, 80, 9, 9);
        int offset = legacyLayout ? 62 : 54;
        return new Box(row.x() + offset, row.y(), row.width() - offset, row.height());
    }

    private Box heardButton() {
        return detail(107, 92, 16, 15);
    }

    /** In the order they went in, which is also the order they play in. */
    @Override
    protected List<ShelfView> arrange(List<ShelfView> found) {
        return found.stream().sorted(Comparator.comparingInt(ShelfView::id)).toList();
    }

    private static boolean plays(@Nullable ShelfView view) {
        return view != null && view.note() != 0;
    }

    // ---- drawing ----

    /** A small square on the disc that plays. */
    @Override
    protected void drawMark(GuiGraphicsExtractor graphics, ShelfView view, Box cell) {
        if (plays(view)) {
            cornerMark(graphics, cell);
        }
    }

    @Override
    protected void drawDetails(GuiGraphicsExtractor graphics, @Nullable ShelfView selected, int mouseX, int mouseY) {
        Box picture = picture();
        if (selected != null) {
            well(graphics, picture);
            graphics.pose().pushMatrix();
            graphics.pose().translate(picture.x() + (picture.width() - 32) / 2.0F, picture.y() + (picture.height() - 32) / 2.0F);
            graphics.pose().scale(2.0F, 2.0F);
            graphics.item(selected.item(), 0, 0);
            graphics.pose().popMatrix();
            String artist = Discs.artist(selected.item());
            int textX = picture.x() + picture.width() + 5;
            int textWidth = detailX() + detailWidth() - textX;
            int y = picture.y() + (picture.height() - (artist.isEmpty() ? 8 : 20)) / 2;
            fitted(graphics, Component.literal(Discs.title(selected.item())), textX, y, textWidth, false);
            fitted(graphics, Component.literal(artist), textX, y + 12, textWidth, false, hintColor());
        } else {
            graphics.textWithWordWrap(font, Component.translatable(menu.views().isEmpty() ? "nullexpansion.disc.empty" : "nullexpansion.disc.none_selected"),
                    detailX(), picture.y() + 2, detailWidth(), theme.textColor(), false);
        }

        Box bar = bar();
        graphics.fill(bar.x(), bar.y(), bar.x() + bar.width(), bar.y() + bar.height(), theme.isLegacy() ? legacyFill() : theme.isDark() ? 0xFF101010 : 0xFF555555);
        if (plays(selected)) {
            int filled = (bar.width() - 2) * menu.progress() / 1000;
            graphics.fill(bar.x() + 1, bar.y() + 1, bar.x() + 1 + filled, bar.y() + bar.height() - 1, theme.isDark() ? symbolColor() : 0xFFFFFFFF);
        }

        boolean any = !menu.views().isEmpty();
        skipArrow(graphics, false, any, mouseX, mouseY);
        skipArrow(graphics, true, any, mouseX, mouseY);
        button(graphics, playButton(), Component.translatable(plays(selected) ? "nullexpansion.disc.stop" : "nullexpansion.disc.play"), mouseX, mouseY, selected != null);
        checkbox(graphics, shuffleBox(), Component.translatable("nullexpansion.disc.shuffle"), menu.settings().shuffle(), menu.settings().shuffle());
        checkbox(graphics, repeatBox(), Component.translatable("nullexpansion.disc.repeat"), menu.settings().repeat(), menu.settings().repeat());
        button(graphics, heardButton(), Component.translatable("nullexpansion.disc.heard",
                Component.translatable(everyoneHears() ? "nullexpansion.disc.heard.everyone" : "nullexpansion.disc.heard.me")), mouseX, mouseY, !menu.docked());
    }

    private boolean everyoneHears() {
        return menu.docked() || menu.settings().everyone();
    }

    /** A triangle against a line. */
    private void skipArrow(GuiGraphicsExtractor graphics, boolean forward, boolean active, int mouseX, int mouseY) {
        Box box = skipButton(forward);
        button(graphics, box, CommonComponents.EMPTY, mouseX, mouseY, active);
        int color = theme.buttonTextColor(active) | 0xFF000000;
        int left = box.x() + (box.width() - 6) / 2;
        int top = box.y() + (box.height() - 7) / 2;
        int line = forward ? left + 5 : left;
        graphics.fill(line, top, line + 1, top + 7, color);
        for (int i = 0; i < 4; i++) {
            int x = forward ? left + i : left + 5 - i;
            graphics.fill(x, top + i, x + 1, top + 7 - i, color);
        }
    }

    // ---- input ----

    @Override
    protected List<Component> tooltipAt(int mouseX, int mouseY) {
        RailTab rail = railAt(mouseX, mouseY);
        if (rail == RailTab.INFO) {
            return List.of(
                    Component.translatable("nullexpansion.shelf.info.select"),
                    CommonComponents.SPACE,
                    Component.translatable("nullexpansion.disc.info.hand"),
                    CommonComponents.SPACE,
                    Component.translatable("nullexpansion.disc.info.dock"),
                    CommonComponents.SPACE,
                    Component.translatable("nullexpansion.shelf.info.dock"));
        }
        if (rail != null) {
            return List.of(ThemeSwitch.tooltip(theme));
        }
        String key = skipButton(false).contains(mouseX, mouseY) ? "nullexpansion.disc.previous"
                : skipButton(true).contains(mouseX, mouseY) ? "nullexpansion.disc.next"
                : shuffleBox().contains(mouseX, mouseY) ? "nullexpansion.disc.shuffle.tooltip"
                : repeatBox().contains(mouseX, mouseY) ? "nullexpansion.disc.repeat.tooltip"
                : !heardButton().contains(mouseX, mouseY) ? null
                : menu.docked() ? "nullexpansion.disc.heard.docked" : everyoneHears() ? "nullexpansion.disc.heard.everyone.tooltip" : "nullexpansion.disc.heard.me.tooltip";
        return key == null ? List.of() : List.of(Component.translatable(key));
    }

    @Override
    protected boolean clickPart(double x, double y) {
        RailTab rail = railAt(x, y);
        if (rail == RailTab.INFO) {
            return true;
        }
        if (rail == RailTab.THEME) {
            nextTheme();
            return press(DiscMenu.BUTTON_REOPEN);
        }
        if (shuffleBox().contains(x, y)) {
            return press(DiscMenu.BUTTON_SHUFFLE);
        }
        if (repeatBox().contains(x, y)) {
            return press(DiscMenu.BUTTON_REPEAT);
        }
        if (heardButton().contains(x, y) && !menu.docked()) {
            return press(DiscMenu.BUTTON_HEARD);
        }
        if (menu.views().isEmpty()) {
            return false;
        }
        if (skipButton(false).contains(x, y)) {
            return press(DiscMenu.BUTTON_PREVIOUS);
        }
        if (skipButton(true).contains(x, y)) {
            return press(DiscMenu.BUTTON_NEXT);
        }
        return menu.selected() != null && playButton().contains(x, y) && press(DiscMenu.BUTTON_PLAY);
    }
}
