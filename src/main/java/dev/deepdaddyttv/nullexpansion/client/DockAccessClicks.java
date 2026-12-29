package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.block.DockAccess;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;

/** The buttons of DeepNull's Dock Access panel. Its own clicks only work for a DeepNull, so they are sent as this mod's here. */
final class DockAccessClicks {
    private static final int OPTIONS_Y = 58;
    private static final int OPTION_STEP = 17;
    private static final int UNLINK_Y = 146;
    private static final int HEIGHT = 15;

    private DockAccessClicks() {
    }

    static void click(@Nullable BlockPos pos, NullScreen.Box panel, double mouseX, double mouseY, BiConsumer<NullMenu.Action, Integer> send) {
        DeepNullDockBlockEntity dock = DockSidesPopup.dock(pos);
        Minecraft minecraft = Minecraft.getInstance();
        if (dock == null || dock.getOwner() != null && !dock.getOwner().equals(minecraft.player.getUUID())) {
            return;
        }
        for (DockAccess option : DockAccess.values()) {
            if (button(panel, OPTIONS_Y + option.ordinal() * OPTION_STEP).contains(mouseX, mouseY)) {
                send.accept(NullMenu.Action.ACCESS, option.ordinal());
            }
        }
        if (dock.getControllerLink() != null && button(panel, UNLINK_Y).contains(mouseX, mouseY)) {
            send.accept(NullMenu.Action.UNLINK, 0);
        }
    }

    private static NullScreen.Box button(NullScreen.Box panel, int y) {
        return new NullScreen.Box(panel.x() + 12, panel.y() + y, panel.width() - 24, HEIGHT);
    }
}
