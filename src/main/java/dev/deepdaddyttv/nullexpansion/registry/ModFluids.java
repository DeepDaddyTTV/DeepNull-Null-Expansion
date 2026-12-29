package dev.deepdaddyttv.nullexpansion.registry;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.DispenseFluidContainer;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Liquid XP: what a DrainNull gives to pipes and buckets. It is in {@code c:experience}, so other mods take it as theirs. */
public final class ModFluids {
    private static final int LIGHT = 10;

    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, NullExpansion.MODID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, NullExpansion.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NullExpansion.MODID);

    /** Two sources never make a third one: that would be free XP. */
    public static final DeferredHolder<FluidType, FluidType> LIQUID_XP_TYPE = TYPES.register("liquid_xp", () -> new FluidType(FluidType.Properties.create()
            .canConvertToSource(false).canDrown(false).supportsBoating(true).fallDistanceModifier(0.0F).lightLevel(LIGHT).viscosity(1500)
            .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL).sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> LIQUID_XP = FLUIDS.register("liquid_xp", () -> new BaseFlowingFluid.Source(properties()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_LIQUID_XP = FLUIDS.register("flowing_liquid_xp", () -> new BaseFlowingFluid.Flowing(properties()));

    public static final DeferredBlock<LiquidBlock> LIQUID_XP_BLOCK = BLOCKS.register("liquid_xp", () -> new LiquidBlock(LIQUID_XP.get(), BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_LIGHT_GREEN).replaceable().noCollission().strength(100.0F).pushReaction(PushReaction.DESTROY).noLootTable().liquid()
            .sound(SoundType.EMPTY).lightLevel(state -> LIGHT)));
    public static final DeferredItem<BucketItem> LIQUID_XP_BUCKET = ModItems.ITEMS.registerItem("liquid_xp_bucket",
            properties -> new BucketItem(LIQUID_XP.get(), properties.craftRemainder(Items.BUCKET).stacksTo(1)));

    private ModFluids() {
    }

    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(LIQUID_XP_TYPE, LIQUID_XP, FLOWING_LIQUID_XP).block(LIQUID_XP_BLOCK).bucket(LIQUID_XP_BUCKET).explosionResistance(100.0F).tickRate(10);
    }

    public static void register(IEventBus modEventBus) {
        TYPES.register(modEventBus);
        FLUIDS.register(modEventBus);
        BLOCKS.register(modEventBus);
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() ->
                DispenserBlock.registerBehavior(LIQUID_XP_BUCKET.get(), DispenseFluidContainer.getInstance())));
    }
}
