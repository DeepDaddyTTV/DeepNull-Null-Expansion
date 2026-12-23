package dev.deepdaddyttv.nullexpansion.mixin;

import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The recipe book must not use a DIYNull as the tool it has turned into, like it leaves named and worn tools alone. */
@Mixin(Inventory.class)
abstract class InventoryMixin {
    @Inject(method = "isUsableForCrafting", at = @At("HEAD"), cancellable = true)
    private static void nullexpansion$leaveDiyNulls(ItemStack stack, CallbackInfoReturnable<Boolean> callback) {
        if (DiyForms.isForm(stack)) {
            callback.setReturnValue(false);
        }
    }
}
