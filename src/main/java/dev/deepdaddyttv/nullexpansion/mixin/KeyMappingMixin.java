package dev.deepdaddyttv.nullexpansion.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.nullexpansion.client.NullExpansionClient;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * With a DraftNull in the hand its menu key is its own: other mods bound to the same key don't get the press.
 * Without one the press goes to the other mod, as this Minecraft version only knows one mapping for each key.
 */
@Mixin(KeyMapping.class)
abstract class KeyMappingMixin {
    @Shadow
    @Final
    private static Map<String, KeyMapping> ALL;
    @Shadow
    @Final
    private static Map<InputConstants.Key, KeyMapping> MAP;
    @Shadow
    private InputConstants.Key key;
    @Shadow
    private int clickCount;

    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void nullexpansion$click(InputConstants.Key key, CallbackInfo callback) {
        KeyMapping claimed = NullExpansionClient.claimKey(key);
        KeyMapping target = claimed != null ? claimed : nullexpansion$hidden(key);
        if (target != null) {
            ((KeyMappingMixin) (Object) target).clickCount++;
            callback.cancel();
        }
    }

    /** Letting go always reaches everyone, so no key is left held down. */
    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void nullexpansion$press(InputConstants.Key key, boolean down, CallbackInfo callback) {
        if (down && NullExpansionClient.claimKey(key) != null) {
            callback.cancel();
            return;
        }
        KeyMapping hidden = nullexpansion$hidden(key);
        if (hidden != null) {
            hidden.setDown(down);
        }
    }

    /** The other mapping on this key that the menu's mapping took the place of, or null when it is in nobody's way. */
    @Unique
    private static @Nullable KeyMapping nullexpansion$hidden(InputConstants.Key key) {
        KeyMapping known = MAP.get(key);
        if (known == null || !NullExpansionClient.isMenuKey(known)) {
            return null;
        }
        for (KeyMapping other : ALL.values()) {
            if (other != known && ((KeyMappingMixin) (Object) other).key.equals(key)) {
                return other;
            }
        }
        return null;
    }
}
