package dev.deepdaddyttv.nullexpansion.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.deepdaddyttv.nullexpansion.client.LiquidXpClient;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Blocks of Liquid XP next to each other sparkle at different times, which one texture can't do. */
@Mixin(FluidRenderer.class)
abstract class FluidRendererMixin {
    @ModifyExpressionValue(method = "tesselate", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/FluidStateModelSet;get(Lnet/minecraft/world/level/material/FluidState;)Lnet/minecraft/client/renderer/block/FluidModel;"))
    private FluidModel nullexpansion$sparkle(FluidModel model, @Local(argsOnly = true) BlockPos pos) {
        return LiquidXpClient.at(model, pos);
    }
}
