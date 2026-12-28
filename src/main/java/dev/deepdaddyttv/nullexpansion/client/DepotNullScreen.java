package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemeSwitch;
import dev.deepdaddyttv.deepnullreforged.inventory.FilterList;
import dev.deepdaddyttv.deepnullreforged.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.depot.DepotMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** The DepotNull screens: a grid of everything it holds with tabs for each sort of gear, and its Filter Upgrade. */
public class DepotNullScreen extends ShelfScreen<DepotMenu> {
    private static final int COLUMNS = 9;
    private static final int TAB_STEP = 21;

    private enum Category {
        ALL(Items.CHEST), TOOLS(Items.IRON_PICKAXE), WEAPONS(Items.IRON_SWORD), ARMOR(Items.IRON_CHESTPLATE), OTHER(Items.SADDLE);

        private final ItemStack icon;

        Category(Item icon) {
            this.icon = new ItemStack(icon);
        }

        private static Category of(ItemStack stack) {
            var equippable = stack.get(DataComponents.EQUIPPABLE);
            if (equippable != null && (equippable.slot().isArmor() || equippable.slot() == EquipmentSlot.BODY)) {
                return ARMOR;
            }
            if (stack.is(ItemTags.SWORDS) || stack.is(Tags.Items.RANGED_WEAPON_TOOLS) || stack.is(Tags.Items.MELEE_WEAPON_TOOLS) && !stack.is(ItemTags.AXES)
                    || stack.is(Items.TRIDENT) || stack.is(Items.MACE)) {
                return WEAPONS;
            }
            return stack.has(DataComponents.TOOL) || stack.is(Tags.Items.TOOLS) || stack.isDamageableItem() && equippable == null ? TOOLS : OTHER;
        }

        private Component label() {
            return Component.translatable("nullexpansion.depot.tab." + name().toLowerCase(Locale.ROOT));
        }
    }

    private enum Sort {
        TYPE(Comparator.comparing(view -> Category.of(view.item()))),
        DURABILITY(Comparator.comparingDouble(view -> view.item().isDamageableItem() ? view.item().getDamageValue() / (double) view.item().getMaxDamage() : 2.0D)),
        ENCHANTMENT(Comparator.comparingInt(view -> -view.item().getEnchantments().size()));

        private final Comparator<ShelfView> order;

        Sort(Comparator<ShelfView> first) {
            this.order = first.thenComparingInt(view -> BuiltInRegistries.ITEM.getId(view.item().getItem()))
                    .thenComparingInt(view -> view.item().getDamageValue()).thenComparingInt(ShelfView::id);
        }

        private Component label() {
            return Component.translatable("nullexpansion.depot.sort." + name().toLowerCase(Locale.ROOT));
        }
    }

    // Kept until the game closes, so that reopening the screen doesn't undo them.
    private static Category category = Category.ALL;
    private static Sort sort = Sort.TYPE;

    public DepotNullScreen(DepotMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, width(menu), menu.inventoryY() + 4 * menu.layout().pitch() + (menu.layout().isLegacy() ? 5 : 7),
                COLUMNS, DepotMenu.ROWS, menu.tier().supportsFilterUpgrade() ? new RailTab[]{RailTab.INFO, RailTab.UPGRADE, RailTab.THEME}
                        : new RailTab[]{RailTab.INFO, RailTab.THEME});
        this.inventoryLabelX = menu.layout().storageX() - (legacyLayout ? 2 : 0);
        this.inventoryLabelY = menu.inventoryY() - (legacyLayout ? 11 : 10);
    }

    /** The list needs room for its scroll bar. */
    private static int width(DepotMenu menu) {
        return menu.layout().width(false) + (menu.view() == DepotMenu.View.ITEMS ? menu.layout().isLegacy() ? 13 : 12 : 0);
    }

    @Override
    protected boolean listView() {
        return menu.view() == DepotMenu.View.ITEMS;
    }

    @Override
    protected int gridY() {
        return menu.gridY();
    }

    @Override
    protected Box searchField() {
        return new Box(leftPos + (legacyLayout ? 8 : 7), topPos + (legacyLayout ? 20 : 18), legacyLayout ? 105 : 88, 14);
    }

    private Box sortButton() {
        Box field = searchField();
        int x = field.x() + field.width() + 4;
        return new Box(x, field.y() - 1, leftPos + imageWidth - (legacyLayout ? 8 : 7) - x, 16);
    }

    private Box tab(Category tab) {
        return new Box(leftPos - 18, topPos + 22 + tab.ordinal() * TAB_STEP, 18, 19);
    }

    private @Nullable Category tabAt(double x, double y) {
        if (listView()) {
            for (Category tab : Category.values()) {
                if (tab(tab).contains(x, y)) {
                    return tab;
                }
            }
        }
        return null;
    }

    private Box back() {
        return new Box(leftPos, topPos - BACK_HEIGHT - 2, 40, BACK_HEIGHT);
    }

    private Box filterButton() {
        int x = menu.layout().storageX() + pitch + 4;
        return new Box(leftPos + x, topPos + (legacyLayout ? 19 : 17), 100, 18);
    }

    private boolean showsFilterButton() {
        return menu.view() == DepotMenu.View.UPGRADE && menu.hasFilter();
    }

    @Override
    protected List<ShelfView> arrange(List<ShelfView> found) {
        return found.stream().filter(view -> category == Category.ALL || Category.of(view.item()) == category).sorted(sort.order).toList();
    }

    // ---- drawing ----

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (listView()) {
            drawTabs(graphics);
        }
        drawFrame(graphics, !listView());
        if (listView()) {
            drawList(graphics, mouseX, mouseY, false);
            button(graphics, sortButton(), sort.label(), mouseX, mouseY, true);
        } else {
            button(graphics, back(), Component.translatable("dn.back.desc"), mouseX, mouseY, true);
            if (showsFilterButton()) {
                button(graphics, filterButton(), Component.translatable("dn.configure_filter.desc"), mouseX, mouseY, true);
            }
        }
        menu.slots.forEach(slot -> drawSlot(graphics, slot.x, slot.y));
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    private void drawTabs(GuiGraphicsExtractor graphics) {
        for (Category tab : Category.values()) {
            Box box = tab(tab);
            if (theme.isLegacy()) {
                well(graphics, new Box(box.x(), box.y(), box.width() + 1, box.height()));
            } else {
                theme.blit(graphics, "rail_tab", box.x(), box.y(), 24, box.height());
            }
            graphics.fakeItem(tab.icon, box.x() + 2, box.y() + 1);
            if (tab == category) {
                graphics.nextStratum();
                graphics.outline(box.x(), box.y(), box.width(), box.height(), theme.isDark() ? 0xFFFFFFFF : 0xFF000000);
            }
        }
    }

    @Override
    protected Component shownTitle() {
        return switch (menu.view()) {
            case ITEMS -> title;
            case UPGRADE -> Component.translatable("nullexpansion.dex.upgrades");
            case FILTER -> Component.translatable("nullexpansion.depot.filter");
        };
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, theme.titleColor(), false);
        if (listView()) {
            String amount = DeepNullCountFormatter.formatExact(menu.total()) + " / " + DeepNullCountFormatter.formatExact(menu.capacity());
            int right = imageWidth - 8;
            graphics.text(font, amount, right - font.width(amount), titleLabelY, theme.titleColor(), false);
            graphics.text(font, font.plainSubstrByWidth(shownTitle().getString(), right - font.width(amount) - titleLabelX - 4), titleLabelX, titleLabelY, theme.titleColor(), false);
            return;
        }
        graphics.text(font, shownTitle(), titleLabelX, titleLabelY, theme.titleColor(), false);
        if (menu.view() == DepotMenu.View.FILTER) {
            graphics.text(font, FilterList.ALLOWED.displayName(), inventoryLabelX, menu.listY(0) - 11, theme.textColor(), false);
            graphics.text(font, FilterList.BLOCKED.displayName(), inventoryLabelX, menu.listY(1) - 11, theme.textColor(), false);
        }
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

    private List<Component> tooltipAt(int mouseX, int mouseY) {
        RailTab rail = railAt(mouseX, mouseY);
        if (rail == RailTab.INFO) {
            return List.of(
                    Component.translatable("nullexpansion.depot.info.store"),
                    CommonComponents.SPACE,
                    Component.translatable("nullexpansion.shelf.info.take"),
                    CommonComponents.SPACE,
                    Component.translatable("nullexpansion.shelf.info.dock"));
        }
        if (rail != null) {
            return List.of(rail == RailTab.THEME ? ThemeSwitch.tooltip(theme) : Component.translatable("nullexpansion.dex.upgrades"));
        }
        Category tab = tabAt(mouseX, mouseY);
        if (tab != null) {
            return List.of(tab.label());
        }
        if (hoveredSlot != null && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            if (hoveredSlot instanceof DepotMenu.FilterSlot) {
                return List.of(Component.translatable("dn.filter_slot.add"));
            }
            if (menu.view() == DepotMenu.View.UPGRADE && hoveredSlot.index == 0) {
                return List.of(new ItemStack(ModItems.FILTER_UPGRADE.get()).getHoverName());
            }
        }
        return List.of();
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = super.getTooltipFromContainerItem(stack);
        if (hoveredSlot instanceof DepotMenu.FilterSlot) {
            return List.of(stack.getHoverName(), Component.translatable("dn.filter_slot.remove").withColor(0xAAAAAA));
        }
        return lines;
    }

    /** The empty upgrade slot shows, faded, the upgrade that goes in it. */
    @Override
    protected void extractSlots(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractSlots(graphics, mouseX, mouseY);
        if (menu.view() == DepotMenu.View.UPGRADE && !menu.getSlot(0).hasItem()) {
            Slot slot = menu.getSlot(0);
            graphics.fakeItem(new ItemStack(ModItems.FILTER_UPGRADE.get()), slot.x, slot.y);
            graphics.nextStratum();
            graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, theme.panelFillColor() & 0xFFFFFF | 0xB0000000);
        }
    }

    // ---- input ----

    @Override
    protected void clickEntry(@Nullable ShelfView view, int button, boolean shift) {
        if (view != null || !menu.getCarried().isEmpty()) {
            send(view, shift && menu.getCarried().isEmpty() ? ShelfMenu.Click.QUICK_MOVE : button == 0 ? ShelfMenu.Click.PICKUP : ShelfMenu.Click.PICKUP_HALF);
        }
    }

    @Override
    protected boolean clickPart(double x, double y) {
        RailTab rail = railAt(x, y);
        if (rail == RailTab.INFO) {
            return true;
        }
        if (rail == RailTab.THEME) {
            nextTheme();
            return open(menu.view());
        }
        if (rail == RailTab.UPGRADE) {
            return open(listView() ? DepotMenu.View.UPGRADE : DepotMenu.View.ITEMS);
        }
        if (!listView()) {
            return back().contains(x, y) ? open(menu.view() == DepotMenu.View.FILTER ? DepotMenu.View.UPGRADE : DepotMenu.View.ITEMS)
                    : showsFilterButton() && filterButton().contains(x, y) && open(DepotMenu.View.FILTER);
        }
        Category tab = tabAt(x, y);
        if (tab != null) {
            category = tab;
        } else if (sortButton().contains(x, y)) {
            sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
        } else {
            return false;
        }
        clickSound();
        refresh(true);
        return true;
    }

    private boolean open(DepotMenu.View view) {
        return press(DepotMenu.BUTTON_VIEW + view.ordinal());
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return tabAt(mouseX, mouseY) == null && !(!listView() && back().contains(mouseX, mouseY)) && super.hasClickedOutside(mouseX, mouseY, left, top);
    }
}
