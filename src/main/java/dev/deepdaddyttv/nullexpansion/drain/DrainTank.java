package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfHandler;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

/** Takes liquid XP of any mod into a DrainNull, and gives it out as the one in the config. */
final class DrainTank implements IFluidHandler {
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
    public int getTanks() {
        return valid.getAsBoolean() ? 1 : 0;
    }

    /** The rate of what comes out. */
    private static LiquidXpRate given() {
        return LiquidXpRate.of(LiquidXp.output());
    }

    private long stored() {
        return valid.getAsBoolean() ? Drain.of(stack).millibuckets() : 0;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return LiquidXp.given((int) Math.min(Integer.MAX_VALUE, given().toFluid(stored())));
    }

    @Override
    public int getTankCapacity(int tank) {
        return (int) Math.min(Integer.MAX_VALUE, given().toFluid(stored() + room()));
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack fluid) {
        return valid.getAsBoolean() && LiquidXp.is(fluid);
    }

    @Override
    public int fill(FluidStack fluid, FluidAction action) {
        LiquidXpRate rate = LiquidXpRate.of(fluid.getFluid());
        int taken = isFluidValid(0, fluid) ? (int) Math.min(rate.toFluid(rate.toStored(fluid.getAmount())), rate.toFluid(room())) : 0;
        if (taken > 0 && action.execute()) {
            Drain drain = Drain.of(stack);
            drain.withMillibuckets(drain.millibuckets() + rate.toStored(taken)).set(stack);
            onChange.run();
        }
        return taken;
    }

    @Override
    public FluidStack drain(FluidStack fluid, FluidAction action) {
        return FluidStack.isSameFluidSameComponents(fluid, LiquidXp.given(1)) ? drain(fluid.getAmount(), action) : FluidStack.EMPTY;
    }

    @Override
    public FluidStack drain(int amount, FluidAction action) {
        int taken = (int) Math.min(given().toFluid(given().toStored(amount)), given().toFluid(stored()));
        if (taken > 0 && action.execute()) {
            Drain drain = Drain.of(stack);
            drain.withMillibuckets(drain.millibuckets() - given().toStored(taken)).set(stack);
            onChange.run();
        }
        return LiquidXp.given(taken);
    }
}
