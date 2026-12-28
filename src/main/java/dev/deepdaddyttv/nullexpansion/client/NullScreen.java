package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.DeepNullConfig;
import dev.deepdaddyttv.deepnullreforged.DeepNullReforged;
import dev.deepdaddyttv.deepnullreforged.UiTheme;
import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.deepnullreforged.client.theme.NullTheme;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemeSwitch;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemedParts;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/** What this mod's Null screens share: the panel, side tabs and parts of the player's DeepNull theme. */
abstract class NullScreen<T extends NullMenu> extends AbstractContainerScreen<T> {
    private static final Identifier LEGACY_PANEL = DeepNullReforged.id("textures/gui/deepnull_filter.png");
    /** The width of DeepNull's Legacy sheets. A wider panel repeats a column on each side of the header's traces. */
    private static final int LEGACY_WIDTH = 202;
    /** Where the header's traces start on those sheets, and how wide the part from column 40 that holds them is. */
    private static final int LEGACY_TRACES_X = 65;
    private static final int LEGACY_TRACES_WIDTH = 80;
    private static final int RAIL_STEP = 21;

    protected enum RailTab { INFO, UPGRADE, RETURNED, SIDES, THEME }

    protected record Box(int x, int y, int width, int height) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    protected final NullTheme theme;
    protected final boolean legacyLayout;
    private final List<RailTab> railTabs;

    protected NullScreen(T menu, Inventory inventory, Component title, int width, int height, RailTab... railTabs) {
        super(menu, inventory, title, width, height);
        this.theme = ThemeSwitch.themeFor(menu.layout(), menu.tier());
        this.legacyLayout = menu.layout().isLegacy();
        this.railTabs = List.of(railTabs);
        this.titleLabelX = 7;
        this.titleLabelY = 6;
    }

    protected abstract Component shownTitle();

    protected Box rail(RailTab tab) {
        int top = topPos + (imageHeight - railTabs.size() * RAIL_STEP) / 2;
        return new Box(theme.railX(leftPos, imageWidth), top + railTabs.indexOf(tab) * RAIL_STEP, theme.railWidth(), theme.railHeight());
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

    /** Switches to the next theme. The caller then reopens the screen, which lays it out again. */
    protected static void nextTheme() {
        DeepNullConfig.setUiTheme(DeepNullConfig.getRenderedUiTheme().next());
    }

    protected void clickSound() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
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
        if (theme.isLegacy()) {
            legacyHeader(graphics);
            int bodyEnd = topPos + imageHeight - 7;
            for (int y = topPos + 17; y < bodyEnd; y += 6) {
                legacyBand(graphics, LEGACY_PANEL, y, 81, Math.min(6, bodyEnd - y));
            }
            legacyBand(graphics, LEGACY_PANEL, bodyEnd, 176, 7);
        } else {
            theme.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
            if (headerTraces) {
                ThemedParts.circuitHeader(graphics, theme, leftPos, topPos, imageWidth, leftPos + titleLabelX + font.width(shownTitle()));
            } else if (theme.isReimagined()) {
                // Something sits where the traces would be, so only the line under the title is drawn.
                graphics.fill(leftPos + 3, topPos + 16, leftPos + imageWidth - 4, topPos + 17, theme.accentColor());
            }
        }
    }

    /** The frame of a slot whose item goes at this place on the panel. */
    protected void drawSlot(GuiGraphicsExtractor graphics, int x, int y) {
        if (theme.isLegacy()) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, legacySheet(), leftPos + x - 2, topPos + y - 2, 7, 17, 21, 21, 256, 256);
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

    /** The traces move right when the title is too long to end before them. */
    private void legacyHeader(GuiGraphicsExtractor graphics) {
        int left = Mth.clamp(titleLabelX + font.width(shownTitle()) + 3 - LEGACY_TRACES_X, (imageWidth - LEGACY_WIDTH) / 2, imageWidth - 40 - 52 - LEGACY_TRACES_WIDTH);
        int right = imageWidth - 40 - 52 - LEGACY_TRACES_WIDTH - left;
        Identifier sheet = legacySheet();
        graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, leftPos, topPos, 0, 0, 40, 17, 256, 256);
        if (left > 0) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, leftPos + 40, topPos, 39, 0, left, 17, 1, 17, 256, 256);
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, leftPos + 40 + left, topPos, 40, 0, LEGACY_TRACES_WIDTH, 17, 256, 256);
        if (right > 0) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, leftPos + 40 + left + LEGACY_TRACES_WIDTH, topPos, 149, 0, right, 17, 1, 17, 256, 256);
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, leftPos + imageWidth - 52, topPos, 150, 0, 52, 17, 256, 256);
    }

    private void legacyBand(GuiGraphicsExtractor graphics, Identifier sheet, int y, int v, int bandHeight) {
        int extra = imageWidth - LEGACY_WIDTH;
        int left = extra / 2;
        int right = extra - left;
        graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, leftPos, y, 0, v, 40, bandHeight, 256, 256);
        if (extra > 0) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, leftPos + 40, y, 39, v, left, bandHeight, 1, bandHeight, 256, 256);
            graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, leftPos + 150 + left, y, 150, v, right, bandHeight, 1, bandHeight, 256, 256);
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, leftPos + 40 + left, y, 40, v, 110, bandHeight, 256, 256);
        graphics.blit(RenderPipelines.GUI_TEXTURED, sheet, leftPos + 150 + extra, y, 150, v, 52, bandHeight, 256, 256);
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
                graphics.blit(RenderPipelines.GUI_TEXTURED, NullExpansion.id("textures/gui/legacy_returned_button.png"),
                        box.x, box.y, 0, 0, box.width, box.height, box.width, box.height);
            } else if (tab == RailTab.SIDES) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, DeepNullReforged.id("textures/gui/widgets/deepnull_dock_sides_button.png"),
                        box.x, box.y, 0, 0, box.width, box.height, box.width, box.height);
            } else {
                // DeepNull keeps these two tabs on 256 px sheets.
                graphics.blit(RenderPipelines.GUI_TEXTURED, DeepNullReforged.id("textures/gui/widgets/deepnull_" + name + "_button.png"),
                        box.x, box.y, 98, tab == RailTab.INFO ? 16 : 37, box.width, box.height, 256, 256);
            }
        } else if (tab == RailTab.RETURNED) {
            theme.blit(graphics, "rail_tab", box.x - 4, box.y, 22, box.height);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, NullExpansion.id("returned"), box.x + (box.width - 1 - 9) / 2,
                    box.y + (box.height - 8) / 2, 9, 8, symbolColor());
        } else {
            theme.railTab(graphics, box.x, box.y, tab == RailTab.INFO ? NullTheme.RailGlyph.INFO
                    : tab == RailTab.SIDES ? NullTheme.RailGlyph.DOCK_SIDES : NullTheme.RailGlyph.UPGRADE);
        }
    }

    /** The colour of this theme's rail symbols. */
    protected int symbolColor() {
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
        float scale = Mth.clamp(width / (float) Math.max(1, font.width(text)), 0.6F, 1.0F);
        String shown = font.plainSubstrByWidth(text.getString(), (int) Math.ceil(width / scale));
        graphics.pose().pushMatrix();
        graphics.pose().translate(alignRight ? x + width - font.width(shown) * scale : x, y + font.lineHeight * (1.0F - scale) / 2.0F);
        graphics.pose().scale(scale, scale);
        graphics.text(font, shown, 0, 0, color, false);
        graphics.pose().popMatrix();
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
