package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.nullexpansion.diy.DiyMenu;
import dev.deepdaddyttv.nullexpansion.diy.ToolMatch;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.loader.api.FabricLoader;

import java.util.List;

/** The DIYNull screen: its tools, with what the selected one is picked for beside them. */
public class DiyNullScreen extends NullScreen<DiyMenu> {
    public DiyNullScreen(DiyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.layout().isLegacy() ? 244 : 222, menu.inventoryY() + 4 * menu.layout().pitch() + (menu.layout().isLegacy() ? 8 : 11),
                RailTab.INFO, RailTab.UPGRADE, RailTab.THEME);
        this.inventoryLabelX = menu.inventoryX() - (legacyLayout ? 2 : 0);
        this.inventoryLabelY = menu.inventoryY() - (legacyLayout ? 11 : 10);
    }

    // ---- positions ----

    private int detailX() {
        return leftPos + menu.detailX();
    }

    private int detailWidth() {
        return legacyLayout ? 114 : 108;
    }

    private int detailY(int legacy, int vanilla) {
        return topPos + (legacyLayout ? legacy : vanilla);
    }

    private Box ownMod() {
        return new Box(detailX(), detailY(48, 43), detailWidth(), 10);
    }

    private Box transform() {
        return new Box(leftPos + (legacyLayout ? 8 : 7), topPos + menu.gridEnd() + 3, legacyLayout ? 102 : 90, legacyLayout ? 17 : 16);
    }

    // ---- drawing ----

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawFrame(graphics, true);
        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                drawSlot(graphics, slot.x, slot.y);
            }
        }
        button(graphics, transform(), Component.translatable("nullexpansion.diy.transform"), mouseX, mouseY, menu.canTransform());
        drawDetails(graphics);
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    private void drawDetails(GuiGraphicsExtractor graphics) {
        ItemStack tool = menu.selectedTool();
        if (tool.isEmpty()) {
            graphics.textWithWordWrap(font, Component.translatable(anyTool() ? "nullexpansion.diy.none_selected" : "nullexpansion.diy.empty"),
                    detailX(), detailY(21, 19), detailWidth(), theme.textColor(), false);
            return;
        }
        fitted(graphics, tool.getHoverName(), detailY(21, 19), theme.textColor());
        fitted(graphics, modName(tool), detailY(32, 29), theme.textColor());
        int line = detailY(43, 39);
        graphics.fill(detailX(), line, detailX() + detailWidth(), line + 1,
                dividerColor());
        boolean canMatch = ToolMatch.hasOwnMod(tool);
        checkbox(graphics, ownMod(), Component.translatable("nullexpansion.diy.own_mod"), canMatch && menu.ownMod(), canMatch);
        graphics.text(font, Component.translatable("nullexpansion.diy.blocks"), detailX(), detailY(63, 58), theme.textColor(), false);
    }

    private boolean anyTool() {
        return menu.slots.stream().anyMatch(slot -> slot instanceof DiyMenu.ToolSlot && slot.hasItem());
    }

    /** Text that shrinks, then is cut, to stay within the details. */
    private void fitted(GuiGraphicsExtractor graphics, Component text, int y, int color) {
        float scale = Mth.clamp(detailWidth() / (float) Math.max(1, font.width(text)), 0.6F, 1.0F);
        graphics.pose().pushMatrix();
        graphics.pose().translate(detailX(), y + font.lineHeight * (1.0F - scale) / 2.0F);
        graphics.pose().scale(scale, scale);
        graphics.text(font, font.plainSubstrByWidth(text.getString(), (int) Math.ceil(detailWidth() / scale)), 0, 0, color, false);
        graphics.pose().popMatrix();
    }

    private static Component modName(ItemStack tool) {
        String mod = BuiltInRegistries.ITEM.getKey(tool.getItem()).getNamespace();
        return Component.literal(FabricLoader.getInstance().getModContainer(mod).map(container -> container.getMetadata().getName()).orElse(mod));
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
    protected void extractSlots(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractSlots(graphics, mouseX, mouseY);
        if (!menu.selectedTool().isEmpty()) {
            Slot selected = menu.getSlot(menu.selected());
            int edge = legacyLayout ? 2 : 1;
            graphics.nextStratum();
            graphics.outline(selected.x - edge, selected.y - edge, 16 + 2 * edge, 16 + 2 * edge, 0xFFFFFFFF);
        }
    }

    @Override
    protected void drawTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<Component> tooltip = tooltipAt(mouseX, mouseY);
        if (!tooltip.isEmpty()) {
            showTooltip(graphics, tooltip, mouseX, mouseY);
        }
    }

    private List<Component> tooltipAt(int mouseX, int mouseY) {
        RailTab tab = railAt(mouseX, mouseY);
        if (tab == RailTab.INFO) {
            return List.of(
                    Component.translatable("nullexpansion.diy.info.pick"),
                    CommonComponents.SPACE,
                    Component.translatable("nullexpansion.diy.info.screen"),
                    CommonComponents.SPACE,
                    Component.translatable("nullexpansion.diy.info.hand"));
        }
        if (transform().contains(mouseX, mouseY) && !menu.selectedTool().isEmpty()) {
            return List.of(Component.translatable(menu.canTransform() ? "nullexpansion.diy.transform.tooltip" : "nullexpansion.diy.transform.docked"));
        }
        if (!menu.selectedTool().isEmpty() && ownMod().contains(mouseX, mouseY)) {
            return List.of(Component.translatable(ToolMatch.hasOwnMod(menu.selectedTool()) ? "nullexpansion.diy.own_mod.tooltip" : "nullexpansion.diy.own_mod.vanilla"));
        }
        if (hoveredSlot instanceof DiyMenu.BlockSlot && !hoveredSlot.hasItem()) {
            return List.of(Component.translatable("nullexpansion.diy.blocks.tooltip"));
        }
        return List.of();
    }

    // ---- input ----

    @Override
    protected boolean click(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && clickPart(event)) {
            return true;
        }
        return super.click(event, doubleClick);
    }

    private boolean clickPart(MouseButtonEvent event) {
        double x = event.x();
        double y = event.y();
        RailTab tab = railAt(x, y);
        if (tab == RailTab.INFO) {
            return true;
        }
        if (tab == RailTab.THEME) {
            nextTheme();
            return press(DiyMenu.BUTTON_REOPEN);
        }
        if (transform().contains(x, y)) {
            return !menu.canTransform() || press(menu.on(DiyMenu.BUTTON_TRANSFORM));
        }
        if (ownMod().contains(x, y) && ToolMatch.hasOwnMod(menu.selectedTool()) && !menu.selectedTool().isEmpty()) {
            return press(menu.on(DiyMenu.BUTTON_OWN_MOD));
        }
        // The first click on a tool selects it, the next one picks it up.
        for (int slot = 0; slot < menu.slots.size() && menu.getSlot(slot) instanceof DiyMenu.ToolSlot toolSlot; slot++) {
            if (new Box(leftPos + toolSlot.x, topPos + toolSlot.y, 16, 16).contains(x, y)) {
                if (toolSlot.hasItem() && slot != menu.selected() && menu.getCarried().isEmpty() && !event.hasShiftDown()) {
                    menu.showSelected(slot);
                    return press(DiyMenu.BUTTON_SELECT + slot);
                }
                return false;
            }
        }
        return false;
    }

    private boolean press(int button) {
        clickSound();
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        return true;
    }
}
