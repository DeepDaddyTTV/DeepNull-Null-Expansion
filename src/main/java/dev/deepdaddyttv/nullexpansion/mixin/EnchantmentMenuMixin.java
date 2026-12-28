package dev.deepdaddyttv.nullexpansion.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.EnchantmentMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Enchanting tables count the XP in carried DrainNulls. {@link PlayerMixin} pays with it. */
@Mixin(EnchantmentMenu.class)
abstract class EnchantmentMenuMixin {
    @ModifyExpressionValue(method = "clickMenuButton", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;experienceLevel:I"))
    private int nullexpansion$countStoredXp(int level, @Local(argsOnly = true) Player player) {
        return CarriedXp.level(player, level);
    }
}
