package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.draft.Build;
import dev.deepdaddyttv.nullexpansion.draft.BuildBlock;
import dev.deepdaddyttv.nullexpansion.draft.BuildPower;
import dev.deepdaddyttv.nullexpansion.draft.BuildRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/**
 * A build as it will be placed, as a small world of its own in full daylight, for drawing its blocks next to each other.
 *
 * @param power  tells which doors stay open
 * @param biome gives grass and leaves their colour
 */
record BuildView(Build build, BuildPower power, @Nullable Biome biome) implements BlockAndTintGetter {
    @Override
    public BlockState getBlockState(BlockPos pos) {
        BuildBlock block = build.palette().get(build.cell(pos.getX(), pos.getY(), pos.getZ()));
        return block == null || !BuildRules.isPlaceable(block) ? Blocks.AIR.defaultBlockState() : power.settled(pos, block.state());
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return Fluids.EMPTY.defaultFluidState();
    }

    @Override
    public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    @Override
    public float getShade(Direction side, boolean shaded) {
        return shaded ? shade(side) : 1.0F;
    }

    static float shade(Direction side) {
        return switch (side) {
            case UP -> 1.0F;
            case DOWN -> 0.5F;
            case NORTH, SOUTH -> 0.8F;
            case EAST, WEST -> 0.6F;
        };
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return new LevelLightEngine(new LightChunkGetter() {
            @Override
            public @Nullable LightChunk getChunkForLighting(int x, int z) {
                return null;
            }

            @Override
            public BlockGetter getLevel() {
                return BuildView.this;
            }
        }, false, false);
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        return 15;
    }

    @Override
    public int getRawBrightness(BlockPos pos, int darkening) {
        return 15;
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver color) {
        return biome == null ? -1 : color.getColor(biome, pos.getX(), pos.getZ());
    }

    @Override
    public int getHeight() {
        return build.size().getY();
    }

    @Override
    public int getMinBuildHeight() {
        return 0;
    }
}
