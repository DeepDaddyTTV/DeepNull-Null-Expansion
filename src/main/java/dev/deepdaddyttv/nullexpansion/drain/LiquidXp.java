package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlockEntities;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.jetbrains.annotations.Nullable;

/** Liquid XP from other mods. */
public final class LiquidXp {
    private LiquidXp() {
    }

    /** Runs before DeepNull registers its own dock tank, which is empty for the Nulls of other mods. */
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, ModBlockEntities.DEEP_NULL_DOCK.get(), DrainTank::of);
    }

    static boolean is(FluidResource resource) {
        if (resource.isEmpty()) {
            return false;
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

    /** The dock's Pull sides, which DeepNull only runs for its own Nulls. */
    static void runDockSides(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock) {
        if (!dock.isAutoExportEnabled()) {
            return;
        }
        for (Direction side : Direction.values()) {
            if (dock.getSideMode(side).pulls()) {
                ResourceHandler<FluidResource> neighbour = level.getCapability(Capabilities.Fluid.BLOCK, pos.relative(side), side.getOpposite());
                DrainTank tank = neighbour == null ? null : DrainTank.of(dock, null);
                if (tank != null) {
                    ResourceHandlerUtil.move(neighbour, tank, LiquidXp::is, DeepNullDockBlockEntity.FLUID_PER_SIDE, null);
                }
            }
        }
    }
}
