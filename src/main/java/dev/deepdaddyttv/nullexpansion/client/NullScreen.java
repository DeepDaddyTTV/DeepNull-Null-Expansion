package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.deepnullreforged.block.DockFace;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.deepnullreforged.client.DockAccessPanel;
import dev.deepdaddyttv.deepnullreforged.client.SlotWidgets;
import dev.deepdaddyttv.deepnullreforged.client.theme.NullTheme;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemedParts;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemeSwitch;
import dev.deepdaddyttv.deepnullreforged.DeepNullConfig;
import dev.deepdaddyttv.deepnullreforged.DeepNullReforged;
import dev.deepdaddyttv.deepnullreforged.UiTheme;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.menu.UpgradeMenu;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** What this mod's Null screens share: the panel, side tabs and parts of the player's DeepNull theme. */
abstract class NullScreen<T extends NullMenu> extends AbstractContainerScreen<T> {
    private static final Identifier LEGACY_PANEL = DeepNullReforged.id("textures/gui/deepnull_filter.png");
    private static final Identifier LEGACY_SIDE_PANEL = DeepNullReforged.id("textures/gui/widgets/deepnull_info_tab.png");
    /** The width of DeepNull's Legacy sheets. A wider panel repeats a column. */
    private static final int LEGACY_WIDTH = 202;
    /** Where the header's traces start on those sheets. */
    private static final int LEGACY_TRACES_X = 65;
    private static final int RAIL_STEP = 21;
    /** What an energy column adds to the panel's width. */
    private static final int WIDE_COLUMN = 50;
    private static final int SLIM_COLUMN = 26;
    private static final int LEGACY_FILL_HEIGHT = 180;
    private static final Component BACK = Component.translatable("screen.deepnullreforged.controller.back");

    protected enum RailTab { INFO, UPGRADE, CHARGING, RETURNED, SIDES, ACCESS, THEME }

    private enum Popup { SIDES, ACCESS }

    protected record Box(int x, int y, int width, int height) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    protected NullTheme theme;
    protected final boolean legacyLayout;
    private final List<RailTab> ownTabs;
    private List<RailTab> railTabs = List.of();
    private @Nullable Popup popup;
    private final DockAccessPanel access = new DockAccessPanel();
    /** What the server said when the screen was laid out. */
    private NullMenu.@Nullable Info laidOut;

    protected NullScreen(T menu, Inventory inventory, Component title, int width, int height, RailTab... railTabs) {
        super(menu, inventory, title, width, height);
        this.theme = ThemeSwitch.themeFor(menu.layout(), menu.tier());
        this.legacyLayout = menu.layout().isLegacy();
        this.ownTabs = List.of(railTabs);
        this.titleLabelX = 7;
        this.titleLabelY = 6;
    }

    protected abstract Component shownTitle();

    // ---- layout ----

    /** The width of the energy column on the panel's left, 0 without an Energy Upgrade. The Legacy sizes have a wide one like DeepNull's, but only where it fits. */
    protected int energyWidth() {
        return menu.info().capacity() <= 0 ? 0 : hasWideBar() ? WIDE_COLUMN : SLIM_COLUMN;
    }

    private boolean hasWideBar() {
        return legacyLayout && imageWidth + WIDE_COLUMN + theme.railWidth() + leftOfPanel() + 4 <= width;
    }

    /** The panel's left edge. Everything on it stays at the same distance from {@code leftPos}, so an energy column only moves this. */
    protected int panelX() {
        return leftPos - energyWidth();
    }

    private Box energyBar() {
        boolean wide = energyWidth() == WIDE_COLUMN;
        int top = topPos + menu.layout().storageY() - 1;
        return new Box(panelX() + (wide ? 6 : 8), top, wide ? 48 : 18, topPos + imageHeight - 8 - top);
    }

    /** Room for tabs on the panel's left side. */
    protected int leftOfPanel() {
        return 0;
    }

    /** Room for buttons above the panel. */
    protected int abovePanel() {
        return 0;
    }

    @Override
    protected void init() {
        super.init();
        laidOut = menu.info();
        theme = ThemeSwitch.themeFor(menu.layout(), menu.tier()).withAccent(laidOut.glass());
        railTabs = new ArrayList<>(ownTabs);
        if (laidOut.charging().isPresent()) {
            railTabs.add(railTabs.indexOf(RailTab.UPGRADE) + 1, RailTab.CHARGING);
        }
        if (menu.info().dock().isPresent()) {
            int end = railTabs.indexOf(RailTab.THEME);
            railTabs.add(end, RailTab.ACCESS);
            if (menu.usesDockSides()) {
                railTabs.add(end, RailTab.SIDES);
            }
        }
        // The panel moves over rather than have its side tabs outside the window.
        int energy = energyWidth();
        int farthest = width - imageWidth - theme.railWidth() - 1;
        leftPos = Math.max(leftOfPanel(), Math.min((width - imageWidth - energy) / 2, farthest - energy)) + energy;
        topPos = Math.max(topPos, Math.min(abovePanel(), height - imageHeight - 1));
        titleLabelX = 7 - energy;
        updateSlotWidgets();
    }

    @Override
    protected void updateSlotWidgets() {
        setSlotWidgets(menu.slots.stream().map(this::slotWidget).toList());
    }

    protected SlotWidget slotWidget(Slot slot) {
        return new SlotWidget(slot, minecraft, imageWidth, leftPos, topPos, new SlotWidget.TooltipProvider.WithDefaultFilledSlot(minecraft) {
            @Override
            public Tooltip forFilledSlot(Slot shown, ItemStack stack) {
                List<Component> lines = slotTooltip(shown, stack);
                return lines == null ? super.forFilledSlot(shown, stack) : Tooltip.createForItem(lines, stack);
            }
        });
    }

    /** The tooltip of the item in a slot, or null for the item's own. */
    protected @Nullable List<Component> slotTooltip(Slot slot, ItemStack stack) {
        return null;
    }

    /** What lies under a popup doesn't react to the mouse or to keys. */
    @Override
    protected @Nullable SlotWidget getHoveredSlot() {
        SlotWidget widget = super.getHoveredSlot();
        return widget == null || dialog() != null || popup != null && overPopup(minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()),
                minecraft.mouseHandler.getScaledYPos(minecraft.getWindow())) ? null : widget;
    }

    protected @Nullable Slot hovered() {
        return SlotWidgets.slot(getHoveredSlot());
    }

    /** The slots are groups as large as the area around them, which would take the clicks meant for a text box in between. */
    @Override
    public Optional<GuiEventListener> getChildAt(double x, double y) {
        for (GuiEventListener child : children()) {
            if (child instanceof EditBox && child.isMouseOver(x, y)) {
                return Optional.of(child);
            }
        }
        return super.getChildAt(x, y);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        NullMenu.Info now = menu.info();
        if (laidOut != null && ((now.capacity() > 0) != (laidOut.capacity() > 0) || now.charging().isPresent() != laidOut.charging().isPresent() || !now.dock().equals(laidOut.dock()) || now.glass() != laidOut.glass())) {
            rebuildWidgets();
        }
    }

    protected Box rail(RailTab tab) {
        int top = topPos + (imageHeight - railTabs.size() * RAIL_STEP) / 2;
        return new Box(theme.railX(leftPos, imageWidth), top + railTabs.indexOf(tab) * RAIL_STEP, theme.railWidth(), theme.railHeight());
    }

    private boolean isCharging() {
        return menu.info().charging().orElse(false);
    }

    /** The side tab under the mouse, or null. */
    protected @Nullable RailTab railAt(double x, double y) {
        for (RailTab tab : railTabs) {
            if (rail(tab).contains(x, y)) {
                return tab;
            }
        }
        return null;
    }

    /** The places outside the panel that this screen draws on, for item lists beside it. */
    public List<Rect2i> extraAreas() {
        List<Box> boxes = new ArrayList<>();
        railTabs.forEach(tab -> boxes.add(rail(tab)));
        if (energyWidth() > 0) {
            boxes.add(new Box(panelX(), topPos, energyWidth(), imageHeight));
        }
        if (popup != null) {
            boxes.add(popupBox());
        }
        if (menu.info().controller().isPresent()) {
            boxes.add(controllerButton());
        }
        if (dialog() != null) {
            boxes.add(dialog());
        }
        addOutside(boxes);
        return boxes.stream().map(box -> new Rect2i(box.x, box.y, box.width, box.height)).toList();
    }

    /** Adds the tabs and buttons beside the panel. */
    protected void addOutside(List<Box> boxes) {
    }

    // ---- dock popups and the way back ----

    private Box popupBox() {
        int right = leftPos + imageWidth + theme.railWidth() + 4;
        int x = right + DockSidesPopup.WIDTH <= width - 4 ? right : Math.max(4, panelX() - DockSidesPopup.WIDTH - 4);
        return new Box(x, Math.max(2, Math.min(topPos + 4, height - DockSidesPopup.HEIGHT - 2)), DockSidesPopup.WIDTH, DockSidesPopup.HEIGHT);
    }

    private Box popupClose() {
        Box box = popupBox();
        int size = ThemedParts.closeSize(theme);
        return new Box(box.x + box.width - size - 8, box.y + 11, size, size);
    }

    /** The place of a box that has to be answered or closed first, or null. */
    protected @Nullable Box dialog() {
        return null;
    }

    protected void drawDialog(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
    }

    protected void clickDialog(MouseButtonEvent event) {
    }

    private boolean overPopup(double x, double y) {
        return popup != null && popupBox().contains(x, y);
    }

    /** Back to the list of the Null Controller this was opened from: under the panel as on a DeepNull, or left of it when there is no room. */
    /** Under the panel like DeepNull's. In a low window: left of the panel, above JEI's own buttons, or else a small one under the tabs. */
    private Box controllerButton() {
        int below = topPos + imageHeight + 2;
        if (below + 14 <= height) {
            return new Box(panelX() + (imageWidth + energyWidth() - 60) / 2, below, 60, 14);
        }
        int left = panelX() - 62 - leftOfPanel();
        return left >= 2 ? new Box(left, topPos + imageHeight - 42, 60, 14)
                : new Box(theme.railX(leftPos, imageWidth), topPos + imageHeight - 18, theme.railWidth(), 14);
    }

    private void drawPopup(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Box box = popupBox();
        graphics.nextStratum();
        ThemedParts.sidePanel(graphics, theme, LEGACY_SIDE_PANEL, box.x, box.y, box.width);
        graphics.text(font, Component.translatable(popup == Popup.SIDES ? "dn.dock_side.title" : "dn.dock_access.title"), box.x + 14, box.y + 12, theme.titleColor(), false);
        ThemedParts.closeButton(graphics, theme, popupClose().x, popupClose().y, popupClose().contains(mouseX, mouseY));
        List<Component> tooltip = List.of();
        if (popup == Popup.ACCESS) {
            access.render(graphics, theme, font, menu.info().dock().orElse(null), box.x, box.y, box.width, mouseX, mouseY);
            Component line = access.tooltip(menu.info().dock().orElse(null), box.x, box.y, box.width, mouseX, mouseY);
            tooltip = line == null ? List.of() : List.of(line);
        } else {
            DeepNullDockBlockEntity dock = DockSidesPopup.dock(menu.info().dock().orElse(null));
            if (dock != null) {
                DockSidesPopup.draw(graphics, theme, font, dock, box.x, box.y, mouseX, mouseY);
                DockFace face = DockSidesPopup.faceAt(box.x, box.y, mouseX, mouseY);
                tooltip = face == null ? List.of() : DockSidesPopup.tooltip(dock, face);
            }
        }
        showTooltip(graphics, tooltip, mouseX, mouseY);
    }

    private void clickPopup(MouseButtonEvent event) {
        Box box = popupBox();
        if (popupClose().contains(event.x(), event.y())) {
            clickSound();
            popup = null;
        } else if (popup == Popup.ACCESS) {
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                DockAccessClicks.click(menu.info().dock().orElse(null), box, event.x(), event.y(), this::act);
            }
        } else {
            DockFace face = DockSidesPopup.faceAt(box.x, box.y, event.x(), event.y());
            if (face != null && (event.button() == InputConstants.MOUSE_BUTTON_LEFT || event.button() == InputConstants.MOUSE_BUTTON_RIGHT)) {
                act(event.button() == InputConstants.MOUSE_BUTTON_LEFT ? NullMenu.Action.SIDE : NullMenu.Action.SIDE_BACK, face.ordinal());
            }
        }
    }

    /** Asks the server for something every Null can do. */
    protected void act(NullMenu.Action action, int value) {
        clickSound();
        ClientPacketDistributor.sendToServer(new ModPayloads.UseNull(menu.containerId, action, value));
    }

    // ---- input ----

    @Override
    public final boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (dialog() != null) {
            clickDialog(event);
            return true;
        }
        if (overPopup(event.x(), event.y())) {
            clickPopup(event);
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            RailTab tab = railAt(event.x(), event.y());
            if (tab == RailTab.SIDES || tab == RailTab.ACCESS) {
                Popup wanted = tab == RailTab.SIDES ? Popup.SIDES : Popup.ACCESS;
                clickSound();
                popup = popup == wanted ? null : wanted;
                return true;
            }
            if (tab == RailTab.CHARGING) {
                act(NullMenu.Action.CHARGING, isCharging() ? 0 : 1);
                return true;
            }
            if (tab == RailTab.UPGRADE) {
                act(menu instanceof UpgradeMenu ? NullMenu.Action.OPEN : NullMenu.Action.OPEN_UPGRADES, 0);
                return true;
            }
            if (menu.info().controller().isPresent() && controllerButton().contains(event.x(), event.y())) {
                act(NullMenu.Action.BACK, 0);
                return true;
            }
        }
        return click(event, doubleClick);
    }

    /** A click on anything but a popup and the tabs that every Null has. */
    protected boolean click(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY) {
        return super.hasClickedOutside(mouseX, mouseY) && railAt(mouseX, mouseY) == null && !overPopup(mouseX, mouseY)
                && !new Box(panelX(), topPos, energyWidth(), imageHeight).contains(mouseX, mouseY)
                && !(menu.info().controller().isPresent() && controllerButton().contains(mouseX, mouseY));
    }

    // ---- over everything else ----

    @Override
    public final void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        // What lies under a popup doesn't react to the mouse.
        boolean asking = dialog() != null;
        boolean covered = asking || overPopup(mouseX, mouseY);
        if (covered) {
            graphics.extractWithoutMouse(() -> super.extractRenderState(graphics));
        } else {
            super.extractRenderState(graphics);
        }
        if (menu.info().controller().isPresent()) {
            Box back = controllerButton();
            button(graphics, back, back.width < 60 ? Component.literal("<") : BACK, mouseX, mouseY, true);
        }
        if (popup != null) {
            drawPopup(graphics, asking ? -1000 : mouseX, asking ? -1000 : mouseY);
        }
        if (asking) {
            graphics.nextStratum();
            graphics.fill(0, 0, width, height, 0x90000000);
            drawDialog(graphics, mouseX, mouseY);
        }
        if (covered) {
            return;
        }
        RailTab tab = railAt(mouseX, mouseY);
        if (tab == RailTab.SIDES || tab == RailTab.ACCESS || tab == RailTab.UPGRADE || tab == RailTab.CHARGING || tab == RailTab.THEME) {
            showTooltip(graphics, List.of(switch (tab) {
                case SIDES -> Component.translatable("dn.dock_side.tab");
                case ACCESS -> Component.translatable("dn.dock_access.tab");
                case CHARGING -> Component.translatable(isCharging() ? "dn.charging_on.desc" : "dn.charging_off.desc");
                case THEME -> ThemeSwitch.tooltip(theme);
                default -> Component.translatable("nullexpansion.upgrades");
            }), mouseX, mouseY);
        } else if (menu.info().controller().isPresent() && controllerButton().width < 60 && controllerButton().contains(mouseX, mouseY)) {
            showTooltip(graphics, List.of(BACK), mouseX, mouseY);
        } else if (energyWidth() > 0 && energyBar().contains(mouseX, mouseY)) {
            showTooltip(graphics, List.of(Component.translatable("dn.energy.desc"), Component.literal(DeepNullCountFormatter.formatExact(menu.info().energy())
                    + " / " + DeepNullCountFormatter.formatExact(menu.info().capacity()) + " FE").withColor(0xAAAAAA)), mouseX, mouseY);
        } else {
            drawTooltips(graphics, mouseX, mouseY);
        }
    }

    /** Tooltips, and whatever else goes over the panel. */
    protected void drawTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
    }

    protected void showTooltip(GuiGraphicsExtractor graphics, List<Component> lines, int mouseX, int mouseY) {
        if (!lines.isEmpty()) {
            graphics.setTooltipForNextFrame(font, lines.stream().flatMap(line -> font.split(line, 200).stream()).toList(), mouseX, mouseY);
        }
    }

    /** Switches to the next theme. The caller then reopens the screen, which lays it out again. */
    protected static void nextTheme() {
        DeepNullConfig.setUiTheme(DeepNullConfig.getRenderedUiTheme().next());
    }

    protected void clickSound() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
    }

    // ---- drawing ----

    /** The panel and its side tabs. */
    protected void drawFrame(GuiGraphicsExtractor graphics, boolean headerTraces) {
        if (!theme.isLegacy()) {
            railTabs.forEach(tab -> drawRail(graphics, tab));
        }
        drawPanel(graphics, headerTraces);
        if (theme.isLegacy()) {
            railTabs.forEach(tab -> drawRail(graphics, tab));
        }
    }

    private void drawPanel(GuiGraphicsExtractor graphics, boolean headerTraces) {
        Box panel = new Box(panelX(), topPos, imageWidth + energyWidth(), imageHeight);
        panel(graphics, panel, leftPos + titleLabelX + font.width(shownTitle()), headerTraces);
        if (energyWidth() > 0) {
            drawEnergy(graphics);
        }
    }

    /** A panel with a header, at least as wide as DeepNull's Legacy sheets. */
    protected void panel(GuiGraphicsExtractor graphics, Box box, int titleRight, boolean headerTraces) {
        if (theme.isLegacy()) {
            // A DeepNull only has room for them beside its name when an Energy Upgrade makes the panel wider, so the same goes here.
            legacyHeader(graphics, box, titleRight, headerTraces && energyWidth() > 0);
            int bodyEnd = box.y + box.height - 7;
            for (int y = box.y + 17; y < bodyEnd; y += 6) {
                legacyBand(graphics, box, y, 81, Math.min(6, bodyEnd - y));
            }
            legacyBand(graphics, box, bodyEnd, 176, 7);
            return;
        }
        theme.panel(graphics, box.x, box.y, box.width, box.height);
        if (headerTraces) {
            ThemedParts.circuitHeader(graphics, theme, box.x, box.y, box.width, titleRight);
        } else if (theme.isReimagined()) {
            // Something sits where the traces would be, so only the line under the title is drawn.
            ThemedParts.headerLine(graphics, theme, box.x, box.y, box.width);
        }
    }

    private void drawEnergy(GuiGraphicsExtractor graphics) {
        Box bar = energyBar();
        int inside = bar.height - 2;
        int filled = menu.info().energy() <= 0 ? 0 : (int) Math.clamp((long) inside * menu.info().energy() / menu.info().capacity(), 1, inside);
        if (theme.isLegacy()) {
            graphics.fill(bar.x, bar.y, bar.x + bar.width, bar.y + bar.height, 0xFF272727);
            graphics.outline(bar.x, bar.y, bar.width, bar.height, legacyOutline());
            // The fill of DeepNull's own sheets, which have one for each tier from Diamond up.
            Identifier sheet = DeepNullReforged.id("textures/gui/deepnullscreen" + Math.max(4, menu.tier().ordinal()) + "_energy_fill.png");
            for (int y = 0; y < filled; y += LEGACY_FILL_HEIGHT) {
                int part = Math.min(LEGACY_FILL_HEIGHT, filled - y);
                graphics.blit(GuiPipeline.TEXTURED, sheet, bar.x + 1, bar.y + 1 + inside - filled + y, 7, 19, bar.width - 2, part, 256, 256);
            }
            return;
        }
        theme.blit(graphics, "energy_well", bar.x, bar.y, bar.width, bar.height);
        if (filled > 0) {
            theme.blit(graphics, "energy_fill", bar.x + 1, bar.y + 1 + inside - filled, bar.width - 2, filled, NullTheme.energyTint(menu.tier()));
        }
        int bolt = bar.width > 18 ? 2 : 1;
        theme.blit(graphics, "energy_bolt", bar.x + (bar.width - 6 * bolt) / 2, bar.y + (bar.height - 8 * bolt) / 2, 6 * bolt, 8 * bolt);
    }

    /** The frame of a slot whose item goes at this place on the panel. */
    protected void drawSlot(GuiGraphicsExtractor graphics, int x, int y) {
        if (theme.isLegacy()) {
            graphics.blit(GuiPipeline.TEXTURED, legacySheet(), leftPos + x - 2, topPos + y - 2, 7, 17, 21, 21, 256, 256);
        } else {
            theme.slot(graphics, leftPos + x, topPos + y);
        }
    }

    /** This tier's own Legacy screen: its header traces and slots are in the tier's colour. */
    private Identifier legacySheet() {
        return DeepNullReforged.id("textures/gui/deepnullscreen" + menu.tier().ordinal() + ".png");
    }

    /** The outline of the slots on {@link #legacySheet()}. */
    protected int legacyOutline() {
        return switch (menu.tier()) {
            case REDSTONE -> 0xFFA40303;
            case LAPIS -> 0xFF034FA4;
            case IRON -> 0xFF8A8989;
            case GOLD -> 0xFFB2A802;
            case DIAMOND -> 0xFF09EDF0;
            case EMERALD -> 0xFF09F086;
            case CREATIVE -> 0xFFB409F0;
        };
    }

    /** The inside of the slots on {@link #legacySheet()}. */
    protected int legacyFill() {
        return switch (menu.tier()) {
            case REDSTONE -> 0xFF4A0101;
            case LAPIS -> 0xFF01104A;
            case IRON -> 0xFF252525;
            case GOLD -> 0xFF3A3B01;
            case DIAMOND -> 0xFF013B37;
            case EMERALD -> 0xFF013B23;
            case CREATIVE -> 0xFF250931;
        };
    }

    /** As on DeepNull's wide sheets, the traces keep their distance from the right edge. A title that would run under them hides them. */
    private void legacyHeader(GuiGraphicsExtractor graphics, Box box, int titleRight, boolean traces) {
        int left = box.x;
        int total = box.width;
        int extra = total - LEGACY_WIDTH;
        Identifier sheet = legacySheet();
        graphics.blit(GuiPipeline.TEXTURED, sheet, left, box.y, 0, 0, 40, 17, 256, 256);
        if (traces && titleRight - left <= LEGACY_TRACES_X + extra + 1) {
            if (extra > 0) {
                graphics.blit(GuiPipeline.TEXTURED, sheet, left + 40, box.y, 39, 0, extra, 17, 1, 17, 256, 256);
            }
            graphics.blit(GuiPipeline.TEXTURED, sheet, left + 40 + extra, box.y, 40, 0, 110, 17, 256, 256);
        } else {
            graphics.blit(GuiPipeline.TEXTURED, sheet, left + 40, box.y, 39, 0, total - 92, 17, 1, 17, 256, 256);
        }
        graphics.blit(GuiPipeline.TEXTURED, sheet, left + total - 52, box.y, 150, 0, 52, 17, 256, 256);
    }

    private void legacyBand(GuiGraphicsExtractor graphics, Box box, int y, int v, int bandHeight) {
        Identifier sheet = LEGACY_PANEL;
        int left0 = box.x;
        int extra = box.width - LEGACY_WIDTH;
        int left = extra / 2;
        int right = extra - left;
        graphics.blit(GuiPipeline.TEXTURED, sheet, left0, y, 0, v, 40, bandHeight, 256, 256);
        if (extra > 0) {
            graphics.blit(GuiPipeline.TEXTURED, sheet, left0 + 40, y, 39, v, left, bandHeight, 1, bandHeight, 256, 256);
            graphics.blit(GuiPipeline.TEXTURED, sheet, left0 + 150 + left, y, 150, v, right, bandHeight, 1, bandHeight, 256, 256);
        }
        graphics.blit(GuiPipeline.TEXTURED, sheet, left0 + 40 + left, y, 40, v, 110, bandHeight, 256, 256);
        graphics.blit(GuiPipeline.TEXTURED, sheet, left0 + 150 + extra, y, 150, v, 52, bandHeight, 256, 256);
    }

    private void drawRail(GuiGraphicsExtractor graphics, RailTab tab) {
        Box box = rail(tab);
        if (tab == RailTab.THEME) {
            ThemeSwitch.renderButton(graphics, theme, box.x, box.y);
            return;
        }
        String name = tab.name().toLowerCase(java.util.Locale.ROOT);
        if (theme.isLegacy()) {
            if (tab == RailTab.RETURNED) {
                graphics.blit(GuiPipeline.TEXTURED, NullExpansion.id("textures/gui/legacy_returned_button.png"),
                        box.x, box.y, 0, 0, box.width, box.height, box.width, box.height);
            } else if (tab == RailTab.SIDES || tab == RailTab.ACCESS) {
                graphics.blit(GuiPipeline.TEXTURED, DeepNullReforged.id("textures/gui/widgets/deepnull_dock_" + name + "_button.png"),
                        box.x, box.y, 0, 0, box.width, box.height, box.width, box.height);
            } else if (tab == RailTab.CHARGING) {
                graphics.blit(GuiPipeline.TEXTURED, DeepNullReforged.id("textures/gui/widgets/deepnull_charging_button_" + (isCharging() ? "on" : "off") + ".png"),
                        box.x, box.y, 98, 58, box.width, box.height, 256, 256);
            } else {
                // DeepNull keeps these two tabs on 256 px sheets.
                graphics.blit(GuiPipeline.TEXTURED, DeepNullReforged.id("textures/gui/widgets/deepnull_" + name + "_button.png"),
                        box.x, box.y, 98, tab == RailTab.INFO ? 16 : 37, box.width, box.height, 256, 256);
            }
        } else if (tab == RailTab.RETURNED) {
            theme.blit(graphics, "rail_tab", box.x - 4, box.y, 22, box.height);
            graphics.blitSprite(GuiPipeline.TEXTURED, NullExpansion.id("returned"), box.x + (box.width - 1 - 9) / 2,
                    box.y + (box.height - 8) / 2, 9, 8, symbolColor());
        } else {
            theme.railTab(graphics, box.x, box.y, tab == RailTab.INFO ? NullTheme.RailGlyph.INFO
                    : tab == RailTab.SIDES ? NullTheme.RailGlyph.DOCK_SIDES : tab == RailTab.ACCESS ? NullTheme.RailGlyph.DOCK_ACCESS
                    : tab == RailTab.CHARGING ? isCharging() ? NullTheme.RailGlyph.CHARGING_ON : NullTheme.RailGlyph.CHARGING_OFF : NullTheme.RailGlyph.UPGRADE);
        }
    }

    /** The colour of this theme's rail symbols. */
    protected int symbolColor() {
        if (theme.hasGlassAccent()) {
            return theme.accentColor();
        }
        return switch (theme.theme()) {
            case VANILLA -> 0xFF2B2B2B;
            case VANILLA_DARK -> 0xFFAAAAAA;
            case VANILLA_EXTRA_DARK -> 0xFF969696;
            case MODERN -> 0xFF2BD6E4;
            case LEGACY -> legacyOutline();
            case REIMAGINED -> switch (menu.tier()) {
                case REDSTONE -> 0xFFB76868;
                case LAPIS -> 0xFF688DB7;
                case IRON -> 0xFFAAAAAA;
                case GOLD -> 0xFFBEB968;
                case DIAMOND -> 0xFF6BDADC;
                case EMERALD -> 0xFF6BDCA8;
                case CREATIVE -> 0xFFBE6BDC;
            };
        };
    }

    protected int hintColor() {
        return theme.isDark() ? 0xFFA0A0A0 : 0xFF606060;
    }

    /** A sunken box; Legacy's is drawn in the colours of its slots. */
    protected void well(GuiGraphicsExtractor graphics, Box box) {
        if (theme.isLegacy()) {
            graphics.fill(box.x, box.y, box.x + box.width, box.y + box.height, legacyFill());
            graphics.outline(box.x, box.y, box.width, box.height, legacyOutline());
        } else {
            theme.well(graphics, box.x, box.y, box.width, box.height);
        }
    }

    protected void button(GuiGraphicsExtractor graphics, Box box, Component label, int mouseX, int mouseY, boolean active) {
        ThemedParts.button(graphics, theme, font, box.x, box.y, box.width, box.height, label.getString(), active && box.contains(mouseX, mouseY), active);
    }

    /** A small square in the corner of a kind. */
    protected void cornerMark(GuiGraphicsExtractor graphics, Box cell) {
        int inset = legacyLayout ? 1 : 0;
        graphics.fill(cell.x() + inset, cell.y() + inset, cell.x() + inset + 5, cell.y() + inset + 5, 0xFF000000);
        graphics.fill(cell.x() + inset + 1, cell.y() + inset + 1, cell.x() + inset + 4, cell.y() + inset + 4, theme.isDark() ? symbolColor() : 0xFFFFFFFF);
    }

    /** A tick box with its label; a dim label shows that the option is off or doesn't apply. */
    protected void checkbox(GuiGraphicsExtractor graphics, Box box, Component label, boolean ticked, boolean lit) {
        well(graphics, new Box(box.x, box.y, 9, 9));
        if (ticked) {
            graphics.fill(box.x + 3, box.y + 3, box.x + 6, box.y + 6, theme.theme() == UiTheme.VANILLA ? 0xFFFFFFFF : symbolColor());
        }
        graphics.text(font, label, box.x + 13, box.y + 1, lit ? theme.textColor() : hintColor(), false);
    }

    protected void drawCount(GuiGraphicsExtractor graphics, int count, Box cell) {
        String text = DeepNullCountFormatter.formatCompact(count);
        float scale = Math.min(1.0F, (cell.width() + 1) / (float) font.width(text));
        graphics.pose().pushMatrix();
        graphics.pose().translate(cell.x() + cell.width() + 1 - font.width(text) * scale, cell.y() + cell.height() + 1 - 8 * scale);
        graphics.pose().scale(scale, scale);
        graphics.text(font, text, 0, 0, 0xFFFFFFFF, true);
        graphics.pose().popMatrix();
    }

    /** Text that shrinks, then is cut, to stay within a width. */
    protected void fitted(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, boolean alignRight) {
        fitted(graphics, text, x, y, width, alignRight, theme.textColor());
    }

    protected void fitted(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, boolean alignRight, int color) {
        float scale = Math.clamp(width / (float) Math.max(1, font.width(text)), 0.6F, 1.0F);
        String shown = font.plainSubstrByWidth(text.getString(), (int) Math.ceil(width / scale));
        graphics.pose().pushMatrix();
        graphics.pose().translate(alignRight ? x + width - font.width(shown) * scale : x, y + font.lineHeight * (1.0F - scale) / 2.0F);
        graphics.pose().scale(scale, scale);
        graphics.text(font, shown, 0, 0, color, false);
        graphics.pose().popMatrix();
    }

    /** A number with a button on each side; Shift takes bigger steps. */
    protected void stepper(GuiGraphicsExtractor graphics, Box box, int amount, int mouseX, int mouseY) {
        button(graphics, stepButton(box, true), Component.literal("-"), mouseX, mouseY, true);
        button(graphics, stepButton(box, false), Component.literal("+"), mouseX, mouseY, true);
        String text = DeepNullCountFormatter.formatCompact(amount);
        graphics.text(font, text, box.x + (box.width - font.width(text) + 1) / 2, box.y + (box.height - 7) / 2, theme.textColor(), false);
    }

    private static Box stepButton(Box box, boolean less) {
        return new Box(less ? box.x : box.x + box.width - box.height, box.y, box.height, box.height);
    }

    /** The amount after a click on a stepper, on the next multiple of the step, or -1 when neither button is there. */
    protected int step(Box box, double x, double y, int amount, int small, int big) {
        int step = minecraft.hasShiftDown() ? big : small;
        if (stepButton(box, true).contains(x, y)) {
            clickSound();
            return Math.max(1, (amount - 1) / step * step);
        }
        if (stepButton(box, false).contains(x, y)) {
            clickSound();
            return Math.min(1_000_000, (amount / step + 1) * step);
        }
        return -1;
    }

    /** A line between parts of a panel. */
    protected int dividerColor() {
        return theme.isReimagined() ? theme.accentColor() : theme.isLegacy() ? legacyOutline() : theme.lineColor();
    }

    /** The box behind a line of typed text. */
    protected void drawTextField(GuiGraphicsExtractor graphics, Box field) {
        if (vanillaTextField()) {
            graphics.fill(field.x, field.y, field.x + field.width, field.y + field.height, 0xFFA0A0A0);
            graphics.fill(field.x + 1, field.y + 1, field.x + field.width - 1, field.y + field.height - 1, 0xFF000000);
        } else {
            well(graphics, field);
        }
    }

    /** In the vanilla themes a well is too close to the panel to read as a text box, so they get vanilla's own. */
    protected boolean vanillaTextField() {
        return theme.theme() == UiTheme.VANILLA || theme.theme() == UiTheme.VANILLA_DARK || theme.theme() == UiTheme.VANILLA_EXTRA_DARK;
    }
}
