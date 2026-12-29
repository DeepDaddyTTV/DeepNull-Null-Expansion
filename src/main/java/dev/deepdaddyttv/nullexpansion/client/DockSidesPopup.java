package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.block.DockFace;
import dev.deepdaddyttv.deepnullreforged.block.DockSideMode;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.client.theme.NullTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import dev.deepdaddyttv.deepnullreforged.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The six faces of a dock with what each one does, laid out like DeepNull's own Dock Sides panel, whose clicks only work for a DeepNull. */
final class DockSidesPopup {
    static final int WIDTH = 146;
    static final int HEIGHT = 170;
    private static final int TILE = 26;
    private static final int GAP = 3;
    private static final int GRID_X = (WIDTH - 3 * TILE - 2 * GAP) / 2;
    private static final int GRID_Y = 30;
    private static final int LEGEND_Y = GRID_Y + 3 * (TILE + GAP) + 4;

    private DockSidesPopup() {
    }

    static @Nullable DeepNullDockBlockEntity dock(@Nullable BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        return pos != null && minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof DeepNullDockBlockEntity dock ? dock : null;
    }

    private static NullScreen.Box tile(int x, int y, DockFace face) {
        int column = switch (face) {
            case LEFT -> 0;
            case TOP, FRONT, BOTTOM -> 1;
            case RIGHT, BACK -> 2;
        };
        int row = switch (face) {
            case TOP -> 0;
            case LEFT, FRONT, RIGHT -> 1;
            case BOTTOM, BACK -> 2;
        };
        return new NullScreen.Box(x + GRID_X + column * (TILE + GAP), y + GRID_Y + row * (TILE + GAP), TILE, TILE);
    }

    static @Nullable DockFace faceAt(int x, int y, double mouseX, double mouseY) {
        for (DockFace face : DockFace.values()) {
            if (tile(x, y, face).contains(mouseX, mouseY)) {
                return face;
            }
        }
        return null;
    }

    /** The faces and the legend, below the panel's title. */
    static void draw(GuiGraphicsExtractor graphics, NullTheme theme, Font font, DeepNullDockBlockEntity dock, int x, int y, int mouseX, int mouseY) {
        DockFace hovered = faceAt(x, y, mouseX, mouseY);
        for (DockFace face : DockFace.values()) {
            NullScreen.Box box = tile(x, y, face);
            DockSideMode mode = dock.getSideMode(face);
            graphics.fill(box.x(), box.y(), box.x() + TILE, box.y() + TILE, face == hovered ? 0xFFFFFFFF : 0xFF151515);
            graphics.fill(box.x() + 1, box.y() + 1, box.x() + TILE - 1, box.y() + TILE - 1, mode.color());
            graphics.fill(box.x() + 3, box.y() + 3, box.x() + TILE - 3, box.y() + TILE - 3, 0xFF000000 | (mode.color() & 0xFEFEFE) >> 1);
            BlockState neighbour = neighbour(dock, face);
            if (!neighbour.isAir()) {
                graphics.item(new ItemStack(neighbour.getBlock()), box.x() + 5, box.y() + 5);
            }
            if (mode == DockSideMode.BLOCKED) {
                cross(graphics, box.x() + 5, box.y() + 5, TILE - 10);
            }
        }
        for (int i = 0; i < DockSideMode.CYCLE.length; i++) {
            DockSideMode mode = DockSideMode.CYCLE[i];
            int left = x + 14 + i % 2 * 62;
            int top = y + LEGEND_Y + i / 2 * 12;
            graphics.fill(left, top, left + 7, top + 7, 0xFF151515);
            graphics.fill(left + 1, top + 1, left + 6, top + 6, mode.color());
            if (mode == DockSideMode.BLOCKED) {
                cross(graphics, left + 1, top + 1, 5);
            }
            graphics.text(font, Component.translatable(mode.translationKey()), left + 10, top, theme.bodyColor(), false);
        }
    }

    static List<Component> tooltip(DeepNullDockBlockEntity dock, DockFace face) {
        DockSideMode mode = dock.getSideMode(face);
        Direction direction = dock.directionOf(face);
        BlockState neighbour = neighbour(dock, face);
        return List.of(Component.translatable(face.translationKey()).append(" (").append(Component.translatable("dn.dock_side.direction." + direction.getSerializedName())).append(")"),
                Component.translatable(mode.translationKey()).withColor(mode == DockSideMode.BLOCKED ? 0xE03C3C : mode.color() & 0xFFFFFF),
                (neighbour.isAir() ? Component.translatable("dn.dock_side.nothing") : neighbour.getBlock().getName()).withColor(0xAAAAAA));
    }

    private static BlockState neighbour(DeepNullDockBlockEntity dock, DockFace face) {
        return dock.getLevel().getBlockState(dock.getBlockPos().relative(dock.directionOf(face)));
    }

    private static void cross(GuiGraphicsExtractor graphics, int x, int y, int size) {
        int thick = size >= 10 ? 2 : 1;
        for (int i = 0; i < size; i++) {
            graphics.fill(x + i, y + i, x + i + thick, y + i + thick, 0xFFE03C3C);
            graphics.fill(x + size - 1 - i, y + i, x + size - 1 - i + thick, y + i + thick, 0xFFE03C3C);
        }
    }
}
