package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.SimpleFluidRenderHandler;
import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;

/** How Liquid XP looks in the world, from outside and from inside. */
public final class LiquidXpClient {
    public static final float FOG_END = 6.0F;
    public static final float FOG_RED = 0.32F;
    public static final float FOG_GREEN = 0.62F;
    public static final float FOG_BLUE = 0.08F;

    private LiquidXpClient() {
    }

    static void register() {
        FluidRenderHandlerRegistry.INSTANCE.register(ModFluids.LIQUID_XP.get(), ModFluids.FLOWING_LIQUID_XP.get(),
                new SimpleFluidRenderHandler(NullExpansion.id("block/liquid_xp_still"), NullExpansion.id("block/liquid_xp_flow")));
    }

    /** Whether the view is from inside Liquid XP. Blindness and the like still come first. */
    public static boolean isInside(Camera camera) {
        if (!camera.isInitialized() || camera.getFluidInCamera() != FogType.NONE
                || camera.getEntity() instanceof LivingEntity living && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) {
            return false;
        }
        BlockPos pos = camera.getBlockPosition();
        var level = camera.getEntity().level();
        var state = level.getFluidState(pos);
        return ModFluids.LIQUID_XP.get().isSame(state.getType()) && camera.getPosition().y < pos.getY() + state.getHeight(level, pos);
    }
}
