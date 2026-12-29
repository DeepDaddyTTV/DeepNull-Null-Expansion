package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.block.DockSideMode;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlockEntities;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.SimpleContainer;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.Nullable;

/** Moves liquid XP, this mod's own and that of others, between DrainNulls, containers and pipes. */
public final class LiquidXp {
    private LiquidXp() {
    }

    /** Runs before DeepNull registers its own dock tank, which is empty for the Nulls of other mods. */
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, ModBlockEntities.DEEP_NULL_DOCK.get(), DrainTank::of);
    }

    /** What comes out of a DrainNull. */
    static FluidResource own() {
        return FluidResource.of(ModFluids.LIQUID_XP.get());
    }

    static boolean is(FluidResource resource) {
        if (resource.isEmpty()) {
            return false;
        } else if (resource.equals(own())) {
            return true;
        }
        var fluid = BuiltInRegistries.FLUID.wrapAsHolder(resource.getFluid());
        for (String entry : NullExpansionConfig.LIQUID_XP.get()) {
            boolean tag = entry.startsWith("#");
            Identifier id = Identifier.tryParse(tag ? entry.substring(1) : entry);
            if (id != null && (tag ? fluid.is(TagKey.create(Registries.FLUID, id)) : fluid.is(id))) {
                return true;
            }
        }
        return false;
    }

    /** Whether a bucket or another container holds some. */
    static boolean isIn(ItemStack container) {
        ResourceHandler<FluidResource> fluids = container.isEmpty() ? null : ItemAccess.forStack(container.copyWithCount(1)).getCapability(Capabilities.Fluid.ITEM);
        for (int i = 0; fluids != null && i < fluids.size(); i++) {
            if (is(fluids.getResource(i))) {
                return true;
            }
        }
        return false;
    }

    /** Empties a container into a DrainNull, as far as it fits. */
    static int empty(ItemAccess container, @Nullable DrainTank tank) {
        ResourceHandler<FluidResource> fluids = container.getCapability(Capabilities.Fluid.ITEM);
        return fluids == null || tank == null ? 0 : ResourceHandlerUtil.move(fluids, tank, LiquidXp::is, Integer.MAX_VALUE, null);
    }

    /** Fills one container from a DrainNull. An empty bucket needs a whole bucket of liquid XP. */
    static int fill(ItemAccess container, @Nullable DrainTank tank) {
        ResourceHandler<FluidResource> fluids = container.getCapability(Capabilities.Fluid.ITEM);
        return fluids == null || tank == null ? 0 : ResourceHandlerUtil.move(tank, fluids, LiquidXp::is, Integer.MAX_VALUE, null);
    }

    /** Whether a container has room for liquid XP. */
    static boolean fitsIn(ItemStack container) {
        ResourceHandler<FluidResource> fluids = container.isEmpty() ? null
                // A filled bucket is another item than an empty one, so this needs a slot and not just a stack.
                : ItemAccess.forHandlerIndexStrict(VanillaContainerWrapper.of(new SimpleContainer(container.copyWithCount(1))), 0).getCapability(Capabilities.Fluid.ITEM);
        if (fluids == null) {
            return false;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            return fluids.insert(own(), FluidInstance.BUCKET_VOLUME, transaction) > 0;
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
                ResourceHandler<FluidResource> neighbour = level.getCapability(Capabilities.Fluid.BLOCK, pos.relative(side), side.getOpposite());
                DrainTank tank = neighbour == null ? null : DrainTank.of(dock, null);
                if (tank != null && mode.pulls()) {
                    ResourceHandlerUtil.move(neighbour, tank, LiquidXp::is, DeepNullDockBlockEntity.FLUID_PER_SIDE, null);
                }
                if (tank != null && mode.pushes()) {
                    ResourceHandlerUtil.move(tank, neighbour, LiquidXp::is, DeepNullDockBlockEntity.FLUID_PER_SIDE, null);
                }
            }
        }
    }
}
