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

/** Takes liquid XP of any mod into a DrainNull, and gives it out as the one in the config. */
final class DrainTank extends SlotStorage<FluidVariant, Drain> {
    /** Fabric counts fluids in droplets. */
    private static final long DROPLETS = FluidConstants.BUCKET / 1000;

    private final ItemStack stack;
    private final BooleanSupplier valid;
    private final Runnable onChange;
    /** The liquid XP it gives out. */
    private final FluidVariant given;

    DrainTank(ItemStack stack, BooleanSupplier valid, Runnable onChange) {
        this(stack, valid, onChange, LiquidXp.given());
    }

    private DrainTank(ItemStack stack, BooleanSupplier valid, Runnable onChange, FluidVariant given) {
        this.given = given;
        this.stack = stack;
        this.valid = valid;
        this.onChange = onChange;
    }

    static @Nullable DrainTank of(DeepNullDockBlockEntity dock, @Nullable Direction side) {
        return of(dock, side, LiquidXp.given());
    }

    static @Nullable DrainTank of(DeepNullDockBlockEntity dock, @Nullable Direction side, FluidVariant given) {
        ItemStack docked = dock.getStoredDeepNull();
        return dock.getLevel() instanceof ServerLevel && docked.getItem() instanceof DrainNullItem && ShelfHandler.stillDocked(dock, docked, side)
                ? new DrainTank(docked, () -> ShelfHandler.stillDocked(dock, docked, side), dock::markStoredDeepNullChanged, given) : null;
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
        return amount(index) > 0 ? given : FluidVariant.blank();
    }

    @Override
    protected long amount(int index) {
        return LiquidXpRate.of(given.getFluid()).toFluid(stored()) * DROPLETS;
    }

    @Override
    protected long capacity(int index) {
        return LiquidXpRate.of(given.getFluid()).toFluid(stored() + room()) * DROPLETS;
    }

    boolean isEmpty() {
        return stored() == 0;
    }

    private boolean isValid(int index, FluidVariant resource) {
        return valid.getAsBoolean() && LiquidXp.is(resource);
    }

    @Override
    protected long insert(int index, FluidVariant resource, long amount, TransactionContext transaction) {
        LiquidXpRate rate = LiquidXpRate.of(resource.getFluid());
        long taken = isValid(index, resource) ? Math.min(rate.toStored(amount / DROPLETS), room() / rate.stored() * rate.stored()) : 0;
        if (taken > 0) {
            updateSnapshots(transaction);
            Drain drain = Drain.of(stack);
            drain.withMillibuckets(drain.millibuckets() + taken).set(stack);
        }
        return rate.toFluid(taken) * DROPLETS;
    }

    @Override
    protected long extract(int index, FluidVariant resource, long amount, TransactionContext transaction) {
        LiquidXpRate rate = LiquidXpRate.of(resource.getFluid());
        long taken = resource.equals(given) ? Math.min(rate.toStored(amount / DROPLETS), stored() / rate.stored() * rate.stored()) : 0;
        if (taken > 0) {
            updateSnapshots(transaction);
            Drain drain = Drain.of(stack);
            drain.withMillibuckets(drain.millibuckets() - taken).set(stack);
        }
        return rate.toFluid(taken) * DROPLETS;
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
