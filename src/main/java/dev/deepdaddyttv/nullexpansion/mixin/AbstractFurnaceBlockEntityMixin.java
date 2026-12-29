package dev.deepdaddyttv.nullexpansion.mixin;

import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A wooden tool is fuel, but the DIYNull behind it is not. */
@Mixin(AbstractFurnaceBlockEntity.class)
abstract class AbstractFurnaceBlockEntityMixin {
    @Inject(method = "isFuel", at = @At("HEAD"), cancellable = true)
    private static void nullexpansion$keepDiyNulls(ItemStack stack, CallbackInfoReturnable<Boolean> callback) {
        if (DiyForms.isForm(stack)) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "getBurnDuration", at = @At("HEAD"), cancellable = true)
    private void nullexpansion$burnNoDiyNulls(ItemStack stack, CallbackInfoReturnable<Integer> callback) {
        if (DiyForms.isForm(stack)) {
            callback.setReturnValue(0);
        }
    }
}
