package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.nullexpansion.desk.Books;
import dev.deepdaddyttv.nullexpansion.desk.DeskMenu;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** The DeskNull from Diamond up: every enchantment with the highest level its books make, and the next book to make from them. */
public class DeskMakingScreen extends DeskScreen {
    private static final int CHOICE_ROWS = 4;
    private static final int BAD_COLOR = 0xFFFF6B6B;
    private static final Comparator<ShelfView> ORDER = Comparator.<ShelfView, String>comparing(view -> name(view).getString()).thenComparingInt(ShelfView::id);

    private int choiceScroll;

    public DeskMakingScreen(DeskMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private static Component name(ShelfView view) {
        return Books.enchantment(view.item()).value().description();
    }

    private static Component level(int level) {
        return Component.translatable("enchantment.level." + level);
    }

    private static String points(long points) {
        return String.format(Locale.ROOT, "%,d", points);
    }

    // ---- positions ----

    @Override
    protected int listWidth() {
        return legacyLayout ? 142 : 126;
    }

    @Override
    protected Box searchField() {
        return new Box(leftPos + (legacyLayout ? 8 : 7), topPos + (legacyLayout ? 20 : 18), listWidth() + 10, 14);
    }

    private int detailX() {
        return leftPos + menu.detailX();
    }

    private int detailWidth() {
        return legacyLayout ? 111 : 100;
    }

    /** The part of a chosen enchantment's row with its level and buttons. */
    private Box choiceRow(int row) {
        return new Box(detailX(), topPos + (legacyLayout ? 41 : 36) + row * (legacyLayout ? 14 : 13), detailWidth(), legacyLayout ? 13 : 12);
    }

    private Box lower(int row) {
        Box box = choiceRow(row);
        return new Box(box.x() + box.width() - 47, box.y(), 13, box.height());
    }

    private Box raise(int row) {
        Box box = choiceRow(row);
        return new Box(box.x() + box.width() - 13, box.y(), 13, box.height());
    }

    private Box withdraw() {
        return new Box(detailX(), topPos + (legacyLayout ? 126 : 113), detailWidth(), legacyLayout ? 17 : 16);
    }

    private int maxChoiceScroll() {
        return Math.max(0, menu.choices().size() - CHOICE_ROWS);
    }

    // ---- drawing ----

    @Override
    protected List<ShelfView> arrange(List<ShelfView> found) {
        return found.stream().sorted(ORDER).toList();
    }

    @Override
    protected boolean highlighted(ShelfView view) {
        return view.note() != 0;
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        drawFrame(graphics, true);
        drawList(graphics, mouseX, mouseY, false);
        menu.slots.forEach(slot -> drawSlot(graphics, slot.x, slot.y));
        drawNewBook(graphics, mouseX, mouseY);
        super.extractContents(graphics);
    }

    @Override
    protected void drawRow(GuiGraphicsExtractor graphics, ShelfView view, Box row) {
        Holder<Enchantment> enchantment = Books.enchantment(view.item());
        int highest = Books.highestLevel(enchantment, view.count());
        Component level = level(highest);
        int right = row.x() + row.width() - 3;
        int textY = row.y() + (legacyLayout ? 3 : 2);
        graphics.text(font, level, right - font.width(level), textY, XP_COLOR, false);
        boolean clashes = view.note() == 0 && clash(view) != null;
        fitted(graphics, name(view), row.x() + 3, textY, right - font.width(level) - 5 - row.x() - 3, false, clashes ? 0xFF8C8C8C : listTextColor());

        int left = row.x() + 3;
        int top = row.y() + row.height() - (legacyLayout ? 7 : 6);
        graphics.fill(left, top, right + 1, top + 5, 0xFF0A1416);
        graphics.fill(left + 1, top + 1, right, top + 4, 0xFF24382A);
        int filled = Math.round((right - left - 1) * (atTop(enchantment, highest) ? 1.0F : (view.count() - Books.worth(highest)) / (float) Books.worth(highest)));
        graphics.fill(left + 1, top + 1, left + 1 + filled, top + 4, 0xFF5FC21C);
        graphics.fill(left + 1, top + 1, left + 1 + filled, top + 2, 0xFF9BF04A);
    }

    private static boolean atTop(Holder<Enchantment> enchantment, int level) {
        return level >= Books.MAX_LEVEL || enchantment.value().getMaxLevel() == 1;
    }

    private @Nullable Holder<Enchantment> clash(ShelfView view) {
        return Books.clash(Books.enchantment(view.item()), menu.choices().stream().map(DeskMenu.Choice::enchantment));
    }

    private void drawNewBook(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int x = detailX();
        graphics.fakeItem(new ItemStack(Items.ENCHANTED_BOOK), x, topPos + (legacyLayout ? 19 : 16));
        graphics.text(font, Component.translatable("nullexpansion.desk.new_book"), x + 20, topPos + (legacyLayout ? 23 : 21), theme.textColor(), false);
        int line = topPos + (legacyLayout ? 36 : 33);
        graphics.fill(x, line, x + detailWidth(), line + 1, theme.isReimagined() ? theme.accentColor() : theme.isLegacy() ? legacyOutline() : theme.lineColor());

        List<DeskMenu.Choice> choices = menu.choices();
        choiceScroll = Math.clamp(choiceScroll, 0, maxChoiceScroll());
        if (choices.isEmpty()) {
            graphics.textWithWordWrap(font, Component.translatable(menu.views().isEmpty() ? "nullexpansion.desk.empty" : "nullexpansion.desk.pick"),
                    x, topPos + (legacyLayout ? 43 : 39), detailWidth(), theme.textColor(), false);
        }
        for (int row = 0; row < CHOICE_ROWS && choiceScroll + row < choices.size(); row++) {
            DeskMenu.Choice choice = choices.get(choiceScroll + row);
            int textY = choiceRow(row).y() + (legacyLayout ? 3 : 2);
            fitted(graphics, choice.enchantment().value().description(), x, textY, detailWidth() - 51, false);
            button(graphics, lower(row), Component.literal("-"), mouseX, mouseY, true);
            button(graphics, raise(row), Component.literal("+"), mouseX, mouseY, choice.level() < Books.highestLevel(choice.enchantment(), choice.view().count()));
            Component level = level(choice.level());
            graphics.text(font, level, lower(row).x() + 30 - font.width(level) / 2 - 6, textY, theme.textColor(), false);
        }
        // More choices than rows: a thin bar left of the buttons shows how far down the list is.
        if (maxChoiceScroll() > 0) {
            Box first = choiceRow(0);
            Box last = choiceRow(CHOICE_ROWS - 1);
            int height = last.y() + last.height() - first.y();
            int thumb = height * CHOICE_ROWS / choices.size();
            int top = first.y() + (height - thumb) * choiceScroll / maxChoiceScroll();
            graphics.fill(x - 4, top, x - 2, top + thumb, symbolColor());
        }

        Slot plain = menu.getSlot(0);
        Slot finished = menu.getSlot(1);
        drawArrow(graphics, leftPos + (plain.x + 16 + finished.x) / 2, topPos + plain.y + 8);
        if (!choices.isEmpty()) {
            long cost = menu.cost();
            boolean enough = minecraft.player.hasInfiniteMaterials() || CarriedXp.available(minecraft.player) >= cost;
            Component price = Component.translatable("nullexpansion.desk.xp", points(cost));
            Component label = Component.translatable("nullexpansion.desk.cost");
            int right = x + detailWidth();
            int priceColor = enough ? theme.isDark() ? XP_COLOR : 0xFF2C6E00 : theme.isDark() ? BAD_COLOR : 0xFFB00000;
            graphics.text(font, label, right - font.width(label), topPos + plain.y - 1, theme.textColor(), false);
            graphics.text(font, price, right - font.width(price), topPos + plain.y + 9, priceColor, false);
        }
        button(graphics, withdraw(), Component.translatable("nullexpansion.desk.withdraw"), mouseX, mouseY, missing() == null);
    }

    private void drawArrow(GuiGraphicsExtractor graphics, int centerX, int centerY) {
        int color = theme.isLegacy() ? legacyOutline() : theme.isReimagined() ? theme.accentColor() : symbolColor();
        graphics.fill(centerX - 9, centerY - 2, centerX + 2, centerY + 2, color);
        for (int i = 0; i < 6; i++) {
            graphics.fill(centerX + 2 + i, centerY - 6 + i, centerX + 3 + i, centerY + 6 - i, color);
        }
    }

    /** Why no book can be made now, or null. */
    private @Nullable Component missing() {
        if (menu.choices().isEmpty()) {
            return Component.translatable("nullexpansion.desk.pick");
        }
        if (menu.getSlot(1).hasItem()) {
            return Component.translatable("nullexpansion.desk.needs.space");
        }
        if (!menu.getSlot(0).hasItem()) {
            return Component.translatable("nullexpansion.desk.needs.book");
        }
        long available = CarriedXp.available(minecraft.player);
        return minecraft.player.hasInfiniteMaterials() || available >= menu.cost() ? null : Component.translatable("nullexpansion.desk.needs.xp",
                points(menu.cost()), points(available));
    }

    /** The plain books are counted in our own way, since there can be thousands. */
    @Override
    protected SlotWidget slotWidget(Slot slot) {
        if (slot.index != 0) {
            return super.slotWidget(slot);
        }
        return new SlotWidget(slot, minecraft, imageWidth, leftPos, topPos, SlotWidget.defaultTooltip(minecraft)) {
            @Override
            protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
                extractSlotHighlight(graphics, SLOT_HIGHLIGHT_BACK_SPRITE);
                if (slot.hasItem()) {
                    graphics.item(slot.getItem(), getX() + 1, getY() + 1);
                    graphics.nextStratum();
                    drawCount(graphics, slot.getItem().getCount(), new Box(getX() + 1, getY() + 1, 16, 16));
                }
                extractSlotHighlight(graphics, SLOT_HIGHLIGHT_FRONT_SPRITE);
            }
        };
    }

    // ---- input ----

    @Override
    protected List<Component> tooltipAt(int mouseX, int mouseY) {
        ShelfView view = menu.getCarried().isEmpty() ? entryAt(mouseX, mouseY) : null;
        if (view != null) {
            Holder<Enchantment> enchantment = Books.enchantment(view.item());
            int highest = Books.highestLevel(enchantment, view.count());
            List<Component> lines = new ArrayList<>();
            lines.add(Component.empty().append(name(view)).append(" ").append(level(highest)).withColor(XP_COLOR));
            if (atTop(enchantment, highest)) {
                lines.add(Component.translatable("nullexpansion.dex.stored", DeepNullCountFormatter.formatExact(view.count())));
            } else {
                lines.add(Component.translatable("nullexpansion.desk.toward", DeepNullCountFormatter.formatExact(view.count() - Books.worth(highest)),
                        DeepNullCountFormatter.formatExact(Books.worth(highest)), level(highest + 1)));
            }
            lines.add(Component.translatable("nullexpansion.desk.counted").withColor(0xAAAAAA));
            Holder<Enchantment> clash = view.note() == 0 ? clash(view) : null;
            if (clash != null) {
                lines.add(Component.translatable("nullexpansion.desk.clash", clash.value().description()).withColor(BAD_COLOR));
            }
            return lines;
        }
        if (withdraw().contains(mouseX, mouseY) && missing() != null) {
            return List.of(missing());
        }
        if (hovered() != null && hovered().index == 0 && menu.getCarried().isEmpty()) {
            return List.of(Component.translatable("nullexpansion.desk.plain"), Component.literal(DeepNullCountFormatter.formatExact(hovered().getItem().getCount())
                    + " / " + DeepNullCountFormatter.formatExact(menu.capacity())).withColor(0xAAAAAA));
        }
        return List.of();
    }

    @Override
    protected List<Component> info() {
        return List.of(Component.translatable("nullexpansion.desk.info.store"), CommonComponents.SPACE,
                Component.translatable("nullexpansion.desk.info.make"), CommonComponents.SPACE,
                Component.translatable("nullexpansion.desk.info.dock"));
    }

    @Override
    protected void clickEntry(@Nullable ShelfView view, int button, boolean shift) {
        if (!menu.getCarried().isEmpty()) {
            send(view, button == InputConstants.MOUSE_BUTTON_LEFT ? ShelfMenu.Click.PICKUP : ShelfMenu.Click.PICKUP_HALF);
        } else if (view != null && button == InputConstants.MOUSE_BUTTON_LEFT) {
            clickSound();
            send(view, ShelfMenu.Click.SELECT);
            choiceScroll = Integer.MAX_VALUE;
        }
    }

    @Override
    protected boolean clickPart(double x, double y) {
        List<DeskMenu.Choice> choices = menu.choices();
        for (int row = 0; row < CHOICE_ROWS && choiceScroll + row < choices.size(); row++) {
            boolean less = lower(row).contains(x, y);
            if (less || raise(row).contains(x, y)) {
                clickSound();
                send(choices.get(choiceScroll + row).view(), less ? ShelfMenu.Click.LOWER : ShelfMenu.Click.RAISE);
                return true;
            }
        }
        if (withdraw().contains(x, y)) {
            return missing() != null || press(menu.on(DeskMenu.BUTTON_WITHDRAW));
        }
        return super.clickPart(x, y);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        Box first = choiceRow(0);
        Box last = choiceRow(CHOICE_ROWS - 1);
        if (new Box(first.x() - 4, first.y(), first.width() + 4, last.y() + last.height() - first.y()).contains(x, y)) {
            choiceScroll = Math.clamp(choiceScroll - (int) Math.signum(scrollY), 0, maxChoiceScroll());
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }
}
