package dev.deepdaddyttv.nullexpansion.gametest;

import com.mojang.serialization.JsonOps;
import dev.deepdaddyttv.deepnullreforged.block.DockSideMode;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlocks;
import dev.deepdaddyttv.nullexpansion.depot.DepotMenu;
import dev.deepdaddyttv.nullexpansion.depot.DepotNullItem;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.menu.UpgradeMenu;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.shelf.Shelf;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class DepotNullGameTests {
    private static final BlockPos DOCK = new BlockPos(1, 1, 1);

    private DepotNullGameTests() {
    }

    private static ItemStack depot(DeepNullTier tier) {
        return new ItemStack(ModItems.DEPOT_NULLS.get(tier).get());
    }

    private static ShelfVault vault(GameTestHelper helper, ItemStack stack) {
        return ShelfVaults.open(helper.getLevel().getServer(), stack);
    }

    private static boolean takes(GameTestHelper helper, ItemStack depot, ItemStack stack) {
        return ((DepotNullItem) depot.getItem()).accepts(vault(helper, depot), ItemVariant.of(stack));
    }

    private static int count(ShelfVault vault, Item item) {
        return vault.shelf().entries().stream().filter(entry -> entry.item().is(item)).mapToInt(Shelf.Entry::count).sum();
    }

    private static DeepNullDockBlockEntity dock(GameTestHelper helper, ItemStack stack) {
        helper.setBlock(DOCK, ModBlocks.DEEP_NULL_DOCK.get());
        var dock = (DeepNullDockBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(DOCK));
        dock.setStoredDeepNull(stack);
        return dock;
    }

    /** A DepotNull in the main hand with its list open. */
    private static DepotMenu open(ServerPlayer player, ItemStack depot, DepotMenu.View view) {
        player.setItemInHand(InteractionHand.MAIN_HAND, depot);
        DepotMenu.open(player, new NullPlace.Held(player, player.getInventory().getSelectedSlot()), view);
        player.containerMenu.broadcastChanges();
        return (DepotMenu) player.containerMenu;
    }

    static void onlyGearGoesIn(GameTestHelper helper) {
        ItemStack depot = depot(DeepNullTier.REDSTONE);
        for (Item item : List.of(Items.IRON_SWORD, Items.DIAMOND_CHESTPLATE, Items.BOW, Items.SADDLE, Items.IRON_HORSE_ARMOR, Items.TOTEM_OF_UNDYING, Items.BUNDLE)) {
            helper.assertTrue(takes(helper, depot, new ItemStack(item)), "It takes " + item);
        }
        for (Item item : List.of(Items.STONE, Items.ENDER_PEARL, Items.ENCHANTED_BOOK, Items.WRITABLE_BOOK, Items.WRITTEN_BOOK, Items.BOOK, Items.SHULKER_BOX, depot.getItem(),
                dev.deepdaddyttv.deepnullreforged.registry.ModItems.REDSTONE_DEEP_NULL.get())) {
            helper.assertFalse(takes(helper, depot, new ItemStack(item)), "It leaves out " + item);
        }
        for (Item item : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION)) {
            helper.assertFalse(takes(helper, depot, PotionContents.createItemStack(item, Potions.HEALING)), "It leaves out " + item);
        }
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new net.minecraft.world.item.component.BundleContents(List.of(new net.minecraft.world.item.ItemStackTemplate(Items.STONE))));
        helper.assertFalse(takes(helper, depot, bundle), "It leaves out a filled bundle");
        helper.succeed();
    }

    static void theConfigAddsAndBlocksItems(GameTestHelper helper) {
        ItemStack depot = depot(DeepNullTier.REDSTONE);
        ShelfVault vault = vault(helper, depot);
        try {
            NullExpansionConfig.DEPOT_ACCEPT.set(List.of("minecraft:ender_pearl", "#minecraft:planks", "minecraft:shulker_box", "not an id"));
            NullExpansionConfig.DEPOT_BLOCK.set(List.of("#minecraft:swords", "minecraft:oak_planks"));
            helper.assertTrue(takes(helper, depot, new ItemStack(Items.ENDER_PEARL)) && takes(helper, depot, new ItemStack(Items.BIRCH_PLANKS)), "Listed items and tags go in");
            helper.assertFalse(takes(helper, depot, new ItemStack(Items.IRON_SWORD)) || takes(helper, depot, new ItemStack(Items.OAK_PLANKS)), "Blocked items stay out");
            helper.assertFalse(takes(helper, depot, new ItemStack(Items.SHULKER_BOX)), "Shulker boxes never go in");
            vault.upgrades().set(NullUpgrade.FILTER, new ItemStack(dev.deepdaddyttv.deepnullreforged.registry.ModItems.FILTER_UPGRADE.get()));
            vault.allowed().set(0, new ItemStack(Items.IRON_SWORD));
            helper.assertFalse(takes(helper, depot, new ItemStack(Items.IRON_SWORD)), "A filter can't get around the config");
        } finally {
            NullExpansionConfig.DEPOT_ACCEPT.set(List.of());
            NullExpansionConfig.DEPOT_BLOCK.set(List.of());
        }
        helper.succeed();
    }

    static void theFilterUpgradeAddsAndBlocksItems(GameTestHelper helper) {
        ServerPlayer player = SharedGameTests.player(helper, "Depot");
        ItemStack depot = depot(DeepNullTier.IRON);
        Item upgrade = dev.deepdaddyttv.deepnullreforged.registry.ModItems.FILTER_UPGRADE.get();
        open(player, depot, DepotMenu.View.ITEMS).act(player, NullMenu.Action.OPEN_UPGRADES, 0);
        UpgradeMenu upgrades = (UpgradeMenu) player.containerMenu;
        helper.assertFalse(upgrades.clickMenuButton(player, UpgradeMenu.BUTTON_LISTS), "No lists without the upgrade");
        upgrades.setCarried(new ItemStack(upgrade));
        upgrades.clicked(0, 0, ContainerInput.PICKUP, player);
        helper.assertTrue(upgrades.getCarried().isEmpty() && upgrades.clickMenuButton(player, UpgradeMenu.BUTTON_LISTS), "The upgrade opens the lists");
        DepotMenu menu = (DepotMenu) player.containerMenu;
        menu.setCarried(new ItemStack(Items.ENDER_PEARL, 16));
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        helper.assertValueEqual(menu.getCarried().getCount(), 16, "The filter only notes the item");
        menu.setCarried(new ItemStack(Items.WOODEN_SWORD));
        menu.clicked(ShelfVault.FILTER_SLOTS, 0, ContainerInput.PICKUP, player);
        menu.clicked(ShelfVault.FILTER_SLOTS, 0, ContainerInput.QUICK_MOVE, player);
        menu.clicked(ShelfVault.FILTER_SLOTS, 0, ContainerInput.SWAP, player);
        helper.assertValueEqual(player.getInventory().countItem(Items.WOODEN_SWORD), 0, "Listed items can't be taken");
        helper.assertTrue(takes(helper, depot, new ItemStack(Items.ENDER_PEARL)), "Allowed adds an item");
        helper.assertFalse(takes(helper, depot, new ItemStack(Items.WOODEN_SWORD)), "Blocked keeps one out");
        vault(helper, depot).upgrades().set(NullUpgrade.FILTER, ItemStack.EMPTY);
        helper.assertFalse(takes(helper, depot, new ItemStack(Items.ENDER_PEARL)), "Without the upgrade the lists do nothing");
        helper.assertTrue(takes(helper, depot, new ItemStack(Items.WOODEN_SWORD)), "Without the upgrade nothing is blocked");
        helper.succeed();
    }

    static void theListTakesAndGives(GameTestHelper helper) {
        ServerPlayer player = SharedGameTests.player(helper, "Depot");
        ItemStack depot = depot(DeepNullTier.REDSTONE);
        DepotMenu menu = open(player, depot, DepotMenu.View.ITEMS);
        ShelfVault vault = vault(helper, depot);
        int capacity = NullExpansionConfig.DEPOT_CAPACITY.of(DeepNullTier.REDSTONE);
        for (int i = 0; i < capacity - 1; i++) {
            menu.setCarried(new ItemStack(Items.IRON_SWORD));
            menu.click(-1, ShelfMenu.Click.PICKUP);
            helper.assertTrue(menu.getCarried().isEmpty(), "Sword " + i + " went in");
        }
        ItemStack worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(7);
        player.getInventory().setItem(9, worn);
        player.getInventory().setItem(10, new ItemStack(Items.BOW));
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        helper.assertTrue(player.getInventory().getItem(9).isEmpty() && vault.shelf().kinds() == 2, "A worn sword is a kind of its own");
        menu.clicked(1, 0, ContainerInput.QUICK_MOVE, player);
        helper.assertTrue(player.getInventory().getItem(10).is(Items.BOW) && vault.shelf().total() == capacity, "Nothing goes past the limit");
        menu.broadcastChanges();
        helper.assertTrue(menu.views().size() == 2 && menu.total() == capacity, "The screen shows both kinds");

        int wornId = vault.shelf().entry(ItemVariant.of(new ItemStack(Items.IRON_SWORD))).id();
        menu.click(wornId, ShelfMenu.Click.QUICK_MOVE);
        helper.assertValueEqual(player.getInventory().countItem(Items.IRON_SWORD), 1, "Shift-click takes one sword");
        menu.click(wornId, ShelfMenu.Click.PICKUP);
        helper.assertTrue(menu.getCarried().is(Items.IRON_SWORD) && menu.getCarried().getCount() == 1, "Click takes one sword");
        menu.setCarried(ItemStack.EMPTY);
        for (int i = 0; i < player.getInventory().getNonEquipmentItems().size(); i++) {
            if (player.getInventory().getItem(i).isEmpty()) {
                player.getInventory().setItem(i, new ItemStack(Items.STONE));
            }
        }
        int before = vault.shelf().total();
        menu.click(wornId, ShelfMenu.Click.QUICK_MOVE);
        helper.assertValueEqual(vault.shelf().total(), before, "A full inventory takes nothing");
        menu.click(12345, ShelfMenu.Click.PICKUP);
        helper.assertTrue(menu.getCarried().isEmpty() && vault.shelf().total() == before, "An unknown entry gives nothing");

        ItemStack other = depot(DeepNullTier.REDSTONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, other);
        menu.click(wornId, ShelfMenu.Click.PICKUP);
        helper.assertTrue(menu.getCarried().isEmpty() && !menu.stillValid(player), "The screen of a Null that is gone gives nothing");
        helper.succeed();
    }

    static void theHeldNullStaysPut(GameTestHelper helper) {
        ServerPlayer player = SharedGameTests.player(helper, "Depot");
        ItemStack depot = depot(DeepNullTier.REDSTONE);
        DepotMenu menu = open(player, depot, DepotMenu.View.ITEMS);
        int slot = 27 + player.getInventory().getSelectedSlot();
        menu.clicked(slot, 0, ContainerInput.PICKUP, player);
        menu.clicked(slot, 0, ContainerInput.QUICK_MOVE, player);
        helper.assertTrue(menu.getCarried().isEmpty() && player.getMainHandItem() == depot, "The open DepotNull can't be moved");
        helper.succeed();
    }

    /** Hoppers fill a docked DepotNull and empty it again, and leave what it doesn't take. */
    static void hoppersUseADockedDepot(GameTestHelper helper) {
        var dock = dock(helper, depot(DeepNullTier.DIAMOND));
        helper.setBlock(DOCK.above(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        helper.setBlock(DOCK.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        var in = (HopperBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(DOCK.above()));
        var out = (HopperBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(DOCK.below()));
        in.setItem(0, new ItemStack(Items.IRON_SWORD));
        in.setItem(1, new ItemStack(Items.STONE, 4));
        helper.succeedWhen(() -> {
            helper.assertTrue(out.countItem(Items.IRON_SWORD) == 1, "The sword went through the dock");
            helper.assertTrue(in.countItem(Items.STONE) == 4 && in.countItem(Items.IRON_SWORD) == 0, "The stone stayed");
            helper.assertValueEqual(vault(helper, dock.getStoredDeepNull()).shelf().total(), 0, "Nothing was copied");
        });
    }

    static void pipesCanChangeTheirMind(GameTestHelper helper) {
        var dock = dock(helper, depot(DeepNullTier.REDSTONE));
        var level = helper.getLevel();
        SlottedStorage<ItemVariant> pipe = (SlottedStorage<ItemVariant>) ItemStorage.SIDED.find(level, dock.getBlockPos(), Direction.UP);
        ShelfVault vault = vault(helper, dock.getStoredDeepNull());
        ItemVariant sword = ItemVariant.of(Items.IRON_SWORD);
        ItemVariant bow = ItemVariant.of(Items.BOW);
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertValueEqual(pipe.insert(sword, 100, transaction), 64L, "Only what fits goes in");
        }
        helper.assertTrue(vault.shelf().total() == 0 && vault.shelf().kinds() == 0, "A cancelled insert leaves nothing");
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertValueEqual(pipe.getSlot(0).insert(sword, 5, transaction), 5L, "Into the empty slot");
            helper.assertValueEqual(pipe.getSlot(1).insert(bow, 2, transaction), 2L, "Into the next one");
            try (Transaction inner = transaction.openNested()) {
                helper.assertValueEqual(pipe.getSlot(0).extract(sword, 9, inner), 5L, "All swords out");
                helper.assertTrue(pipe.getSlot(1).getResource().equals(bow), "The slots don't move meanwhile");
            }
            transaction.commit();
        }
        helper.assertTrue(count(vault, Items.IRON_SWORD) == 5 && count(vault, Items.BOW) == 2, "Only the outer change stays");
        try (Transaction transaction = Transaction.openOuter()) {
            pipe.extract(sword, 5, transaction);
            transaction.commit();
        }
        helper.assertTrue(vault.shelf().kinds() == 1 && pipe.getSlotCount() == 2, "An empty kind disappears");
        dock.setSideMode(Direction.UP, DockSideMode.BLOCKED);
        helper.assertTrue(pipe.getSlotCount() == 0 && (SlottedStorage<ItemVariant>) ItemStorage.SIDED.find(level, dock.getBlockPos(), Direction.UP) == null, "A blocked side gives nothing");
        dock.setSideMode(Direction.UP, DockSideMode.NEUTRAL);
        dock.removeStoredDeepNull();
        helper.assertValueEqual(pipe.getSlotCount(), 0, "A Null that left the dock can't be reached");
        helper.succeed();
    }

    static void dockSidesPushAndPull(GameTestHelper helper) {
        var dock = dock(helper, depot(DeepNullTier.DIAMOND));
        helper.setBlock(DOCK.north(), Blocks.CHEST);
        helper.setBlock(DOCK.south(), Blocks.CHEST);
        var from = (ChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(DOCK.north()));
        var to = (ChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(DOCK.south()));
        from.setItem(3, new ItemStack(Items.IRON_SWORD));
        from.setItem(4, new ItemStack(Items.STONE, 3));
        dock.setSideMode(Direction.NORTH, DockSideMode.PULL);
        dock.setSideMode(Direction.SOUTH, DockSideMode.PUSH);
        helper.succeedWhen(() -> {
            helper.assertTrue(to.countItem(Items.IRON_SWORD) == 1 && from.countItem(Items.IRON_SWORD) == 0, "The sword was pulled in and pushed out");
            helper.assertValueEqual(from.countItem(Items.STONE), 3, "The stone stayed");
        });
    }

    static void aDockTakesTheFilterUpgrade(GameTestHelper helper) {
        ServerPlayer player = SharedGameTests.player(helper, "Depot");
        ItemStack upgrade = new ItemStack(dev.deepdaddyttv.deepnullreforged.registry.ModItems.FILTER_UPGRADE.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, upgrade);
        player.setShiftKeyDown(true);
        for (DeepNullTier tier : List.of(DeepNullTier.LAPIS, DeepNullTier.IRON)) {
            var dock = dock(helper, depot(tier));
            dock.getStoredDeepNull().getItem();
            ((DepotNullItem) dock.getStoredDeepNull().getItem()).useItemOnDocked(player, InteractionHand.MAIN_HAND, upgrade, dock);
            helper.assertTrue(vault(helper, dock.getStoredDeepNull()).upgrades().get(NullUpgrade.FILTER).isEmpty() == (tier == DeepNullTier.LAPIS), "Filters start at Iron: " + tier);
        }
        helper.assertValueEqual(upgrade.getCount(), 1, "One upgrade was used");
        helper.succeed();
    }

    static void contentsSurviveSavingAndUnknownItems(GameTestHelper helper) {
        ItemStack depot = depot(DeepNullTier.EMERALD);
        ShelfVault vault = vault(helper, depot);
        ItemStack worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(7);
        vault.shelf().add(ItemVariant.of(worn), 300);
        vault.shelf().add(ItemVariant.of(Items.BOW), 2);
        vault.select(vault.shelf().entry(ItemVariant.of(Items.BOW)).id());
        vault.blocked().set(3, new ItemStack(Items.STONE));
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var json = ShelfVault.CODEC.encodeStart(ops, vault).getOrThrow().getAsJsonObject();
        var gone = json.getAsJsonArray("items").get(0).deepCopy();
        gone.getAsJsonObject().getAsJsonObject("item").addProperty("id", "missing_mod:hammer");
        json.getAsJsonArray("items").add(gone);
        ShelfVault read = ShelfVault.CODEC.parse(ops, json).getOrThrow();
        helper.assertTrue(read.shelf().count(ItemVariant.of(worn)) == 300 && read.shelf().total() == 302, "The items are back");
        helper.assertTrue(read.selected().item().isOf(Items.BOW) && read.blocked().get(3).is(Items.STONE), "The selection and filter are back");
        helper.assertTrue(ShelfVault.CODEC.encodeStart(ops, read).getOrThrow().toString().contains("missing_mod:hammer"), "The item of the missing mod is kept");
        helper.succeed();
    }

    /** Clicks on a dock open the screen, and a player who looks at it sees what a hopper brings. */
    static void aDockedScreenFollowsTheContents(GameTestHelper helper) {
        ServerPlayer player = SharedGameTests.player(helper, "Depot");
        var dock = dock(helper, depot(DeepNullTier.DIAMOND));
        player.gameMode.useItemOn(player, helper.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(dock.getBlockPos()), Direction.UP, dock.getBlockPos(), false));
        DepotMenu menu = (DepotMenu) player.containerMenu;
        menu.broadcastChanges();
        SlottedStorage<ItemVariant> pipe = (SlottedStorage<ItemVariant>) ItemStorage.SIDED.find(helper.getLevel(), dock.getBlockPos(), Direction.UP);
        try (Transaction transaction = Transaction.openOuter()) {
            pipe.insert(ItemVariant.of(Items.BOW), 3, transaction);
            transaction.commit();
        }
        menu.broadcastChanges();
        helper.assertTrue(menu.stillValid(player) && menu.total() == 3, "The open screen shows the new items");
        dock.removeStoredDeepNull();
        helper.assertFalse(menu.stillValid(player), "It closes when the Null is taken");
        helper.succeed();
    }

    static void twoPlayersCantTakeTheSameItem(GameTestHelper helper) {
        var dock = dock(helper, depot(DeepNullTier.DIAMOND));
        ServerPlayer one = SharedGameTests.player(helper, "One");
        ServerPlayer two = SharedGameTests.player(helper, "Two");
        for (ServerPlayer player : List.of(one, two)) {
            player.gameMode.useItemOn(player, helper.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(dock.getBlockPos()), Direction.UP, dock.getBlockPos(), false));
        }
        DepotMenu first = (DepotMenu) one.containerMenu;
        DepotMenu second = (DepotMenu) two.containerMenu;
        first.setCarried(new ItemStack(Items.BOW));
        first.click(-1, ShelfMenu.Click.PICKUP);
        second.broadcastChanges();
        int id = second.views().iterator().next().id();
        second.click(id, ShelfMenu.Click.PICKUP);
        first.click(id, ShelfMenu.Click.PICKUP);
        first.click(id, ShelfMenu.Click.QUICK_MOVE);
        helper.assertTrue(second.getCarried().is(Items.BOW), "The first click gets it");
        helper.assertTrue(first.getCarried().isEmpty() && one.getInventory().countItem(Items.BOW) == 0, "The second gets nothing");
        helper.succeed();
    }
}
