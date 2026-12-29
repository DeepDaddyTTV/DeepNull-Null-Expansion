package dev.deepdaddyttv.nullexpansion.gametest;

import com.mojang.serialization.JsonOps;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlocks;
import dev.deepdaddyttv.nullexpansion.desk.DeskMenu;
import dev.deepdaddyttv.nullexpansion.drain.PlayerXp;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfNullItem;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameType;


final class DeskNullGameTests {
    private DeskNullGameTests() {
    }

    private static ItemStack desk(DeepNullTier tier) {
        return new ItemStack(ModItems.DESK_NULLS.get(tier).get());
    }

    private static Holder<Enchantment> enchantment(GameTestHelper helper, ResourceKey<Enchantment> key) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    private static ItemStack book(GameTestHelper helper, ResourceKey<Enchantment> key, int level) {
        return EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment(helper, key), level));
    }

    private static int count(GameTestHelper helper, ShelfVault vault, ResourceKey<Enchantment> key) {
        return vault.shelf().count(ItemVariant.of(book(helper, key, 1)));
    }

    private static ShelfVault vault(GameTestHelper helper, ItemStack stack) {
        return ShelfVaults.open(helper.getLevel().getServer(), stack);
    }

    private static void store(ItemStack desk, ShelfVault vault, ItemStack books) {
        ((ShelfNullItem) desk.getItem()).store(vault, books, books.getCount());
    }

    private static ServerPlayer opened(GameTestHelper helper, ItemStack desk) {
        ServerPlayer player = SharedGameTests.player(helper, "Desk");
        player.setItemInHand(InteractionHand.MAIN_HAND, desk);
        desk.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        return player;
    }

    private static void click(GameTestHelper helper, DeskMenu menu, ShelfVault vault, ResourceKey<Enchantment> key, ShelfMenu.Click click) {
        menu.click(vault.shelf().entry(ItemVariant.of(book(helper, key, 1))).id(), click);
        menu.broadcastChanges();
    }

    static void goldStoresWholeBooks(GameTestHelper helper) {
        ItemStack desk = desk(DeepNullTier.REDSTONE);
        ServerPlayer player = opened(helper, desk);
        ShelfVault vault = vault(helper, desk);
        DeskMenu menu = (DeskMenu) player.containerMenu;
        helper.assertFalse(menu.makesBooks(), "Redstone makes no books");
        player.getInventory().setItem(9, book(helper, Enchantments.SHARPNESS, 3));
        player.getInventory().setItem(10, book(helper, Enchantments.SHARPNESS, 3));
        player.getInventory().setItem(11, new ItemStack(Items.BOOK, 3));
        for (int i = 0; i < 3; i++) {
            menu.quickMoveStack(player, i);
        }
        ItemVariant kind = ItemVariant.of(book(helper, Enchantments.SHARPNESS, 3));
        helper.assertTrue(vault.shelf().count(kind) == 2 && vault.shelf().kinds() == 1, "Equal books share a row and stay what they are");
        helper.assertValueEqual(player.getInventory().countItem(Items.BOOK), 3, "Plain books stay out");
        menu.click(vault.shelf().entry(kind).id(), ShelfMenu.Click.QUICK_MOVE);
        helper.assertValueEqual(player.getInventory().countItem(Items.ENCHANTED_BOOK), 1, "The same book comes out");
        store(desk, vault, book(helper, Enchantments.MENDING, 1).copyWithCount(100));
        helper.assertValueEqual(vault.shelf().total(), 64, "Its room counts all books");
        helper.succeed();
    }

    static void diamondCountsEnchantments(GameTestHelper helper) {
        ItemStack desk = desk(DeepNullTier.DIAMOND);
        ShelfVault vault = vault(helper, desk);
        ItemStack both = book(helper, Enchantments.SHARPNESS, 5);
        both.set(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS, with(helper, 5, 2));
        store(desk, vault, both);
        store(desk, vault, book(helper, Enchantments.SHARPNESS, 1));
        helper.assertValueEqual(count(helper, vault, Enchantments.SHARPNESS), 17, "V counts as 16");
        helper.assertValueEqual(count(helper, vault, Enchantments.UNBREAKING), 2, "II counts as 2");
        ServerPlayer player = opened(helper, desk);
        helper.assertValueEqual(player.containerMenu.getSlot(0).getItem().getCount(), 2, "Each left its plain book");
        helper.succeed();
    }

    private static ItemEnchantments with(GameTestHelper helper, int sharpness, int unbreaking) {
        ItemEnchantments.Mutable enchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        enchantments.set(enchantment(helper, Enchantments.SHARPNESS), sharpness);
        enchantments.set(enchantment(helper, Enchantments.UNBREAKING), unbreaking);
        return enchantments.toImmutable();
    }

    static void withdrawMakesTheChosenBook(GameTestHelper helper) {
        ItemStack desk = desk(DeepNullTier.DIAMOND);
        ShelfVault vault = vault(helper, desk);
        store(desk, vault, book(helper, Enchantments.SHARPNESS, 5));
        store(desk, vault, book(helper, Enchantments.SHARPNESS, 5));
        store(desk, vault, book(helper, Enchantments.UNBREAKING, 3));
        ServerPlayer player = opened(helper, desk);
        DeskMenu menu = (DeskMenu) player.containerMenu;
        menu.broadcastChanges();
        helper.assertFalse(menu.clickMenuButton(player, menu.on(DeskMenu.BUTTON_WITHDRAW)), "Nothing is chosen");
        click(helper, menu, vault, Enchantments.SHARPNESS, ShelfMenu.Click.SELECT);
        click(helper, menu, vault, Enchantments.UNBREAKING, ShelfMenu.Click.SELECT);
        helper.assertTrue(menu.choices().size() == 2 && menu.choices().getFirst().level() == 6, "The highest level comes first: two of V make VI");
        click(helper, menu, vault, Enchantments.SHARPNESS, ShelfMenu.Click.RAISE);
        helper.assertValueEqual(menu.choices().getFirst().level(), 6, "No more than the books make");
        click(helper, menu, vault, Enchantments.UNBREAKING, ShelfMenu.Click.LOWER);
        helper.assertFalse(menu.clickMenuButton(player, menu.on(DeskMenu.BUTTON_WITHDRAW)), "It needs XP");
        helper.assertTrue(count(helper, vault, Enchantments.SHARPNESS) == 32 && !menu.getSlot(1).hasItem(), "Nothing was used");
        player.setExperienceLevels(40);
        long before = PlayerXp.points(player);
        long cost = menu.cost();
        helper.assertTrue(cost > 0 && menu.clickMenuButton(player, menu.on(DeskMenu.BUTTON_WITHDRAW)), "Now it works");
        helper.assertValueEqual(before - PlayerXp.points(player), cost, "It costs what the screen says");
        helper.assertTrue(menu.getSlot(1).getItem().get(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS).equals(with(helper, 6, 2)), "Sharpness VI and Unbreaking II");
        helper.assertTrue(count(helper, vault, Enchantments.SHARPNESS) == 0 && count(helper, vault, Enchantments.UNBREAKING) == 2, "Those books are used");
        helper.assertValueEqual(menu.getSlot(0).getItem().getCount(), 2, "So is one plain book");
        helper.assertTrue(menu.quickMoveStack(player, 1).isEmpty() && player.getInventory().countItem(Items.ENCHANTED_BOOK) == 1 && !menu.getSlot(1).hasItem(), "It is taken once");
        helper.succeed();
    }

    static void clashingEnchantmentsAreRefused(GameTestHelper helper) {
        ItemStack desk = desk(DeepNullTier.DIAMOND);
        ShelfVault vault = vault(helper, desk);
        store(desk, vault, book(helper, Enchantments.SHARPNESS, 1));
        store(desk, vault, book(helper, Enchantments.SMITE, 1));
        store(desk, vault, book(helper, Enchantments.MENDING, 1).copyWithCount(8));
        ServerPlayer player = opened(helper, desk);
        DeskMenu menu = (DeskMenu) player.containerMenu;
        click(helper, menu, vault, Enchantments.SHARPNESS, ShelfMenu.Click.SELECT);
        click(helper, menu, vault, Enchantments.SMITE, ShelfMenu.Click.SELECT);
        helper.assertValueEqual(menu.choices().size(), 1, "Smite doesn't go with Sharpness");
        click(helper, menu, vault, Enchantments.SHARPNESS, ShelfMenu.Click.LOWER);
        helper.assertTrue(menu.choices().isEmpty(), "Lowering level I takes it off");
        click(helper, menu, vault, Enchantments.SMITE, ShelfMenu.Click.SELECT);
        click(helper, menu, vault, Enchantments.MENDING, ShelfMenu.Click.SELECT);
        helper.assertTrue(menu.choices().size() == 2 && menu.choices().get(1).level() == 1, "Mending has one level, whatever is stored");
        helper.succeed();
    }

    static void depositsAlwaysReturnTheirPlainBook(GameTestHelper helper) {
        ItemStack desk = desk(DeepNullTier.DIAMOND);
        ShelfVault vault = vault(helper, desk);
        store(desk, vault, new ItemStack(Items.BOOK, 1500));
        ServerPlayer player = opened(helper, desk);
        DeskMenu menu = (DeskMenu) player.containerMenu;
        helper.assertValueEqual(menu.getSlot(0).getItem().getCount(), 1024, "Diamond holds 1,024");
        player.getInventory().setItem(9, book(helper, Enchantments.SHARPNESS, 1));
        menu.quickMoveStack(player, 2);
        helper.assertTrue(count(helper, vault, Enchantments.SHARPNESS) == 1 && player.getInventory().countItem(Items.BOOK) == 1, "Full: the emptied book is handed back");
        // Put in the plain book slot, an enchanted book is stored too.
        menu.setCarried(book(helper, Enchantments.SHARPNESS, 1));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(menu.getCarried().isEmpty() && count(helper, vault, Enchantments.SHARPNESS) == 2 && player.getInventory().countItem(Items.BOOK) == 2, "The book slot takes enchanted books apart");
        helper.succeed();
    }

    static void thePlainBookSlotGivesStacks(GameTestHelper helper) {
        ItemStack desk = desk(DeepNullTier.EMERALD);
        store(desk, vault(helper, desk), new ItemStack(Items.BOOK, 1000));
        ServerPlayer player = opened(helper, desk);
        DeskMenu menu = (DeskMenu) player.containerMenu;
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(menu.getCarried().getCount() == 64 && menu.getSlot(0).getItem().getCount() == 936, "A click takes a stack");
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(menu.getCarried().isEmpty() && menu.getSlot(0).getItem().getCount() == 1000, "And puts it back");
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        int moved = player.getInventory().countItem(Items.BOOK);
        helper.assertTrue(moved > 0 && moved % 64 == 0 && menu.getSlot(0).getItem().getCount() == 1000 - moved, "Shift-click moves stacks");
        int held = menu.getSlot(0).getItem().getCount();
        menu.clicked(0, 5, ClickType.SWAP, player);
        menu.clicked(0, 1, ClickType.THROW, player);
        menu.clicked(0, 0, ClickType.THROW, player);
        helper.assertValueEqual(menu.getSlot(0).getItem().getCount(), held - 1, "Only a single book is thrown");
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            helper.assertTrue(stack.getCount() <= 64, "No oversized stacks");
        }
        helper.succeed();
    }

    static void draggingOverTheBookSlotLosesNothing(GameTestHelper helper) {
        ItemStack desk = desk(DeepNullTier.DIAMOND);
        store(desk, vault(helper, desk), new ItemStack(Items.BOOK, 200));
        ServerPlayer player = opened(helper, desk);
        DeskMenu menu = (DeskMenu) player.containerMenu;
        menu.setCarried(new ItemStack(Items.BOOK, 40));
        menu.clicked(-999, 0, ClickType.QUICK_CRAFT, player);
        menu.clicked(0, 1, ClickType.QUICK_CRAFT, player);
        menu.clicked(4, 1, ClickType.QUICK_CRAFT, player);
        menu.clicked(-999, 2, ClickType.QUICK_CRAFT, player);
        int all = menu.getCarried().getCount() + menu.getSlot(0).getItem().getCount() + player.getInventory().countItem(Items.BOOK);
        helper.assertValueEqual(all, 240, "All books are still there");
        menu.setCarried(new ItemStack(Items.BOOK, 1));
        int before = menu.getSlot(0).getItem().getCount() + player.getInventory().countItem(Items.BOOK) + 1;
        menu.clicked(0, 0, ClickType.PICKUP_ALL, player);
        helper.assertValueEqual(menu.getCarried().getCount() + menu.getSlot(0).getItem().getCount() + player.getInventory().countItem(Items.BOOK), before, "Also after a double click");
        helper.assertTrue(menu.getCarried().getCount() <= 64, "The hand holds a stack at most");
        helper.succeed();
    }

    static void theDiamondUpgradeTakesBooksApart(GameTestHelper helper) {
        ItemStack gold = desk(DeepNullTier.GOLD);
        ShelfVault vault = vault(helper, gold);
        store(gold, vault, book(helper, Enchantments.SHARPNESS, 1).copyWithCount(3));
        store(gold, vault, book(helper, Enchantments.SHARPNESS, 4).copyWithCount(2));
        ShelfVaults.save(helper.getLevel().getServer(), gold, vault);
        ItemStack diamond = gold.transmuteCopy(ModItems.DESK_NULLS.get(DeepNullTier.DIAMOND).get());
        for (int i = 0; i < 2; i++) {
            ShelfVault upgraded = vault(helper, diamond);
            helper.assertTrue(count(helper, upgraded, Enchantments.SHARPNESS) == 19 && upgraded.shelf().kinds() == 1, "3 + 2 x 8, however often it is opened");
        }
        helper.assertValueEqual(opened(helper, diamond).containerMenu.getSlot(0).getItem().getCount(), 5, "Their plain books are there");
        helper.succeed();
    }

    static void pipesFillADockedDeskNull(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModBlocks.DEEP_NULL_DOCK.get());
        var dock = (DeepNullDockBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        dock.setStoredDeepNull(desk(DeepNullTier.DIAMOND));
        var pipe = (SlottedStorage<ItemVariant>) ItemStorage.SIDED.find(helper.getLevel(), helper.absolutePos(pos), Direction.UP);
        ItemVariant sharp = ItemVariant.of(book(helper, Enchantments.SHARPNESS, 2));
        try (Transaction transaction = Transaction.openOuter()) {
            pipe.insert(sharp, 1, transaction);
        }
        helper.assertValueEqual(count(helper, vault(helper, dock.getStoredDeepNull()), Enchantments.SHARPNESS), 0, "A cancelled transfer leaves nothing");
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertValueEqual(pipe.insert(sharp, 1, transaction), 1L, "Enchanted books go in");
            helper.assertValueEqual(pipe.insert(ItemVariant.of(Items.BOOK), 2000, transaction), 1023L, "Plain books up to the limit");
            helper.assertValueEqual(pipe.insert(sharp, 1, transaction), 0L, "No room left for another plain book");
            helper.assertValueEqual(pipe.extract(ItemVariant.of(Items.BOOK), 5, transaction), 0L, "Nothing comes out");
            transaction.commit();
        }
        helper.assertValueEqual(count(helper, vault(helper, dock.getStoredDeepNull()), Enchantments.SHARPNESS), 2, "It is stored");
        helper.succeed();
    }

    static void booksAreSaved(GameTestHelper helper) {
        ItemStack desk = desk(DeepNullTier.DIAMOND);
        ShelfVault vault = vault(helper, desk);
        store(desk, vault, book(helper, Enchantments.SHARPNESS, 3).copyWithCount(2));
        ServerPlayer player = opened(helper, desk);
        player.setGameMode(GameType.CREATIVE);
        DeskMenu menu = (DeskMenu) player.containerMenu;
        click(helper, menu, vault, Enchantments.SHARPNESS, ShelfMenu.Click.SELECT);
        click(helper, menu, vault, Enchantments.SHARPNESS, ShelfMenu.Click.LOWER);
        helper.assertTrue(menu.clickMenuButton(player, menu.on(DeskMenu.BUTTON_WITHDRAW)), "Creative players need no XP");
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        ShelfVault read = ShelfVault.CODEC.parse(ops, ShelfVault.CODEC.encodeStart(ops, vault).getOrThrow()).getOrThrow();
        helper.assertValueEqual(count(helper, read, Enchantments.SHARPNESS), 4, "Enchantments are back");
        helper.assertValueEqual(ShelfVault.CODEC.encodeStart(ops, read).getOrThrow().toString(), ShelfVault.CODEC.encodeStart(ops, vault).getOrThrow().toString(), "So are the books");
        helper.succeed();
    }
}
