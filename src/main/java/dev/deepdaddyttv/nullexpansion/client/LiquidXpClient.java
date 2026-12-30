package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.SimpleFluidRenderHandler;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FogType;
import org.jetbrains.annotations.Nullable;

/** How Liquid XP looks in the world, from outside and from inside. */
public final class LiquidXpClient {
    public static final float FOG_END = 6.0F;
    public static final float FOG_RED = 0.32F;
    public static final float FOG_GREEN = 0.62F;
    public static final float FOG_BLUE = 0.08F;

    private static final ResourceLocation STILL = NullExpansion.id("block/liquid_xp_still");
    private static final ResourceLocation FLOWING = NullExpansion.id("block/liquid_xp_flow");
    /** How many textures there are of each, with the stars at other places and times. */
    private static final int LOOKS = 4;

    private LiquidXpClient() {
    }

    static void register() {
        FluidRenderHandlerRegistry.INSTANCE.register(ModFluids.LIQUID_XP.get(), ModFluids.FLOWING_LIQUID_XP.get(),
                new Handler());
        BlockRenderLayerMap.INSTANCE.putFluids(RenderType.translucent(), ModFluids.LIQUID_XP.get(), ModFluids.FLOWING_LIQUID_XP.get());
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

    /** Blocks next to each other sparkle at different times: never the same texture for two that touch, in the order in which their undertones run on. */
    private static final class Handler extends SimpleFluidRenderHandler {
        private final TextureAtlasSprite[][] looks = new TextureAtlasSprite[LOOKS][];

        private Handler() {
            super(STILL, FLOWING);
        }

        @Override
        public void reloadTextures(TextureAtlas atlas) {
            super.reloadTextures(atlas);
            looks[0] = sprites;
            for (int i = 1; i < LOOKS; i++) {
                looks[i] = new TextureAtlasSprite[]{atlas.getSprite(STILL.withSuffix("_" + i)), atlas.getSprite(FLOWING.withSuffix("_" + i))};
            }
        }

        @Override
        public TextureAtlasSprite[] getFluidSprites(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos, FluidState state) {
            return pos == null ? sprites : looks[Math.floorMod(pos.getX() + 2 * pos.getZ() + 3 * pos.getY(), LOOKS)];
        }
    }
}
