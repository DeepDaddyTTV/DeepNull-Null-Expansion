package dev.deepdaddyttv.nullexpansion.gametest;

import com.mojang.serialization.JsonOps;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlocks;
import dev.deepdaddyttv.nullexpansion.drink.DrinkMenu;
import dev.deepdaddyttv.nullexpansion.drink.DrinkNullItem;
import dev.deepdaddyttv.nullexpansion.drink.DrinkRule;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfNullItem;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

final class DrinkNullGameTests {
    private DrinkNullGameTests() {
    }

    private static ItemStack drink(DeepNullTier tier) {
        return new ItemStack(ModItems.DRINK_NULLS.get(tier).get());
    }

    private static ItemVariant potion(Item item, Holder<Potion> potion) {
        return ItemVariant.of(PotionContents.createItemStack(item, potion));
    }

    private static ShelfVault vault(GameTestHelper helper, ItemStack stack) {
        return ShelfVaults.open(helper.getLevel().getServer(), stack);
    }

    private static void install(ShelfVault vault, NullUpgrade upgrade) {
        vault.upgrades().set(upgrade, new ItemStack(upgrade.item()));
    }

    /** A player with a DrinkNull in the main hand that holds this many of a selected potion. */
    private static ServerPlayer holding(GameTestHelper helper, ItemStack drink, ItemVariant potion, int count) {
        ServerPlayer player = SharedGameTests.player(helper, "Drink");
        player.setItemInHand(InteractionHand.MAIN_HAND, drink);
        ShelfVault vault = vault(helper, drink);
        vault.shelf().add(potion, count);
        vault.select(vault.shelf().entry(potion).id());
        ShelfVaults.save(helper.getLevel().getServer(), drink, vault);
        return player;
    }

    private static void tick(GameTestHelper helper, ServerPlayer player, ItemStack drink) {
        player.tickCount = 5;
        drink.getItem().inventoryTick(drink, helper.getLevel(), player, null);
    }

    static void onlyPotionsGoIn(GameTestHelper helper) {
        ItemStack drink = drink(DeepNullTier.REDSTONE);
        ShelfVault vault = vault(helper, drink);
        ShelfNullItem item = (ShelfNullItem) drink.getItem();
        for (Item bottle : new Item[]{Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION}) {
            helper.assertTrue(item.accepts(vault, potion(bottle, Potions.SWIFTNESS)), "It takes " + bottle);
        }
        helper.assertFalse(item.accepts(vault, potion(Items.TIPPED_ARROW, Potions.SWIFTNESS)), "It leaves tipped arrows");
        for (Item other : new Item[]{Items.GLASS_BOTTLE, Items.HONEY_BOTTLE, Items.IRON_SWORD, Items.MILK_BUCKET}) {
            helper.assertFalse(item.accepts(vault, ItemVariant.of(other)), "It leaves out " + other);
        }
        helper.succeed();
    }

    static void eachPotionHasItsOwnRoom(GameTestHelper helper) {
        ItemStack drink = drink(DeepNullTier.REDSTONE);
        ShelfVault vault = vault(helper, drink);
        ShelfNullItem item = (ShelfNullItem) drink.getItem();
        vault.shelf().add(potion(Items.POTION, Potions.HEALING), 64);
        helper.assertValueEqual(item.room(vault, potion(Items.POTION, Potions.HEALING)), 0, "Healing is full");
        helper.assertValueEqual(item.room(vault, potion(Items.POTION, Potions.STRONG_HEALING)), 64, "Another potion still has room");
        helper.succeed();
    }

    static void rightClickDrinksTheSelectedPotion(GameTestHelper helper) {
        ItemStack drink = drink(DeepNullTier.IRON);
        ItemVariant swiftness = potion(Items.POTION, Potions.SWIFTNESS);
        ServerPlayer player = holding(helper, drink, swiftness, 2);
        vault(helper, drink).shelf().add(potion(Items.POTION, Potions.HARMING), 1);
        drink.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.isUsingItem() && player.getUseItemRemainingTicks() == 32, "It takes as long as a potion");
        player.stopUsingItem();
        helper.assertTrue(drink.finishUsingItem(helper.getLevel(), player) == drink, "The DrinkNull stays in the hand");
        helper.assertTrue(player.hasEffect(MobEffects.SPEED), "The potion worked");
        helper.assertValueEqual(player.getInventory().countItem(Items.GLASS_BOTTLE), 1, "The bottle comes back");
        drink.finishUsingItem(helper.getLevel(), player);
        helper.assertTrue(vault(helper, drink).shelf().entry(swiftness) == null, "Both are gone");
        // One kind is left, so it counts as selected; with two it would be nobody's choice.
        vault(helper, drink).shelf().add(potion(Items.POTION, Potions.POISON), 1);
        helper.assertTrue(vault(helper, drink).selected() == null, "No other potion takes its place");
        float health = player.getHealth();
        drink.finishUsingItem(helper.getLevel(), player);
        helper.assertTrue(player.getHealth() == health && vault(helper, drink).shelf().total() == 2, "Nothing is drunk without a choice");
        helper.succeed();
    }

    static void creativePlayersKeepTheirPotions(GameTestHelper helper) {
        ItemStack drink = drink(DeepNullTier.IRON);
        ServerPlayer player = holding(helper, drink, potion(Items.POTION, Potions.SWIFTNESS), 1);
        player.setGameMode(GameType.CREATIVE);
        drink.finishUsingItem(helper.getLevel(), player);
        helper.assertTrue(player.hasEffect(MobEffects.SPEED) && vault(helper, drink).shelf().total() == 1, "Nothing was used up");
        helper.assertTrue(player.getInventory().countItem(Items.GLASS_BOTTLE) == 0 && player.getInventory().countItem(Items.POTION) == 0, "And nothing was made");
        helper.succeed();
    }

    static void rightClickThrowsSplashPotions(GameTestHelper helper) {
        for (Item bottle : new Item[]{Items.SPLASH_POTION, Items.LINGERING_POTION}) {
            ItemStack drink = drink(DeepNullTier.IRON);
            ServerPlayer player = holding(helper, drink, potion(bottle, Potions.SLOWNESS), 3);
            player.snapTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 3, 1.5)));
            drink.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            var thrown = helper.getLevel().getEntitiesOfClass(AbstractThrownPotion.class, player.getBoundingBox().inflate(2), potion -> potion.getOwner() == player);
            helper.assertTrue(thrown.size() == 1 && thrown.getFirst().getItem().is(bottle), "One flies: " + bottle);
            helper.assertValueEqual(vault(helper, drink).shelf().total(), 2, "One was used");
            thrown.getFirst().discard();
        }
        helper.succeed();
    }

    static void rulesDrinkWhenNeeded(GameTestHelper helper) {
        ItemStack drink = drink(DeepNullTier.IRON);
        ItemVariant healing = potion(Items.POTION, Potions.HEALING);
        ServerPlayer player = holding(helper, drink, healing, 5);
        ShelfVault vault = vault(helper, drink);
        install(vault, NullUpgrade.AUTO_DRINK);
        player.setHealth(6);
        tick(helper, player, drink);
        helper.assertValueEqual(player.getHealth(), 6.0F, "No rule, no drink");
        vault.setDrinkRule(healing, DrinkRule.LOW_HEALTH);
        tick(helper, player, drink);
        helper.assertValueEqual(player.getHealth(), 10.0F, "Below 4 hearts it heals");
        player.setHealth(2);
        tick(helper, player, drink);
        helper.assertValueEqual(player.getHealth(), 2.0F, "Not faster than by hand");
        player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(drink));
        player.setHealth(8);
        tick(helper, player, drink);
        helper.assertValueEqual(vault.shelf().total(), 4, "Not at 4 hearts");
        helper.succeed();
    }

    static void rulesDontWasteRunningEffects(GameTestHelper helper) {
        ItemStack drink = drink(DeepNullTier.IRON);
        ItemVariant fire = potion(Items.POTION, Potions.FIRE_RESISTANCE);
        ServerPlayer player = holding(helper, drink, fire, 5);
        ShelfVault vault = vault(helper, drink);
        install(vault, NullUpgrade.AUTO_DRINK);
        vault.setDrinkRule(fire, DrinkRule.BURNING);
        tick(helper, player, drink);
        helper.assertValueEqual(vault.shelf().total(), 5, "Not on fire");
        player.setRemainingFireTicks(100);
        tick(helper, player, drink);
        helper.assertTrue(player.hasEffect(MobEffects.FIRE_RESISTANCE) && vault.shelf().total() == 4, "On fire");
        Runnable again = () -> {
            player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(drink));
            tick(helper, player, drink);
        };
        again.run();
        helper.assertValueEqual(vault.shelf().total(), 4, "Still protected");
        player.setRemainingFireTicks(0);
        vault.setDrinkRule(fire, DrinkRule.KEEP_ACTIVE);
        again.run();
        helper.assertValueEqual(vault.shelf().total(), 4, "Still active");
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 40));
        again.run();
        helper.assertValueEqual(vault.shelf().total(), 3, "Renewed before it ends");
        player.setGameMode(GameType.SPECTATOR);
        player.removeAllEffects();
        again.run();
        helper.assertValueEqual(vault.shelf().total(), 3, "Spectators drink nothing");
        helper.succeed();
    }

    static void theScreenSelectsDrinksAndSetsRules(GameTestHelper helper) {
        ItemStack drink = drink(DeepNullTier.IRON);
        ItemVariant swiftness = potion(Items.POTION, Potions.SWIFTNESS);
        ItemVariant splash = potion(Items.SPLASH_POTION, Potions.HARMING);
        ServerPlayer player = holding(helper, drink, swiftness, 5);
        ShelfVault vault = vault(helper, drink);
        install(vault, NullUpgrade.AUTO_DRINK);
        vault.shelf().add(splash, 2);
        player.setShiftKeyDown(true);
        drink.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        DrinkMenu menu = (DrinkMenu) player.containerMenu;
        menu.broadcastChanges();
        helper.assertTrue(menu.selected().item().is(Items.POTION), "The selected potion is shown");
        helper.assertTrue(menu.clickMenuButton(player, menu.on(DrinkMenu.BUTTON_RULE)), "Rules can be set");
        menu.broadcastChanges();
        helper.assertValueEqual(menu.selected().note(), DrinkRule.LOW_HEALTH.ordinal(), "The screen shows the new rule");
        helper.assertTrue(menu.clickMenuButton(player, menu.on(DrinkMenu.BUTTON_USE)) && player.hasEffect(MobEffects.SPEED), "Drink works");
        helper.assertFalse(menu.clickMenuButton(player, menu.on(DrinkMenu.BUTTON_USE)), "But not twice at once");
        int seen = menu.on(DrinkMenu.BUTTON_RULE);
        menu.click(vault.shelf().entry(splash).id(), ShelfMenu.Click.SELECT);
        helper.assertFalse(menu.clickMenuButton(player, seen), "A click for the potion that was selected before does nothing");
        helper.assertFalse(menu.clickMenuButton(player, menu.on(DrinkMenu.BUTTON_RULE)), "Splash potions need another upgrade");
        install(vault, NullUpgrade.AUTO_THROW);
        helper.assertTrue(menu.clickMenuButton(player, menu.on(DrinkMenu.BUTTON_RULE)) && vault.drinkRule(splash) == DrinkRule.AT_MONSTER, "With it they can be thrown at monsters");
        menu.click(vault.shelf().entry(splash).id(), ShelfMenu.Click.QUICK_MOVE);
        helper.assertTrue(player.getInventory().countItem(Items.SPLASH_POTION) == 1 && vault.shelf().count(splash) == 1, "Take gives one");
        helper.assertTrue(vault.shelf().total() == 5, "Nothing was copied");
        player.closeContainer();
        ShelfNullItem.cycle(player, true);
        helper.assertTrue(vault.selected().item().equals(swiftness), "Shift+Scroll goes round");
        helper.succeed();
    }

    static void rulesAndPotionsAreSaved(GameTestHelper helper) {
        ItemStack drink = drink(DeepNullTier.IRON);
        ShelfVault vault = vault(helper, drink);
        ItemVariant healing = potion(Items.POTION, Potions.HEALING);
        vault.shelf().add(healing, 3);
        vault.setDrinkRule(healing, DrinkRule.LOW_HEALTH);
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var json = ShelfVault.CODEC.encodeStart(ops, vault).getOrThrow().getAsJsonObject();
        var broken = json.getAsJsonArray("drink_rules").get(0).deepCopy();
        broken.getAsJsonObject().getAsJsonObject("potion").addProperty("id", "missing_mod:flask");
        json.getAsJsonArray("drink_rules").add(broken);
        ShelfVault read = ShelfVault.CODEC.parse(ops, json).getOrThrow();
        helper.assertTrue(read.shelf().count(healing) == 3 && read.drinkRule(healing) == DrinkRule.LOW_HEALTH && read.drinkRules().size() == 1, "All that can be read is back");
        helper.succeed();
    }

    static void pipesFillADockedDrinkNull(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModBlocks.DEEP_NULL_DOCK.get());
        var dock = (DeepNullDockBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        dock.setStoredDeepNull(drink(DeepNullTier.REDSTONE));
        var pipe = (SlottedStorage<ItemVariant>) ItemStorage.SIDED.find(helper.getLevel(), helper.absolutePos(pos), Direction.UP);
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertValueEqual(pipe.insert(potion(Items.POTION, Potions.HEALING), 100, transaction), 64L, "Up to the limit of its kind");
            helper.assertValueEqual(pipe.insert(potion(Items.POTION, Potions.SWIFTNESS), 5, transaction), 5L, "Another kind too");
            helper.assertValueEqual(pipe.insert(ItemVariant.of(Items.GLASS_BOTTLE), 5, transaction), 0L, "No empty bottles");
            transaction.commit();
        }
        helper.assertTrue(dock.getStoredDeepNull().getItem() instanceof DrinkNullItem && vault(helper, dock.getStoredDeepNull()).shelf().total() == 69, "They are stored");
        helper.succeed();
    }
}
