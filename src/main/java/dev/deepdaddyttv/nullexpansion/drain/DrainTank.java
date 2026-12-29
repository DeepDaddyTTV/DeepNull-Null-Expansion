package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfHandler;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

/** Takes liquid XP of any mod into a DrainNull, and gives it out as the one in the config. */
final class DrainTank extends SnapshotJournal<Drain> implements ResourceHandler<FluidResource> {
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
    public int size() {
        return valid.getAsBoolean() ? 1 : 0;
    }

    private long stored() {
        return valid.getAsBoolean() ? Drain.of(stack).millibuckets() : 0;
    }

    @Override
    public FluidResource getResource(int index) {
        return getAmountAsLong(index) > 0 ? LiquidXp.given() : FluidResource.EMPTY;
    }

    @Override
    public long getAmountAsLong(int index) {
        return LiquidXpRate.of(LiquidXp.output()).toFluid(stored());
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        return resource.isEmpty() || LiquidXp.is(resource)
                ? LiquidXpRate.of(resource.isEmpty() ? LiquidXp.output() : resource.getFluid()).toFluid(stored() + room()) : 0;
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        return valid.getAsBoolean() && LiquidXp.is(resource);
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        LiquidXpRate rate = LiquidXpRate.of(resource.getFluid());
        int taken = isValid(index, resource) ? (int) Math.min(rate.toFluid(rate.toStored(amount)), rate.toFluid(room())) : 0;
        if (taken > 0) {
            updateSnapshots(transaction);
            Drain drain = Drain.of(stack);
            drain.withMillibuckets(drain.millibuckets() + rate.toStored(taken)).set(stack);
        }
        return taken;
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        LiquidXpRate rate = LiquidXpRate.of(resource.getFluid());
        int taken = resource.equals(LiquidXp.given()) ? (int) Math.min(rate.toFluid(rate.toStored(amount)), rate.toFluid(stored())) : 0;
        if (taken > 0) {
            updateSnapshots(transaction);
            Drain drain = Drain.of(stack);
            drain.withMillibuckets(drain.millibuckets() - rate.toStored(taken)).set(stack);
        }
        return taken;
    }

    @Override
    protected Drain createSnapshot() {
        return Drain.of(stack);
    }

    @Override
    protected void revertToSnapshot(Drain before) {
        before.set(stack);
    }

    @Override
    protected void onRootCommit(Drain before) {
        onChange.run();
    }
}
