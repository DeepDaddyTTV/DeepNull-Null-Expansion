package dev.deepdaddyttv.nullexpansion.mixin.apothic;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Apothic Enchanting's own table counts the XP in carried DrainNulls, and is paid with it. It takes points, not levels,
 * and enchants for free when the player's own points don't cover the price, so both of these have to work or neither.
 */
@Mixin(targets = "dev.shadowsoffire.apothic_enchanting.table.ApothEnchantmentMenu")
abstract class ApothEnchantmentMenuMixin {
    @ModifyExpressionValue(method = "clickMenuButton", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;experienceLevel:I"))
    private int nullexpansion$countStoredXp(int level, @Local(argsOnly = true) Player player) {
        return CarriedXp.level(player, level);
    }

    @WrapOperation(method = "lambda$clickMenuButton$0", at = @At(value = "INVOKE", target = "Ldev/shadowsoffire/placebo/util/EnchantmentUtils;chargeExperience(Lnet/minecraft/world/entity/player/Player;I)Z"))
    private boolean nullexpansion$payWithStoredXp(Player player, int points, Operation<Boolean> payOwn) {
        return CarriedXp.payPoints(player, points) || payOwn.call(player, points);
    }
}
