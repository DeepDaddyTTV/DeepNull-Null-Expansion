package dev.deepdaddyttv.nullexpansion.dex;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullInventory;
import dev.deepdaddyttv.deepnullreforged.item.DeepNullItem;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The DeepNulls and DampNulls another Null works with: the ones its player carries, or for a docked Null the ones in
 * docks touching it or on the same Null Controller.
 */
public final class NearbyNulls {
    private final @Nullable Player player;
    private final List<DeepNullInventory> itemNulls = new ArrayList<>();
    private final List<DeepNullInventory> fluidNulls = new ArrayList<>();

    private NearbyNulls(@Nullable Player player) {
        this.player = player;
    }

    public static NearbyNulls carriedBy(Player player) {
        NearbyNulls nearby = new NearbyNulls(player);
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() instanceof DeepNullItem item) {
                nearby.add(new DeepNullInventory(item.tier(), stack, player.level().registryAccess(), null));
            }
        }
        return nearby;
    }

    static NearbyNulls around(DeepNullDockBlockEntity dock) {
        NearbyNulls nearby = new NearbyNulls(null);
        for (DeepNullDockBlockEntity other : dock.connectedDocks()) {
            DeepNullInventory inventory = other.createInventory();
            if (inventory != null) {
                nearby.add(inventory);
            }
        }
        return nearby;
    }

    private void add(DeepNullInventory inventory) {
        (inventory.isFluidOnly() ? fluidNulls : itemNulls).add(inventory);
    }

    /** Takes items out of DeepNulls, leaving what each slot keeps. Takes nothing when there aren't enough. */
    boolean take(Predicate<ItemStack> wanted, int count) {
        return count(wanted, count) >= count && remove(wanted, count);
    }

    private int count(Predicate<ItemStack> wanted, int enough) {
        int found = 0;
        for (DeepNullInventory inventory : itemNulls) {
            for (int slot = 0; slot < inventory.getSlots() && found < enough; slot++) {
                ItemStack stack = inventory.getExtractableStackInSlot(slot);
                if (!stack.isEmpty() && wanted.test(stack)) {
                    found += inventory.extractItem(slot, enough - found, true).getCount();
                }
            }
        }
        return found;
    }

    private boolean remove(Predicate<ItemStack> wanted, int count) {
        int left = count;
        for (DeepNullInventory inventory : itemNulls) {
            for (int slot = 0; slot < inventory.getSlots() && left > 0; slot++) {
                ItemStack stack = inventory.getExtractableStackInSlot(slot);
                if (!stack.isEmpty() && wanted.test(stack)) {
                    left -= inventory.extractItem(slot, left, false).getCount();
                }
            }
        }
        return left <= 0;
    }

    /** How many of an item the player has in the inventory and in DeepNulls, counted up to enough. */
    public int available(Predicate<ItemStack> wanted, int enough) {
        int found = 0;
        if (player != null) {
            Inventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize() && found < enough; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.isEmpty() && wanted.test(stack)) {
                    found += stack.getCount();
                }
            }
        }
        return found >= enough ? enough : found + count(wanted, enough - found);
    }

    /** One item from the player's own inventory if they have it, otherwise from a DeepNull. */
    public boolean takeOne(Predicate<ItemStack> wanted) {
        if (player != null) {
            Inventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.isEmpty() && wanted.test(stack)) {
                    stack.shrink(1);
                    inventory.setChanged();
                    return true;
                }
            }
        }
        return take(wanted, 1);
    }

    /** Puts a stack in DeepNulls, first the ones that hold the item or filter for it. False, storing nothing, when it doesn't all fit. */
    boolean store(ItemStack stack) {
        if (!insert(stack, true).isEmpty()) {
            return false;
        }
        insert(stack, false);
        return true;
    }

    private ItemStack insert(ItemStack stack, boolean simulate) {
        ItemStack left = stack.copy();
        for (DeepNullInventory inventory : itemNulls) {
            if (left.isEmpty()) {
                return left;
            }
            if (inventory.allowsAutomationOutput(left)) {
                left = inventory.insertAutomationOutput(left, simulate).copy();
            }
        }
        for (DeepNullInventory inventory : itemNulls) {
            if (left.isEmpty()) {
                return left;
            }
            if (!inventory.isLocked() && !inventory.allowsAutomationOutput(left)) {
                left = inventory.insertForAutomation(left, simulate).copy();
            }
        }
        return left;
    }

    boolean hasDeepNull() {
        return !itemNulls.isEmpty();
    }

    boolean hasDampNull() {
        return !fluidNulls.isEmpty();
    }

    /** Pours a fluid into one DampNull, first one that holds it. False, pouring nothing, when it doesn't all fit. */
    boolean pour(FluidStack fluid) {
        for (boolean matching : new boolean[]{true, false}) {
            for (DeepNullInventory inventory : fluidNulls) {
                if (inventory.hasMatchingFluidSlotWithRoom(fluid) == matching && inventory.fillFluid(fluid, true) == fluid.getAmount()) {
                    inventory.fillFluid(fluid, false);
                    return true;
                }
            }
        }
        return false;
    }
}
