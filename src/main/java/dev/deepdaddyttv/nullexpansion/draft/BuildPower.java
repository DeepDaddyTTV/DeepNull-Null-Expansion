package dev.deepdaddyttv.nullexpansion.draft;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.SignalGetter;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The redstone in a build as it was copied. A door that stood open because of power from outside the build closes when it
 * is placed; one that has its lever in the build stays open, also when wires, repeaters or a block lie in between.
 */
public final class BuildPower implements SignalGetter {
    private final Build build;
    private final Map<BlockPos, Boolean> known = new HashMap<>();

    public BuildPower(Build build) {
        this.build = build;
    }

    /** The block as it is once the whole build stands. */
    public BlockState settled(BlockPos pos, BlockState state) {
        BlockState placed = BuildRules.placed(state);
        if (!BuildRules.value(placed, BlockStateProperties.OPEN, false) || !BuildRules.value(placed, BlockStateProperties.POWERED, false)
                || known.computeIfAbsent(pos.immutable(), at -> staysPowered(at, state))) {
            return placed;
        }
        return placed.setValue(BlockStateProperties.OPEN, false).setValue(BlockStateProperties.POWERED, false);
    }

    private boolean staysPowered(BlockPos pos, BlockState state) {
        Set<BlockPos> seen = new HashSet<>();
        if (isFed(pos, seen)) {
            return true;
        }
        // Either half of a door opens both.
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && isFed(BuildRules.isSecondHalf(state) ? pos.below() : pos.above(), seen);
    }

    /** Whether a block around this one powers it from inside the build. Long wires are followed without recursion. */
    private boolean isFed(BlockPos start, Set<BlockPos> seen) {
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        addFeeding(start, open, seen);
        while (!open.isEmpty()) {
            BlockPos pos = open.poll();
            BlockState state = getBlockState(pos);
            if (state.is(Blocks.REDSTONE_WIRE)) {
                addFeeding(pos, open, seen);
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    addWire(pos.relative(side), open, seen);
                    addWire(pos.relative(side).above(), open, seen);
                    addWire(pos.relative(side).below(), open, seen);
                }
            } else if (state.getBlock() instanceof DiodeBlock) {
                add(pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING)), state.getValue(BlockStateProperties.HORIZONTAL_FACING), open, seen);
            } else if (state.isSignalSource()) {
                // A button that was pressed is not pressed any more; a lever keeps its position.
                BlockState placed = BuildRules.placed(state);
                for (Direction side : Direction.values()) {
                    if (placed.getSignal(this, pos, side) > 0) {
                        return true;
                    }
                }
            } else {
                // An ordinary block passes on what strongly powers it.
                for (Direction side : Direction.values()) {
                    if (getDirectSignal(pos.relative(side), side) > 0 && seen.add(pos.relative(side))) {
                        open.add(pos.relative(side));
                    }
                }
            }
        }
        return false;
    }

    private void addFeeding(BlockPos pos, ArrayDeque<BlockPos> open, Set<BlockPos> seen) {
        for (Direction side : Direction.values()) {
            add(pos.relative(side), side, open, seen);
        }
    }

    private void add(BlockPos pos, Direction side, ArrayDeque<BlockPos> open, Set<BlockPos> seen) {
        if (hasSignal(pos, side) && seen.add(pos)) {
            open.add(pos);
        }
    }

    private void addWire(BlockPos pos, ArrayDeque<BlockPos> open, Set<BlockPos> seen) {
        BlockState state = getBlockState(pos);
        if (state.is(Blocks.REDSTONE_WIRE) && state.getValue(BlockStateProperties.POWER) > 0 && seen.add(pos)) {
            open.add(pos);
        }
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        BuildBlock block = build.palette().get(build.cell(pos.getX(), pos.getY(), pos.getZ()));
        return block == null || block.state() == null ? Blocks.AIR.defaultBlockState() : block.state();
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
    public int getHeight() {
        return build.size().getY();
    }

    @Override
    public int getMinBuildHeight() {
        return 0;
    }
}
