package dev.deepdaddyttv.nullexpansion.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** XP from orbs goes to the gear in DripNulls and to DrainNulls first. */
@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin {
    @ModifyArg(method = "playerTouch", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;giveExperiencePoints(I)V"))
    private int nullexpansion$shareXp(int amount, @Local(argsOnly = true) Player player) {
        return player instanceof ServerPlayer serverPlayer ? CarriedXp.onOrbPickup(serverPlayer, amount) : amount;
    }
}
