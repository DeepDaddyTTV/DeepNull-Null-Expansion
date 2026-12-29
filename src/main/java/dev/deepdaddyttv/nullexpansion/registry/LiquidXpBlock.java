package dev.deepdaddyttv.nullexpansion.registry;

import dev.deepdaddyttv.nullexpansion.mixin.LivingEntityAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/** Vanilla only swims in what counts as water, which Liquid XP must not, so it slows down and carries by itself. */
final class LiquidXpBlock extends LiquidBlock {
    LiquidXpBlock(FlowingFluid fluid, Properties properties) {
        super(fluid, properties);
    }

    @Override
    protected void entityInside(BlockState block, Level level, BlockPos pos, Entity entity) {
        FluidState state = block.getFluidState();
        if (!entity.blockPosition().equals(pos) || entity.getY() > pos.getY() + state.getHeight(level, pos)
                || entity instanceof Player player && player.getAbilities().flying) {
            return;
        }
        entity.resetFallDistance();
        Vec3 flow = state.getFlow(level, pos).scale(0.014);
        Vec3 motion = entity.getDeltaMovement();
        double gravity = entity.getGravity();
        if (entity instanceof LivingEntity living) {
            // Gravity and the drag of air follow after this, so they are made up for here.
            double sinking = motion.y * 0.8 - gravity / 16 + (((LivingEntityAccessor) living).nullexpansion$isJumping() ? 0.04 : 0);
            entity.setDeltaMovement(motion.x * 0.88 + flow.x, sinking / 0.98 + gravity + flow.y, motion.z * 0.88 + flow.z);
        } else if (entity instanceof ItemEntity) {
            double rising = Math.min(motion.y * 0.9 + 0.01, 0.06);
            entity.setDeltaMovement(motion.x * 0.95 + flow.x, (rising + gravity) / 0.98 + flow.y, motion.z * 0.95 + flow.z);
        }
    }
}
