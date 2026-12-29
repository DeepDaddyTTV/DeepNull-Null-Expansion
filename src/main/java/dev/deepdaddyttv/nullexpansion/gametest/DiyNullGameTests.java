package dev.deepdaddyttv.nullexpansion.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import dev.deepdaddyttv.nullexpansion.diy.DiyLink;
import dev.deepdaddyttv.nullexpansion.diy.DiyMenu;
import dev.deepdaddyttv.nullexpansion.diy.DiyNullItem;
import dev.deepdaddyttv.nullexpansion.diy.DiyVault;
import dev.deepdaddyttv.nullexpansion.diy.DiyVaults;
import dev.deepdaddyttv.nullexpansion.diy.ToolMatch;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.SimpleContainer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.server.loading.ServerModLoader;

import java.util.function.Consumer;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

final class DiyNullGameTests {
    private static final BlockPos BLOCK = new BlockPos(2, 1, 1);

    /** A wrench of the only mod with blocks here, DeepNull. It exists only on the GameTest server. */
    private static final Identifier WRENCH = Identifier.fromNamespaceAndPath("deepnullreforged", "test_wrench");

    /** Like some mods' wrenches: it claims to dig every block at once, so that crouch-clicking takes machines down. */
    private static final Identifier FAST_WRENCH = Identifier.fromNamespaceAndPath("deepnullreforged", "test_fast_wrench");

    private DiyNullGameTests() {
    }

    static void registerItem(IEventBus modEventBus) {
        modEventBus.addListener((RegisterEvent event) -> {
            if (ServerModLoader.isGameTestServer()) {
                event.register(Registries.ITEM, WRENCH, () -> new Item(new Item.Properties()
                        .setId(ResourceKey.create(Registries.ITEM, WRENCH)).stacksTo(1)));
                event.register(Registries.ITEM, FAST_WRENCH, () -> new Item(new Item.Properties()
                        .setId(ResourceKey.create(Registries.ITEM, FAST_WRENCH)).stacksTo(1)) {
                    @Override
                    public float getDestroySpeed(ItemStack stack, BlockState state) {
                        return 1000.0F;
                    }
                });
            }
        });
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "DiyTest")) {
            /** A fake player normally ignores this; these tests click in the opened menu. */
            @Override
            public OptionalInt openMenu(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> extraData) {
                containerMenu = provider.createMenu(1, getInventory(), this);
                return OptionalInt.of(1);
            }
        };
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 1))));
        return player;
    }

    /** A DIYNull in the main hand holding these tools in its first slots. */
    private static DiyVault hold(GameTestHelper helper, ServerPlayer player, Item... tools) {
        ItemStack stack = new ItemStack(ModItems.DIY_NULLS.get(DeepNullTier.DIAMOND).get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        DiyVault vault = DiyVaults.open(helper.getLevel().getServer(), stack);
        for (int slot = 0; slot < tools.length; slot++) {
            vault.setTool(slot, new ItemStack(tools[slot]));
        }
        DiyVaults.save(helper.getLevel().getServer(), stack, vault);
        return vault;
    }

    private static void pick(GameTestHelper helper, ServerPlayer player, Block block) {
        helper.setBlock(BLOCK, block);
        DiyForms.pick(player, helper.absolutePos(BLOCK), false);
    }

    private static void pickAir(ServerPlayer player) {
        DiyForms.pick(player, null, false);
    }

    private static void tick(ServerPlayer player) {
        DiyForms.onPlayerTick(new PlayerTickEvent.Post(player));
    }

    private static boolean holds(ServerPlayer player, Item item) {
        return player.getMainHandItem().is(item);
    }

    private static boolean holdsNull(ServerPlayer player) {
        return player.getMainHandItem().getItem() instanceof DiyNullItem;
    }

    // ---- turning into tools ----

    static void pickBlockSwapsTools(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL, Items.SHEARS);
        player.getMainHandItem().set(DataComponents.CUSTOM_NAME, Component.literal("Toolbox"));
        pick(helper, player, Blocks.STONE);
        helper.assertTrue(holds(player, Items.IRON_PICKAXE) && vault.toolCount() == 3, "Stone gives the pickaxe itself");
        pick(helper, player, Blocks.OAK_LOG);
        helper.assertTrue(holds(player, Items.IRON_AXE) && vault.tool(0).is(Items.IRON_PICKAXE), "A log swaps to the axe");
        pick(helper, player, Blocks.DIRT);
        helper.assertTrue(holds(player, Items.IRON_SHOVEL), "Dirt swaps to the shovel");
        pick(helper, player, Blocks.WOOL.white());
        helper.assertTrue(holds(player, Items.SHEARS), "Wool swaps to the shears");
        pickAir(player);
        helper.assertTrue(holdsNull(player) && vault.toolCount() == 4, "The air turns it back with every tool stored");
        helper.assertTrue(player.getMainHandItem().getHoverName().getString().equals("Toolbox"), "It keeps its name");
        helper.assertTrue(!vault.tool(3).has(ModComponents.TOOL_FORM.get()), "Stored tools carry no mark");
        pickAir(player);
        helper.assertTrue(holdsNull(player), "The air does nothing more");
        helper.succeed();
    }

    static void theToolIsTheRealOne(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.IRON_PICKAXE);
        vault.tool(0).setDamageValue(7);
        vault.tool(0).set(DataComponents.CUSTOM_NAME, Component.literal("Old Faithful"));
        pick(helper, player, Blocks.STONE);
        ItemStack tool = player.getMainHandItem();
        helper.assertTrue(tool.getDamageValue() == 7 && tool.getHoverName().getString().equals("Old Faithful"), "It has the stored tool's wear and name");
        helper.assertTrue(player.gameMode.destroyBlock(helper.absolutePos(BLOCK)), "It digs");
        helper.assertTrue(tool.getDamageValue() == 8, "It wears");
        pick(helper, player, Blocks.STONE);
        helper.assertTrue(player.getMainHandItem().getDamageValue() == 8, "Picking for the same tool keeps it");
        pickAir(player);
        helper.assertTrue(vault.tool(0).getDamageValue() == 8, "The wear is stored");
        helper.succeed();
    }

    static void withoutAMatchPickBlockIsNormal(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        hold(helper, player, Items.IRON_PICKAXE);
        player.getInventory().setItem(4, new ItemStack(Items.WOOL.white()));
        pick(helper, player, Blocks.WOOL.white());
        helper.assertTrue(player.getInventory().getSelectedSlot() == 4, "Pick block selects the wool");
        helper.assertTrue(player.getInventory().getItem(0).getItem() instanceof DiyNullItem, "The DIYNull stays a Null");
        helper.succeed();
    }

    static void chosenBlocksComeFirst(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.IRON_PICKAXE, Items.BRUSH, Items.DIAMOND_PICKAXE);
        helper.assertTrue(ToolMatch.find(vault, Blocks.STONE.defaultBlockState()) == 2, "The faster pickaxe wins");
        helper.assertTrue(ToolMatch.find(vault, Blocks.HOPPER.defaultBlockState()) == 2, "A hopper is for pickaxes");
        vault.setBlock(1, 0, "minecraft:hopper");
        helper.assertTrue(ToolMatch.find(vault, Blocks.HOPPER.defaultBlockState()) == 1, "Until it is set for the brush");
        vault.setTool(1, new ItemStack(Items.SHEARS));
        helper.assertTrue(ToolMatch.find(vault, Blocks.HOPPER.defaultBlockState()) == 2, "Another tool in the slot starts afresh");
        vault.setTool(0, new ItemStack(Items.DIAMOND_PICKAXE));
        helper.assertTrue(ToolMatch.find(vault, Blocks.STONE.defaultBlockState()) == 0, "Between equals the first wins");
        helper.assertTrue(ToolMatch.find(vault, Blocks.BEDROCK.defaultBlockState()) != 1, "Shears are not for bedrock");
        helper.succeed();
    }

    static void wrenchesMatchTheirMod(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.IRON_PICKAXE);
        Item wrench = BuiltInRegistries.ITEM.getValue(WRENCH);
        vault.setTool(1, new ItemStack(wrench));
        var dock = dev.deepdaddyttv.deepnullreforged.registry.ModBlocks.DEEP_NULL_DOCK.get().defaultBlockState();
        helper.assertTrue(ToolMatch.isTool(new ItemStack(wrench)) && ToolMatch.find(vault, dock) == 1, "A block of the wrench's mod gives the wrench");
        helper.assertTrue(ToolMatch.find(vault, Blocks.STONE.defaultBlockState()) == 0, "Stone still gives the pickaxe");
        helper.succeed();
    }

    static void aWrenchIsNotADiggingTool(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, BuiltInRegistries.ITEM.getValue(FAST_WRENCH), Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL, Items.SHEARS);
        var dock = dev.deepdaddyttv.deepnullreforged.registry.ModBlocks.DEEP_NULL_DOCK.get().defaultBlockState();
        helper.assertTrue(ToolMatch.find(vault, dock) == 0, "Its own mod's block gives the wrench");
        helper.assertTrue(ToolMatch.find(vault, Blocks.STONE.defaultBlockState()) == 1, "Stone gives the pickaxe");
        helper.assertTrue(ToolMatch.find(vault, Blocks.OAK_LOG.defaultBlockState()) == 2, "A log gives the axe");
        helper.assertTrue(ToolMatch.find(vault, Blocks.DIRT.defaultBlockState()) == 3, "Dirt gives the shovel");
        helper.assertTrue(ToolMatch.find(vault, Blocks.WOOL.white().defaultBlockState()) == 4, "Wool gives the shears");
        helper.assertTrue(ToolMatch.find(vault, Blocks.GLASS.defaultBlockState()) == -1, "Glass gives nothing");
        helper.succeed();
    }

    static void rightClickAndScrollUseTheSelectedTool(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.IRON_PICKAXE, Items.IRON_AXE);
        DiyNullItem.cycle(player, true);
        helper.assertTrue(vault.selected() == 1, "Scrolling selects the next tool");
        DiyNullItem.cycle(player, true);
        helper.assertTrue(vault.selected() == 0, "It skips empty slots and wraps");
        DiyNullItem.cycle(player, false);
        player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
        helper.assertTrue(holds(player, Items.IRON_AXE) && DiyForms.isForm(player.getMainHandItem()), "Right-click turns into it");
        helper.succeed();
    }

    // ---- keeping things safe ----

    static void aBrokenToolLeavesTheNull(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.IRON_PICKAXE, Items.IRON_AXE);
        pick(helper, player, Blocks.STONE);
        ItemStack tool = player.getMainHandItem();
        tool.setDamageValue(tool.getMaxDamage() - 1);
        tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "The pickaxe breaks");
        tick(player);
        helper.assertTrue(holdsNull(player) && vault.toolCount() == 1, "The DIYNull is back with the other tool");
        pick(helper, player, Blocks.OAK_LOG);
        helper.assertTrue(holds(player, Items.IRON_AXE), "And works");
        helper.succeed();
    }

    static void awayFromThePlayerItIsTheNull(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.IRON_PICKAXE);
        pick(helper, player, Blocks.STONE);
        SimpleContainer chest = new SimpleContainer(27);
        player.containerMenu = ChestMenu.threeRows(1, player.getInventory(), chest);
        chest.setItem(5, player.getMainHandItem());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        tick(player);
        helper.assertTrue(chest.getItem(5).getItem() instanceof DiyNullItem && vault.toolCount() == 1, "In a chest it is the DIYNull");
        player.containerMenu = player.inventoryMenu;
        player.setItemInHand(InteractionHand.MAIN_HAND, chest.getItem(5));
        pick(helper, player, Blocks.STONE);
        player.drop(player.getMainHandItem().copy(), false, Prediction.SERVER_ONLY);
        var dropped = helper.getEntities(EntityTypes.ITEM, new BlockPos(1, 1, 1), 4.0D);
        helper.assertTrue(dropped.size() == 1 && dropped.getFirst().getItem().getItem() instanceof DiyNullItem && vault.toolCount() == 1, "Dropped it is the DIYNull");
        helper.succeed();
    }

    /** The furnace ticks before the player does, so it must not matter who comes first. */
    static void aFurnaceNeverBurnsTheNull(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.WOODEN_PICKAXE, Items.IRON_AXE);
        for (ContainerInput way : List.of(ContainerInput.QUICK_MOVE, ContainerInput.PICKUP, ContainerInput.SWAP)) {
            helper.setBlock(BLOCK, Blocks.AIR);
            player.containerMenu = player.inventoryMenu;
            pick(helper, player, Blocks.STONE);
            helper.assertTrue(holds(player, Items.WOODEN_PICKAXE), "It is a wooden pickaxe");
            helper.setBlock(BLOCK, Blocks.FURNACE);
            FurnaceBlockEntity furnace = helper.getBlockEntity(BLOCK, FurnaceBlockEntity.class);
            furnace.setItem(0, new ItemStack(Items.RAW_IRON, 8));
            var menu = furnace.createMenu(1, player.getInventory(), player);
            player.containerMenu = menu;
            int hand = 30 + player.getInventory().getSelectedSlot();
            if (way == ContainerInput.SWAP) {
                menu.clicked(1, player.getInventory().getSelectedSlot(), way, player);
            } else {
                menu.clicked(hand, 0, way, player);
                if (way == ContainerInput.PICKUP) {
                    menu.clicked(1, 0, way, player);
                }
            }
            menu.broadcastChanges();
            AbstractFurnaceBlockEntity.serverTick(helper.getLevel(), helper.absolutePos(BLOCK), helper.getBlockState(BLOCK), furnace);
            tick(player);
            ItemStack found = ItemStack.EMPTY;
            for (ItemStack stack : List.of(menu.getCarried(), furnace.getItem(1), menu.getSlot(hand).getItem())) {
                found = stack.isEmpty() ? found : stack;
            }
            for (int slot = 3; slot < 39 && found.isEmpty(); slot++) {
                found = menu.getSlot(slot).getItem();
            }
            helper.assertTrue(!found.isEmpty(), "The DIYNull is still there after " + way);
            menu.setCarried(ItemStack.EMPTY);
            furnace.clearContent();
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, DiyForms.toNull(helper.getLevel().getServer(), found));
            helper.assertTrue(holdsNull(player) && vault.toolCount() == 2, "With both tools after " + way);
        }
        player.containerMenu = player.inventoryMenu;
        helper.succeed();
    }

    static void theToolIsNoFuelOrIngredient(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        hold(helper, player, Items.WOODEN_PICKAXE);
        pick(helper, player, Blocks.STONE);
        ItemStack form = player.getMainHandItem();
        helper.assertTrue(new ItemStack(Items.WOODEN_PICKAXE).has(DataComponents.COOKING_FUEL), "A plain wooden pickaxe is still fuel");
        helper.assertTrue(!form.has(DataComponents.COOKING_FUEL), "The DIYNull is not");
        helper.assertTrue(!Inventory.isUsableForCrafting(form) && Inventory.isUsableForCrafting(new ItemStack(Items.WOODEN_PICKAXE)), "The recipe book leaves only the DIYNull alone");
        helper.setBlock(BLOCK, Blocks.FURNACE);
        FurnaceBlockEntity furnace = helper.getBlockEntity(BLOCK, FurnaceBlockEntity.class);
        ItemStack left = HopperBlockEntity.addItem(null, furnace, form.copy(), Direction.NORTH);
        helper.assertTrue(left.getCount() == 1 && furnace.getItem(1).isEmpty(), "A hopper can't push it into a furnace as fuel");
        DiyVault vault = DiyVaults.open(helper.getLevel().getServer(), DiyForms.toNull(helper.getLevel().getServer(), form));
        helper.assertTrue(ItemStack.matches(vault.tool(0), new ItemStack(Items.WOODEN_PICKAXE)), "Back in the DIYNull it is a plain wooden pickaxe");
        helper.succeed();
    }

    /** Clicks that arrive together must not reach the result before the tool has turned back. */
    static void workStationsNeverUseTheTool(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.IRON_PICKAXE, Items.IRON_AXE);
        var access = ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(BLOCK));
        List<AbstractContainerMenu> menus = List.of(new AnvilMenu(1, player.getInventory(), access), new GrindstoneMenu(1, player.getInventory(), access),
                new CraftingMenu(1, player.getInventory(), access), new EnchantmentMenu(1, player.getInventory(), access));
        for (AbstractContainerMenu menu : menus) {
            String name = menu.getClass().getSimpleName();
            player.containerMenu = player.inventoryMenu;
            pick(helper, player, Blocks.STONE);
            player.getMainHandItem().setDamageValue(50);
            player.containerMenu = menu;
            int input = menu instanceof CraftingMenu ? 1 : 0;
            menu.setCarried(player.getMainHandItem());
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            menu.clicked(input, 0, ContainerInput.PICKUP, player);
            menu.broadcastChanges();
            helper.assertTrue(menu.getSlot(input).getItem().getItem() instanceof DiyNullItem, "It turns back at once in " + name);
            player.setItemInHand(InteractionHand.MAIN_HAND, menu.getSlot(input).getItem().copy());
            menu.getSlot(input).set(ItemStack.EMPTY);
            helper.assertTrue(vault.toolCount() == 2, "With both tools from " + name);
        }
        player.containerMenu = player.inventoryMenu;
        helper.succeed();
    }

    static void aBlockThatTakesTheToolHoldsTheNull(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.WOODEN_PICKAXE);
        pick(helper, player, Blocks.STONE);
        helper.setBlock(BLOCK, Blocks.DECORATED_POT);
        BlockPos pos = helper.absolutePos(BLOCK);
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        helper.assertTrue(player.getMainHandItem().isEmpty(), "The pot takes it");
        helper.runAfterDelay(2, () -> {
            var pot = helper.getBlockEntity(BLOCK, DecoratedPotBlockEntity.class);
            helper.assertTrue(pot.getTheItem().getItem() instanceof DiyNullItem && vault.toolCount() == 1, "The pot holds the DIYNull");
            helper.succeed();
        });
    }

    static void copiesNeverStoreTwice(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.IRON_PICKAXE);
        pick(helper, player, Blocks.STONE);
        ItemStack copy = player.getMainHandItem().copy();
        pickAir(player);
        ItemStack diyNull = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, copy);
        pickAir(player);
        helper.assertTrue(holds(player, Items.IRON_PICKAXE) && !DiyForms.isForm(player.getMainHandItem()), "A copied tool is only a tool");
        helper.assertTrue(vault.toolCount() == 1, "The DIYNull holds one");
        helper.assertTrue(diyNull.get(ModComponents.DIY_LINK.get()).tools() == 1, "Its tooltip agrees");
        helper.succeed();
    }

    static void onlyToolsGoIn(GameTestHelper helper) {
        for (Item item : List.of(Items.IRON_PICKAXE, Items.SHEARS, Items.FLINT_AND_STEEL, Items.BRUSH, Items.IRON_SWORD, Items.FISHING_ROD, Items.SPYGLASS)) {
            helper.assertTrue(ToolMatch.isTool(new ItemStack(item)), "Fits: " + item);
        }
        for (Item item : List.of(Items.STONE, Items.IRON_CHESTPLATE, Items.WATER_BUCKET, Items.MILK_BUCKET, Items.POTION, Items.BUNDLE, Items.SHULKER_BOX,
                Items.ENCHANTED_BOOK, Items.TRIDENT, Items.SHIELD, Items.ELYTRA, Items.BED.red(), Items.MUSIC_DISC_CAT)) {
            helper.assertTrue(!ToolMatch.isTool(new ItemStack(item)), "Doesn't fit: " + item);
        }
        for (var nullItem : List.of(ModItems.DIY_NULLS, ModItems.DEX_NULLS, ModItems.DRIP_NULLS)) {
            helper.assertTrue(!ToolMatch.isTool(new ItemStack(nullItem.get(DeepNullTier.IRON).get())), "No Null in a DIYNull");
        }
        helper.succeed();
    }

    static void menuStoresSelectsAndTransforms(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.IRON_AXE);
        player.getInventory().setItem(12, new ItemStack(Items.IRON_PICKAXE));
        player.setShiftKeyDown(true);
        player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        DiyMenu menu = (DiyMenu) player.containerMenu;
        for (int slot = 0; slot < menu.slots.size(); slot++) {
            if (menu.slots.get(slot).container == player.getInventory() && menu.slots.get(slot).getContainerSlot() == 12) {
                menu.clicked(slot, 0, ContainerInput.QUICK_MOVE, player);
            }
        }
        helper.assertTrue(vault.tool(1).is(Items.IRON_PICKAXE) && vault.selected() == 1, "Shift-click stores the pickaxe and selects it");

        int block = DiyNullItem.slots(DeepNullTier.DIAMOND);
        menu.setCarried(new ItemStack(Items.HOPPER, 3));
        menu.clicked(block, 0, ContainerInput.PICKUP, player);
        helper.assertTrue(vault.block(1, 0).equals("minecraft:hopper") && menu.getCarried().getCount() == 3, "A block is noted, not taken");
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(block, 0, ContainerInput.QUICK_MOVE, player);
        helper.assertTrue(vault.block(1, 0).isEmpty() && menu.getCarried().isEmpty() && player.getInventory().countItem(Items.HOPPER) == 0, "Removing it gives nothing");
        menu.clicked(block, 0, ContainerInput.THROW, player);
        menu.clicked(block, 0, ContainerInput.CLONE, player);

        menu.clickMenuButton(player, DiyMenu.BUTTON_SELECT);
        helper.assertTrue(menu.selected() == 0 && menu.selectedTool().is(Items.IRON_AXE), "Selecting works");
        menu.clickMenuButton(player, menu.on(DiyMenu.BUTTON_TRANSFORM));
        helper.assertTrue(holds(player, Items.IRON_AXE) && player.containerMenu == player.inventoryMenu, "Transform closes the screen with the axe in hand");
        helper.assertTrue(!menu.stillValid(player), "The old screen is no longer valid");
        helper.succeed();
    }

    static void contentsSurviveSavingAndUnknownItems(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DiyVault vault = hold(helper, player, Items.IRON_PICKAXE, Items.IRON_AXE, Items.SHEARS);
        vault.setBlock(0, 1, "removedmod:machine");
        pick(helper, player, Blocks.STONE);
        ItemStack form = player.getMainHandItem();
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        ItemStack loadedForm = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, form).getOrThrow()).getOrThrow();
        helper.assertTrue(ItemStack.matches(form, loadedForm), "The tool keeps its mark");
        pickAir(player);
        String saved = DiyVault.CODEC.encodeStart(ops, vault).getOrThrow().toString().replace("minecraft:iron_axe", "removedmod:wrench");
        DiyVault loaded = DiyVault.CODEC.parse(ops, com.google.gson.JsonParser.parseString(saved)).getOrThrow();
        helper.assertTrue(loaded.tool(0).is(Items.IRON_PICKAXE) && loaded.tool(2).is(Items.SHEARS) && loaded.block(0, 1).equals("removedmod:machine"), "Everything readable loads");
        helper.assertTrue(DiyVault.CODEC.encodeStart(ops, loaded).getOrThrow().toString().contains("\"id\":\"removedmod:wrench\""), "A tool from a removed mod is kept for when it returns");
        helper.succeed();
    }

    static void tierUpgradeKeepsTools(GameTestHelper helper) {
        ItemStack stack = new ItemStack(ModItems.DIY_NULLS.get(DeepNullTier.REDSTONE).get());
        DiyVault vault = DiyVaults.open(helper.getLevel().getServer(), stack);
        vault.setTool(0, new ItemStack(Items.SHEARS));
        ItemStack panel = new ItemStack(dev.deepdaddyttv.deepnullreforged.registry.ModItems.LAPIS_PANEL.get());
        ItemStack copper = new ItemStack(Items.COPPER_INGOT);
        CraftingInput input = CraftingInput.of(3, 3, List.of(copper, panel, copper, panel, stack, panel, copper, panel, copper));
        ItemStack result = helper.getLevel().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .orElseThrow().value().assemble(input);
        helper.assertTrue(result.is(ModItems.DIY_NULLS.get(DeepNullTier.LAPIS).get()), "It becomes the next tier");
        DiyLink link = result.get(ModComponents.DIY_LINK.get());
        helper.assertTrue(link != null && link.id().equals(vault.id()), "With the same tools");
        helper.succeed();
    }
}
