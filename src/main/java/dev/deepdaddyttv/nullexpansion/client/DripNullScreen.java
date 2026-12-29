package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemedParts;
import dev.deepdaddyttv.nullexpansion.drip.DripLink;
import dev.deepdaddyttv.nullexpansion.drip.DripMenu;
import dev.deepdaddyttv.nullexpansion.drip.Loadout;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The DripNull screen: one loadout at a time, its Returned Items and its upgrade, in the player's DeepNull theme. */
public class DripNullScreen extends NullScreen<DripMenu> {
    private static final int WORN_COLOR = 0xFF3FBF6A;
    private static final int TAB_HEIGHT = 18;
    private static final int TAB_GAP = 2;
    private static final int SIDE_TAB_WIDTH = 18;
    private static final EquipmentSlot[] DOLL_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    private @Nullable EditBox nameBox;
    private int namedLoadout = -1;
    private @Nullable RemotePlayer doll;

    public DripNullScreen(DripMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.layout().width(false), menu.height(), RailTab.INFO, RailTab.UPGRADE, RailTab.RETURNED, RailTab.THEME);
        this.inventoryLabelX = menu.layout().storageX() - (legacyLayout ? 2 : 0);
        this.inventoryLabelY = menu.inventoryY() - (legacyLayout ? 11 : 10);
    }

    private boolean loadoutView() {
        return menu.view() == DripMenu.View.LOADOUT;
    }

    @Override
    protected void init() {
        super.init();
        namedLoadout = -1;
        if (loadoutView()) {
            Box box = nameField();
            nameBox = addRenderableWidget(new EditBox(font, box.x() + 4, box.y() + (box.height() - 7) / 2, box.width() - 8, 10,
                    Component.translatable("nullexpansion.drip.name")));
            nameBox.setMaxLength(Loadout.MAX_NAME);
            nameBox.setBordered(false);
            nameBox.setTextShadow(false);
            nameBox.setTextColor(vanillaTextField() ? 0xFFFFFFFF : theme.textColor());
        }
    }

    // ---- positions ----

    /** The loadout tabs go down the panel's left side when there is no room above it. */
    private boolean tabsBeside() {
        return loadoutView() && imageHeight + TAB_HEIGHT + 3 > height;
    }

    @Override
    protected int leftOfPanel() {
        return tabsBeside() ? SIDE_TAB_WIDTH + TAB_GAP : 0;
    }

    @Override
    protected int abovePanel() {
        return tabsBeside() ? 0 : TAB_HEIGHT + 3;
    }

    private Box tab(int index) {
        int count = menu.loadouts();
        if (tabsBeside()) {
            int step = Math.min(TAB_HEIGHT + TAB_GAP, imageHeight / count);
            return new Box(panelX() - SIDE_TAB_WIDTH - TAB_GAP, topPos + (imageHeight - count * step) / 2 + index * step, SIDE_TAB_WIDTH, step - TAB_GAP);
        }
        int tabWidth = Math.min(32, (imageWidth - (count - 1) * TAB_GAP) / count);
        return new Box(leftPos + index * (tabWidth + TAB_GAP), topPos - TAB_HEIGHT - 2, tabWidth, TAB_HEIGHT);
    }

    @Override
    protected void addOutside(List<Box> boxes) {
        if (loadoutView()) {
            for (int i = 0; i < menu.loadouts(); i++) {
                boxes.add(tab(i));
            }
        } else {
            boxes.add(back());
        }
    }

    private Box back() {
        return new Box(leftPos, topPos - TAB_HEIGHT - 2, 40, TAB_HEIGHT);
    }

    private Box takeAll() {
        return new Box(leftPos + imageWidth - 64, topPos + 2, 59, 13);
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
        drawFrame(graphics, menu.view() != DripMenu.View.RETURNED);
        menu.slots.forEach(slot -> drawSlot(graphics, slot.x, slot.y));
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

    private void drawLoadout(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        for (int i = 0; i < menu.loadouts(); i++) {
            Box box = tab(i);
            boolean lit = i == menu.selected() || box.contains(mouseX, mouseY);
            ThemedParts.button(graphics, theme, font, box.x(), box.y(), box.width(), box.height(), Integer.toString(i + 1), lit, true);
            if (i == menu.selected()) {
                graphics.outline(box.x(), box.y(), box.width(), box.height(), 0xFFFFFFFF);
            }
            if (i == menu.worn()) {
                graphics.fill(box.x() + 3, box.y() + box.height() - 4, box.x() + box.width() - 3, box.y() + box.height() - 3, WORN_COLOR);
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
            graphics.fill(name.x(), name.y(), name.x() + name.width(), name.y() + name.height(), 0xFFA0A0A0);
            graphics.fill(name.x() + 1, name.y() + 1, name.x() + name.width() - 1, name.y() + name.height() - 1, 0xFF000000);
        } else {
            well(graphics, name);
        }

        for (Loadout.Part part : Loadout.Part.values()) {
            Box box = part(part);
            boolean on = menu.covers(part);
            checkbox(graphics, box, partName(part), on, true);
        }
        button(graphics, wear(), wearLabel(), mouseX, mouseY, true);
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

    /** The figure stands in for the player, so it needs no name above it; the world would show one for any other player nearby. */
    static void onNameTag(RenderNameTagEvent.CanRender event) {
        if (Minecraft.getInstance().gui.screen() instanceof DripNullScreen screen && event.getEntity() == screen.doll) {
            event.setCanRender(TriState.FALSE);
        }
    }

    private void drawFigure(GuiGraphicsExtractor graphics, Box box, int mouseX, int mouseY) {
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        if (doll == null) {
            doll = new RemotePlayer(minecraft.level, minecraft.player.getGameProfile());
            // Only entities in the world get an ID, and drawing one asks for it.
            doll.setId(-1);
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
        InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, box.x() + 1, box.y() + 1, box.x() + box.width() - 1, box.y() + box.height() - 1,
                legacyLayout ? 32 : 28, 0.0625F, mouseX, mouseY, doll);
    }

    @Override
    protected Component shownTitle() {
        return switch (menu.view()) {
            case LOADOUT -> title;
            case RETURNED -> Component.translatable("nullexpansion.drip.returned");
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
    protected void drawTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<Component> tooltip = tooltipAt(mouseX, mouseY);
        if (!tooltip.isEmpty()) {
            showTooltip(graphics, tooltip, mouseX, mouseY);
        }
    }

    private List<Component> tooltipAt(int mouseX, int mouseY) {
        RailTab rail = railAt(mouseX, mouseY);
        if (rail != null) {
            return rail == RailTab.RETURNED ? List.of(Component.translatable("nullexpansion.drip.returned.count", menu.returnedStacks())) : List.of(
                        Component.translatable("nullexpansion.drip.info.wear"),
                        CommonComponents.SPACE,
                        Component.translatable("nullexpansion.drip.info.worn"),
                        CommonComponents.SPACE,
                        Component.translatable("nullexpansion.drip.info.returned"),
                        CommonComponents.SPACE,
                        Component.translatable("nullexpansion.drip.info.hand"));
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
    protected boolean click(MouseButtonEvent event, boolean doubleClick) {
        if (nameBox != null && nameBox.isFocused() && !nameField().contains(event.x(), event.y())) {
            finishName();
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int button = buttonAt(event.x(), event.y());
            if (button >= 0) {
                clickSound();
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
                return true;
            }
            if (rail(RailTab.INFO).contains(event.x(), event.y())) {
                return true;
            }
        }
        return super.click(event, doubleClick);
    }

    /** The menu button under the mouse, or -1. */
    private int buttonAt(double x, double y) {
        if (rail(RailTab.THEME).contains(x, y)) {
            nextTheme();
            return DripMenu.BUTTON_VIEW + menu.view().ordinal();
        }
        if (rail(RailTab.RETURNED).contains(x, y)) {
            return viewButton(DripMenu.View.RETURNED);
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
                return menu.on(DripMenu.BUTTON_PART + part.ordinal());
            }
        }
        return wear().contains(x, y) ? menu.on(DripMenu.BUTTON_WEAR) : -1;
    }

    /** A view's own tab goes back to the loadouts. */
    private int viewButton(DripMenu.View view) {
        return DripMenu.BUTTON_VIEW + (menu.view() == view ? DripMenu.View.LOADOUT : view).ordinal();
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        List<Box> boxes = new ArrayList<>();
        addOutside(boxes);
        return super.hasClickedOutside(mouseX, mouseY, left, top) && boxes.stream().noneMatch(box -> box.contains(mouseX, mouseY));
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
