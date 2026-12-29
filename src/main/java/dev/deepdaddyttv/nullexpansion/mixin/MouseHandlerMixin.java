package dev.deepdaddyttv.nullexpansion.mixin;

import dev.deepdaddyttv.nullexpansion.client.NullExpansionClient;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs before DeepNull's own Shift+Scroll, which would otherwise also act on a DeepNull in the offhand. */
@Mixin(value = MouseHandler.class, priority = 900)
abstract class MouseHandlerMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void nullexpansion$scroll(long window, double x, double y, CallbackInfo callback) {
        if (NullExpansionClient.scroll(y)) {
            callback.cancel();
        }
    }
}
