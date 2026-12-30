package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.deepnullreforged.client.render.StoredFluidVisual;
import dev.deepdaddyttv.deepnullreforged.DeepNullReforged;
import dev.deepdaddyttv.nullexpansion.drain.DrainMenu;
import dev.deepdaddyttv.nullexpansion.drain.PlayerXp;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;

import java.util.List;
import java.util.Locale;

/** The DrainNull's tank, with buttons to move levels in and out. */
public class DrainNullScreen extends NullScreen<DrainMenu> {
    private static final Identifier LIQUID = NullExpansion.id("liquid_xp");
    private static final int LIQUID_SIZE = 16;
    /** The tank's own Liquid XP is a larger picture, so that its undertones don't repeat. */
    private static final int XP_SIZE = 64;
    private static final int TANK_SPRITE = 18;
    /** How many stars can glow in a full tank at once, and how many milliseconds pass from one to the next in the same turn. */
    private static final int SPARKLES = 4;
    private static final int SPARKLE_TIME = 3600;
    /** The tiny dots that twinkle between the stars. */
    private static final int DOTS = 12;
    private static final int DOT_TIME = 2600;
    private static final int STAR_EDGE = 0xC4F454;
    private static final int STAR_MIDDLE = 0xF6FFBE;
    /** The first tank on DeepNull's sheets for the Legacy theme, with the dark brackets around it. */
    private static final int SHEET_X = 7;
    private static final int SHEET_Y = 17;
    private static final int SHEET_WIDTH = 20;
    /** The corners of that tank, brackets and glints included. What is between them gets as long as it has to be. */
    private static final int CORNER_X = 9;
    private static final int CORNER_Y = 11;
    private static final int LEGACY_TANK_FILL = 0xFF1F1F1F;

    public DrainNullScreen(DrainMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.layout().width(false), menu.inventoryY() + 4 * menu.layout().pitch() + (menu.layout().isLegacy() ? 8 : 11),
                RailTab.INFO, RailTab.UPGRADE, RailTab.THEME);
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
        graphics.text(font, Component.translatable("nullexpansion.drain.points", String.format(Locale.ROOT, "%,d", points)), columnX(), top + 19, theme.textColor(), false);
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

    /** The tank of the DampNull, in every theme, but wider. */
    private void drawTank(GuiGraphicsExtractor graphics) {
        Box tank = tank();
        if (theme.isLegacy()) {
            graphics.fill(tank.x(), tank.y(), tank.x() + tank.width(), tank.y() + tank.height(), LEGACY_TANK_FILL);
            drawLiquid(graphics, tank);
            drawLegacyGlass(graphics, new Box(tank.x() - 1, tank.y() - 1, tank.width() + 2, tank.height() + 2));
            return;
        }
        // The marks and Vanilla's glint would repeat across a tank that is wider than theirs.
        int part = Math.min(TANK_SPRITE, tank.width());
        theme.blit(graphics, "tank_back", tank.x(), tank.y(), tank.width(), tank.height());
        drawLiquid(graphics, tank);
        theme.blit(graphics, "tank_gauge", tank.x() + tank.width() - part, tank.y() + 1, part, tank.height() - 2);
        theme.blit(graphics, "tank_glass", tank.x(), tank.y(), theme.isVanillaStyle() ? part : tank.width(), tank.height());
    }

    private void drawLiquid(GuiGraphicsExtractor graphics, Box tank) {
        long points = menu.drain().points();
        if (points <= 0) {
            return;
        }
        int inside = tank.height() - 2;
        // Legacy's glass hides the lowest row.
        int least = theme.isLegacy() ? 2 : 1;
        int filled = (int) Math.clamp(inside * points / Math.max(1, menu.capacity()), least, inside);
        int left = tank.x() + 1;
        int right = tank.x() + tank.width() - 1;
        int bottom = tank.y() + tank.height() - 1;
        int tiles = Mth.positiveCeilDiv(filled, LIQUID_SIZE) * LIQUID_SIZE;
        graphics.enableScissor(left, bottom - filled, right, bottom);
        if (menu.fluid() == ModFluids.LIQUID_XP.get()) {
            int height = Mth.positiveCeilDiv(filled, XP_SIZE) * XP_SIZE;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, LIQUID, left, bottom - height, right - left, height);
            drawSparkles(graphics, left, bottom, right - left, inside, filled);
            graphics.disableScissor();
            graphics.fill(left, bottom - filled, right, bottom - filled + 1, 0xA0E4FF9C);
            return;
        }
        StoredFluidVisual liquid = StoredFluidVisual.of(new FluidStack(menu.fluid(), FluidType.BUCKET_VOLUME));
        for (int y = bottom - LIQUID_SIZE; y > bottom - tiles - LIQUID_SIZE; y -= LIQUID_SIZE) {
            for (int x = left; x < right; x += LIQUID_SIZE) {
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, liquid.sprite(), x, y, LIQUID_SIZE, LIQUID_SIZE, liquid.tint());
            }
        }
        graphics.disableScissor();
    }

    /** Stars and dots that glow up and fade out, each time in another place in the liquid. */
    private static void drawSparkles(GuiGraphicsExtractor graphics, int left, int bottom, int width, int height, int filled) {
        long time = System.nanoTime() / 1_000_000L;
        for (int i = 0; i < DOTS; i++) {
            long now = time + (long) i * 733;
            float age = now % DOT_TIME / (DOT_TIME * 0.5F);
            RandomSource random = RandomSource.create((now / DOT_TIME * DOTS + i) * 341873128712L);
            int x = left + random.nextInt(width);
            int up = random.nextInt(height);
            if (age < 1.0F && up < filled) {
                graphics.fill(x, bottom - 1 - up, x + 1, bottom - up, (int) (Mth.sin(age * Mth.PI) * 190) << 24 | STAR_EDGE);
            }
        }
        for (int i = 0; i < SPARKLES; i++) {
            long now = time + (long) i * SPARKLE_TIME / SPARKLES;
            // The last quarter of the time there is none.
            float age = now % SPARKLE_TIME / (SPARKLE_TIME * 0.75F);
            RandomSource random = RandomSource.create((now / SPARKLE_TIME * SPARKLES + i) * 341873128712L);
            int x = left + 2 + random.nextInt(width - 4);
            // Each has its own part of the height, so that they don't meet.
            int up = 2 + (height - 4) * i / SPARKLES + random.nextInt((height - 4) / SPARKLES);
            if (age >= 1.0F || up > filled - 3) {
                continue;
            }
            float glow = Mth.sin(age * Mth.PI);
            int y = bottom - 1 - up;
            int edge = (int) (Math.max(0.0F, glow * 1.5F - 0.5F) * 255) << 24 | STAR_EDGE;
            int tip = (int) (Math.max(0.0F, glow * 2.0F - 1.3F) * 200) << 24 | STAR_EDGE;
            graphics.fill(x - 2, y, x - 1, y + 1, tip);
            graphics.fill(x + 2, y, x + 3, y + 1, tip);
            graphics.fill(x, y - 2, x + 1, y - 1, tip);
            graphics.fill(x, y + 2, x + 1, y + 3, tip);
            graphics.fill(x - 1, y, x, y + 1, edge);
            graphics.fill(x + 1, y, x + 2, y + 1, edge);
            graphics.fill(x, y - 1, x + 1, y, edge);
            graphics.fill(x, y + 1, x + 1, y + 2, edge);
            graphics.fill(x, y, x + 1, y + 1, (int) (glow * 255) << 24 | STAR_MIDDLE);
        }
    }

    private void drawLegacyGlass(GuiGraphicsExtractor graphics, Box box) {
        Identifier sheet = DeepNullReforged.id("textures/gui/dampnullscreen" + menu.tier().ordinalId() + "_tank.png");
        int sheetHeight = switch (menu.tier()) {
            case REDSTONE -> 29;
            case LAPIS -> 50;
            case IRON -> 71;
            case GOLD -> 45;
            case DIAMOND -> 56;
            case EMERALD, CREATIVE -> 67;
        };
        int[] x = {0, CORNER_X, box.width() - CORNER_X, box.width()};
        int[] y = {0, CORNER_Y, box.height() - CORNER_Y, box.height()};
        int[] u = {0, CORNER_X, SHEET_WIDTH - CORNER_X, SHEET_WIDTH};
        int[] v = {0, CORNER_Y, sheetHeight - CORNER_Y, sheetHeight};
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                if (row != 1 || column != 1) {
                    graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, box.x() + x[column], box.y() + y[row], SHEET_X + u[column], SHEET_Y + v[row],
                            x[column + 1] - x[column], y[row + 1] - y[row], u[column + 1] - u[column], v[row + 1] - v[row], 256, 256);
                }
            }
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, titleLabelX, titleLabelY, theme.titleColor(), false);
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
            Component liquid = new FluidStack(menu.fluid(), FluidType.BUCKET_VOLUME).getHoverName();
            return List.of(Component.translatable("nullexpansion.drain.info.store"), CommonComponents.SPACE,
                    Component.translatable("nullexpansion.drain.info.liquid", liquid), CommonComponents.SPACE, Component.translatable("nullexpansion.drain.info.dock", liquid));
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
    protected boolean click(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            RailTab rail = railAt(x, y);
            if (rail == RailTab.THEME) {
                nextTheme();
                return press(DrainMenu.BUTTON_REOPEN);
            } else if (rail != null) {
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
        }
        if ((event.button() == InputConstants.MOUSE_BUTTON_LEFT || event.button() == InputConstants.MOUSE_BUTTON_RIGHT) && tank().contains(x, y) && !menu.getCarried().isEmpty()) {
            return press(event.button() == InputConstants.MOUSE_BUTTON_LEFT ? DrainMenu.BUTTON_FILL : DrainMenu.BUTTON_POUR);
        }
        return super.click(event, doubleClick);
    }
}
