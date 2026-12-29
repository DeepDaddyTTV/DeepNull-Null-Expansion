package dev.deepdaddyttv.nullexpansion.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.compat.DeferredHolder;
import dev.deepdaddyttv.nullexpansion.compat.DeferredRegister;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/** A shaped recipe whose result keeps the contents and name of the Null in the grid. */
public class NullUpgradeRecipe extends ShapedRecipe {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, NullExpansion.MODID);

    private static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<NullUpgradeRecipe>> SERIALIZER = SERIALIZERS.register("null_upgrade", Serializer::new);

    private final ShapedRecipePattern shape;
    private final ItemStack upgraded;

    public NullUpgradeRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern, ItemStack result, boolean showNotification) {
        super(group, category, pattern, result, showNotification);
        this.shape = pattern;
        this.upgraded = result;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack result = super.assemble(input, registries);
        for (int slot = 0; slot < input.size(); slot++) {
            if (input.getItem(slot).getItem() instanceof DockableNull) {
                return input.getItem(slot).transmuteCopy(result.getItem(), 1);
            }
        }
        return result;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }

    private static final class Serializer implements RecipeSerializer<NullUpgradeRecipe> {
        private static final MapCodec<NullUpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.STRING.optionalFieldOf("group", "").forGetter(ShapedRecipe::getGroup),
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(ShapedRecipe::category),
                ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.shape),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.upgraded),
                Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(ShapedRecipe::showNotification)
        ).apply(instance, NullUpgradeRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, NullUpgradeRecipe> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, ShapedRecipe::getGroup,
                CraftingBookCategory.STREAM_CODEC, ShapedRecipe::category,
                ShapedRecipePattern.STREAM_CODEC, recipe -> recipe.shape,
                ItemStack.STREAM_CODEC, recipe -> recipe.upgraded,
                ByteBufCodecs.BOOL, ShapedRecipe::showNotification,
                NullUpgradeRecipe::new);

        @Override
        public MapCodec<NullUpgradeRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, NullUpgradeRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
