package dev.deepdaddyttv.nullexpansion.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.deepdaddyttv.nullexpansion.client.LiquidXpClient;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** The green fog inside Liquid XP. */
@Mixin(FogRenderer.class)
public class FogRendererMixin {
    @Shadow
    private static float fogRed;
    @Shadow
    private static float fogGreen;
    @Shadow
    private static float fogBlue;

    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void nullexpansion$color(Camera camera, float partialTick, ClientLevel level, int renderDistance, float bossDarkness, CallbackInfo info) {
        if (LiquidXpClient.isInside(camera)) {
            fogRed = LiquidXpClient.FOG_RED;
            fogGreen = LiquidXpClient.FOG_GREEN;
            fogBlue = LiquidXpClient.FOG_BLUE;
            RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0F);
        }
    }

    @Inject(method = "setupFog", at = @At("TAIL"))
    private static void nullexpansion$fog(Camera camera, FogRenderer.FogMode mode, float farPlane, boolean thick, float partialTick, CallbackInfo info) {
        if (LiquidXpClient.isInside(camera)) {
            RenderSystem.setShaderFogStart(0.0F);
            RenderSystem.setShaderFogEnd(LiquidXpClient.FOG_END);
        }
    }
}
