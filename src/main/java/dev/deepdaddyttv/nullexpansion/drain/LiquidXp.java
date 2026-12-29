package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.block.DockSideMode;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlockEntities;
import dev.deepdaddyttv.nullexpansion.compat.Transfers;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import org.jetbrains.annotations.Nullable;

/** Moves liquid XP, this mod's own and that of others, between DrainNulls, containers and pipes. */
public final class LiquidXp {
    private LiquidXp() {
    }

    /** Runs before DeepNull registers its own dock tank, which is empty for the Nulls of other mods. */
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.DEEP_NULL_DOCK.get(), DrainTank::of);
    }

    /** The fluid that comes out of a DrainNull: the one in the config, or this mod's own when that one isn't in the game. */
    public static Fluid output() {
        ResourceLocation id = ResourceLocation.tryParse(NullExpansionConfig.LIQUID_XP_OUTPUT.get().trim());
        Fluid fluid = id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.EMPTY);
        return fluid.isSource(fluid.defaultFluidState()) ? fluid : ModFluids.LIQUID_XP.get();
    }

    static FluidStack given(int amount) {
        return amount <= 0 ? FluidStack.EMPTY : new FluidStack(output(), amount);
    }

    static boolean is(FluidStack fluidStack) {
        if (fluidStack.isEmpty()) {
            return false;
        } else if (FluidStack.isSameFluidSameComponents(fluidStack, given(1)) || fluidStack.getFluid() == ModFluids.LIQUID_XP.get()) {
            return true;
        }
        return NullExpansionConfig.LIQUID_XP.get().stream().anyMatch(entry -> LiquidXpRate.matches(fluidStack.getFluid(), entry));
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

    /** Fills one container from a DrainNull. An empty bucket needs a whole bucket of liquid XP. Returns the filled one, or null when nothing moved. */
    static @Nullable ItemStack fill(ItemStack container, @Nullable DrainTank tank) {
        IFluidHandlerItem fluids = container.isEmpty() ? null : container.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        return fluids == null || tank == null || Transfers.move(tank, fluids, LiquidXp::is, Integer.MAX_VALUE) <= 0 ? null : fluids.getContainer();
    }

    /** Whether a container has room for liquid XP. */
    static boolean fitsIn(ItemStack container) {
        IFluidHandlerItem fluids = container.isEmpty() ? null : container.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        return fluids != null && fluids.fill(given(FluidType.BUCKET_VOLUME), IFluidHandler.FluidAction.SIMULATE) > 0;
    }

    /** The dock's Push and Pull sides, which DeepNull only runs for its own Nulls. */
    static void runDockSides(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock) {
        if (!dock.isAutoExportEnabled()) {
            return;
        }
        for (Direction side : Direction.values()) {
            DockSideMode mode = dock.getSideMode(side);
            if (mode.pulls() || mode.pushes()) {
                IFluidHandler neighbour = level.getCapability(Capabilities.FluidHandler.BLOCK, pos.relative(side), side.getOpposite());
                DrainTank tank = neighbour == null ? null : DrainTank.of(dock, null);
                if (tank != null && mode.pulls()) {
                    Transfers.move(neighbour, tank, LiquidXp::is, DeepNullDockBlockEntity.MAX_FLUID_TRANSFER_LIMIT);
                }
                if (tank != null && mode.pushes()) {
                    Transfers.move(tank, neighbour, LiquidXp::is, DeepNullDockBlockEntity.MAX_FLUID_TRANSFER_LIMIT);
                }
            }
        }
    }
}
