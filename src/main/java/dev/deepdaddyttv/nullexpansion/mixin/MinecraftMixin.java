package dev.deepdaddyttv.nullexpansion.mixin;

import dev.deepdaddyttv.nullexpansion.client.DiyNullClient;
import dev.deepdaddyttv.nullexpansion.client.DripNullClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pick block on the air does nothing in vanilla and fires no event, but turns a DIYNull's tool back. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
    private void nullexpansion$pickTool(CallbackInfo callback) {
        if (DiyNullClient.pick((Minecraft) (Object) this)) {
            callback.cancel();
        }
    }

    /** What a DripNull put in the hand waits until the button is let go. */
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void nullexpansion$waitForRelease(CallbackInfo callback) {
        if (DripNullClient.waitsForRelease()) {
            callback.cancel();
        }
    }
}
