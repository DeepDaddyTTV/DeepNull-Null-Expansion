package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.fog.environment.FogEnvironment;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.resources.model.sprite.Material;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;

/** How Liquid XP looks in the world, from outside and from inside. */
final class LiquidXpClient {
    private static final float FOG_END = 6.0F;

    private LiquidXpClient() {
    }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterFluidModelsEvent event) -> event.register(
                new FluidModel.Unbaked(new Material(NullExpansion.id("block/liquid_xp_still")), new Material(NullExpansion.id("block/liquid_xp_flow")), null, null),
                ModFluids.LIQUID_XP, ModFluids.FLOWING_LIQUID_XP));
        modEventBus.addListener((RegisterClientExtensionsEvent event) -> event.registerFluidType(new IClientFluidTypeExtensions() {
            @Override
            public void modifyFogColor(Camera camera, float partialTick, ClientLevel level, int renderDistance, float darkenWorldAmount, Vector4f fluidFogColor) {
                fluidFogColor.set(0.32F, 0.62F, 0.08F, fluidFogColor.w());
            }

            @Override
            public void modifyFogRender(Camera camera, @Nullable FogEnvironment environment, float renderDistance, float partialTick, FogData fogData) {
                fogData.environmentalStart = 0.0F;
                fogData.environmentalEnd = FOG_END;
                fogData.skyEnd = FOG_END;
                fogData.cloudEnd = FOG_END;
            }
        }, ModFluids.LIQUID_XP_TYPE));
    }
}
