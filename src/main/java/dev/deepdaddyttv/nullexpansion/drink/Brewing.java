package dev.deepdaddyttv.nullexpansion.drink;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.compat.fluids.FluidStack;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.dex.NearbyNulls;
import dev.deepdaddyttv.nullexpansion.mixin.RecipeManagerAccessor;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.BrewingInput;
import net.minecraft.world.item.crafting.BrewingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** The Auto-Brew Upgrade: brews one potion in a dock, from the ingredients in the Nulls around it. */
public final class Brewing {
    /** A Brewing Stand's three bottles. */
    public static final int BATCH = 3;
    /** As with a water source, filling bottles uses none up, but there must be a bucket of it. */
    private static final int WATER = 1000;
    /** Far more than Minecraft has, in case a mod's recipes never end. */
    private static final int MAX_POTIONS = 4096;

    /** One step: this ingredient turns the bottles into the result. */
    public record Step(ItemStack ingredient, ItemStack result) {
    }

    /**
     * How to brew everything that starts with a Water Bottle. In singleplayer the game and the screen each have their own
     * recipes, so there is one of these for each, for as long as the recipes are in use.
     */
    private static final Map<RecipeMap, Book> BOOKS = Collections.synchronizedMap(new WeakHashMap<>());

    /** @param steps for each potion, the potion before it and the ingredient, by the shortest way */
    private record Book(Map<ItemVariant, Map.Entry<ItemVariant, ItemStack>> steps) {
        private static Book of(RecipeMap brewing) {
            List<BrewingRecipe> recipes = brewing.byType(RecipeType.BREWING).stream().map(RecipeHolder::value).toList();
            List<ItemStack> ingredients = recipes.stream().flatMap(recipe -> recipe.getReagent().ingredient().items()).map(Holder::value).distinct()
                    .sorted(Comparator.comparingInt(BuiltInRegistries.ITEM::getId)).map(ItemStack::new).toList();
            Map<ItemVariant, Map.Entry<ItemVariant, ItemStack>> steps = new LinkedHashMap<>();
            ItemVariant water = ItemVariant.of(water());
            ArrayDeque<ItemVariant> open = new ArrayDeque<>(List.of(water));
            while (!open.isEmpty() && steps.size() < MAX_POTIONS) {
                ItemVariant from = open.poll();
                ItemStack source = from.toStack(1);
                List<BrewingRecipe> fitting = recipes.stream().filter(recipe -> recipe.getInput().test(source)).toList();
                for (ItemStack ingredient : ingredients) {
                    BrewingInput input = new BrewingInput(source, ingredient);
                    ItemStack made = fitting.stream().filter(recipe -> recipe.matches(input)).findFirst().map(recipe -> recipe.assemble(input)).orElse(ItemStack.EMPTY);
                    ItemVariant result = ItemVariant.of(made);
                    if (!made.isEmpty() && !result.equals(water) && Potions.isPotion(made) && steps.putIfAbsent(result, Map.entry(from, ingredient)) == null) {
                        open.add(result);
                    }
                }
            }
            return new Book(steps);
        }
    }

    private Brewing() {
    }

    static ItemStack water() {
        return PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.WATER);
    }

    public static RecipeMap recipes(ServerLevel level) {
        return ((RecipeManagerAccessor) level.recipeAccess()).nullexpansion$recipes();
    }

    private static Book book(RecipeMap brewing) {
        return BOOKS.computeIfAbsent(brewing, Book::of);
    }

    /** Every potion that can be brewed from a Water Bottle, simple ones first. */
    public static Collection<ItemVariant> brewable(RecipeMap brewing) {
        return book(brewing).steps.keySet();
    }

    /** The steps from a Water Bottle to a potion, or none when it can't be brewed. */
    public static List<Step> stepsTo(RecipeMap brewing, ItemStack potion) {
        Book book = book(brewing);
        List<Step> steps = new ArrayList<>();
        ItemVariant at = ItemVariant.of(potion);
        for (var step = book.steps.get(at); step != null; step = book.steps.get(at)) {
            steps.addFirst(new Step(step.getValue(), at.toStack(1)));
            at = step.getKey();
        }
        return steps;
    }

    static int ticksPerStep(DeepNullTier tier) {
        return NullExpansionConfig.DRINK_BREW_TICKS.of(tier);
    }

    static boolean canBrew(DrinkNullItem item, ShelfVault vault) {
        return item.supports(NullUpgrade.AUTO_BREW) && vault.upgrades().has(NullUpgrade.AUTO_BREW);
    }

    /** One tick in a dock. Nothing is used up before a step is done. Returns true when the stored potions changed. */
    static boolean tick(ServerLevel level, DeepNullDockBlockEntity dock, DrinkNullItem item, ShelfVault vault) {
        Brew brew = vault.brew();
        if (!canBrew(item, vault) || !brew.running()) {
            return returnBatch(vault);
        }
        GlobalPos here = GlobalPos.of(level.dimension(), dock.getBlockPos());
        if (brew.isWorkedElsewhere(here, level.getGameTime())) {
            return false;
        }
        // Looking around for ingredients every tick would be wasteful, so a stopped step looks again twice a second.
        if (brew.progress() == 0 && level.getGameTime() % 10 != 0) {
            return false;
        }
        boolean lastTick = brew.progress() + 1 >= ticksPerStep(item.tier());
        if (brew.progress() > 0 && !lastTick) {
            brew.setProgress(brew.progress() + 1);
            brew.work(here, level.getGameTime());
            return false;
        }
        List<Step> steps = stepsTo(recipes(level), brew.potion());
        int next = nextStep(steps, brew.batch());
        if (next < 0) {
            // The batch belongs to a potion chosen earlier.
            return returnBatch(vault);
        }
        NearbyNulls nulls = NearbyNulls.around(dock);
        ItemVariant potion = ItemVariant.of(brew.potion());
        boolean ready = !isDone(item, vault, potion) && nulls.count(isSame(steps.get(next).ingredient()), 1) >= 1 && (next > 0 || takeBottles(vault, nulls, true));
        if (!ready) {
            brew.setProgress(0);
            return false;
        }
        if (!lastTick) {
            brew.setProgress(1);
            brew.work(here, level.getGameTime());
            return false;
        }
        brew.setProgress(0);
        if (next == 0) {
            takeBottles(vault, nulls, false);
        }
        nulls.take(isSame(steps.get(next).ingredient()), 1);
        brew.setBatch(steps.get(next).result().copyWithCount(BATCH));
        if (next == steps.size() - 1) {
            returnBatch(vault);
        }
        return true;
    }

    /** Whether there are as many as wanted, or no room for three more. */
    static boolean isDone(DrinkNullItem item, ShelfVault vault, ItemVariant potion) {
        return vault.shelf().count(potion) >= vault.brew().amount() || item.room(vault, potion) < BATCH;
    }

    private static java.util.function.Predicate<ItemStack> isSame(ItemStack ingredient) {
        return stack -> ItemStack.isSameItem(stack, ingredient);
    }

    /** The step that comes after this batch; 0 when nothing is brewed yet, -1 when the batch isn't on the way to the potion. */
    static int nextStep(List<Step> steps, ItemStack batch) {
        if (batch.isEmpty()) {
            return steps.isEmpty() ? -1 : 0;
        }
        for (int step = 0; step < steps.size() - 1; step++) {
            if (ItemStack.isSameItemSameComponents(steps.get(step).result(), batch)) {
                return step + 1;
            }
        }
        return -1;
    }

    /** Three stored Water Bottles, or three Glass Bottles from the Nulls around the dock when there is water too. */
    static boolean takeBottles(ShelfVault vault, NearbyNulls nulls, boolean simulate) {
        ItemVariant water = ItemVariant.of(water());
        if (vault.shelf().count(water) >= BATCH) {
            if (!simulate) {
                vault.shelf().remove(water, BATCH);
            }
            return true;
        }
        FluidStack fluid = new FluidStack(Fluids.WATER, WATER);
        if (nulls.count(stack -> stack.is(Items.GLASS_BOTTLE), BATCH) < BATCH || !nulls.drain(fluid, true)) {
            return false;
        }
        if (!simulate) {
            nulls.take(stack -> stack.is(Items.GLASS_BOTTLE), BATCH);
        }
        return true;
    }

    /** What the next three bottles take, for the screen. */
    static List<ModPayloads.BrewNeeds.Need> needs(RecipeMap brewing, ItemStack potion, ShelfVault vault, @Nullable NearbyNulls nulls) {
        List<ModPayloads.BrewNeeds.Need> needs = new ArrayList<>();
        int water = vault.shelf().count(ItemVariant.of(water()));
        if (water >= BATCH) {
            needs.add(new ModPayloads.BrewNeeds.Need(water(), false, water, BATCH));
        } else {
            needs.add(need(new ItemStack(Items.GLASS_BOTTLE), BATCH, nulls));
            needs.add(new ModPayloads.BrewNeeds.Need(new ItemStack(Items.WATER_BUCKET), true, nulls != null && nulls.drain(new FluidStack(Fluids.WATER, WATER), true) ? WATER : 0, WATER));
        }
        Map<ItemVariant, Integer> ingredients = new LinkedHashMap<>();
        stepsTo(brewing, potion).forEach(step -> ingredients.merge(ItemVariant.of(step.ingredient()), 1, Integer::sum));
        ingredients.forEach((item, count) -> needs.add(need(item.toStack(1), count, nulls)));
        return needs;
    }

    private static ModPayloads.BrewNeeds.Need need(ItemStack item, int count, @Nullable NearbyNulls nulls) {
        return new ModPayloads.BrewNeeds.Need(item, false, nulls == null ? 0 : nulls.count(isSame(item), Integer.MAX_VALUE), count);
    }

    /** How the chosen potion is coming along. */
    static ModPayloads.BrewStatus status(DrinkNullItem item, ShelfVault vault, @Nullable DeepNullDockBlockEntity dock) {
        Brew brew = vault.brew();
        return dock == null ? ModPayloads.BrewStatus.UNDOCKED : brew.progress() > 0 ? ModPayloads.BrewStatus.BREWING
                : isDone(item, vault, ItemVariant.of(brew.potion())) ? ModPayloads.BrewStatus.DONE : ModPayloads.BrewStatus.WAITING;
    }

    /** How far the three bottles are, all their steps together. */
    static int percent(RecipeMap brewing, DeepNullTier tier, Brew brew) {
        int steps = stepsTo(brewing, brew.potion()).size();
        int done = nextStep(stepsTo(brewing, brew.potion()), brew.batch());
        return steps == 0 || done < 0 ? 0 : (int) (100L * (done * ticksPerStep(tier) + brew.progress()) / ((long) steps * ticksPerStep(tier)));
    }

    /** Stores the bottles of a finished or stopped batch. They were in here all along, so they may go past the limit. */
    private static boolean returnBatch(ShelfVault vault) {
        ItemStack batch = vault.brew().batch();
        if (batch.isEmpty()) {
            return false;
        }
        vault.shelf().add(ItemVariant.of(batch), batch.getCount());
        vault.brew().setBatch(ItemStack.EMPTY);
        return true;
    }
}
