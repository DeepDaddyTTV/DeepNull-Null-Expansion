package dev.deepdaddyttv.nullexpansion.registry;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;

/** Moves those in Liquid XP as water does. Without this NeoForge doesn't move them at all, and they are stuck. */
final class LiquidXpType extends FluidType {
    private static final double DRAG = 0.8;

    LiquidXpType(Properties properties) {
        super(properties);
    }

    /** No {@code @Override}: the first betas of NeoForge 26.1 don't have this yet. */
    public boolean move(LivingEntity entity, Vec3 input, double gravity) {
        boolean falling = entity.getDeltaMovement().y <= 0;
        double before = entity.getY();
        entity.moveRelative(0.02F * (float) entity.getAttributeValue(NeoForgeMod.SWIM_SPEED), input);
        entity.move(MoverType.SELF, entity.getDeltaMovement());
        Vec3 motion = entity.getFluidFallingAdjustedMovement(gravity, falling, entity.getDeltaMovement().scale(DRAG));
        // Climbs out at the edge.
        boolean climbs = entity.horizontalCollision && entity.isFree(motion.x, motion.y + 0.6 - entity.getY() + before, motion.z);
        entity.setDeltaMovement(climbs ? motion.with(Direction.Axis.Y, 0.3) : motion);
        return true;
    }
}
