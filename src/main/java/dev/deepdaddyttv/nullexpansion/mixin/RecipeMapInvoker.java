package dev.deepdaddyttv.nullexpansion.mixin;

import com.google.common.collect.Multimap;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.Mixin;

/** Minecraft only makes these from a data pack's recipes, not from the ones a server sent. */
@Mixin(RecipeMap.class)
public interface RecipeMapInvoker {
    @Invoker("<init>")
    static RecipeMap nullexpansion$create(Multimap<RecipeType<?>, RecipeHolder<?>> byType, Map<ResourceKey<Recipe<?>>, RecipeHolder<?>> byKey) {
        throw new AssertionError();
    }
}
