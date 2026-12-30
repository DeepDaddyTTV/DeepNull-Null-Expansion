package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import net.minecraft.client.Camera;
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
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/** How Liquid XP looks in the world, from outside and from inside. */
public final class LiquidXpClient {
    private static final float FOG_END = 6.0F;

    private static final Identifier STILL = NullExpansion.id("block/liquid_xp_still");
    private static final Identifier FLOWING = NullExpansion.id("block/liquid_xp_flow");
    /** How many textures there are of each, with the stars at other places and times. */
    private static final int LOOKS = 4;
    private static volatile Looks looks = new Looks(null, List.of());

    private LiquidXpClient() {
    }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterFluidModelsEvent event) -> event.register(
                new FluidModel.Unbaked(new Material(STILL), new Material(FLOWING), null, null),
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
            models.add(new FluidModel(model.layer(), look(atlas, model.stillMaterial(), STILL, i), look(atlas, model.flowingMaterial(), FLOWING, i), null, model.fluidTintSource()));
        }
        return List.copyOf(models);
    }

    private static Material.Baked look(TextureAtlas atlas, Material.Baked first, Identifier name, int number) {
        return new Material.Baked(atlas.getSprite(name.withSuffix("_" + number)), first.forceTranslucent());
    }

    /** Made again when the textures are loaded again, as the model is then another one. */
    private record Looks(@Nullable FluidModel base, List<FluidModel> models) {
    }
}
