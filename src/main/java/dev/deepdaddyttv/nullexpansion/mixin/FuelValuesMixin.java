package dev.deepdaddyttv.nullexpansion.mixin;

import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.FuelValues;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;

/** A wooden tool is fuel, but the DIYNull behind it is not. This also covers fuel burners that take it from the hand or a pipe. */
@Mixin(FuelValues.class)
abstract class FuelValuesMixin {
    @Inject(method = "isFuel", at = @At("HEAD"), cancellable = true)
    private void nullexpansion$keepDiyNulls(ItemStack stack, CallbackInfoReturnable<Boolean> callback) {
        if (DiyForms.isForm(stack)) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "burnDuration", at = @At("HEAD"), cancellable = true)
    private void nullexpansion$burnNoDiyNulls(ItemStack stack, CallbackInfoReturnable<Integer> callback) {
        if (DiyForms.isForm(stack)) {
            callback.setReturnValue(0);
        }
    }
}
