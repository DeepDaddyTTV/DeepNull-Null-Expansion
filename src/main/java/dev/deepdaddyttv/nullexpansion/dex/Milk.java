package dev.deepdaddyttv.nullexpansion.dex;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalFluidTags;
import net.fabricmc.fabric.api.transfer.v1.fluid.base.EmptyItemFluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.base.FullItemFluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributeHandler;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.references.ItemIds;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;

/**
 * Milk that DampNulls can hold, for the Milk Upgrade. Minecraft only has it in buckets, and unlike NeoForge, Fabric brings
 * none. It can't be poured into the world. When another mod gives milk buckets its own milk first, that is used.
 */
public final class Milk extends Fluid {
    /** Everyone's milk. */
    static final TagKey<Fluid> TAG = ConventionalFluidTags.MILK;
    public static final Milk FLUID = new Milk();

    private Milk() {
        super(Properties.of().bucketItem(ItemIds.MILK_BUCKET).explosionResistance(0.0F));
    }

    public static void register() {
        Registry.register(BuiltInRegistries.FLUID, NullExpansion.id("milk"), FLUID);
        FluidVariantAttributes.register(FLUID, new FluidVariantAttributeHandler() {
            @Override
            public Component getName(FluidVariant fluid) {
                return Component.translatable("fluid.nullexpansion.milk");
            }
        });
        FluidStorage.combinedItemApiProvider(Items.MILK_BUCKET).register(context ->
                new FullItemFluidStorage(context, Items.BUCKET, FluidVariant.of(FLUID), FluidConstants.BUCKET));
        FluidStorage.combinedItemApiProvider(Items.BUCKET).register(context ->
                new EmptyItemFluidStorage(context, Items.MILK_BUCKET, FLUID, FluidConstants.BUCKET));
    }

    @Override
    protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, FluidState other, Direction direction) {
        return true;
    }

    @Override
    protected Vec3 getFlow(BlockGetter level, BlockPos pos, FluidState state) {
        return Vec3.ZERO;
    }

    @Override
    public int getTickDelay(LevelReader level) {
        return 0;
    }

    @Override
    public float getHeight(FluidState state, BlockGetter level, BlockPos pos) {
        return 0.0F;
    }

    @Override
    public float getOwnHeight(FluidState state) {
        return 0.0F;
    }

    @Override
    protected BlockState createLegacyBlock(FluidState state) {
        return Blocks.AIR.defaultBlockState();
    }

    @Override
    public boolean isSource(FluidState state) {
        return true;
    }

    @Override
    public boolean isFalling(FluidState state) {
        return false;
    }

    @Override
    public int getAmount(FluidState state) {
        return 8;
    }

    @Override
    public VoxelShape getShape(FluidState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }
}
