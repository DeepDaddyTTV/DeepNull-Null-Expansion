package dev.deepdaddyttv.nullexpansion.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.nullexpansion.client.NullExpansionClient;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** With a DraftNull in the hand its menu key is its own: other mods bound to the same key don't get the press. */
@Mixin(KeyMapping.class)
abstract class KeyMappingMixin {
    @Shadow
    private int clickCount;

    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void nullexpansion$click(InputConstants.Key key, CallbackInfo callback) {
        KeyMapping claimed = NullExpansionClient.claimKey(key);
        if (claimed != null) {
            ((KeyMappingMixin) (Object) claimed).clickCount++;
            callback.cancel();
        }
    }

    /** Letting go always reaches everyone, so no key is left held down. */
    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void nullexpansion$press(InputConstants.Key key, boolean down, CallbackInfo callback) {
        if (down && NullExpansionClient.claimKey(key) != null) {
            callback.cancel();
        }
    }
}
