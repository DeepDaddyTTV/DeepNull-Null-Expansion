package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.mixin.FogRendererAccessor;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderingRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.fog.environment.FogEnvironment;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;

/** How Liquid XP looks in the world, from outside and from inside. */
final class LiquidXpClient {
    private static final float FOG_END = 6.0F;
    private static final Vector3fc FOG_COLOR = new Vector3f(0.32F, 0.62F, 0.08F);

    private LiquidXpClient() {
    }

    static void register() {
        FluidRenderingRegistry.register(ModFluids.LIQUID_XP.get(), ModFluids.FLOWING_LIQUID_XP.get(),
                new FluidModel.Unbaked(new Material(NullExpansion.id("block/liquid_xp_still")), new Material(NullExpansion.id("block/liquid_xp_flow")), null, null));
        // The last one is the open air. Blindness and the like still come first.
        List<FogEnvironment> fogs = new ArrayList<>(FogRendererAccessor.nullexpansion$environments());
        fogs.add(fogs.size() - 1, new Fog());
        FogRendererAccessor.nullexpansion$setEnvironments(fogs);
    }

    private static final class Fog extends FogEnvironment {
        @Override
        public boolean isApplicable(@Nullable FogType type, Entity entity) {
            Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
            if (type != FogType.ATMOSPHERIC || !camera.isInitialized()) {
                return false;
            }
            BlockPos pos = camera.blockPosition();
            var state = entity.level().getFluidState(pos);
            return ModFluids.LIQUID_XP.get().isSame(state.getType()) && camera.position().y < pos.getY() + state.getHeight(entity.level(), pos);
        }

        @Override
        public Vector3fc getBaseColor(ClientLevel level, Camera camera, int renderDistance, float partialTick) {
            return FOG_COLOR;
        }

        @Override
        public void setupFog(FogData fog, Camera camera, ClientLevel level, float renderDistance, DeltaTracker deltaTracker) {
            fog.environmentalStart = 0.0F;
            fog.environmentalEnd = FOG_END;
            fog.skyEnd = FOG_END;
            fog.cloudEnd = FOG_END;
        }
    }
}
