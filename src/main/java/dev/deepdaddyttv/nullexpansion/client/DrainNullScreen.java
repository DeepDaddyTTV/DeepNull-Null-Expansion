package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.DeepNullReforged;
import dev.deepdaddyttv.deepnullreforged.block.DockFace;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemeSwitch;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemedParts;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.drain.DrainMenu;
import dev.deepdaddyttv.nullexpansion.drain.PlayerXp;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/** The DrainNull's tank, with buttons to move levels in and out. */
public class DrainNullScreen extends NullScreen<DrainMenu> {
    private static final Identifier LIQUID = NullExpansion.id("textures/gui/liquid_xp.png");
    private static final Identifier LEGACY_SIDE_PANEL = DeepNullReforged.id("textures/gui/widgets/deepnull_info_tab.png");
    private static final int LIQUID_SIZE = 16;

    private boolean sidesOpen;

    public DrainNullScreen(DrainMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.layout().width(false), menu.inventoryY() + 4 * menu.layout().pitch() + (menu.layout().isLegacy() ? 5 : 7),
                menu.dockPos() == null ? new RailTab[]{RailTab.INFO, RailTab.THEME} : new RailTab[]{RailTab.INFO, RailTab.SIDES, RailTab.THEME});
        this.inventoryLabelX = 7;
        this.inventoryLabelY = menu.inventoryY() - (legacyLayout ? 11 : 10);
    }

    // ---- positions ----

    private Box tank() {
        return new Box(leftPos + 7, topPos + (legacyLayout ? 20 : 18), legacyLayout ? 40 : 36, legacyLayout ? 92 : 90);
    }

    private int columnX() {
        return leftPos + (legacyLayout ? 55 : 49);
    }

    /** Store is row 0, Take row 1. */
    private Box amount(int row, int index) {
        int[] widths = legacyLayout ? new int[]{24, 30, 36} : new int[]{22, 26, 32};
        int x = leftPos + imageWidth - (legacyLayout ? 8 : 7);
        for (int i = widths.length - 1; i >= index; i--) {
            x -= widths[i] + (i > index ? 3 : 0);
        }
        return new Box(x, topPos + (legacyLayout ? 52 : 48) + row * 17, widths[index], 15);
    }

    private Box checkboxAt(int row) {
        return new Box(columnX(), topPos + (legacyLayout ? 89 : 85) + row * 12, leftPos + imageWidth - 7 - columnX(), 10);
    }

    private int popupX() {
        int right = leftPos + imageWidth + theme.railWidth() + 4;
        return right + DockSidesPopup.WIDTH <= width - 4 ? right : Math.max(4, leftPos - DockSidesPopup.WIDTH - 4);
    }

    private Box popup() {
        return new Box(popupX(), topPos + 4, DockSidesPopup.WIDTH, DockSidesPopup.HEIGHT);
    }

    private Box popupClose() {
        int size = ThemedParts.closeSize(theme);
        return new Box(popupX() + DockSidesPopup.WIDTH - size - 8, topPos + 15, size, size);
    }

    /** The dock behind the Dock Sides popup, or null while that is closed. */
    private @Nullable DeepNullDockBlockEntity shownDock() {
        return sidesOpen ? DockSidesPopup.dock(menu.dockPos()) : null;
    }

    /** The place of an amount in {@link DrainMenu#LEVELS}. Shift changes 1 to 5 and 10 to 100. */
    private int amountIndex(int button) {
        return button == 2 ? 4 : button + (minecraft.hasShiftDown() ? 2 : 0);
    }

    // ---- drawing ----

    @Override
    protected Component shownTitle() {
        return title;
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawFrame(graphics, true);
        drawTank(graphics);
        long points = menu.drain().points();
        int level = PlayerXp.levelForPoints(points);
        String levels = String.format(Locale.ROOT, "%,d", level);
        int top = topPos + (legacyLayout ? 20 : 18);
        graphics.pose().pushMatrix();
        graphics.pose().translate(columnX(), top);
        graphics.pose().scale(2.0F, 2.0F);
        graphics.text(font, levels, 0, 0, theme.isDark() ? 0xFF80FF20 : 0xFF2C6E00, false);
        graphics.pose().popMatrix();
        int labelX = columnX() + 2 * font.width(levels) + 4;
        fitted(graphics, Component.translatable(level == 1 ? "nullexpansion.drain.level" : "nullexpansion.drain.levels"), labelX, top + 7, leftPos + imageWidth - 7 - labelX, false);
        graphics.text(font, Component.translatable("nullexpansion.drain.points", String.format(Locale.ROOT, "%,d", points)), columnX(), top + 19, hintColor(), false);
        for (int row = 0; row < 2; row++) {
            graphics.text(font, Component.translatable(row == 0 ? "nullexpansion.drain.store" : "nullexpansion.drain.take"), columnX(), amount(row, 0).y() + 4, theme.textColor(), false);
            boolean possible = row == 1 ? points > 0 : points < menu.capacity() && PlayerXp.points(minecraft.player) > 0;
            for (int i = 0; i < 3; i++) {
                Component label = i == 2 ? Component.translatable("nullexpansion.drain.all") : Component.literal(Integer.toString(DrainMenu.LEVELS[amountIndex(i)]));
                button(graphics, amount(row, i), label, mouseX, mouseY, possible);
            }
        }
        checkbox(graphics, checkboxAt(0), Component.translatable("nullexpansion.drain.collect"), menu.drain().collect(), true);
        checkbox(graphics, checkboxAt(1), Component.translatable("nullexpansion.drain.spend"), menu.drain().spend(), true);
        menu.slots.forEach(slot -> drawSlot(graphics, slot.x, slot.y));
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    private void drawTank(GuiGraphicsExtractor graphics) {
        Box tank = tank();
        well(graphics, tank);
        int left = tank.x() + 1;
        int right = tank.x() + tank.width() - 1;
        int bottom = tank.y() + tank.height() - 1;
        int inside = tank.height() - 2;
        long points = menu.drain().points();
        int filled = points == 0 ? 0 : (int) Math.clamp(inside * points / Math.max(1, menu.capacity()), 1, inside);
        for (int y = 0; y < filled; y += LIQUID_SIZE) {
            int height = Math.min(LIQUID_SIZE, filled - y);
            for (int x = left; x < right; x += LIQUID_SIZE) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, LIQUID, x, bottom - y - height, 0, LIQUID_SIZE - height, Math.min(LIQUID_SIZE, right - x), height, LIQUID_SIZE, LIQUID_SIZE);
            }
        }
        int markColor = theme.isLegacy() ? legacyOutline() : theme.isReimagined() ? theme.accentColor() : theme.isDark() ? 0xFF8A8A8A : 0xFF373737;
        for (int i = 1; i < 8; i++) {
            int y = tank.y() + tank.height() * i / 8;
            graphics.fill(right - (i % 2 == 0 ? 11 : 6), y, right, y + 1, markColor);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, titleLabelX, titleLabelY, theme.titleColor(), false);
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, theme.titleColor(), false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        DeepNullDockBlockEntity dock = shownDock();
        if (dock != null) {
            graphics.nextStratum();
            ThemedParts.sidePanel(graphics, theme, LEGACY_SIDE_PANEL, popupX(), topPos + 4, DockSidesPopup.WIDTH);
            graphics.text(font, Component.translatable("dn.dock_side.title"), popupX() + 14, topPos + 16, theme.titleColor(), false);
            ThemedParts.closeButton(graphics, theme, popupClose().x(), popupClose().y(), popupClose().contains(mouseX, mouseY));
            DockSidesPopup.draw(graphics, theme, font, dock, popupX(), topPos + 4, mouseX, mouseY);
        }
        List<Component> tooltip = tooltipAt(mouseX, mouseY, dock);
        if (!tooltip.isEmpty()) {
            graphics.setTooltipForNextFrame(font, tooltip.stream().flatMap(line -> font.split(line, 200).stream()).toList(), mouseX, mouseY);
        }
    }

    private List<Component> tooltipAt(int mouseX, int mouseY, @Nullable DeepNullDockBlockEntity dock) {
        if (dock != null && popup().contains(mouseX, mouseY)) {
            DockFace face = DockSidesPopup.faceAt(popupX(), topPos + 4, mouseX, mouseY);
            return face == null ? List.of() : DockSidesPopup.tooltip(dock, face);
        }
        RailTab rail = railAt(mouseX, mouseY);
        if (rail != null) {
            return rail == RailTab.THEME ? List.of(ThemeSwitch.tooltip(theme)) : rail == RailTab.SIDES ? List.of(Component.translatable("dn.dock_side.tab"))
                    : List.of(Component.translatable("nullexpansion.drain.info.store"), CommonComponents.SPACE,
                    Component.translatable("nullexpansion.drain.info.liquid"), CommonComponents.SPACE, Component.translatable("nullexpansion.drain.info.dock"));
        }
        if (tank().contains(mouseX, mouseY)) {
            return List.of(Component.translatable("nullexpansion.drain.amount", String.format(Locale.ROOT, "%,d", menu.drain().points()), String.format(Locale.ROOT, "%,d", menu.capacity())));
        }
        if (checkboxAt(0).contains(mouseX, mouseY)) {
            return List.of(Component.translatable("nullexpansion.drain.collect.tooltip"));
        }
        return checkboxAt(1).contains(mouseX, mouseY) ? List.of(Component.translatable("nullexpansion.drain.spend.tooltip")) : List.of();
    }

    // ---- input ----

    private boolean press(int button) {
        clickSound();
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        if (shownDock() != null && popup().contains(x, y)) {
            DockFace face = DockSidesPopup.faceAt(popupX(), topPos + 4, x, y);
            if (face != null && event.button() < 2) {
                return press(DrainMenu.BUTTON_SIDE + 2 * face.ordinal() + event.button());
            }
            sidesOpen = !popupClose().contains(x, y);
            return true;
        }
        if (event.button() == 0) {
            RailTab rail = railAt(x, y);
            if (rail == RailTab.THEME) {
                nextTheme();
                return press(DrainMenu.BUTTON_REOPEN);
            } else if (rail != null) {
                sidesOpen = rail == RailTab.SIDES && !sidesOpen;
                return true;
            }
            for (int row = 0; row < 2; row++) {
                for (int i = 0; i < 3; i++) {
                    if (amount(row, i).contains(x, y)) {
                        return press((row == 0 ? DrainMenu.BUTTON_STORE : DrainMenu.BUTTON_TAKE) + amountIndex(i));
                    }
                }
            }
            for (int row = 0; row < 2; row++) {
                if (checkboxAt(row).contains(x, y)) {
                    return press(row == 0 ? DrainMenu.BUTTON_COLLECT : DrainMenu.BUTTON_SPEND);
                }
            }
            if (tank().contains(x, y) && !menu.getCarried().isEmpty()) {
                return press(DrainMenu.BUTTON_FILL);
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top) && !(sidesOpen && popup().contains(mouseX, mouseY)) && railAt(mouseX, mouseY) == null;
    }
}
