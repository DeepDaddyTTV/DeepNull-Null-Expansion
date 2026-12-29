package dev.deepdaddyttv.nullexpansion.mixin;

import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The recipe book must not use a DIYNull as the tool it has turned into, like it leaves named and worn tools alone. */
@Mixin(StackedContents.class)
abstract class StackedContentsMixin {
    @Inject(method = "accountSimpleStack", at = @At("HEAD"), cancellable = true)
    private void nullexpansion$leaveDiyNulls(ItemStack stack, CallbackInfo callback) {
        if (DiyForms.isForm(stack)) {
            callback.cancel();
        }
    }
}
