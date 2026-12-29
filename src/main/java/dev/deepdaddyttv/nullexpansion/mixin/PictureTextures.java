package dev.deepdaddyttv.nullexpansion.mixin;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.Mixin;

/** What a picture in a screen is drawn on. */
@Mixin(PictureInPictureRenderer.class)
public interface PictureTextures {
    @Accessor("textureView")
    GpuTextureView nullexpansion$color();

    @Accessor("depthTextureView")
    GpuTextureView nullexpansion$depth();
}
