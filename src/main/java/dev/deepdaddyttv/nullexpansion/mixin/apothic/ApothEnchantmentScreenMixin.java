package dev.deepdaddyttv.nullexpansion.mixin.apothic;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Apothic Enchanting's screen lights up what carried DrainNulls can pay for. */
@Mixin(targets = "dev.shadowsoffire.apothic_enchanting.table.ApothEnchantmentScreen")
abstract class ApothEnchantmentScreenMixin {
    @ModifyExpressionValue(method = {"extractBackground", "extractRenderState"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;experienceLevel:I"))
    private int nullexpansion$countStoredXp(int level) {
        return CarriedXp.level(Minecraft.getInstance().player, level);
    }
}
