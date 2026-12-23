package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.DeepNullConfig;
import dev.deepdaddyttv.deepnullreforged.DeepNullReforged;
import dev.deepdaddyttv.deepnullreforged.UiTheme;
import dev.deepdaddyttv.deepnullreforged.client.theme.NullTheme;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemeSwitch;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemedParts;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.drip.DripLink;
import dev.deepdaddyttv.nullexpansion.drip.DripMenu;
import dev.deepdaddyttv.nullexpansion.drip.Loadout;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The DripNull screen: one loadout at a time, its Returned Items and its upgrade, in the player's DeepNull theme. */
public class DripNullScreen extends AbstractContainerScreen<DripMenu> {
    private static final Identifier LEGACY_PANEL = DeepNullReforged.id("textures/gui/deepnull_filter.png");
    private static final int WORN_COLOR = 0xFF3FBF6A;
    private static final int TAB_HEIGHT = 18;
    private static final int TAB_GAP = 2;
    private static final int RAIL_STEP = 21;
    private static final EquipmentSlot[] DOLL_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    private enum Tab { INFO, UPGRADE, RETURNED, THEME }

    private record Box(int x, int y, int width, int height) {
        private boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    private final NullTheme theme;
    private final boolean legacyLayout;
    private @Nullable EditBox nameBox;
    private int namedLoadout = -1;
    private @Nullable RemotePlayer doll;

    public DripNullScreen(DripMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.layout().width(false), menu.height());
        this.theme = ThemeSwitch.themeFor(menu.layout(), menu.tier());
        this.legacyLayout = menu.layout().isLegacy();
        this.titleLabelX = 7;
        this.titleLabelY = 6;
        this.inventoryLabelX = menu.layout().storageX() - (legacyLayout ? 2 : 0);
        this.inventoryLabelY = menu.inventoryY() - (legacyLayout ? 11 : 10);
    }

    private boolean loadoutView() {
        return menu.view() == DripMenu.View.LOADOUT;
    }

    @Override
    protected void init() {
        // Leave room for the tabs above the panel.
        super.init();
        topPos = Math.max(topPos, Math.min(TAB_HEIGHT + 4, height - imageHeight - 2));
        namedLoadout = -1;
        if (loadoutView()) {
            Box box = nameField();
            nameBox = addRenderableWidget(new EditBox(font, box.x + 4, box.y + (box.height - 7) / 2, box.width - 8, 10,
                    Component.translatable("nullexpansion.drip.name")));
            nameBox.setMaxLength(Loadout.MAX_NAME);
            nameBox.setBordered(false);
            nameBox.setTextShadow(false);
            nameBox.setTextColor(vanillaTextField() ? 0xFFFFFFFF : theme.textColor());
        }
    }

    // ---- positions ----

    private Box tab(int index) {
        int count = menu.loadouts();
        int tabWidth = Math.min(32, (imageWidth - (count - 1) * TAB_GAP) / count);
        return new Box(leftPos + index * (tabWidth + TAB_GAP), topPos - TAB_HEIGHT - 2, tabWidth, TAB_HEIGHT);
    }

    private Box back() {
        return new Box(leftPos, topPos - TAB_HEIGHT - 2, 40, TAB_HEIGHT);
    }

    private Box takeAll() {
        return new Box(leftPos + imageWidth - 64, topPos + 2, 59, 13);
    }

    private Box rail(Tab tab) {
        int top = topPos + (imageHeight - Tab.values().length * RAIL_STEP) / 2;
        return new Box(theme.railX(leftPos, imageWidth), top + tab.ordinal() * RAIL_STEP, theme.railWidth(), theme.railHeight());
    }

    private Box figure() {
        return legacyLayout ? new Box(leftPos + 30, topPos + 19, 50, 81) : new Box(leftPos + 27, topPos + 17, 44, 72);
    }

    private int columnX() {
        return leftPos + (legacyLayout ? 107 : 97);
    }

    private int columnWidth() {
        return legacyLayout ? 88 : 72;
    }

    private Box nameField() {
        return new Box(columnX(), topPos + (legacyLayout ? 19 : 17), columnWidth(), legacyLayout ? 15 : 14);
    }

    private Box part(Loadout.Part part) {
        int y = legacyLayout ? 37 + part.ordinal() * 11 : 33 + part.ordinal() * 10;
        return new Box(columnX(), topPos + y, columnWidth(), 10);
    }

    private Box wear() {
        return new Box(columnX(), topPos + (legacyLayout ? 83 : 73), columnWidth(), legacyLayout ? 17 : 16);
    }

    // ---- drawing ----

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!theme.isLegacy()) {
            for (Tab tab : Tab.values()) {
                drawRail(graphics, tab);
            }
        }
        drawPanel(graphics);
        if (theme.isLegacy()) {
            for (Tab tab : Tab.values()) {
                drawRail(graphics, tab);
            }
        }
        if (loadoutView()) {
            drawLoadout(graphics, mouseX, mouseY);
        } else {
            button(graphics, back(), Component.translatable("dn.back.desc"), mouseX, mouseY, true);
            if (menu.view() == DripMenu.View.RETURNED) {
                button(graphics, takeAll(), Component.translatable("nullexpansion.drip.take_all"), mouseX, mouseY, menu.returnedStacks() > 0);
            }
        }
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    private void drawPanel(GuiGraphicsExtractor graphics) {
        if (theme.isLegacy()) {
            legacyBand(graphics, legacySheet(), topPos, 0, 17);
            int bodyEnd = topPos + imageHeight - 7;
            for (int y = topPos + 17; y < bodyEnd; y += 6) {
                legacyBand(graphics, LEGACY_PANEL, y, 81, Math.min(6, bodyEnd - y));
            }
            legacyBand(graphics, LEGACY_PANEL, bodyEnd, 176, 7);
        } else {
            theme.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
            if (menu.view() != DripMenu.View.RETURNED) {
                ThemedParts.circuitHeader(graphics, theme, leftPos, topPos, imageWidth, leftPos + titleLabelX + font.width(shownTitle()));
            } else if (theme.isReimagined()) {
                // Take all sits where the traces would be, so only the line under the title is drawn.
                graphics.fill(leftPos + 3, topPos + 16, leftPos + imageWidth - 4, topPos + 17, theme.accentColor());
            }
        }
        for (Slot slot : menu.slots) {
            if (theme.isLegacy()) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, legacySheet(), leftPos + slot.x - 2, topPos + slot.y - 2, 7, 17, 21, 21, 256, 256);
            } else {
                theme.slot(graphics, leftPos + slot.x, topPos + slot.y);
            }
        }
    }

    /** This tier's own Legacy screen: its header traces and slots are in the tier's colour. */
    private Identifier legacySheet() {
        return DeepNullReforged.id("textures/gui/deepnullscreen" + menu.tier().ordinal() + ".png");
    }

    /** The outline of the slots on {@link #legacySheet()}. */
    private int legacyOutline() {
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
    private int legacyFill() {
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

    private void legacyBand(GuiGraphicsExtractor graphics, Identifier sheet, int y, int v, int bandHeight) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, leftPos, y, 0, v, imageWidth, bandHeight, 256, 256);
    }

    private void drawRail(GuiGraphicsExtractor graphics, Tab tab) {
        Box box = rail(tab);
        if (tab == Tab.THEME) {
            ThemeSwitch.renderButton(graphics, theme, box.x, box.y);
            return;
        }
        String name = tab.name().toLowerCase(java.util.Locale.ROOT);
        if (theme.isLegacy()) {
            if (tab == Tab.RETURNED) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, NullExpansion.id("textures/gui/legacy_returned_button.png"),
                        box.x, box.y, 0, 0, box.width, box.height, box.width, box.height);
            } else {
                // DeepNull keeps these two tabs on 256 px sheets.
                graphics.blit(RenderPipelines.GUI_TEXTURED, DeepNullReforged.id("textures/gui/widgets/deepnull_" + name + "_button.png"),
                        box.x, box.y, 98, tab == Tab.INFO ? 16 : 37, box.width, box.height, 256, 256);
            }
        } else if (tab == Tab.RETURNED) {
            theme.blit(graphics, "rail_tab", box.x - 4, box.y, 22, box.height);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, NullExpansion.id("returned"), box.x + (box.width - 1 - 9) / 2,
                    box.y + (box.height - 8) / 2, 9, 8, symbolColor());
        } else {
            theme.railTab(graphics, box.x, box.y, tab == Tab.INFO ? NullTheme.RailGlyph.INFO : NullTheme.RailGlyph.UPGRADE);
        }
    }

    /** The colour of this theme's rail symbols. */
    private int symbolColor() {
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

    private void drawLoadout(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        for (int i = 0; i < menu.loadouts(); i++) {
            Box box = tab(i);
            boolean lit = i == menu.selected() || box.contains(mouseX, mouseY);
            ThemedParts.button(graphics, theme, font, box.x, box.y, box.width, box.height, Integer.toString(i + 1), lit, true);
            if (i == menu.selected()) {
                graphics.outline(box.x, box.y, box.width, box.height, 0xFFFFFFFF);
            }
            if (i == menu.worn()) {
                graphics.fill(box.x + 3, box.y + box.height - 4, box.x + box.width - 3, box.y + box.height - 3, WORN_COLOR);
            }
        }

        Box figure = figure();
        well(graphics, figure);
        drawFigure(graphics, figure, mouseX, mouseY);

        if (nameBox != null) {
            if (namedLoadout != menu.selected()) {
                namedLoadout = menu.selected();
                nameBox.setValue(menu.name(namedLoadout));
            }
            nameBox.setHint(DripLink.displayName(menu.selected(), "").copy().withColor(hintColor() & 0xFFFFFF));
        }
        Box name = nameField();
        if (vanillaTextField()) {
            graphics.fill(name.x, name.y, name.x + name.width, name.y + name.height, 0xFFA0A0A0);
            graphics.fill(name.x + 1, name.y + 1, name.x + name.width - 1, name.y + name.height - 1, 0xFF000000);
        } else {
            well(graphics, name);
        }

        for (Loadout.Part part : Loadout.Part.values()) {
            Box box = part(part);
            boolean on = menu.covers(part);
            well(graphics, new Box(box.x, box.y, 9, 9));
            if (on) {
                graphics.fill(box.x + 3, box.y + 3, box.x + 6, box.y + 6, theme.theme() == UiTheme.VANILLA ? 0xFFFFFFFF : symbolColor());
            }
            graphics.text(font, partName(part), box.x + 13, box.y + 1, on ? theme.textColor() : hintColor(), false);
        }
        button(graphics, wear(), wearLabel(), mouseX, mouseY, true);
    }

    private int hintColor() {
        return theme.isDark() ? 0xFFA0A0A0 : 0xFF606060;
    }

    private static Component partName(Loadout.Part part) {
        return Component.translatable("nullexpansion.drip.part." + part.name().toLowerCase(java.util.Locale.ROOT));
    }

    private Component wearLabel() {
        if (menu.secondsLeft() > 0) {
            return Component.translatable("nullexpansion.drip.cancel", menu.secondsLeft());
        }
        if (menu.worn() == menu.selected()) {
            return Component.translatable("nullexpansion.drip.take_off");
        }
        return Component.translatable(savesWornGear() ? "nullexpansion.drip.save" : "nullexpansion.drip.wear");
    }

    /** With nothing worn, wearing an empty loadout keeps the player's gear on and makes it the loadout's. */
    private boolean savesWornGear() {
        return menu.worn() < 0 && menu.selectedIsEmpty();
    }

    private void drawFigure(GuiGraphicsExtractor graphics, Box box, int mouseX, int mouseY) {
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        if (doll == null) {
            doll = new RemotePlayer(minecraft.level, minecraft.player.getGameProfile());
            var synced = minecraft.player.getEntityData().getNonDefaultValues();
            if (synced != null) {
                doll.getEntityData().assignValues(synced);
            }
            doll.setPose(Pose.STANDING);
        }
        for (int i = 0; i < DOLL_SLOTS.length; i++) {
            Loadout.Part part = i == DripMenu.OFFHAND_SLOT ? Loadout.Part.OFFHAND : Loadout.Part.ARMOR;
            ItemStack stack = menu.covers(part) ? menu.getSlot(i).getItem() : ItemStack.EMPTY;
            if (doll.getItemBySlot(DOLL_SLOTS[i]) != stack) {
                doll.setItemSlot(DOLL_SLOTS[i], stack);
            }
        }
        InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, box.x + 1, box.y + 1, box.x + box.width - 1, box.y + box.height - 1,
                legacyLayout ? 32 : 28, 0.0625F, mouseX, mouseY, doll);
    }

    /** A sunken box; Legacy's is drawn in the colours of its slots. */
    private void well(GuiGraphicsExtractor graphics, Box box) {
        if (theme.isLegacy()) {
            graphics.fill(box.x, box.y, box.x + box.width, box.y + box.height, legacyFill());
            graphics.outline(box.x, box.y, box.width, box.height, legacyOutline());
        } else {
            theme.well(graphics, box.x, box.y, box.width, box.height);
        }
    }

    private void button(GuiGraphicsExtractor graphics, Box box, Component label, int mouseX, int mouseY, boolean active) {
        ThemedParts.button(graphics, theme, font, box.x, box.y, box.width, box.height, label.getString(), active && box.contains(mouseX, mouseY), active);
    }

    /** In the vanilla themes a well is too close to the panel to read as a text box, so they get vanilla's own. */
    private boolean vanillaTextField() {
        return theme.theme() == UiTheme.VANILLA || theme.theme() == UiTheme.VANILLA_DARK || theme.theme() == UiTheme.VANILLA_EXTRA_DARK;
    }

    private Component shownTitle() {
        return switch (menu.view()) {
            case LOADOUT -> title;
            case RETURNED -> Component.translatable("nullexpansion.drip.returned");
            case UPGRADE -> Component.translatable("nullexpansion.drip.upgrades");
        };
    }

    /** A part that is off shows its slots faded: whatever is in them stays stored. */
    @Override
    protected void extractSlots(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractSlots(graphics, mouseX, mouseY);
        if (!loadoutView()) {
            return;
        }
        // Items are drawn over anything else on their layer, so the fade needs the next one.
        graphics.nextStratum();
        for (int i = 0; i < DripMenu.LOADOUT_SLOTS; i++) {
            if (!menu.covers(Loadout.Part.of(DripMenu.inventorySlot(i)))) {
                Slot slot = menu.getSlot(i);
                graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, theme.panelFillColor() & 0xFFFFFF | 0xB0000000);
            }
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, shownTitle(), titleLabelX, titleLabelY, theme.titleColor(), false);
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, theme.titleColor(), false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        List<Component> tooltip = tooltipAt(mouseX, mouseY);
        if (!tooltip.isEmpty()) {
            graphics.setTooltipForNextFrame(font, tooltip.stream().flatMap(line -> font.split(line, 200).stream()).toList(), mouseX, mouseY);
        }
    }

    private List<Component> tooltipAt(int mouseX, int mouseY) {
        for (Tab tab : Tab.values()) {
            if (rail(tab).contains(mouseX, mouseY)) {
                return switch (tab) {
                    case INFO -> List.of(
                            Component.translatable("nullexpansion.drip.info.wear"),
                            CommonComponents.SPACE,
                            Component.translatable("nullexpansion.drip.info.worn"),
                            CommonComponents.SPACE,
                            Component.translatable("nullexpansion.drip.info.returned"),
                            CommonComponents.SPACE,
                            Component.translatable("nullexpansion.drip.info.hand"));
                    case UPGRADE -> List.of(Component.translatable("nullexpansion.drip.upgrades"));
                    case RETURNED -> List.of(Component.translatable("nullexpansion.drip.returned.count", menu.returnedStacks()));
                    case THEME -> List.of(ThemeSwitch.tooltip(theme));
                };
            }
        }
        if (!loadoutView()) {
            return List.of();
        }
        for (int i = 0; i < menu.loadouts(); i++) {
            if (tab(i).contains(mouseX, mouseY)) {
                Component name = DripLink.displayName(i, menu.name(i));
                return i == menu.worn() ? List.of(name, Component.translatable("nullexpansion.drip.tooltip.worn")) : List.of(name);
            }
        }
        if (part(Loadout.Part.INVENTORY).contains(mouseX, mouseY)) {
            List<Component> lines = new ArrayList<>(List.of(Component.translatable("nullexpansion.drip.part.inventory.tooltip")));
            if (menu.storedInventoryStacks() > 0) {
                lines.add(Component.translatable("nullexpansion.drip.part.inventory.stored", menu.storedInventoryStacks()));
            }
            return lines;
        }
        if (wear().contains(mouseX, mouseY) && menu.secondsLeft() == 0) {
            return List.of(Component.translatable(savesWornGear() ? "nullexpansion.drip.save.tooltip"
                    : menu.worn() == menu.selected() ? "nullexpansion.drip.take_off.tooltip" : "nullexpansion.drip.wear.tooltip"));
        }
        return List.of();
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = super.getTooltipFromContainerItem(stack);
        if (menu.view() == DripMenu.View.RETURNED && hoveredSlot != null && !(hoveredSlot.container instanceof Inventory)) {
            lines = new ArrayList<>(lines);
            lines.add(Component.translatable("nullexpansion.drip.returned.why").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        return lines;
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (nameBox != null && nameBox.isFocused() && !nameField().contains(event.x(), event.y())) {
            finishName();
        }
        if (event.button() == 0) {
            int button = buttonAt(event.x(), event.y());
            if (button >= 0) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
                return true;
            }
            if (rail(Tab.INFO).contains(event.x(), event.y())) {
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** The menu button under the mouse, or -1. */
    private int buttonAt(double x, double y) {
        if (rail(Tab.THEME).contains(x, y)) {
            DeepNullConfig.setUiTheme(DeepNullConfig.getRenderedUiTheme().next());
            return DripMenu.BUTTON_VIEW + menu.view().ordinal();
        }
        if (rail(Tab.RETURNED).contains(x, y)) {
            return viewButton(DripMenu.View.RETURNED);
        }
        if (rail(Tab.UPGRADE).contains(x, y)) {
            return viewButton(DripMenu.View.UPGRADE);
        }
        if (!loadoutView()) {
            if (back().contains(x, y)) {
                return viewButton(DripMenu.View.LOADOUT);
            }
            return menu.view() == DripMenu.View.RETURNED && menu.returnedStacks() > 0 && takeAll().contains(x, y) ? DripMenu.BUTTON_TAKE_ALL : -1;
        }
        for (int i = 0; i < menu.loadouts(); i++) {
            if (tab(i).contains(x, y)) {
                return DripMenu.BUTTON_SELECT + i;
            }
        }
        for (Loadout.Part part : Loadout.Part.values()) {
            if (part(part).contains(x, y)) {
                return DripMenu.BUTTON_PART + part.ordinal();
            }
        }
        return wear().contains(x, y) ? DripMenu.BUTTON_WEAR : -1;
    }

    /** A view's own tab goes back to the loadouts. */
    private int viewButton(DripMenu.View view) {
        return DripMenu.BUTTON_VIEW + (menu.view() == view ? DripMenu.View.LOADOUT : view).ordinal();
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        for (Tab tab : Tab.values()) {
            if (rail(tab).contains(mouseX, mouseY)) {
                return false;
            }
        }
        return super.hasClickedOutside(mouseX, mouseY, left, top) && mouseY < top - TAB_HEIGHT - 2 | mouseY >= top | mouseX < left | mouseX >= left + imageWidth;
    }

    private void finishName() {
        if (nameBox == null) {
            return;
        }
        String name = nameBox.getValue().strip();
        if (namedLoadout >= 0 && !name.equals(menu.name(namedLoadout))) {
            menu.rename(namedLoadout, name);
            ClientPacketDistributor.sendToServer(new ModPayloads.RenameLoadout(menu.containerId, namedLoadout, name));
        }
        nameBox.setFocused(false);
        setFocused(null);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (nameBox != null && nameBox.isFocused()) {
            if (event.isEscape() || event.isConfirmation()) {
                finishName();
            } else {
                nameBox.keyPressed(event);
            }
            // Typing a name must not close the screen or move items.
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void removed() {
        finishName();
        super.removed();
    }
}
