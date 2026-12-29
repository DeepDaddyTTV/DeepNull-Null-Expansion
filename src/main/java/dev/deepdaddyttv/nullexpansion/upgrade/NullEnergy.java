package dev.deepdaddyttv.nullexpansion.upgrade;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.compat.server.ServerLifecycleHooks;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfHandler;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.SimpleContainer;
import org.jetbrains.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

import java.util.function.BooleanSupplier;

/** Lets cables at a dock and chargers fill a Null's Energy Upgrade. What is inside is for the Null itself, so none comes out. */
public final class NullEnergy extends SnapshotParticipant<Integer> implements EnergyStorage {
    private final UpgradableNull item;
    private final Upgrades upgrades;
    private final BooleanSupplier valid;
    private final Runnable onChange;

    private NullEnergy(UpgradableNull item, Upgrades upgrades, BooleanSupplier valid, Runnable onChange) {
        this.item = item;
        this.upgrades = upgrades;
        this.valid = valid;
        this.onChange = onChange;
    }

    public static void register() {
        EnergyStorage.ITEM.registerForItems((stack, context) -> of(stack),
                ModItems.ITEMS.getEntries().stream().filter(entry -> entry.get() instanceof UpgradableNull upgradable
                        && upgradable.supports(NullUpgrade.ENERGY)).map(entry -> (ItemLike) entry.get()).toArray(ItemLike[]::new));
    }

    public static @Nullable EnergyStorage of(DeepNullDockBlockEntity dock, @Nullable Direction side) {
        ItemStack docked = dock.getStoredDeepNull();
        if (!(dock.getLevel() instanceof ServerLevel level) || side != null && !dock.getSideMode(side).isOpen()) {
            return null;
        }
        return of(level.getServer(), docked, () -> ShelfHandler.stillDocked(dock, docked, side));
    }

    private static @Nullable EnergyStorage of(ItemStack stack) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null || !server.isSameThread() ? null : of(server, stack, () -> true);
    }

    private static @Nullable EnergyStorage of(MinecraftServer server, ItemStack stack, BooleanSupplier valid) {
        Upgrades upgrades = stack.getItem() instanceof UpgradableNull item ? item.upgrades(server, stack, false) : null;
        return upgrades == null || ((UpgradableNull) stack.getItem()).energyCapacity(upgrades) <= 0 ? null
                : new NullEnergy((UpgradableNull) stack.getItem(), upgrades, valid, () -> ((UpgradableNull) stack.getItem()).upgradesChanged(server, stack));
    }

    @Override
    public long getAmount() {
        return Math.min(upgrades.energy(), getCapacity());
    }

    @Override
    public long getCapacity() {
        return valid.getAsBoolean() ? item.energyCapacity(upgrades) : 0;
    }

    @Override
    public long insert(long amount, TransactionContext transaction) {
        int stored = (int) Math.min(Math.min(amount, item.energyTransfer(upgrades)), Math.max(0, getCapacity() - upgrades.energy()));
        if (stored <= 0) {
            return 0;
        }
        updateSnapshots(transaction);
        upgrades.setEnergy(upgrades.energy() + stored);
        return stored;
    }

    @Override
    public long extract(long amount, TransactionContext transaction) {
        return 0;
    }

    @Override
    public boolean supportsExtraction() {
        return false;
    }

    @Override
    protected Integer createSnapshot() {
        return upgrades.energy();
    }

    @Override
    protected void readSnapshot(Integer before) {
        upgrades.setEnergy(before);
    }

    @Override
    protected void onFinalCommit() {
        onChange.run();
    }

    // ---- charging ----

    /** Charges one stored item with a Null's energy, for this many ticks at once. Returns the item, which is a new stack when it was charged. */
    public static ItemStack charge(UpgradableNull item, Upgrades upgrades, ItemStack stack, int ticks) {
        long available = Math.min(upgrades.energy(), item.energyCapacity(upgrades));
        int offered = (int) Math.min(available, (long) item.energyTransfer(upgrades) * ticks);
        if (offered <= 0 || stack.isEmpty() || stack.getItem() instanceof UpgradableNull) {
            return stack;
        }
        SimpleContainer holder = new SimpleContainer(stack.copy());
        EnergyStorage battery = ContainerItemContext.ofSingleSlot(ContainerStorage.of(holder, null).getSlot(0)).find(EnergyStorage.ITEM);
        if (battery == null || battery.getAmount() >= battery.getCapacity()) {
            return stack;
        }
        int charged = 0;
        try (Transaction transaction = Transaction.openOuter()) {
            // One call is one tick's worth to the item.
            for (int tick = 0; tick < ticks && charged < offered; tick++) {
                long taken = battery.insert(Math.min(offered - charged, item.energyTransfer(upgrades)), transaction);
                if (taken <= 0) {
                    break;
                }
                charged += (int) taken;
            }
            transaction.commit();
        }
        if (charged <= 0) {
            return stack;
        }
        upgrades.setEnergy(upgrades.energy() - charged);
        return holder.getItem(0);
    }
}
