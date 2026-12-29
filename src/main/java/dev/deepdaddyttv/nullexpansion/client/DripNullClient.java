package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.drip.DripNullItem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

/** Holding use swaps gear once. The next swap waits until the button is let go, and so does whatever the swap put in the hand. */
public final class DripNullClient {
    private static boolean waitForRelease;

    private DripNullClient() {
    }

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> tick());
    }

    public static boolean waitsForRelease() {
        return waitForRelease;
    }

    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !minecraft.options.keyUse.isDown()) {
            waitForRelease = false;
        } else if (minecraft.player.isUsingItem() && minecraft.player.getUseItem().getItem() instanceof DripNullItem) {
            waitForRelease = true;
        }
    }
}
