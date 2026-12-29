package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Liquid XP from other mods. */
public final class LiquidXp {
    private LiquidXp() {
    }

    /** What a dock with a DrainNull takes from pipes. */
    public static @Nullable SlottedStorage<FluidVariant> tank(DeepNullDockBlockEntity dock, @Nullable Direction side) {
        return DrainTank.of(dock, side);
    }

    static boolean is(FluidVariant resource) {
        if (resource.isBlank()) {
            return false;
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

    /** The dock's Pull sides, which DeepNull only runs for its own Nulls. */
    static void runDockSides(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock) {
        if (!dock.isAutoExportEnabled()) {
            return;
        }
        for (Direction side : Direction.values()) {
            if (dock.getSideMode(side).pulls()) {
                Storage<FluidVariant> neighbour = FluidStorage.SIDED.find(level, pos.relative(side), side.getOpposite());
                DrainTank tank = neighbour == null ? null : DrainTank.of(dock, null);
                if (tank != null) {
                    StorageUtil.move(neighbour, tank, LiquidXp::is, DeepNullDockBlockEntity.FLUID_PER_SIDE * (FluidConstants.BUCKET / 1000), null);
                }
            }
        }
    }
}
