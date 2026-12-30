package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.mixin.FogRendererAccessor;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderingRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.fog.environment.FogEnvironment;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** How Liquid XP looks in the world, from outside and from inside. */
public final class LiquidXpClient {
    private static final float FOG_END = 6.0F;
    private static final Vector3fc FOG_COLOR = new Vector3f(0.32F, 0.62F, 0.08F);

    private static final Identifier STILL = NullExpansion.id("block/liquid_xp_still");
    private static final Identifier FLOWING = NullExpansion.id("block/liquid_xp_flow");
    /** How many textures there are of each, with the stars at other places and times. */
    private static final int LOOKS = 4;
    private static volatile Looks looks = new Looks(null, List.of());

    private LiquidXpClient() {
    }

    static void register() {
        FluidRenderingRegistry.register(ModFluids.LIQUID_XP.get(), ModFluids.FLOWING_LIQUID_XP.get(),
                new FluidModel.Unbaked(new Material(STILL), new Material(FLOWING), null, null));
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

    /** The model for the liquid at this place: one of the looks for Liquid XP, and the same model for any other fluid. */
    public static FluidModel at(FluidModel model, BlockPos pos) {
        Looks known = looks;
        if (known.base != model) {
            if (!model.stillMaterial().sprite().contents().name().equals(STILL)) {
                return model;
            }
            looks = known = new Looks(model, looksOf(model));
        }
        // Never the same for two blocks that touch, and in the order in which the undertones of the textures run on
        return known.models.get(Math.floorMod(pos.getX() + 2 * pos.getZ() + 3 * pos.getY(), LOOKS));
    }

    private static List<FluidModel> looksOf(FluidModel model) {
        TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        List<FluidModel> models = new ArrayList<>();
        models.add(model);
        for (int i = 1; i < LOOKS; i++) {
            models.add(new FluidModel(model.layer(), look(atlas, model.stillMaterial(), STILL, i), look(atlas, model.flowingMaterial(), FLOWING, i), null, model.tintSource()));
        }
        return List.copyOf(models);
    }

    private static Material.Baked look(TextureAtlas atlas, Material.Baked first, Identifier name, int number) {
        return new Material.Baked(atlas.getSprite(name.withSuffix("_" + number)), first.forceTranslucent());
    }

    /** Made again when the textures are loaded again, as the model is then another one. */
    private record Looks(@Nullable FluidModel base, List<FluidModel> models) {
    }

    /** SodiumFluidRendererMixin does nothing when Sodium's code no longer fits, so this says it in the log. */
    static void checkSodium() {
        if (!FabricLoader.getInstance().isModLoaded("sodium")) {
            return;
        }
        boolean fits = false;
        try {
            for (Method method : Class.forName("net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer").getDeclaredMethods()) {
                List<Class<?>> takes = List.of(method.getParameterTypes());
                fits |= method.getName().equals("render") && takes.contains(FluidModel.class) && takes.contains(BlockPos.class);
            }
        } catch (ReflectiveOperationException | LinkageError exception) {
            NullExpansion.LOGGER.debug("Sodium's fluid renderer", exception);
        }
        if (!fits) {
            NullExpansion.LOGGER.warn("This version of Sodium draws fluids in another way, so the stars in Liquid XP all blink together");
        }
    }
}
