package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.block.DockSideMode;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.world.SimpleContainer;
import org.jetbrains.annotations.Nullable;

/** Moves liquid XP, this mod's own and that of others, between DrainNulls, containers and pipes. */
public final class LiquidXp {
    private static final long PER_SIDE = DeepNullDockBlockEntity.FLUID_PER_SIDE * (FluidConstants.BUCKET / 1000);

    private LiquidXp() {
    }

    /** What a dock with a DrainNull takes from pipes. */
    public static @Nullable SlottedStorage<FluidVariant> tank(DeepNullDockBlockEntity dock, @Nullable Direction side) {
        return DrainTank.of(dock, side);
    }

    /** What comes out of a DrainNull. */
    static FluidVariant own() {
        return FluidVariant.of(ModFluids.LIQUID_XP.get());
    }

    static boolean is(FluidVariant resource) {
        if (resource.isBlank()) {
            return false;
        } else if (resource.equals(own())) {
            return true;
        }
        var fluid = BuiltInRegistries.FLUID.wrapAsHolder(resource.getFluid());
        for (String entry : NullExpansionConfig.LIQUID_XP.get()) {
            boolean tag = entry.startsWith("#");
            ResourceLocation id = ResourceLocation.tryParse(tag ? entry.substring(1) : entry);
            if (id != null && (tag ? fluid.is(TagKey.create(Registries.FLUID, id)) : fluid.is(id))) {
                return true;
            }
        }
        return false;
    }

    /** Whether a bucket or another container holds some. */
    static boolean isIn(ItemStack container) {
        Storage<FluidVariant> fluids = container.isEmpty() ? null : ContainerItemContext.withConstant(container.copyWithCount(1)).find(FluidStorage.ITEM);
        if (fluids != null) {
            for (StorageView<FluidVariant> tank : fluids) {
                if (is(tank.getResource())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Empties a container into a DrainNull, as far as it fits. */
    static long empty(ContainerItemContext container, @Nullable DrainTank tank) {
        Storage<FluidVariant> fluids = container.find(FluidStorage.ITEM);
        return fluids == null || tank == null ? 0 : StorageUtil.move(fluids, tank, LiquidXp::is, Long.MAX_VALUE, null);
    }

    /** Fills one container from a DrainNull. An empty bucket needs a whole bucket of liquid XP. */
    static long fill(ContainerItemContext container, @Nullable DrainTank tank) {
        Storage<FluidVariant> fluids = container.find(FluidStorage.ITEM);
        return fluids == null || tank == null ? 0 : StorageUtil.move(tank, fluids, LiquidXp::is, Long.MAX_VALUE, null);
    }

    /** Whether a container has room for liquid XP. */
    static boolean fitsIn(ItemStack container) {
        // A filled bucket is another item than an empty one, so this needs a slot and not just a stack.
        Storage<FluidVariant> fluids = container.isEmpty() ? null : ContainerItemContext.ofSingleSlot(
                InventoryStorage.of(new SimpleContainer(container.copyWithCount(1)), null).getSlot(0)).find(FluidStorage.ITEM);
        if (fluids == null) {
            return false;
        }
        try (Transaction transaction = Transaction.openOuter()) {
            return fluids.insert(own(), FluidConstants.BUCKET, transaction) > 0;
        }
    }

    /** The dock's Push and Pull sides, which DeepNull only runs for its own Nulls. */
    static void runDockSides(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock) {
        if (!dock.isAutoExportEnabled()) {
            return;
        }
        for (Direction side : Direction.values()) {
            DockSideMode mode = dock.getSideMode(side);
            if (mode.pulls() || mode.pushes()) {
                Storage<FluidVariant> neighbour = FluidStorage.SIDED.find(level, pos.relative(side), side.getOpposite());
                DrainTank tank = neighbour == null ? null : DrainTank.of(dock, null);
                if (tank != null && mode.pulls()) {
                    StorageUtil.move(neighbour, tank, LiquidXp::is, PER_SIDE, null);
                }
                if (tank != null && mode.pushes()) {
                    StorageUtil.move(tank, neighbour, LiquidXp::is, PER_SIDE, null);
                }
            }
        }
    }
}
