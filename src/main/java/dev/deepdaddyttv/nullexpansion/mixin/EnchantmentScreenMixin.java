package dev.deepdaddyttv.nullexpansion.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The enchanting table's screen lights up what carried DrainNulls can pay for. */
@Mixin(EnchantmentScreen.class)
abstract class EnchantmentScreenMixin {
    @ModifyExpressionValue(method = {"tickTooltipAndActiveState", "getTooltip"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;experienceLevel:I"))
    private int nullexpansion$countStoredXp(int level) {
        return CarriedXp.level(Minecraft.getInstance().player, level);
    }
}
