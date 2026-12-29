package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.nullexpansion.draft.BuildRef;
import dev.deepdaddyttv.nullexpansion.draft.DraftLink;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/** The see-through menu over the game for as long as its key is held: picks, anchors, turns and moves the build in the preview. */
class DraftHoldScreen extends Screen {
    private static final int LEFT_WIDTH = 118;
    private static final int LEFT_HEIGHT = 146;
    private static final int RIGHT_HEIGHT = 110;
    private static final int[] AXIS_COLORS = {0xFFFF5B5B, 0xFF7CF05A, 0xFF5B9BFF};
    private static final DraftNullItem.Action[] MOVES = {DraftNullItem.Action.MOVE_X, DraftNullItem.Action.MOVE_Y, DraftNullItem.Action.MOVE_Z};
    private static final int GREY = 0xFFA0A0A0;
    private static final int RED = 0xFFFF6B6B;

    /** The buttons in the left panel, with their symbols. */
    private enum Choice {
        ANCHOR(DraftNullItem.Action.ANCHOR, "...###...", "...#.#...", "...###...", "....#....", ".#######.", "....#....", "#...#...#", "##..#..##", ".#######.", "...###..."),
        ROTATE(DraftNullItem.Action.ROTATE, "..####..#", ".#....#.#", "#......##", "#....####", "#........", "#.......#", ".#.....#.", "..#####.."),
        MIRROR(DraftNullItem.Action.MIRROR, "....#....", "..#.#.#..", ".##...##.", "###.#.###", ".##...##.", "..#.#.#..", "....#...."),
        STOP(DraftNullItem.Action.STOP, "##.....##", "###...###", ".###.###.", "..#####..", "...###...", "..#####..", ".###.###.", "###...###", "##.....##");

        private final DraftNullItem.Action action;
        private final String[] symbol;

        Choice(DraftNullItem.Action action, String... symbol) {
            this.action = action;
            this.symbol = symbol;
        }
    }

    private record Button(int x, int y, int width, int height, DraftNullItem.Action action, int amount) {
        private boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    DraftHoldScreen() {
        super(Component.translatable("key.nullexpansion.draft_menu"));
    }

    // ---- positions ----

    private int leftX() {
        return 6;
    }

    private int leftY() {
        return Math.max(2, (height - LEFT_HEIGHT) / 2);
    }

    private int rightX() {
        return width - 6 - LEFT_WIDTH;
    }

    private int rightY() {
        return Math.max(2, (height - RIGHT_HEIGHT) / 2);
    }

    private Button cycle(boolean next) {
        return new Button(next ? leftX() + LEFT_WIDTH - 18 : leftX() + 5, leftY() + 5, 13, 21, next ? DraftNullItem.Action.NEXT : DraftNullItem.Action.PREVIOUS, 0);
    }

    private Button choice(Choice choice) {
        return new Button(leftX() + 5, leftY() + 32 + choice.ordinal() * 22, LEFT_WIDTH - 10, 19, choice.action, 0);
    }

    private Button move(int axis, boolean more) {
        return new Button(more ? rightX() + LEFT_WIDTH - 22 : rightX() + 25, rightY() + 19 + axis * 20, 17, 17, MOVES[axis], more ? 1 : -1);
    }

    private static boolean isAnchored() {
        DraftLink link = DraftNullClient.placing();
        return link != null && link.anchorIn(Minecraft.getInstance().level) != null;
    }

    private @Nullable Button buttonAt(double x, double y) {
        for (boolean next : new boolean[]{false, true}) {
            if (cycle(next).contains(x, y)) {
                return cycle(next);
            }
        }
        for (Choice choice : Choice.values()) {
            if (choice(choice).contains(x, y)) {
                return choice(choice);
            }
        }
        for (int axis = 0; axis < 3 && isAnchored(); axis++) {
            for (boolean more : new boolean[]{false, true}) {
                if (move(axis, more).contains(x, y)) {
                    return move(axis, more);
                }
            }
        }
        return null;
    }

    // ---- drawing ----

    /** The game stays as it is behind the menu. */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        DraftLink link = DraftNullClient.placing();
        if (link == null) {
            return;
        }
        boolean anchored = isAnchored();
        drawLeft(graphics, link.placing().orElseThrow(), anchored, mouseX, mouseY);
        drawRight(graphics, anchored, mouseX, mouseY);
    }

    private void drawLeft(GuiGraphicsExtractor graphics, BuildRef build, boolean anchored, int mouseX, int mouseY) {
        int x = leftX();
        int y = leftY();
        DraftNullClient.glass(graphics, x, y, LEFT_WIDTH, LEFT_HEIGHT);
        for (boolean next : new boolean[]{false, true}) {
            Button button = cycle(next);
            soft(graphics, button, true, mouseX, mouseY);
            graphics.centeredText(font, next ? ">" : "<", button.x + 7, button.y + 7, 0xFFFFFFFF);
        }
        centred(graphics, build.name(), x + LEFT_WIDTH / 2, y + 7);
        centred(graphics, build.sizeText(), x + LEFT_WIDTH / 2, y + 18);
        for (Choice choice : Choice.values()) {
            Button button = choice(choice);
            soft(graphics, button, true, mouseX, mouseY);
            int color = button.contains(mouseX, mouseY) ? 0xFFFFFFFF : DraftNullClient.color();
            for (int row = 0; row < choice.symbol.length; row++) {
                for (int column = 0; column < choice.symbol[row].length(); column++) {
                    if (choice.symbol[row].charAt(column) == '#') {
                        int left = button.x + 7 + column;
                        int top = button.y + 9 - choice.symbol.length / 2 + row;
                        graphics.fill(left, top, left + 1, top + 1, color);
                    }
                }
            }
            String key = choice == Choice.ANCHOR && anchored ? "unanchor" : choice.name().toLowerCase(Locale.ROOT);
            graphics.text(font, Component.translatable("nullexpansion.draft.menu." + key), button.x + 22, button.y + 6, 0xFFFFFFFF, false);
        }
        int blocked = DraftNullClient.blocked().size();
        Component note = blocked == 0 ? Component.translatable("nullexpansion.draft.menu.clear") : blocked == 1 ? Component.translatable("nullexpansion.draft.menu.blocked.one")
                : Component.translatable("nullexpansion.draft.menu.blocked", DeepNullCountFormatter.formatExact(blocked));
        line(graphics, note, x + 6, y + 124, blocked == 0 ? 0xFFFFFFFF : RED);
        line(graphics, Component.translatable("nullexpansion.draft.menu.have", DeepNullCountFormatter.formatExact(DraftNullClient.have()),
                DeepNullCountFormatter.formatExact(DraftNullClient.needed())), x + 6, y + 134, 0xFFFFFFFF);
    }

    private void drawRight(GuiGraphicsExtractor graphics, boolean anchored, int mouseX, int mouseY) {
        int x = rightX();
        int y = rightY();
        int color = anchored ? 0xFFFFFFFF : GREY;
        DraftNullClient.glass(graphics, x, y, LEFT_WIDTH, RIGHT_HEIGHT);
        graphics.text(font, Component.translatable("nullexpansion.draft.menu.move"), x + 6, y + 6, 0xFFFFFFFF, false);
        Vec3i moved = DraftNullClient.moved();
        int[] values = {moved.getX(), moved.getY(), moved.getZ()};
        for (int axis = 0; axis < 3; axis++) {
            int top = y + 19 + axis * 20;
            graphics.fill(x + 6, top + 1, x + 9, top + 16, AXIS_COLORS[axis]);
            graphics.text(font, "XYZ".substring(axis, axis + 1), x + 14, top + 5, color, false);
            for (boolean more : new boolean[]{false, true}) {
                Button button = move(axis, more);
                soft(graphics, button, anchored, mouseX, mouseY);
                graphics.centeredText(font, more ? "+" : "-", button.x + 9, top + 5, color);
            }
            graphics.fill(x + 44, top, x + LEFT_WIDTH - 24, top + 17, 0x90000000);
            graphics.centeredText(font, Integer.toString(values[axis]), x + 69, top + 5, color);
        }
        line(graphics, Component.translatable(anchored ? "nullexpansion.draft.menu.shift" : "nullexpansion.draft.menu.first"), x + 6, y + 81, 0xFFFFFFFF);
        line(graphics, Component.translatable("nullexpansion.draft.menu.close", DraftNullClient.MENU_KEY.getTranslatedKeyMessage()), x + 6, y + 95, 0xFFFFFFFF);
    }

    private void soft(GuiGraphicsExtractor graphics, Button button, boolean active, int mouseX, int mouseY) {
        boolean hovered = active && button.contains(mouseX, mouseY);
        graphics.fill(button.x, button.y, button.x + button.width, button.y + button.height, hovered ? 0xC0506068 : active ? 0xA02B3238 : 0x60101418);
        graphics.outline(button.x, button.y, button.width, button.height, hovered ? 0xFFFFFFFF : active ? DraftNullClient.color() : 0x80606060);
    }

    private void centred(GuiGraphicsExtractor graphics, String text, int x, int y) {
        shrunk(graphics, Component.literal(text), x, y, LEFT_WIDTH - 42, true, 0xFFFFFFFF);
    }

    private void line(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
        shrunk(graphics, text, x, y, LEFT_WIDTH - 12, false, color);
    }

    private void shrunk(GuiGraphicsExtractor graphics, Component text, int x, int y, int most, boolean centred, int color) {
        float scale = Math.min(1.0F, most / (float) Math.max(1, font.width(text)));
        FormattedCharSequence shown = text.getVisualOrderText();
        graphics.pose().pushMatrix();
        graphics.pose().translate(centred ? x - font.width(shown) * scale / 2.0F : x, y + font.lineHeight * (1.0F - scale) / 2.0F);
        graphics.pose().scale(scale, scale);
        graphics.text(font, shown, 0, 0, color, false);
        graphics.pose().popMatrix();
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        Button button = event.button() == 0 ? buttonAt(event.x(), event.y()) : null;
        if (button == null) {
            return super.mouseClicked(event, doubleClick);
        }
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        DraftNullClient.act(button.action, event.hasShiftDown() ? button.amount * 5 : button.amount);
        if (button.action == DraftNullItem.Action.STOP) {
            onClose();
        }
        return true;
    }

    /** Also catches the key when it was let go of before this screen was open. */
    @Override
    public void tick() {
        InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(DraftNullClient.MENU_KEY);
        long window = minecraft.getWindow().handle();
        boolean down = key.getType() == InputConstants.Type.MOUSE ? GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS
                : key.getType() != InputConstants.Type.KEYSYM || GLFW.glfwGetKey(window, key.getValue()) == GLFW.GLFW_PRESS;
        if (!down || DraftNullClient.held() == null) {
            onClose();
        }
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (DraftNullClient.MENU_KEY.matches(event)) {
            onClose();
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public Component getNarrationMessage() {
        DraftLink link = DraftNullClient.placing();
        return link == null ? CommonComponents.EMPTY : CommonComponents.joinForNarration(title, Component.literal(link.placing().orElseThrow().name()));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean isInGameUi() {
        return true;
    }
}
