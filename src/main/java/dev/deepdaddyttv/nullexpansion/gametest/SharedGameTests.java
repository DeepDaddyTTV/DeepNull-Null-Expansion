package dev.deepdaddyttv.nullexpansion.gametest;

import com.mojang.authlib.GameProfile;
import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.api.StyleableNull;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.block.entity.NullWorkbenchBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullInventory;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.inventory.NullTrimPattern;
import dev.deepdaddyttv.deepnullreforged.item.DeepNullItem;
import dev.deepdaddyttv.deepnullreforged.recipe.NullWorkbenchRecipe;
import dev.deepdaddyttv.deepnullreforged.recipe.NullWorkbenchRecipes;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlocks;
import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import dev.deepdaddyttv.nullexpansion.diy.DiyVaults;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.recipe.NullUpgradeRecipe;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;

/** What holds for every Null of this mod. */
final class SharedGameTests {
    private static final BlockPos DOCK = new BlockPos(3, 1, 3);

    /** On a test player that a sign asked for its text. */
    static final String SIGN_OPENED = "nullexpansion_sign_opened";

    private SharedGameTests() {
    }

    /** Right-clicks a mob the way the server does for a real player. */
    static void click(ServerPlayer player, Entity target) {
        if (UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, target, new EntityHitResult(target)) == InteractionResult.PASS) {
            player.interactOn(target, InteractionHand.MAIN_HAND, Vec3.ZERO);
        }
    }

    static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name)) {
            /** A fake player normally ignores this; these tests click in the opened menu. */
            @Override
            public OptionalInt openMenu(MenuProvider provider) {
                containerMenu = provider.createMenu(1, getInventory(), this);
                return OptionalInt.of(1);
            }

            @Override
            public void openTextEdit(SignBlockEntity sign, SignTextSlot slot) {
                addTag(SIGN_OPENED);
            }
        };
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 1))));
        return player;
    }

    /** Lays out every recipe of the mod in a grid and crafts it, so each tier can really be made from the one before. */
    static void everyRecipeCrafts(GameTestHelper helper) {
        var recipes = helper.getLevel().getServer().getRecipeManager();
        Set<Item> crafted = new HashSet<>();
        for (RecipeHolder<?> holder : recipes.getRecipes()) {
            if (!holder.id().identifier().getNamespace().equals(NullExpansion.MODID)) {
                continue;
            }
            String name = holder.id().identifier().getPath();
            if (!(holder.value() instanceof CraftingRecipe recipe)) {
                continue;
            }
            List<ItemStack> grid = new ArrayList<>();
            int width;
            int height;
            boolean upgrades = recipe instanceof NullUpgradeRecipe;
            if (recipe instanceof ShapedRecipe shaped) {
                width = shaped.getWidth();
                height = shaped.getHeight();
                shaped.getIngredients().forEach(ingredient -> grid.add(ingredient.map(SharedGameTests::first).orElse(ItemStack.EMPTY)));
            } else {
                recipe.placementInfo().ingredients().forEach(ingredient -> grid.add(first(ingredient)));
                width = grid.size();
                height = 1;
            }
            for (ItemStack stack : grid) {
                if (stack.getItem() instanceof DockableNull) {
                    stack.set(DataComponents.CUSTOM_NAME, Component.literal("Mine"));
                }
            }
            CraftingInput input = CraftingInput.of(width, height, grid);
            var found = recipes.getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel()).orElse(null);
            helper.assertTrue(found != null && found.id().equals(holder.id()), "The grid makes " + name);
            ItemStack result = recipe.assemble(input);
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(result.getItem()).getPath().equals(made(name)), "It gives " + name + ", got " + result);
            helper.assertTrue(!upgrades || result.getHoverName().getString().equals("Mine"), "The Null keeps its name in " + name);
            crafted.add(result.getItem());
        }
        for (var nulls : List.of(ModItems.DRIP_NULLS, ModItems.DEX_NULLS, ModItems.DIY_NULLS, ModItems.DEPOT_NULLS, ModItems.DRAFT_NULLS, ModItems.DISC_NULLS, ModItems.DRAIN_NULLS, ModItems.DESK_NULLS, ModItems.DRINK_NULLS)) {
            nulls.forEach((tier, item) -> helper.assertTrue(tier == DeepNullTier.CREATIVE || crafted.contains(item.get()), "Craftable: " + item.getId()));
        }
        ModItems.UPGRADES.values().forEach(item -> helper.assertTrue(crafted.contains(item.get()), "Craftable: " + item.getId()));
        helper.succeed();
    }

    /** The item a recipe makes, by the recipe's name. */
    private static String made(String recipe) {
        String name = recipe.substring(recipe.lastIndexOf('/') + 1);
        return name.contains("_null_") ? name.replace("_upgrade", "") : name;
    }

    /** Lays out every Null Workbench recipe of the mod, and turns a DeepNull into each Null only while it is empty. */
    static void everyWorkbenchRecipeCrafts(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.NULL_WORKBENCH.get());
        var workbench = (NullWorkbenchBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        int nulls = 0;
        for (RecipeHolder<?> holder : helper.getLevel().getServer().getRecipeManager().getRecipes()) {
            if (!holder.id().identifier().getNamespace().equals(NullExpansion.MODID) || !(holder.value() instanceof NullWorkbenchRecipe recipe)) {
                continue;
            }
            String name = holder.id().identifier().getPath();
            List<ItemStack> grid = new ArrayList<>(recipe.ingredients().stream().map(part -> first(part.ingredient()).copyWithCount(part.count())).toList());
            for (ItemStack stack : grid) {
                helper.assertTrue(stack.getCount() <= stack.getMaxStackSize(), "One slot can hold what " + name + " asks for");
            }
            while (grid.size() < NullWorkbenchBlockEntity.INPUT_SLOT_COUNT) {
                grid.add(ItemStack.EMPTY);
            }
            var input = new NullWorkbenchRecipe.Input(grid);
            var found = NullWorkbenchRecipes.matching(helper.getLevel(), input);
            helper.assertTrue(!found.isEmpty() && found.getFirst().id().equals(holder.id()), "The Null Workbench makes " + name);
            ItemStack result = workbench.previewCraft(recipe, input);
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(result.getItem()).getPath().equals(made(name)), "It gives " + name + ", got " + result);
            if (grid.getFirst().getItem() instanceof DeepNullItem item) {
                nulls++;
                new DeepNullInventory(item.tier(), grid.getFirst(), helper.getLevel().registryAccess(), null).setStackInSlot(0, new ItemStack(Items.DIRT));
                helper.assertTrue(workbench.previewCraft(recipe, input).isEmpty(), "A DeepNull with something in it isn't used up for " + name);
            }
        }
        helper.assertTrue(nulls == 54, "All nine Nulls at six tiers, got " + nulls);
        helper.succeed();
    }

    private static ItemStack first(Ingredient ingredient) {
        return new ItemStack(ingredient.items().findFirst().orElseThrow().value());
    }

    /** The Workbench colours and trims these Nulls like a DeepNull, and the style stays through tier upgrades and transforming. */
    static void everyKindHasItsOwnFrame(GameTestHelper helper) {
        Set<Integer> frames = new HashSet<>();
        for (DeepNullTier tier : DeepNullTier.values()) {
            for (Item item : BuiltInRegistries.ITEM) {
                String name = BuiltInRegistries.ITEM.getKey(item).getPath();
                if (!(item instanceof StyleableNull) || !name.endsWith("_null_" + tier.ordinalId()) || !(item instanceof DockableNull)) {
                    continue;
                }
                ItemStack stack = new ItemStack(item);
                var fresh = DeepNullInventory.readStyleRenderData(stack);
                frames.add(fresh.frameColor());
                DeepNullInventory.writeAddOnStyle(stack, fresh.frameColor(), 0x123456, NullTrimPattern.NONE, NullTrimPattern.DEFAULT_COLOR);
                helper.assertTrue(DeepNullInventory.readStyleRenderData(stack).frameColor() == fresh.frameColor(), name + " keeps its frame when only the glass is coloured");
                helper.assertTrue(looksLike(name.substring(0, name.indexOf("_null_")), fresh.frameColor()), name + " has the same frame before and after colouring");
            }
        }
        helper.assertTrue(frames.size() == 9 && !frames.contains(DeepNullInventory.DEFAULT_DEEPNULL_FRAME_COLOR), "Nine kinds, nine frames, got " + frames.size());
        helper.succeed();
    }

    /** Whether the frame's picture is DeepNull's greyscale frame in this tint. */
    private static boolean looksLike(String kind, int tint) {
        try (InputStream frame = NullExpansion.class.getResourceAsStream("/assets/nullexpansion/textures/item/" + kind + "_frame.png");
             InputStream grey = DeepNullInventory.class.getResourceAsStream("/assets/deepnullreforged/textures/item/deepnull/frame_greyscale.png")) {
            BufferedImage picture = ImageIO.read(frame);
            BufferedImage base = ImageIO.read(grey);
            for (int shift = 0; shift <= 16; shift += 8) {
                int expected = (base.getRGB(3, 3) & 0xFF) * (tint >> shift & 0xFF) / 255;
                if (Math.abs((picture.getRGB(3, 3) >> shift & 0xFF) - expected) > 1) {
                    return false;
                }
            }
            return true;
        } catch (IOException broken) {
            throw new UncheckedIOException(broken);
        }
    }

    static void everyNullCanBeStyled(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        var player = player(helper, "Stylist");
        helper.setBlock(pos, ModBlocks.NULL_WORKBENCH.get());
        var workbench = (NullWorkbenchBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        var slots = workbench.getItemHandler();
        for (var nulls : List.of(ModItems.DRIP_NULLS, ModItems.DEX_NULLS, ModItems.DIY_NULLS, ModItems.DEPOT_NULLS, ModItems.DRAFT_NULLS, ModItems.DISC_NULLS, ModItems.DRAIN_NULLS, ModItems.DESK_NULLS, ModItems.DRINK_NULLS)) {
            ItemStack stack = new ItemStack(nulls.get(DeepNullTier.REDSTONE).get());
            String name = stack.getHoverName().getString();
            slots.setStackInSlot(NullWorkbenchBlockEntity.NULL_SLOT, stack);
            slots.setStackInSlot(NullWorkbenchBlockEntity.STYLE_TEMPLATE_SLOT, new ItemStack(Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE));
            helper.assertTrue(workbench.applyStyleColors(0x112233, 0x445566, 0xCB2B18, player), "The Workbench styles " + name);
            ItemStack styled = workbench.getStackInSlot(NullWorkbenchBlockEntity.NULL_SLOT);
            var style = DeepNullInventory.readStyleRenderData(styled);
            helper.assertTrue(style.frameColor() == 0x112233 && style.glassColor() == 0x445566 && style.trimPattern() == NullTrimPattern.SENTRY, "Colours and trim are on " + name);
            var recipe = (NullUpgradeRecipe) helper.getLevel().getServer().getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE,
                    nulls.get(DeepNullTier.LAPIS).getId().withSuffix("_upgrade"))).orElseThrow().value();
            List<ItemStack> grid = new ArrayList<>(recipe.getIngredients().stream()
                    .map(ingredient -> ingredient.map(SharedGameTests::first).orElse(ItemStack.EMPTY)).toList());
            grid.set(4, styled);
            ItemStack upgraded = recipe.assemble(CraftingInput.of(3, 3, grid));
            helper.assertTrue(upgraded.is(nulls.get(DeepNullTier.LAPIS).get()) && DeepNullInventory.readStyleRenderData(upgraded).equals(style), "The next tier keeps the style of " + name);
            if (nulls == ModItems.DIY_NULLS) {
                var server = helper.getLevel().getServer();
                DiyVaults.open(server, styled).setTool(0, new ItemStack(Items.IRON_AXE));
                ItemStack back = DiyForms.toNull(server, DiyForms.toTool(server, styled, 0));
                helper.assertTrue(DeepNullInventory.readStyleRenderData(back).equals(style), "Turning into a tool and back keeps the style");
            }
            slots.setStackInSlot(NullWorkbenchBlockEntity.NULL_SLOT, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /** Two players with the screen of one docked Null open see the same things, and only one of them gets an item. */
    static void twoPlayersShareADockedNull(GameTestHelper helper) {
        for (var nulls : List.of(ModItems.DRIP_NULLS, ModItems.DIY_NULLS)) {
            for (DeepNullTier tier : List.of(DeepNullTier.REDSTONE, DeepNullTier.EMERALD)) {
                Item item = nulls == ModItems.DRIP_NULLS ? Items.IRON_HELMET : Items.IRON_AXE;
                helper.setBlock(DOCK, ModBlocks.DEEP_NULL_DOCK.get());
                var dock = (DeepNullDockBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(DOCK));
                dock.setStoredDeepNull(new ItemStack(nulls.get(tier).get()));
                ServerPlayer one = player(helper, "One");
                ServerPlayer two = player(helper, "Two");
                for (ServerPlayer player : List.of(one, two)) {
                    player.gameMode.useItemOn(player, helper.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(dock.getBlockPos()), Direction.UP, dock.getBlockPos(), false));
                }
                String name = nulls.get(tier).getId().getPath();
                one.containerMenu.setCarried(new ItemStack(item));
                one.containerMenu.clicked(0, 0, ContainerInput.PICKUP, one);
                helper.assertTrue(one.containerMenu.getCarried().isEmpty() && two.containerMenu.getSlot(0).getItem().is(item), "Both see what one put in " + name);
                two.containerMenu.clicked(0, 0, ContainerInput.PICKUP, two);
                one.containerMenu.clicked(0, 0, ContainerInput.PICKUP, one);
                one.containerMenu.clicked(0, 0, ContainerInput.QUICK_MOVE, one);
                helper.assertTrue(two.containerMenu.getCarried().is(item), "The first to take it from " + name + " gets it");
                helper.assertTrue(one.containerMenu.getCarried().isEmpty() && one.getInventory().countItem(item) == 0, "The other gets nothing from " + name);
                one.containerMenu = one.inventoryMenu;
                two.containerMenu = two.inventoryMenu;
            }
        }
        helper.succeed();
    }
}
