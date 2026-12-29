package dev.deepdaddyttv.nullexpansion.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.deepdaddyttv.nullexpansion.client.NullExpansionClient;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** The figure on a DripNull's screen stands in for the player, so it needs no name above it. */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
    @ModifyExpressionValue(method = "extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;shouldShowName(Lnet/minecraft/world/entity/Entity;D)Z"))
    private boolean nullexpansion$hideName(boolean shown, @Local(argsOnly = true) Entity entity) {
        return shown && !NullExpansionClient.isFigure(entity);
    }
}
