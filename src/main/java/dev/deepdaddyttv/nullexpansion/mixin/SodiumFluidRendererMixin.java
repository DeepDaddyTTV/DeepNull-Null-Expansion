package dev.deepdaddyttv.nullexpansion.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.deepdaddyttv.nullexpansion.client.LiquidXpClient;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Sodium draws fluids itself. Without it, or if it changes, Liquid XP just sparkles in step. See {@link FluidRendererMixin}. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer", remap = false)
abstract class SodiumFluidRendererMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, require = 0)
    private FluidModel nullexpansion$sparkle(FluidModel model, @Local(argsOnly = true, ordinal = 0) BlockPos pos) {
        return LiquidXpClient.at(model, pos);
    }
}
