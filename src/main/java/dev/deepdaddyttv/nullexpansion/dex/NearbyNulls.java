package dev.deepdaddyttv.nullexpansion.dex;

import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import com.mojang.authlib.GameProfile;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullInventory;
import dev.deepdaddyttv.deepnullreforged.item.DeepNullItem;
import dev.deepdaddyttv.nullexpansion.depot.DepotNullItem;
import dev.deepdaddyttv.nullexpansion.drain.DrainNullItem;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The DeepNulls and DampNulls another Null works with: the ones its player carries, or for a docked Null the ones in
 * docks touching it or on the same Null Controller.
 */
public final class NearbyNulls {
    private final @Nullable Player player;
    private final List<DeepNullInventory> itemNulls = new ArrayList<>();
    private final List<DeepNullInventory> fluidNulls = new ArrayList<>();
    /** The dock of a docked Null, and the ones it works with. */
    private @Nullable DeepNullDockBlockEntity dock;
    private List<DeepNullDockBlockEntity> docks = List.of();
    private boolean filled;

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

    public static NearbyNulls around(DeepNullDockBlockEntity dock) {
        NearbyNulls nearby = new NearbyNulls(null);
        nearby.dock = dock;
        nearby.docks = dock.connectedDocks();
        for (DeepNullDockBlockEntity other : nearby.docks) {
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
    public boolean take(Predicate<ItemStack> wanted, int count) {
        return count(wanted, count) >= count && remove(wanted, count);
    }

    public int count(Predicate<ItemStack> wanted, int enough) {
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

    /** Who the work is done for: the player, or whoever placed the dock. */
    GameProfile user() {
        return player != null ? player.getGameProfile() : dock == null || dock.getOwner() == null ? MobLoot.FARMER : new GameProfile(dock.getOwner(), MobLoot.FARMER.getName());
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
        filled = true;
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

    /** Whether anything was stored or poured since the last time this was asked. */
    boolean takeFilled() {
        boolean was = filled;
        filled = false;
        return was;
    }

    // ---- in a dock ----

    boolean isDocked() {
        return dock != null;
    }

    /** Puts a stack in the DeepNulls and DepotNulls around the dock, then out of its Push sides. Returns what is left. */
    ItemStack deliver(ItemStack stack) {
        ItemStack left = insert(stack, false);
        for (DeepNullDockBlockEntity other : docks) {
            if (!left.isEmpty() && other.getStoredDeepNull().getItem() instanceof DepotNullItem) {
                left = insertInto(ShelfHandler.of(other, null), left);
            }
        }
        for (Direction side : Direction.values()) {
            if (!left.isEmpty() && dock != null && dock.isAutoExportEnabled() && dock.getSideMode(side).pushes()) {
                left = insertInto(ItemStorage.SIDED.find(dock.getLevel(), dock.getBlockPos().relative(side), side.getOpposite()), left);
            }
        }
        return left;
    }

    private static ItemStack insertInto(@Nullable Storage<ItemVariant> target, ItemStack stack) {
        if (target == null) {
            return stack;
        }
        try (Transaction transaction = Transaction.openOuter()) {
            int stored = (int) target.insert(ItemVariant.of(stack), stack.getCount(), transaction);
            transaction.commit();
            return stack.copyWithCount(stack.getCount() - stored);
        }
    }

    /** The XP in the DrainNulls around the dock. */
    long storedXp() {
        return DrainNullItem.pointsIn(docks);
    }

    void spendXp(int points) {
        DrainNullItem.spendFrom(docks, points);
    }

    boolean hasDeepNull() {
        return !itemNulls.isEmpty();
    }

    boolean hasDampNull() {
        return !fluidNulls.isEmpty();
    }

    /** Takes this much of a fluid out of one DampNull, or nothing. */
    public boolean drain(FluidStack fluid, boolean simulate) {
        for (DeepNullInventory inventory : fluidNulls) {
            if (inventory.drainFluid(fluid, true).getAmount() == fluid.getAmount()) {
                if (!simulate) {
                    inventory.drainFluid(fluid, false);
                }
                return true;
            }
        }
        return false;
    }

    /** Pours a fluid into one DampNull, first one that holds it. False, pouring nothing, when it doesn't all fit. */
    boolean pour(FluidStack fluid) {
        for (boolean matching : new boolean[]{true, false}) {
            for (DeepNullInventory inventory : fluidNulls) {
                if (inventory.fillExistingFluidSlotsOnly(fluid.copyWithAmount(1), true) > 0 == matching && inventory.fillFluid(fluid, true) == fluid.getAmount()) {
                    inventory.fillFluid(fluid, false);
                    filled = true;
                    return true;
                }
            }
        }
        return false;
    }
}
