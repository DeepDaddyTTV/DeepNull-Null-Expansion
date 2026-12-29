package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlockEntities;
import dev.deepdaddyttv.nullexpansion.compat.Transfers;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/** Liquid XP from other mods. */
public final class LiquidXp {
    private LiquidXp() {
    }

    /** Runs before DeepNull registers its own dock tank, which is empty for the Nulls of other mods. */
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.DEEP_NULL_DOCK.get(), DrainTank::of);
    }

    static boolean is(FluidStack fluidStack) {
        if (fluidStack.isEmpty()) {
            return false;
        }
        var fluid = BuiltInRegistries.FLUID.wrapAsHolder(fluidStack.getFluid());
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
        IFluidHandlerItem fluids = container.isEmpty() ? null : container.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        for (int i = 0; fluids != null && i < fluids.getTanks(); i++) {
            if (is(fluids.getFluidInTank(i))) {
                return true;
            }
        }
        return false;
    }

    /** Empties one container into a DrainNull, as far as it fits. Returns what is left of the container, or null when nothing moved. */
    static @Nullable ItemStack empty(ItemStack container, @Nullable DrainTank tank) {
        IFluidHandlerItem fluids = container.isEmpty() ? null : container.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        return fluids == null || tank == null || Transfers.move(fluids, tank, LiquidXp::is, Integer.MAX_VALUE) <= 0 ? null : fluids.getContainer();
    }

    /** The dock's Pull sides, which DeepNull only runs for its own Nulls. */
    static void runDockSides(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock) {
        if (!dock.isAutoExportEnabled()) {
            return;
        }
        for (Direction side : Direction.values()) {
            if (dock.getSideMode(side).pulls()) {
                IFluidHandler neighbour = level.getCapability(Capabilities.FluidHandler.BLOCK, pos.relative(side), side.getOpposite());
                DrainTank tank = neighbour == null ? null : DrainTank.of(dock, null);
                if (tank != null) {
                    Transfers.move(neighbour, tank, LiquidXp::is, DeepNullDockBlockEntity.MAX_FLUID_TRANSFER_LIMIT);
                }
            }
        }
    }
}
