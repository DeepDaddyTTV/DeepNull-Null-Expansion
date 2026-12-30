package dev.deepdaddyttv.nullexpansion.registry;

import dev.deepdaddyttv.nullexpansion.compat.DeferredHolder;
import dev.deepdaddyttv.nullexpansion.compat.DeferredItem;
import dev.deepdaddyttv.nullexpansion.compat.DeferredRegister;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.dispenser.DispenseBehaviorIds;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Liquid XP: what a DrainNull gives to pipes and buckets. It isn't in {@code c:experience}: on Fabric
 * a point of those is 10 mB and not 20, so other mods would make two of one. */
public final class ModFluids {
    private static final int LIGHT = 10;

    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, NullExpansion.MODID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, NullExpansion.MODID);

    public static final DeferredHolder<Fluid, LiquidXpFluid> LIQUID_XP = FLUIDS.register("liquid_xp", LiquidXpFluid::new);

    public static final DeferredHolder<Block, LiquidBlock> LIQUID_XP_BLOCK = BLOCKS.register("liquid_xp", () -> new LiquidBlock(LIQUID_XP.get(), BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK, NullExpansion.id("liquid_xp")))
            .mapColor(MapColor.COLOR_LIGHT_GREEN).replaceable().noCollision().strength(100.0F).pushReaction(PushReaction.POPPED).noLootTable().liquid()
            .noSound().lightLevel(state -> LIGHT)));
    public static final DeferredItem<BucketItem> LIQUID_XP_BUCKET = ModItems.ITEMS.registerItem("liquid_xp_bucket",
            properties -> new BucketItem(LIQUID_XP.get(), properties.craftRemainder(Items.BUCKET).stacksTo(1).dispensed(DispenseBehaviorIds.FILLED_BUCKET)));

    private ModFluids() {
    }

    public static void register() {
        FLUIDS.register();
        BLOCKS.register();
    }
}
