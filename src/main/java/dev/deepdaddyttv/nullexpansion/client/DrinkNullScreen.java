package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.deepnullreforged.client.gui.GuiGraphicsExtractor;
import dev.deepdaddyttv.deepnullreforged.client.gui.KeyEvent;
import dev.deepdaddyttv.deepnullreforged.client.gui.MouseButtonEvent;
import dev.deepdaddyttv.nullexpansion.drink.Brewing;
import dev.deepdaddyttv.nullexpansion.drink.DrinkMenu;
import dev.deepdaddyttv.nullexpansion.drink.DrinkRule;
import dev.deepdaddyttv.nullexpansion.drink.Potions;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.LingeringPotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import org.jetbrains.annotations.Nullable;

/** The DrinkNull's screen: its potions on the left, what the selected one does and when to drink it on the right. */
public class DrinkNullScreen extends SplitScreen<DrinkMenu> {
    private static final int DIALOG_WIDTH = 202;
    private static final int NEED_STEP = 17;
    private static final int MAX_NEEDS = 8;
    private static final int DEFAULT_AMOUNT = 64;
    private static final int SHOWN_EFFECTS = 2;
    private static final Comparator<ShelfView> ORDER = Comparator.<ShelfView>comparingInt(view -> BuiltInRegistries.ITEM.getId(view.item().getItem()))
            .thenComparing(view -> view.item().getHoverName().getString()).thenComparingInt(ShelfView::id);

    /** The potion picked from those that can be brewed, or null while a stored one is. */
    private @Nullable ItemStack wanted;
    /** The potion that the Auto-Brew popup is about, or null while it is closed. */
    private @Nullable ItemStack asked;
    private int amount = DEFAULT_AMOUNT;
    private boolean listedBrews;
    private int ticks;

    public DrinkNullScreen(DrinkMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, RailTab.INFO, RailTab.UPGRADE, RailTab.THEME);
    }

    private boolean brews() {
        return menu.has(NullUpgrade.AUTO_BREW);
    }

    /** With a line for Auto-Brew below it, everything above moves closer together. */
    private Box ruleButton() {
        return brews() ? detail(68, 62, 14, 12) : detail(76, 67, 16, 15);
    }

    private Box brewButton() {
        Box row = detail(85, 76, 16, 13);
        return new Box(row.x(), row.y(), row.width() - (menu.brew() == null ? 0 : 22), row.height());
    }

    /** What is being brewed, beside the button. */
    private Box brewing() {
        Box button = brewButton();
        return new Box(button.x() + button.width() + 5, button.y() + (button.height() - 16) / 2, 16, 16);
    }

    private Box useButton() {
        Box row = detail(104, 91, 17, 16);
        return new Box(row.x(), row.y(), (row.width() - 4) / 2, row.height());
    }

    private Box takeButton() {
        Box use = useButton();
        return new Box(use.x() + use.width() + 4, use.y(), detailWidth() - use.width() - 4, use.height());
    }

    @Override
    protected List<ShelfView> arrange(List<ShelfView> found) {
        List<ShelfView> stored = found.stream().filter(view -> view.count() > 0).sorted(ORDER).toList();
        return Stream.concat(stored.stream(), found.stream().filter(view -> view.count() == 0)).toList();
    }

    /** With an Auto-Brew Upgrade, the potions that can be brewed follow those that are stored. */
    @Override
    protected Collection<ShelfView> views() {
        if (!brews() || minecraft.level == null) {
            return menu.views();
        }
        List<ShelfView> all = new ArrayList<>(menu.views());
        Set<ItemVariant> stored = all.stream().map(view -> ItemVariant.of(view.item())).collect(Collectors.toSet());
        int id = -2;
        for (ItemVariant potion : Brewing.brewable(minecraft.level.potionBrewing())) {
            if (!stored.contains(potion)) {
                all.add(new ShelfView(id, potion.toStack(1), 0, 0));
            }
            id--;
        }
        return all;
    }

    @Override
    protected @Nullable ShelfView selectedView() {
        if (wanted == null || !brews()) {
            return menu.selected();
        }
        return shown().stream().filter(view -> view.count() == 0 && ItemStack.isSameItemSameComponents(view.item(), wanted)).findFirst().orElse(menu.selected());
    }

    @Override
    protected void clickEntry(@Nullable ShelfView view, int button, boolean shift) {
        if (view != null && view.count() == 0 && menu.getCarried().isEmpty()) {
            clickSound();
            wanted = view.item();
            return;
        }
        if (view != null && menu.getCarried().isEmpty() && button == 0 && !shift) {
            wanted = null;
        }
        super.clickEntry(view != null && view.count() == 0 ? null : view, button, shift);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (listedBrews != brews()) {
            listedBrews = brews();
            refresh(false);
        }
        if (asked != null && ++ticks % 20 == 0) {
            ask(false);
        }
    }

    // ---- Auto-Brew ----

    private void ask(boolean confirmed) {
        ClientPlayNetworking.send(new ModPayloads.AskBrew(menu.containerId, asked, amount, confirmed));
    }

    private void openBrew(ItemStack potion) {
        clickSound();
        asked = potion.copyWithCount(1);
        ModPayloads.BrewState now = menu.brew();
        if (now != null) {
            amount = now.amount();
        }
        menu.receiveNeeds(null);
        ask(false);
    }

    /** What the server says is needed for the potion in the popup. */
    private ModPayloads.@Nullable BrewNeeds needs() {
        ModPayloads.BrewNeeds told = menu.needs();
        return told != null && asked != null && ItemStack.isSameItemSameComponents(told.potion(), asked) ? told : null;
    }

    /** Whether the potion in the popup is the one being brewed. */
    private boolean brewsAsked() {
        return menu.brew() != null && asked != null && ItemStack.isSameItemSameComponents(menu.brew().potion(), asked);
    }

    private boolean canConfirm() {
        ModPayloads.BrewNeeds needs = needs();
        return brewsAsked() || needs != null && needs.docked() && needs.needs().stream().allMatch(ModPayloads.BrewNeeds.Need::enough);
    }

    private int needRows() {
        ModPayloads.BrewNeeds needs = needs();
        return needs == null ? 0 : Math.min(MAX_NEEDS, needs.needs().size());
    }

    @Override
    protected @Nullable Box dialog() {
        if (asked == null) {
            return null;
        }
        int tall = 85 + Math.max(4, needRows()) * NEED_STEP + (needs() != null && !needs().docked() ? 12 : 0);
        return new Box((width - DIALOG_WIDTH) / 2, Math.max(1, (height - tall) / 2), DIALOG_WIDTH, tall);
    }

    private Box stopAt(Box dialog) {
        return new Box(dialog.x() + dialog.width() - 8 - 60, dialog.y() + dialog.height() - 40, 60, 13);
    }

    private Box answer(Box dialog, boolean confirm) {
        int wide = (dialog.width() - 20) / 2;
        return new Box(dialog.x() + (confirm ? 8 : 12 + wide), dialog.y() + dialog.height() - 24, wide, 16);
    }

    @Override
    protected void drawDialog(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Box box = dialog();
        Component heading = Component.translatable("nullexpansion.drink.brew");
        panel(graphics, box, box.x() + 7 + font.width(heading), true);
        graphics.text(font, heading, box.x() + 7, box.y() + 6, theme.titleColor(), false);

        int y = box.y() + 21;
        drawSlot(graphics, box.x() + 9 - leftPos, y + 1 - topPos);
        graphics.item(asked, box.x() + 9, y + 1);
        int textX = box.x() + 32;
        int textWidth = box.x() + box.width() - 9 - textX;
        fitted(graphics, asked.getHoverName(), textX, y, textWidth, false);
        fitted(graphics, effects(asked), textX, y + 10, textWidth, false);

        ModPayloads.BrewNeeds needs = needs();
        y += 21;
        for (int i = 0; i < needRows(); i++) {
            ModPayloads.BrewNeeds.Need need = needs.needs().get(i);
            graphics.item(need.item(), box.x() + 9, y);
            boolean enough = need.enough();
            int right = box.x() + box.width() - 9;
            mark(graphics, right - 8, y + 5, enough);
            Component count = need.water() ? Component.translatable(enough ? "nullexpansion.drink.brew.water.found" : "nullexpansion.drink.brew.water.none")
                    : Component.literal(DeepNullCountFormatter.formatCompact(need.have()) + " / " + need.count());
            graphics.text(font, count, right - 12 - font.width(count), y + 5, theme.textColor(), false);
            fitted(graphics, need.water() ? Component.translatable("block.minecraft.water") : need.item().getHoverName(), textX, y + 5,
                    right - 18 - font.width(count) - textX, false);
            y += NEED_STEP;
        }
        if (needs != null && !needs.docked()) {
            fitted(graphics, Component.translatable("nullexpansion.drink.brew.undocked"), box.x() + 9, y + 2, box.width() - 18, false, theme.isDark() ? 0xFFFF7A7A : 0xFFB02020);
        }

        Box stopAt = stopAt(box);
        graphics.text(font, Component.translatable("nullexpansion.drink.brew.stop_at"), box.x() + 9, stopAt.y() + 3, theme.textColor(), false);
        stepper(graphics, stopAt, amount, mouseX, mouseY);
        button(graphics, answer(box, true), Component.translatable("nullexpansion.drink.brew.confirm"), mouseX, mouseY, canConfirm());
        button(graphics, answer(box, false), Component.translatable(brewsAsked() ? "nullexpansion.drink.brew.stop" : "gui.cancel"), mouseX, mouseY, true);
        if (new Box(box.x() + 8, stopAt.y(), box.width() - 16, stopAt.height()).contains(mouseX, mouseY)) {
            showTooltip(graphics, List.of(Component.translatable("nullexpansion.drink.brew.stop_at.tooltip")), mouseX, mouseY);
        }
    }

    /** A green check mark, or a red cross. */
    private static void mark(GuiGraphicsExtractor graphics, int x, int y, boolean good) {
        for (int i = 0; i < 7; i++) {
            int down = good ? i < 3 ? 2 + i : 6 - i : i;
            int color = good ? 0xFF3FBF6A : 0xFFE03C3C;
            if (good) {
                graphics.fill(x + i, y + down, x + i + 1, y + down + 2, color);
            } else {
                graphics.fill(x + i, y + i, x + i + 1, y + i + 1, color);
                graphics.fill(x + 6 - i, y + i, x + 7 - i, y + i + 1, color);
            }
        }
    }

    private static Component described(MobEffectInstance effect) {
        Component name = Component.translatable(effect.getDescriptionId());
        return effect.getAmplifier() <= 0 ? name
                : Component.translatable("potion.withAmplifier", name, Component.translatable("potion.potency." + effect.getAmplifier()));
    }

    /** The cloud of a lingering potion gives a quarter of the time. */
    private static float durationScale(ItemStack potion) {
        return potion.getItem() instanceof LingeringPotionItem ? 0.25F : 1.0F;
    }

    private static Component effects(ItemStack potion) {
        MutableComponent line = Component.empty();
        for (MobEffectInstance effect : contents(potion).getAllEffects()) {
            if (!line.getSiblings().isEmpty()) {
                line.append(", ");
            }
            line.append(described(effect));
            if (!effect.getEffect().value().isInstantenous()) {
                line.append(" ").append(MobEffectUtil.formatDuration(effect, durationScale(potion), 20.0F));
            }
        }
        return line.getSiblings().isEmpty() ? Component.translatable("effect.none") : line;
    }

    @Override
    protected void clickDialog(MouseButtonEvent event) {
        Box box = dialog();
        double x = event.x();
        double y = event.y();
        int stepped = step(stopAt(box), x, y, amount, 16, 64);
        if (stepped > 0) {
            amount = stepped;
        } else if (answer(box, true).contains(x, y) && canConfirm()) {
            clickSound();
            ask(true);
            asked = null;
        } else if (answer(box, false).contains(x, y)) {
            clickSound();
            if (brewsAsked()) {
                amount = 0;
                ask(true);
                amount = DEFAULT_AMOUNT;
            }
            asked = null;
        } else if (!box.contains(x, y)) {
            asked = null;
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (asked != null) {
            if (event.isEscape() || minecraft.options.keyInventory.matches(event.key(), event.scancode())) {
                asked = null;
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return asked != null || super.mouseScrolled(x, y, scrollX, scrollY);
    }

    private static Component status(ModPayloads.BrewState state) {
        return Component.translatable("nullexpansion.drink.brew.status." + state.status().name().toLowerCase(Locale.ROOT), state.percent());
    }

    /** Whether the upgrade that uses this kind of potion by itself is installed. */
    private boolean hasRule(ItemStack potion) {
        return menu.has(Potions.isDrinkable(potion) ? NullUpgrade.AUTO_DRINK : NullUpgrade.AUTO_THROW);
    }

    private static DrinkRule rule(ShelfView view) {
        return DrinkRule.values()[view.note()];
    }

    // ---- drawing ----

    /** A small square on each potion it drinks by itself. */
    @Override
    protected void drawMark(GuiGraphicsExtractor graphics, ShelfView view, Box cell) {
        if (view.count() == 0) {
            int inset = legacyLayout ? 1 : 0;
            graphics.fill(cell.x() + inset, cell.y() + inset, cell.x() + inset + 16, cell.y() + inset + 16, theme.panelFillColor() & 0xFFFFFF | 0xA0000000);
        } else if (hasRule(view.item()) && rule(view) != DrinkRule.NEVER) {
            cornerMark(graphics, cell);
        }
    }

    @Override
    protected void drawDetails(GuiGraphicsExtractor graphics, @Nullable ShelfView selected, int mouseX, int mouseY) {
        boolean drinkable = selected != null && Potions.isDrinkable(selected.item());
        boolean stored = selected != null && selected.count() > 0;
        button(graphics, useButton(), Component.translatable(selected == null || drinkable ? "nullexpansion.drink.drink" : "nullexpansion.drink.throw"), mouseX, mouseY, stored);
        button(graphics, takeButton(), Component.translatable("nullexpansion.shelf.take"), mouseX, mouseY, stored);
        if (brews()) {
            drawBrewButton(graphics, selected, mouseX, mouseY);
        }
        Box heading = detail(23, 21, 9, 9);
        if (selected == null) {
            wrapped(graphics, Component.translatable(menu.views().isEmpty() ? "nullexpansion.drink.empty" : "nullexpansion.drink.none_selected"),
                    heading.x(), heading.y(), heading.width(), theme.textColor(), false);
            return;
        }
        heading(graphics, selected.item().getHoverName(), heading);
        int y = heading.y() + (brews() ? legacyLayout ? 15 : 13 : legacyLayout ? 18 : 15);
        int step = legacyLayout && !brews() ? 11 : legacyLayout || !brews() ? 10 : 9;
        row(graphics, Component.translatable("nullexpansion.dex.detail.stored"), Component.literal(DeepNullCountFormatter.formatExact(selected.count())), y);
        int shown = 0;
        for (MobEffectInstance effect : contents(selected.item()).getAllEffects()) {
            if (++shown > SHOWN_EFFECTS) {
                break;
            }
            y += step;
            effectRow(graphics, selected.item(), effect, y);
        }
        if (shown == 0) {
            graphics.text(font, Component.translatable("effect.none"), detailX(), y + step, theme.textColor(), false);
        }
        if (stored && hasRule(selected.item())) {
            Box rule = ruleButton();
            // Two effects need the line the label would take.
            if (shown < 2) {
                graphics.text(font, Component.translatable(drinkable ? "nullexpansion.drink.rule" : "nullexpansion.drink.rule.throw"), rule.x(), rule.y() - 10, theme.textColor(), false);
            }
            button(graphics, rule, rule(selected).label(), mouseX, mouseY, true);
        }
    }

    private void drawBrewButton(GuiGraphicsExtractor graphics, @Nullable ShelfView selected, int mouseX, int mouseY) {
        button(graphics, brewButton(), Component.translatable("nullexpansion.drink.brew"), mouseX, mouseY, canBrew(selected));
        ModPayloads.BrewState state = menu.brew();
        if (state != null) {
            Box place = brewing();
            graphics.item(state.potion(), place.x(), place.y());
            graphics.nextStratum();
            mark(graphics, place.x() + 10, place.y() + 9, true);
        }
    }

    private boolean canBrew(@Nullable ShelfView selected) {
        return selected != null && minecraft.level != null && Brewing.brewable(minecraft.level.potionBrewing()).contains(ItemVariant.of(selected.item()));
    }

    private static PotionContents contents(ItemStack potion) {
        return potion.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
    }

    private void effectRow(GuiGraphicsExtractor graphics, ItemStack potion, MobEffectInstance effect, int y) {
        boolean heals = effect.is(MobEffects.HEAL);
        if (heals || effect.is(MobEffects.HARM)) {
            int hearts = (heals ? 2 : 3) << Math.min(effect.getAmplifier(), 8);
            row(graphics, Component.translatable(heals ? "nullexpansion.drink.heals" : "nullexpansion.drink.hurts"),
                    Component.translatable("nullexpansion.drink.hearts", hearts), y);
        } else {
            row(graphics, described(effect), effect.getEffect().value().isInstantenous() ? Component.empty()
                    : MobEffectUtil.formatDuration(effect, durationScale(potion), 20.0F), y);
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
                    Component.translatable("nullexpansion.drink.info.rule"),
                    CommonComponents.SPACE,
                    Component.translatable("nullexpansion.drink.info.hand"),
                    CommonComponents.SPACE,
                    Component.translatable("nullexpansion.shelf.info.dock"));
        }
        ShelfView selected = selectedView();
        if (brews() && brewButton().contains(mouseX, mouseY)) {
            return List.of(Component.translatable(selected == null || canBrew(selected) ? "nullexpansion.drink.brew.tooltip" : "nullexpansion.drink.brew.never"));
        }
        if (brews() && menu.brew() != null && brewing().contains(mouseX, mouseY)) {
            return List.of(menu.brew().potion().getHoverName(), status(menu.brew()).copy().withColor(0xAAAAAA),
                    Component.translatable("nullexpansion.drink.brew.until", DeepNullCountFormatter.formatExact(menu.brew().amount())).withColor(0xAAAAAA));
        }
        if (selected != null && selected.count() > 0 && hasRule(selected.item()) && ruleButton().contains(mouseX, mouseY)) {
            return List.of(Component.translatable(Potions.isDrinkable(selected.item()) ? "nullexpansion.drink.rule" : "nullexpansion.drink.rule.throw"), rule(selected).description().copy().withColor(0xAAAAAA));
        }
        return List.of();
    }

    @Override
    protected boolean clickPart(double x, double y) {
        RailTab rail = railAt(x, y);
        if (rail == RailTab.INFO) {
            return true;
        }
        if (rail == RailTab.THEME) {
            nextTheme();
            return press(DrinkMenu.BUTTON_REOPEN);
        }
        if (brews() && menu.brew() != null && brewing().contains(x, y)) {
            openBrew(menu.brew().potion());
            return true;
        }
        ShelfView selected = selectedView();
        if (selected != null && brews() && canBrew(selected) && brewButton().contains(x, y)) {
            openBrew(selected.item());
            return true;
        }
        if (selected == null || selected.count() == 0) {
            return false;
        }
        if (hasRule(selected.item()) && ruleButton().contains(x, y)) {
            return press(menu.on(DrinkMenu.BUTTON_RULE));
        }
        if (useButton().contains(x, y)) {
            return press(menu.on(DrinkMenu.BUTTON_USE));
        }
        if (takeButton().contains(x, y)) {
            clickSound();
            send(selected, ShelfMenu.Click.QUICK_MOVE);
            return true;
        }
        return false;
    }
}
