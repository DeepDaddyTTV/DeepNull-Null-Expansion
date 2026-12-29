package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfHandler;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import dev.deepdaddyttv.nullexpansion.shelf.SlotStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

/** Takes liquid XP of any mod into a DrainNull, and gives it out as this mod's own. */
final class DrainTank extends SlotStorage<FluidVariant, Drain> {
    /** Fabric counts fluids in droplets. */
    private static final long DROPLETS = FluidConstants.BUCKET / 1000;

    private final ItemStack stack;
    private final BooleanSupplier valid;
    private final Runnable onChange;

    DrainTank(ItemStack stack, BooleanSupplier valid, Runnable onChange) {
        this.stack = stack;
        this.valid = valid;
        this.onChange = onChange;
    }

    static @Nullable DrainTank of(DeepNullDockBlockEntity dock, @Nullable Direction side) {
        ItemStack docked = dock.getStoredDeepNull();
        return dock.getLevel() instanceof ServerLevel && docked.getItem() instanceof DrainNullItem && ShelfHandler.stillDocked(dock, docked, side)
                ? new DrainTank(docked, () -> ShelfHandler.stillDocked(dock, docked, side), dock::markStoredDeepNullChanged) : null;
    }

    private long room() {
        return valid.getAsBoolean() && stack.getItem() instanceof DrainNullItem item
                ? Math.max(0, item.capacity() * Drain.MILLIBUCKETS_PER_POINT - Drain.of(stack).millibuckets()) : 0;
    }

    @Override
    public int getSlotCount() {
        return valid.getAsBoolean() ? 1 : 0;
    }

    private long stored() {
        return valid.getAsBoolean() ? Drain.of(stack).millibuckets() : 0;
    }

    @Override
    protected FluidVariant resource(int index) {
        return stored() > 0 ? LiquidXp.own() : FluidVariant.blank();
    }

    @Override
    protected long amount(int index) {
        return stored() * DROPLETS;
    }

    @Override
    protected long capacity(int index) {
        return (stored() + room()) * DROPLETS;
    }

    private boolean isValid(int index, FluidVariant resource) {
        return valid.getAsBoolean() && LiquidXp.is(resource);
    }

    @Override
    protected long insert(int index, FluidVariant resource, long amount, TransactionContext transaction) {
        long stored = isValid(index, resource) ? Math.min(amount / DROPLETS, room()) : 0;
        if (stored > 0) {
            updateSnapshots(transaction);
            Drain drain = Drain.of(stack);
            drain.withMillibuckets(drain.millibuckets() + stored).set(stack);
        }
        return stored * DROPLETS;
    }

    @Override
    protected long extract(int index, FluidVariant resource, long amount, TransactionContext transaction) {
        long taken = resource.equals(LiquidXp.own()) ? Math.min(amount / DROPLETS, stored()) : 0;
        if (taken > 0) {
            updateSnapshots(transaction);
            Drain drain = Drain.of(stack);
            drain.withMillibuckets(drain.millibuckets() - taken).set(stack);
        }
        return taken * DROPLETS;
    }

    @Override
    protected Drain createSnapshot() {
        return Drain.of(stack);
    }

    @Override
    protected void readSnapshot(Drain before) {
        before.set(stack);
    }

    @Override
    protected void onFinalCommit() {
        onChange.run();
    }
}
