package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.nullexpansion.desk.DeskMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** The DeskNull up to Gold: whole enchanted books, which come out as they went in. */
public class DeskStorageScreen extends DeskScreen {
    private enum Sort {
        NAME(Comparator.comparing(view -> bookName(view.item()))),
        LEVEL(Comparator.comparingInt(view -> -enchantments(view.item()).entrySet().stream().mapToInt(entry -> entry.getIntValue()).max().orElse(0))),
        COUNT(Comparator.comparingInt(view -> -view.count()));

        private final Comparator<ShelfView> order;

        Sort(Comparator<ShelfView> first) {
            this.order = first.thenComparing(view -> bookName(view.item())).thenComparingInt(ShelfView::id);
        }

        private Component label() {
            return Component.translatable("nullexpansion.desk.sort." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static Sort sort = Sort.NAME;

    public DeskStorageScreen(DeskMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private static ItemEnchantments enchantments(ItemStack book) {
        return book.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
    }

    private static String bookName(ItemStack book) {
        return enchantments(book).entrySet().stream().map(entry -> Enchantment.getFullname(entry.getKey(), entry.getIntValue()).getString()).sorted()
                .collect(Collectors.joining(", "));
    }

    @Override
    protected int listWidth() {
        return legacyLayout ? 189 : 163;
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

    @Override
    protected List<ShelfView> arrange(List<ShelfView> found) {
        return found.stream().sorted(sort.order).toList();
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawFrame(graphics, false);
        drawList(graphics, mouseX, mouseY, false);
        button(graphics, sortButton(), sort.label(), mouseX, mouseY, true);
        menu.slots.forEach(slot -> drawSlot(graphics, slot.x, slot.y));
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void drawRow(GuiGraphicsExtractor graphics, ShelfView view, Box row) {
        graphics.item(view.item(), row.x() + 2, row.y());
        String count = DeepNullCountFormatter.formatExact(view.count());
        int right = row.x() + row.width() - 5;
        graphics.text(font, count, right - font.width(count), row.y() + 5, listTextColor(), false);
        fitted(graphics, Component.literal(bookName(view.item())), row.x() + 23, row.y() + 5, right - font.width(count) - 6 - row.x() - 23, false, listTextColor());
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractLabels(graphics, mouseX, mouseY);
        String amount = DeepNullCountFormatter.formatExact(menu.total()) + " / " + DeepNullCountFormatter.formatExact(menu.capacity());
        graphics.text(font, amount, imageWidth - 8 - font.width(amount), titleLabelY, theme.titleColor(), false);
    }

    @Override
    protected void drawTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.drawTooltips(graphics, mouseX, mouseY);
        drawEntryTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected List<Component> tooltipAt(int mouseX, int mouseY) {
        return List.of();
    }

    @Override
    protected List<Component> info() {
        return List.of(Component.translatable("nullexpansion.depot.info.store"), CommonComponents.SPACE,
                Component.translatable("nullexpansion.shelf.info.take"), CommonComponents.SPACE,
                Component.translatable("nullexpansion.shelf.info.dock"));
    }

    @Override
    protected void clickEntry(@Nullable ShelfView view, int button, boolean shift) {
        if (view != null || !menu.getCarried().isEmpty()) {
            send(view, shift && menu.getCarried().isEmpty() ? ShelfMenu.Click.QUICK_MOVE : button == InputConstants.MOUSE_BUTTON_LEFT ? ShelfMenu.Click.PICKUP : ShelfMenu.Click.PICKUP_HALF);
        }
    }

    @Override
    protected boolean clickPart(double x, double y) {
        if (sortButton().contains(x, y)) {
            sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
            clickSound();
            refresh(true);
            return true;
        }
        return super.clickPart(x, y);
    }
}
