package dev.deepdaddyttv.nullexpansion.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Anvils take XP from carried DrainNulls. */
@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin {
    @ModifyExpressionValue(method = "mayPickup", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;experienceLevel:I"))
    private int nullexpansion$countStoredXp(int level, @Local(argsOnly = true) Player player) {
        return CarriedXp.level(player, level);
    }

    @WrapWithCondition(method = "onTake", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;giveExperienceLevels(I)V"))
    private boolean nullexpansion$payWithStoredXp(Player player, int change) {
        return !CarriedXp.payLevels(player, -change, -change);
    }
}
