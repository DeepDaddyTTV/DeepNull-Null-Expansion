package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemeSwitch;
import dev.deepdaddyttv.nullexpansion.drink.DrinkMenu;
import dev.deepdaddyttv.nullexpansion.drink.DrinkRule;
import dev.deepdaddyttv.nullexpansion.drink.Potions;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

/** The DrinkNull's screen: its potions on the left, what the selected one does and when to drink it on the right. */
public class DrinkNullScreen extends SplitScreen<DrinkMenu> {
    private static final int SHOWN_EFFECTS = 2;
    private static final Comparator<ShelfView> ORDER = Comparator.<ShelfView>comparingInt(view -> BuiltInRegistries.ITEM.getId(view.item().getItem()))
            .thenComparing(view -> view.item().getHoverName().getString()).thenComparingInt(ShelfView::id);

    public DrinkNullScreen(DrinkMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, RailTab.INFO, RailTab.THEME);
    }

    private Box ruleButton() {
        return detail(76, 67, 16, 15);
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
        return found.stream().sorted(ORDER).toList();
    }

    private static DrinkRule rule(ShelfView view) {
        return DrinkRule.values()[view.note()];
    }

    // ---- drawing ----

    /** A small square on each potion it drinks by itself. */
    @Override
    protected void drawMark(GuiGraphicsExtractor graphics, ShelfView view, Box cell) {
        if (rule(view) != DrinkRule.NEVER) {
            int inset = legacyLayout ? 1 : 0;
            graphics.fill(cell.x() + inset, cell.y() + inset, cell.x() + inset + 5, cell.y() + inset + 5, 0xFF000000);
            graphics.fill(cell.x() + inset + 1, cell.y() + inset + 1, cell.x() + inset + 4, cell.y() + inset + 4, theme.isDark() ? symbolColor() : 0xFFFFFFFF);
        }
    }

    @Override
    protected void drawDetails(GuiGraphicsExtractor graphics, @Nullable ShelfView selected, int mouseX, int mouseY) {
        boolean drinkable = selected != null && Potions.isDrinkable(selected.item());
        button(graphics, useButton(), Component.translatable(selected == null || drinkable ? "nullexpansion.drink.drink" : "nullexpansion.drink.throw"), mouseX, mouseY, selected != null);
        button(graphics, takeButton(), Component.translatable("nullexpansion.shelf.take"), mouseX, mouseY, selected != null);
        Box heading = detail(23, 21, 9, 9);
        if (selected == null) {
            graphics.textWithWordWrap(font, Component.translatable(menu.views().isEmpty() ? "nullexpansion.drink.empty" : "nullexpansion.drink.none_selected"),
                    heading.x(), heading.y(), heading.width(), theme.textColor(), false);
            return;
        }
        heading(graphics, selected.item().getHoverName(), heading);
        int y = heading.y() + (legacyLayout ? 18 : 15);
        int step = legacyLayout ? 11 : 10;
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
            graphics.text(font, Component.translatable("effect.none"), detailX(), y + step, hintColor(), false);
        }
        if (drinkable) {
            Box rule = ruleButton();
            // Two effects need the line the label would take.
            if (shown < 2) {
                graphics.text(font, Component.translatable("nullexpansion.drink.rule"), rule.x(), rule.y() - 10, theme.textColor(), false);
            }
            button(graphics, rule, rule(selected).label(), mouseX, mouseY, true);
        }
    }

    private static PotionContents contents(ItemStack potion) {
        return potion.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
    }

    private void effectRow(GuiGraphicsExtractor graphics, ItemStack potion, MobEffectInstance effect, int y) {
        boolean heals = effect.is(MobEffects.INSTANT_HEALTH);
        if (heals || effect.is(MobEffects.INSTANT_DAMAGE)) {
            int hearts = (heals ? 2 : 3) << Math.min(effect.getAmplifier(), 8);
            row(graphics, Component.translatable(heals ? "nullexpansion.drink.heals" : "nullexpansion.drink.hurts"),
                    Component.translatable("nullexpansion.drink.hearts", hearts), y);
        } else {
            row(graphics, PotionContents.getPotionDescription(effect.getEffect(), effect.getAmplifier()), effect.getEffect().value().isInstantenous() ? Component.empty()
                    : MobEffectUtil.formatDuration(effect, potion.getOrDefault(DataComponents.POTION_DURATION_SCALE, 1.0F), 20.0F), y);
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
        if (rail != null) {
            return List.of(ThemeSwitch.tooltip(theme));
        }
        ShelfView selected = menu.selected();
        if (selected != null && Potions.isDrinkable(selected.item()) && ruleButton().contains(mouseX, mouseY)) {
            return List.of(Component.translatable("nullexpansion.drink.rule"), rule(selected).description().copy().withColor(0xAAAAAA));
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
        ShelfView selected = menu.selected();
        if (selected == null) {
            return false;
        }
        if (Potions.isDrinkable(selected.item()) && ruleButton().contains(x, y)) {
            return press(DrinkMenu.BUTTON_RULE);
        }
        if (useButton().contains(x, y)) {
            return press(DrinkMenu.BUTTON_USE);
        }
        if (takeButton().contains(x, y)) {
            clickSound();
            send(selected, ShelfMenu.Click.QUICK_MOVE);
            return true;
        }
        return false;
    }
}
