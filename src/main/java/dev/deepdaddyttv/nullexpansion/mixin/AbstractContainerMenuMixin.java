package dev.deepdaddyttv.nullexpansion.mixin;

import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server sends a menu's changes after every click. Two clicks can arrive in one tick, too soon to wait for it to end. */
@Mixin(AbstractContainerMenu.class)
abstract class AbstractContainerMenuMixin {
    @Inject(method = {"broadcastChanges", "broadcastFullState"}, at = @At("HEAD"))
    private void nullexpansion$returnDiyNulls(CallbackInfo callback) {
        DiyForms.returnFrom((AbstractContainerMenu) (Object) this);
    }
}
