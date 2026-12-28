package dev.deepdaddyttv.nullexpansion.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.EnchantmentMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Enchanting is paid with the XP in carried DrainNulls. */
@Mixin(Player.class)
abstract class PlayerMixin {
    @WrapWithCondition(method = "onEnchantmentPerformed", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;giveExperienceLevels(I)V"))
    private boolean nullexpansion$payWithStoredXp(Player player, int change) {
        int cost = -change;
        // The third button takes 3 levels but asks for up to 30.
        int needed = player.containerMenu instanceof EnchantmentMenu menu && cost > 0 && cost <= menu.costs.length ? menu.costs[cost - 1] : cost;
        return !CarriedXp.payLevels(player, needed, cost);
    }
}
