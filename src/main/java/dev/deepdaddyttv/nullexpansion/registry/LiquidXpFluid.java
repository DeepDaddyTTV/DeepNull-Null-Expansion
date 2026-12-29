package dev.deepdaddyttv.nullexpansion.registry;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/** Liquid XP in the world. Two sources never make a third one: that would be free XP. */
public final class LiquidXpFluid extends FlowingFluid {
    LiquidXpFluid() {
        super(Fluid.Properties.of().bucketItem(ResourceKey.create(Registries.ITEM, NullExpansion.id("liquid_xp_bucket"))).soundEvent(SoundEvents.BUCKET_FILL)
                .explosionResistance(100.0F).drag(0.8F).fallDistanceMultiplier(0.0F));
    }

    @Override
    protected boolean canConvertToSource(ServerLevel level) {
        return false;
    }

    @Override
    public double getFlowScale(Level level) {
        return 0.014D;
    }

    /** Vanilla slows and carries everything else by itself, but only floats items in water and lava. */
    @Override
    protected void entityInside(Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects) {
        FluidState state = level.getFluidState(pos);
        if (entity instanceof ItemEntity && entity.blockPosition().equals(pos) && state.is(this) && entity.getY() <= pos.getY() + state.getHeight(level, pos)) {
            // Items fall before they move, so the next fall is made up for here.
            Vec3 motion = entity.getDeltaMovement();
            entity.setDeltaMovement(motion.x, (Math.min(motion.y * 0.9 + 0.01, 0.06) + entity.getGravity()) / 0.98, motion.z);
        }
    }

    @Override
    protected int getSlopeFindDistance(LevelReader level) {
        return 4;
    }

    @Override
    protected BlockState createLegacyBlock(FluidState state) {
        return ModFluids.LIQUID_XP_BLOCK.get().defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
    }

    @Override
    protected int getDropOff(LevelReader level) {
        return 1;
    }

    @Override
    public int getTickDelay(LevelReader level) {
        return 10;
    }

    @Override
    protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, FluidState other, Direction direction) {
        return direction == Direction.DOWN && !other.is(this);
    }
}
