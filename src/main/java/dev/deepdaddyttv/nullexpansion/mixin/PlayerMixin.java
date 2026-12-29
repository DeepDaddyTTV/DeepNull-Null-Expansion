package dev.deepdaddyttv.nullexpansion.mixin;

import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import dev.deepdaddyttv.nullexpansion.drip.DripTimer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.EnchantmentMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Enchanting is paid with the XP in carried DrainNulls. DIYNulls and DripNulls have work to do every tick. */
@Mixin(Player.class)
abstract class PlayerMixin {
    @ModifyVariable(method = "onEnchantmentPerformed", at = @At("HEAD"), argsOnly = true)
    private int nullexpansion$payWithStoredXp(int cost) {
        Player player = (Player) (Object) this;
        // The third button takes 3 levels but asks for up to 30.
        int needed = player.containerMenu instanceof EnchantmentMenu menu && cost > 0 && cost <= menu.costs.length ? menu.costs[cost - 1] : cost;
        return CarriedXp.payLevels(player, needed, cost) ? 0 : cost;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void nullexpansion$tick(CallbackInfo callback) {
        if ((Object) this instanceof ServerPlayer player) {
            DiyForms.onPlayerTick(player);
            DripTimer.onPlayerTick(player);
        }
    }
}
