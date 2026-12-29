package dev.deepdaddyttv.nullexpansion.mixin;

import dev.deepdaddyttv.nullexpansion.client.DiyNullClient;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks tools from a DIYNull wherever an item's count and damage are drawn. */
@Mixin(GuiGraphics.class)
abstract class GuiGraphicsMixin {
    @Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
    private void nullexpansion$markTools(Font font, ItemStack stack, int x, int y, String text, CallbackInfo callback) {
        DiyNullClient.drawMark((GuiGraphics) (Object) this, stack, x, y);
    }
}
