package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.drip.DripNullItem;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Holding use swaps gear once. The next swap waits until the button is let go, and so does whatever the swap put in the hand. */
final class DripNullClient {
    private static boolean waitForRelease;

    private DripNullClient() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((InputEvent.InteractionKeyMappingTriggered event) -> {
            if (event.isUseItem() && waitForRelease) {
                event.setSwingHand(false);
                event.setCanceled(true);
            }
        });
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
