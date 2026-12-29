package dev.deepdaddyttv.nullexpansion.registry;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.dispenser.DispenseBehaviorIds;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Liquid XP: what a DrainNull gives to pipes and buckets. It is in {@code c:experience}, so other mods take it as theirs. */
public final class ModFluids {
    private static final int LIGHT = 10;

    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, NullExpansion.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NullExpansion.MODID);

    public static final DeferredHolder<Fluid, BaseFlowingFluid> LIQUID_XP = FLUIDS.register("liquid_xp", LiquidXpFluid::new);
    public static final DeferredBlock<LiquidBlock> LIQUID_XP_BLOCK = BLOCKS.registerBlock("liquid_xp", properties -> new LiquidBlock(LIQUID_XP.get(), properties
            .mapColor(MapColor.COLOR_LIGHT_GREEN).replaceable().noCollision().strength(100.0F).pushReaction(PushReaction.POPPED).noLootTable().liquid()
            .noSound().lightLevel(state -> LIGHT)));
    public static final DeferredItem<BucketItem> LIQUID_XP_BUCKET = ModItems.ITEMS.registerItem("liquid_xp_bucket",
            properties -> new BucketItem(LIQUID_XP.get(), properties.craftRemainder(Items.BUCKET).stacksTo(1).dispensed(DispenseBehaviorIds.FILLED_BUCKET)));

    private ModFluids() {
    }

    public static void register(IEventBus modEventBus) {
        FLUIDS.register(modEventBus);
        BLOCKS.register(modEventBus);
    }

    /** Two sources never make a third one: that would be free XP. */
    private static final class LiquidXpFluid extends BaseFlowingFluid {
        private LiquidXpFluid() {
            super(Fluid.Properties.of().bucketItem(ResourceKey.create(Registries.ITEM, NullExpansion.id("liquid_xp_bucket"))).soundEvent(SoundEvents.BUCKET_FILL)
                    .explosionResistance(100.0F).drag(0.8F).fallDistanceMultiplier(0.0F).descriptionId("fluid_type.nullexpansion.liquid_xp")
                    .canDrown(false).supportsBoating(true).lightEmission(LIGHT)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY), LIQUID_XP_BLOCK);
        }

        @Override
        public int getTickDelay(LevelReader level) {
            return 10;
        }

        @Override
        public double getFlowScale(Level level) {
            return 0.014D;
        }
    }
}
