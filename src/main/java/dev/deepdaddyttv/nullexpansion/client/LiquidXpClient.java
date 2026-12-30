package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.joml.Vector3f;

/** How Liquid XP looks in the world, from outside and from inside. */
final class LiquidXpClient {
    private static final float FOG_END = 6.0F;
    private static final ResourceLocation STILL = NullExpansion.id("block/liquid_xp_still");
    private static final ResourceLocation FLOWING = NullExpansion.id("block/liquid_xp_flow");

    /** How many textures there are of each, with the stars at other places and times. */
    private static final int LOOKS = 4;

    private LiquidXpClient() {
    }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            ItemBlockRenderTypes.setRenderLayer(ModFluids.LIQUID_XP.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(ModFluids.FLOWING_LIQUID_XP.get(), RenderType.translucent());
        }));
        modEventBus.addListener((RegisterClientExtensionsEvent event) -> event.registerFluidType(new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return STILL;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return FLOWING;
            }

            @Override
            public ResourceLocation getStillTexture(FluidState state, BlockAndTintGetter level, BlockPos pos) {
                return look(STILL, pos);
            }

            @Override
            public ResourceLocation getFlowingTexture(FluidState state, BlockAndTintGetter level, BlockPos pos) {
                return look(FLOWING, pos);
            }

            @Override
            public Vector3f modifyFogColor(Camera camera, float partialTick, ClientLevel level, int renderDistance, float darkenWorldAmount, Vector3f fluidFogColor) {
                return new Vector3f(0.32F, 0.62F, 0.08F);
            }

            @Override
            public void modifyFogRender(Camera camera, FogRenderer.FogMode mode, float renderDistance, float partialTick, float nearDistance, float farDistance, FogShape shape) {
                RenderSystem.setShaderFogStart(0.0F);
                RenderSystem.setShaderFogEnd(FOG_END);
            }
        }, ModFluids.LIQUID_XP_TYPE));
    }

    /** Blocks next to each other sparkle at different times: never the same texture for two that touch, in the order in which their undertones run on. */
    private static ResourceLocation look(ResourceLocation first, BlockPos pos) {
        int number = Math.floorMod(pos.getX() + 2 * pos.getZ() + 3 * pos.getY(), LOOKS);
        return number == 0 ? first : first.withSuffix("_" + number);
    }
}
