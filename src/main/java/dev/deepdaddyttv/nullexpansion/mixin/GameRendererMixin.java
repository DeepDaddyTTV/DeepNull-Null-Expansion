package dev.deepdaddyttv.nullexpansion.mixin;

import dev.deepdaddyttv.nullexpansion.client.DraftPreview;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Draws a DraftNull's preview once the world is done, before the hand. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow
    @Final
    private GameRenderState gameRenderState;

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;render", shift = At.Shift.AFTER))
    private void nullexpansion$drawPreview(DeltaTracker delta, CallbackInfo callback) {
        DraftPreview.draw(gameRenderState.levelRenderState.cameraRenderState);
    }
}
