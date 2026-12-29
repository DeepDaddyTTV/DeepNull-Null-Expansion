package dev.deepdaddyttv.nullexpansion.draft;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.mixin.GrowingPlantBlockAccessor;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.GrowingPlantBodyBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which blocks a build keeps, what each one costs, and how it is placed so that nothing comes for free. */
public final class BuildRules {
    /** Blocks that are never copied, imported or placed. */
    private static final TagKey<Block> LEFT_OUT = TagKey.create(Registries.BLOCK, NullExpansion.id("draft_null_ignored"));

    /** Each of these counts how many of the item are in the block. */
    private static final List<IntegerProperty> AMOUNTS = List.of(BlockStateProperties.LAYERS, BlockStateProperties.CANDLES, BlockStateProperties.PICKLES,
            BlockStateProperties.EGGS, BlockStateProperties.FLOWER_AMOUNT);
    /** Something is inside the block, or it grew, which the block's own item doesn't pay for. */
    private static final Set<String> NOT_PAID_FOR = Set.of("age", "berries", "bloom", "can_summon", "charges", "extended", "eye", "has_book", "has_bottle_0", "has_bottle_1",
            "has_bottle_2", "has_record", "hatch", "honey_level", "hydration", "natural", "stage", "slot_0_occupied", "slot_1_occupied", "slot_2_occupied",
            "slot_3_occupied", "slot_4_occupied", "slot_5_occupied");
    /** What was going on at the block for a moment. Nothing would end it at the new place. */
    private static final Set<String> MOMENTARY = Set.of("crafting", "occupied", "power", "sculk_sensor_phase", "shrieking", "tilt", "triggered");

    private BuildRules() {
    }

    /** Air, liquids, and blocks that can't be broken or carried. */
    public static boolean isLeftOut(BlockState state) {
        return state.isAir() || state.getBlock() instanceof LiquidBlock || state.getBlock().defaultDestroyTime() < 0.0F || state.is(Blocks.PISTON_HEAD) || state.is(LEFT_OUT);
    }

    static <T extends Comparable<T>> T value(BlockState state, Property<T> property, T other) {
        return state.hasProperty(property) ? state.getValue(property) : other;
    }

    /** The upper half of a door or tall plant, or the head of a bed. It comes with the other half. */
    static boolean isSecondHalf(BlockState state) {
        return value(state, BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER) == DoubleBlockHalf.UPPER
                || value(state, BlockStateProperties.BED_PART, BedPart.FOOT) == BedPart.HEAD;
    }

    /** What the block costs. Empty for a second half, and for a block no item places; see {@link #isPlaceable}. */
    static List<ItemStack> itemsFor(BlockState state) {
        return isSecondHalf(state) ? List.of() : cost(state);
    }

    private static List<ItemStack> cost(BlockState state) {
        if (state.is(Blocks.TALL_SEAGRASS)) {
            return List.of(new ItemStack(Items.SEAGRASS, 2));
        }
        // The lower part of kelp and the upper part of hanging vines have no item of their own.
        if (state.getBlock() instanceof GrowingPlantBodyBlock && state.getBlock().asItem() == Items.AIR) {
            Item plant = ((GrowingPlantBlockAccessor) state.getBlock()).nullexpansion$getHeadBlock().asItem();
            return plant == Items.AIR ? List.of() : List.of(new ItemStack(plant));
        }
        if (state.getBlock() instanceof FlowerPotBlock pot) {
            Item flower = pot.getPotted().asItem();
            return flower == Items.AIR ? List.of(new ItemStack(Items.FLOWER_POT)) : List.of(new ItemStack(Items.FLOWER_POT), new ItemStack(flower));
        }
        Item item = placed(state).getBlock().asItem();
        if (item == Items.AIR) {
            return List.of();
        }
        int count = value(state, BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM) == SlabType.DOUBLE ? 2 : 1;
        for (IntegerProperty amount : AMOUNTS) {
            count = Math.max(count, value(state, amount, 1));
        }
        if (state.getBlock() instanceof VineBlock || state.getBlock() instanceof MultifaceBlock) {
            count = Math.max(1, (int) state.getProperties().stream()
                    .filter(property -> property instanceof BooleanProperty side && side != BlockStateProperties.WATERLOGGED && state.getValue(side)).count());
        }
        return List.of(new ItemStack(item, count));
    }

    public static boolean isPlaceable(BuildBlock block) {
        return block.state() != null && !cost(block.state()).isEmpty();
    }

    /** The items for a whole build, the most needed first. Stacks can be larger than usual. */
    public static List<ItemStack> itemsFor(Build build) {
        int[] counts = build.counts();
        Map<Item, Integer> items = new LinkedHashMap<>();
        for (int kind = 1; kind < counts.length; kind++) {
            BlockState state = build.palette().get(kind).state();
            if (state != null) {
                for (ItemStack stack : itemsFor(state)) {
                    items.merge(stack.getItem(), stack.getCount() * counts[kind], Integer::sum);
                }
            }
        }
        List<ItemStack> list = new ArrayList<>();
        items.forEach((item, count) -> list.add(new ItemStack(item, count)));
        list.sort((first, second) -> second.getCount() - first.getCount());
        return list;
    }

    /** Plants such as kelp, which are full of water. They can only be placed in water, or they would bring it along for free. */
    static boolean growsInWater(BlockState state) {
        return !state.hasProperty(BlockStateProperties.WATERLOGGED) && !state.getFluidState().isEmpty();
    }

    /** The block as it is after placing it by hand: empty, not grown, dry, and not in use. */
    public static BlockState placed(BlockState state) {
        if (state.getBlock() instanceof AbstractCauldronBlock) {
            return Blocks.CAULDRON.defaultBlockState();
        }
        if (state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH)) {
            return Blocks.DIRT.defaultBlockState();
        }
        BlockState placed = state.trySetValue(BlockStateProperties.WATERLOGGED, false).trySetValue(BlockStateProperties.PERSISTENT, true);
        if (state.getBlock() instanceof BarrelBlock) {
            // Somebody was looking into it.
            placed = placed.setValue(BlockStateProperties.OPEN, false);
        }
        for (Property<?> property : state.getProperties()) {
            if (NOT_PAID_FOR.contains(property.getName()) || MOMENTARY.contains(property.getName()) || property == BlockStateProperties.LEVEL_COMPOSTER) {
                placed = withFirstValue(placed, property);
            }
        }
        if (state.getBlock() instanceof AbstractFurnaceBlock || state.getBlock() instanceof RedstoneLampBlock) {
            placed = placed.trySetValue(BlockStateProperties.LIT, false);
        }
        // Doors and the like find out by themselves whether they still have power, and close if not.
        if (!(state.getBlock() instanceof LeverBlock) && !state.hasProperty(BlockStateProperties.OPEN)) {
            placed = placed.trySetValue(BlockStateProperties.POWERED, false);
        }
        return placed;
    }

    private static <T extends Comparable<T>> BlockState withFirstValue(BlockState state, Property<T> property) {
        return property instanceof BooleanProperty bool ? state.setValue(bool, false) : state.setValue(property, property.getPossibleValues().iterator().next());
    }
}
