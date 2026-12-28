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

/** Takes liquid XP of any mod into a DrainNull. None comes out, because it no longer has a fluid of its own. */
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

    @Override
    public FluidResource getResource(int index) {
        return FluidResource.EMPTY;
    }

    @Override
    public long getAmountAsLong(int index) {
        return 0;
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        return resource.isEmpty() || LiquidXp.is(resource) ? room() : 0;
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        return valid.getAsBoolean() && LiquidXp.is(resource);
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        int stored = isValid(index, resource) ? (int) Math.min(amount, room()) : 0;
        if (stored > 0) {
            updateSnapshots(transaction);
            Drain drain = Drain.of(stack);
            drain.withMillibuckets(drain.millibuckets() + stored).set(stack);
        }
        return stored;
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        return 0;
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
