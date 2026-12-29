package dev.deepdaddyttv.nullexpansion.mixin;

import net.minecraft.client.renderer.fog.environment.FogEnvironment;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;

import java.util.List;

@Mixin(FogRenderer.class)
public interface FogRendererAccessor {
    @Accessor("FOG_ENVIRONMENTS")
    static List<FogEnvironment> nullexpansion$environments() {
        throw new AssertionError();
    }

    @Mutable
    @Accessor("FOG_ENVIRONMENTS")
    static void nullexpansion$setEnvironments(List<FogEnvironment> environments) {
        throw new AssertionError();
    }
}
