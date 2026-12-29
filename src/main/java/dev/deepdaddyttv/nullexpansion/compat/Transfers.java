package dev.deepdaddyttv.nullexpansion.compat;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.function.Predicate;

/** Moves items and fluids between inventories. Whatever the target won't take stays where it was. */
public final class Transfers {
    private Transfers() {
    }

    public static int move(IItemHandler from, IItemHandler to, int limit) {
        int moved = 0;
        for (int slot = 0; slot < from.getSlots() && moved < limit; slot++) {
            while (moved < limit) {
                ItemStack offered = from.extractItem(slot, limit - moved, true);
                int fits = offered.isEmpty() ? 0 : offered.getCount() - ItemHandlerHelper.insertItem(to, offered, true).getCount();
                ItemStack taken = fits <= 0 ? ItemStack.EMPTY : from.extractItem(slot, fits, false);
                if (taken.isEmpty()) {
                    break;
                }
                ItemStack left = ItemHandlerHelper.insertItem(to, taken, false);
                moved += taken.getCount() - left.getCount();
                if (!left.isEmpty()) {
                    // The target took less than it promised.
                    from.insertItem(slot, left, false);
                    break;
                }
            }
        }
        return moved;
    }

    public static int move(IFluidHandler from, IFluidHandler to, Predicate<FluidStack> wanted, int limit) {
        int moved = 0;
        for (int tank = 0; tank < from.getTanks() && moved < limit; tank++) {
            FluidStack held = from.getFluidInTank(tank);
            if (held.isEmpty() || !wanted.test(held)) {
                continue;
            }
            FluidStack offered = from.drain(held.copyWithAmount(Math.min(held.getAmount(), limit - moved)), IFluidHandler.FluidAction.SIMULATE);
            int fits = offered.isEmpty() ? 0 : to.fill(offered, IFluidHandler.FluidAction.SIMULATE);
            // A bucket only gives all it holds or nothing.
            if (fits > 0 && from.drain(offered.copyWithAmount(fits), IFluidHandler.FluidAction.SIMULATE).getAmount() == fits) {
                moved += to.fill(from.drain(offered.copyWithAmount(fits), IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
            }
        }
        return moved;
    }
}
