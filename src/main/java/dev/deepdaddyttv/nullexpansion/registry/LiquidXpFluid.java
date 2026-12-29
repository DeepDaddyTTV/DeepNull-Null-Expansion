package dev.deepdaddyttv.nullexpansion.registry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** Liquid XP in the world. Two sources never make a third one: that would be free XP. */
public abstract class LiquidXpFluid extends FlowingFluid {
    @Override
    public Fluid getFlowing() {
        return ModFluids.FLOWING_LIQUID_XP.get();
    }

    @Override
    public Fluid getSource() {
        return ModFluids.LIQUID_XP.get();
    }

    @Override
    public Item getBucket() {
        return ModFluids.LIQUID_XP_BUCKET.get();
    }

    @Override
    protected boolean canConvertToSource(ServerLevel level) {
        return false;
    }

    @Override
    protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        Block.dropResources(state, level, pos, state.hasBlockEntity() ? level.getBlockEntity(pos) : null);
    }

    /** Vanilla only swims in what counts as water, which this must not, so it slows down and carries by itself. */
    @Override
    protected void entityInside(Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects) {
        FluidState state = level.getFluidState(pos);
        if (!entity.blockPosition().equals(pos) || !isSame(state.getType()) || entity.getY() > pos.getY() + state.getHeight(level, pos)
                || entity instanceof Player player && player.getAbilities().flying) {
            return;
        }
        entity.resetFallDistance();
        Vec3 flow = state.getFlow(level, pos).scale(0.014);
        Vec3 motion = entity.getDeltaMovement();
        if (entity instanceof LivingEntity living) {
            // What is left of a step through the air, turned into one through water.
            double sinking = (motion.y / 0.98 + entity.getGravity()) * 0.8 - entity.getGravity() / 16;
            entity.setDeltaMovement(motion.x * 0.88 + flow.x, sinking + (living.isJumping() ? 0.04 : 0) + flow.y, motion.z * 0.88 + flow.z);
        } else if (entity instanceof ItemEntity) {
            // Items fall before they move, so the next fall is made up for here.
            double rising = Math.min(motion.y * 0.9 + 0.01, 0.06);
            entity.setDeltaMovement(motion.x * 0.95 + flow.x, (rising + entity.getGravity()) / 0.98 + flow.y, motion.z * 0.95 + flow.z);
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
    public boolean isSame(Fluid other) {
        return other == getSource() || other == getFlowing();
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
    protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, Fluid other, Direction direction) {
        return direction == Direction.DOWN && !isSame(other);
    }

    @Override
    protected float getExplosionResistance() {
        return 100.0F;
    }

    @Override
    public Optional<SoundEvent> getPickupSound() {
        return Optional.of(SoundEvents.BUCKET_FILL);
    }

    static final class Flowing extends LiquidXpFluid {
        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override
        public int getAmount(FluidState state) {
            return state.getValue(LEVEL);
        }

        @Override
        public boolean isSource(FluidState state) {
            return false;
        }
    }

    static final class Source extends LiquidXpFluid {
        @Override
        public int getAmount(FluidState state) {
            return 8;
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }
    }
}
