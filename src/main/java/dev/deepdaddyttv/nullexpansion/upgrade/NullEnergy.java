package dev.deepdaddyttv.nullexpansion.upgrade;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlockEntities;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfHandler;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

/** Lets cables at a dock and chargers fill a Null's Energy Upgrade. What is inside is for the Null itself, so none comes out. */
public final class NullEnergy extends SnapshotJournal<Integer> implements EnergyHandler {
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

    /** Runs before DeepNull registers its own dock energy, which only looks at DeepNulls. */
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Energy.BLOCK, ModBlockEntities.DEEP_NULL_DOCK.get(), NullEnergy::of);
        event.registerItem(Capabilities.Energy.ITEM, (stack, access) -> of(stack),
                ModItems.ITEMS.getEntries().stream().filter(entry -> entry.get() instanceof UpgradableNull upgradable
                        && upgradable.supports(NullUpgrade.ENERGY)).map(entry -> (ItemLike) entry.get()).toArray(ItemLike[]::new));
    }

    public static @Nullable EnergyHandler of(DeepNullDockBlockEntity dock, @Nullable Direction side) {
        ItemStack docked = dock.getStoredDeepNull();
        if (!(dock.getLevel() instanceof ServerLevel level) || side != null && !dock.getSideMode(side).isOpen()) {
            return null;
        }
        return of(level.getServer(), docked, () -> ShelfHandler.stillDocked(dock, docked, side));
    }

    private static @Nullable EnergyHandler of(ItemStack stack) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null || !server.isSameThread() ? null : of(server, stack, () -> true);
    }

    private static @Nullable EnergyHandler of(MinecraftServer server, ItemStack stack, BooleanSupplier valid) {
        Upgrades upgrades = stack.getItem() instanceof UpgradableNull item ? item.upgrades(server, stack, false) : null;
        return upgrades == null || ((UpgradableNull) stack.getItem()).energyCapacity(upgrades) <= 0 ? null
                : new NullEnergy((UpgradableNull) stack.getItem(), upgrades, valid, () -> ((UpgradableNull) stack.getItem()).upgradesChanged(server, stack));
    }

    @Override
    public long getAmountAsLong() {
        return Math.min(upgrades.energy(), getCapacityAsLong());
    }

    @Override
    public long getCapacityAsLong() {
        return valid.getAsBoolean() ? item.energyCapacity(upgrades) : 0;
    }

    @Override
    public int insert(int amount, TransactionContext transaction) {
        int stored = (int) Math.min(Math.min(amount, item.energyTransfer(upgrades)), Math.max(0, getCapacityAsLong() - upgrades.energy()));
        if (stored <= 0) {
            return 0;
        }
        updateSnapshots(transaction);
        upgrades.setEnergy(upgrades.energy() + stored);
        return stored;
    }

    @Override
    public int extract(int amount, TransactionContext transaction) {
        return 0;
    }

    @Override
    protected Integer createSnapshot() {
        return upgrades.energy();
    }

    @Override
    protected void revertToSnapshot(Integer before) {
        upgrades.setEnergy(before);
    }

    @Override
    protected void onRootCommit(Integer before) {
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
        var holder = new ItemStacksResourceHandler(NonNullList.of(ItemStack.EMPTY, stack.copy()));
        EnergyHandler battery = ItemAccess.forHandlerIndexStrict(holder, 0).getCapability(Capabilities.Energy.ITEM);
        if (battery == null || battery.getAmountAsLong() >= battery.getCapacityAsLong()) {
            return stack;
        }
        int charged = 0;
        try (Transaction transaction = Transaction.openRoot()) {
            // One call is one tick's worth to the item.
            for (int tick = 0; tick < ticks && charged < offered; tick++) {
                int taken = battery.insert(Math.min(offered - charged, item.energyTransfer(upgrades)), transaction);
                if (taken <= 0) {
                    break;
                }
                charged += taken;
            }
            transaction.commit();
        }
        if (charged <= 0) {
            return stack;
        }
        upgrades.setEnergy(upgrades.energy() - charged);
        return holder.getResource(0).toStack(holder.getAmountAsInt(0));
    }
}
