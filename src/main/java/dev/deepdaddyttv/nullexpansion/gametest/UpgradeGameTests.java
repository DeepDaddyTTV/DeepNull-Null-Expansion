package dev.deepdaddyttv.nullexpansion.gametest;

import dev.deepdaddyttv.deepnullreforged.block.DockFace;
import dev.deepdaddyttv.deepnullreforged.block.DockSideMode;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullInventory;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.item.DeepNullItem;
import dev.deepdaddyttv.deepnullreforged.item.EnderUpgradeItem;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlocks;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.compat.DeferredItem;
import dev.deepdaddyttv.nullexpansion.dex.DexMenu;
import dev.deepdaddyttv.nullexpansion.dex.DexNullItem;
import dev.deepdaddyttv.nullexpansion.dex.DexVault;
import dev.deepdaddyttv.nullexpansion.dex.DexVaults;
import dev.deepdaddyttv.nullexpansion.dex.NetMode;
import dev.deepdaddyttv.nullexpansion.dex.StoredMob;
import dev.deepdaddyttv.nullexpansion.diy.DiyVault;
import dev.deepdaddyttv.nullexpansion.diy.DiyVaults;
import dev.deepdaddyttv.nullexpansion.drain.Drain;
import dev.deepdaddyttv.nullexpansion.drink.Brewing;
import dev.deepdaddyttv.nullexpansion.drink.DrinkMenu;
import dev.deepdaddyttv.nullexpansion.drink.DrinkNullItem;
import dev.deepdaddyttv.nullexpansion.drink.DrinkRule;
import dev.deepdaddyttv.nullexpansion.drip.DripVault;
import dev.deepdaddyttv.nullexpansion.drip.DripVaults;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.menu.UpgradeMenu;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import dev.deepdaddyttv.nullexpansion.upgrade.Ender;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import dev.deepdaddyttv.nullexpansion.upgrade.UpgradableNull;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyItem;

/** Every upgrade, and the Upgrades page that all Nulls share. */
final class UpgradeGameTests {
    private static final BlockPos DOCK = new BlockPos(2, 1, 2);
    /** Holds energy on the GameTest server only. */
    private static final Item BATTERY = Items.WARPED_FUNGUS_ON_A_STICK;

    private UpgradeGameTests() {
    }

    static void register() {
        EnergyStorage.ITEM.registerForItems((stack, context) -> SimpleEnergyItem.createStorage(context, 100_000, 1_000, 1_000), BATTERY);
    }

    // ---- set-up ----

    private static MinecraftServer server(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }

    private static ItemStack of(Map<DeepNullTier, ? extends DeferredItem<? extends Item>> nulls, DeepNullTier tier) {
        return new ItemStack(nulls.get(tier).get());
    }

    private static ItemStack card(NullUpgrade upgrade) {
        return new ItemStack(upgrade.item());
    }

    /** Installs upgrades as a player would, so one that this tier doesn't take fails the test. */
    private static void install(GameTestHelper helper, ItemStack stack, NullUpgrade... upgrades) {
        UpgradableNull item = (UpgradableNull) stack.getItem();
        for (NullUpgrade upgrade : upgrades) {
            helper.assertTrue(item.takes(upgrade, card(upgrade)), stack + " takes " + upgrade);
            item.setUpgrade(server(helper), stack, upgrade, card(upgrade));
        }
    }

    private static void setEnergy(GameTestHelper helper, ItemStack stack, int amount) {
        UpgradableNull item = (UpgradableNull) stack.getItem();
        item.upgrades(server(helper), stack, true).setEnergy(amount);
        item.upgradesChanged(server(helper), stack);
    }

    private static int energy(GameTestHelper helper, ItemStack stack) {
        return ((UpgradableNull) stack.getItem()).upgrades(server(helper), stack, false).energy();
    }

    private static DeepNullDockBlockEntity dock(GameTestHelper helper, BlockPos pos, ItemStack docked) {
        helper.setBlock(pos, ModBlocks.DEEP_NULL_DOCK.get());
        var dock = (DeepNullDockBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        dock.setStoredDeepNull(docked);
        return dock;
    }

    private static ItemStack deepNull(GameTestHelper helper, ItemStack... contents) {
        ItemStack stack = new ItemStack(dev.deepdaddyttv.deepnullreforged.registry.ModItems.IRON_DEEP_NULL.get());
        DeepNullInventory inventory = new DeepNullInventory(((DeepNullItem) stack.getItem()).tier(), stack, helper.getLevel().registryAccess(), null);
        for (ItemStack content : contents) {
            inventory.insertForAutomation(content, false);
        }
        return stack;
    }

    private static int stored(DeepNullDockBlockEntity dock, Item item) {
        DeepNullInventory inventory = dock.createInventory();
        int total = 0;
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            total += inventory.getStackInSlot(slot).is(item) ? inventory.getStackInSlot(slot).getCount() : 0;
        }
        return total;
    }

    // ---- DexNull ----

    private static DexVault vault(GameTestHelper helper, ItemStack stack) {
        return DexVaults.open(server(helper), stack);
    }

    private static StoredMob mobs(GameTestHelper helper, ItemStack dex, EntityType<?> type, int count) {
        return vault(helper, dex).add(EntityType.getKey(type), new CompoundTag(), count);
    }

    private static void run(GameTestHelper helper, DeepNullDockBlockEntity dock, NullUpgrade upgrade) {
        ItemStack stack = dock.getStoredDeepNull();
        vault(helper, stack).makeDue(upgrade, helper.getLevel().getGameTime());
        ((DexNullItem) stack.getItem()).dockedTick(helper.getLevel(), dock.getBlockPos(), dock, stack);
    }

    static void farmTurnsMobsIntoDrops(GameTestHelper helper) {
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.EMERALD);
        install(helper, dex, NullUpgrade.FARM, NullUpgrade.ENERGY);
        setEnergy(helper, dex, 10_000);
        StoredMob cows = mobs(helper, dex, EntityType.COW, 20);
        var dock = dock(helper, DOCK, dex);
        var deep = dock(helper, DOCK.east(), deepNull(helper));
        run(helper, dock, NullUpgrade.FARM);
        helper.assertValueEqual(cows.count(), 20, "Nothing happens before a player sets an amount");
        cows.setFarmAbove(12);
        run(helper, dock, NullUpgrade.FARM);
        helper.assertValueEqual(cows.count(), 15, "Emerald farms 5 a second");
        helper.assertValueEqual(energy(helper, dex), 10_000 - 5 * 256, "At 256 FE each");
        helper.assertTrue(stored(deep, Items.BEEF) >= 5, "The beef is in the DeepNull");
        run(helper, dock, NullUpgrade.FARM);
        run(helper, dock, NullUpgrade.FARM);
        helper.assertValueEqual(cows.count(), 12, "Down to the set amount and no further");
        helper.assertTrue(helper.getEntities(EntityType.ITEM, DOCK, 6.0D).isEmpty() && helper.getEntities(EntityType.EXPERIENCE_ORB, DOCK, 6.0D).isEmpty(), "Nothing falls on the floor");
        setEnergy(helper, dex, 255);
        cows.setFarmAbove(1);
        run(helper, dock, NullUpgrade.FARM);
        helper.assertValueEqual(cows.count(), 12, "It stops without energy");
        helper.succeed();
    }

    static void farmWaitsForRoom(GameTestHelper helper) {
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.EMERALD);
        install(helper, dex, NullUpgrade.FARM, NullUpgrade.ENERGY);
        setEnergy(helper, dex, 10_000);
        StoredMob cows = mobs(helper, dex, EntityType.COW, 20);
        cows.setFarmAbove(1);
        var dock = dock(helper, DOCK, dex);
        for (int i = 0; i < 4; i++) {
            run(helper, dock, NullUpgrade.FARM);
        }
        helper.assertValueEqual(cows.count(), 19, "One cow's drops wait, and the others live on");
        var deep = dock(helper, DOCK.east(), deepNull(helper));
        run(helper, dock, NullUpgrade.FARM);
        helper.assertTrue(cows.count() == 14 && stored(deep, Items.BEEF) >= 6, "With room the waiting drops go too");
        helper.succeed();
    }

    static void farmPushesOutOfTheDock(GameTestHelper helper) {
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.GOLD);
        install(helper, dex, NullUpgrade.FARM, NullUpgrade.ENERGY);
        setEnergy(helper, dex, 10_000);
        StoredMob cows = mobs(helper, dex, EntityType.COW, 5);
        cows.setFarmAbove(1);
        var dock = dock(helper, DOCK, dex);
        helper.setBlock(DOCK.above(), Blocks.CHEST);
        run(helper, dock, NullUpgrade.FARM);
        helper.assertTrue(cows.count() == 4 && chest(helper, DOCK.above()).isEmpty(), "Only a Push side sends drops out");
        dock.setSideMode(Direction.UP, DockSideMode.PUSH);
        run(helper, dock, NullUpgrade.FARM);
        helper.assertValueEqual(cows.count(), 3, "Gold farms 1 a second");
        helper.assertTrue(chest(helper, DOCK.above()).countItem(Items.BEEF) >= 2, "The chest has the beef");
        helper.succeed();
    }

    private static net.minecraft.world.level.block.entity.ChestBlockEntity chest(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockEntity(pos);
    }

    static void withoutEnergyItCostsXp(GameTestHelper helper) {
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.DIAMOND);
        install(helper, dex, NullUpgrade.FARM, NullUpgrade.DUPLICATOR);
        StoredMob cows = mobs(helper, dex, EntityType.COW, 20);
        cows.setFarmAbove(1);
        StoredMob zombies = mobs(helper, dex, EntityType.ZOMBIE, 1);
        zombies.setCopyUpTo(20);
        ItemStack carried = dex.copy();
        var dock = dock(helper, DOCK, dex);
        dock(helper, DOCK.east(), deepNull(helper));
        run(helper, dock, NullUpgrade.FARM);
        helper.assertValueEqual(cows.count(), 20, "No XP, no farming");
        ItemStack drain = of(ModItems.DRAIN_NULLS, DeepNullTier.IRON);
        Drain.EMPTY.plusPoints(23).set(drain);
        var tank = dock(helper, DOCK.west(), drain);
        run(helper, dock, NullUpgrade.FARM);
        helper.assertTrue(cows.count() == 17 && Drain.of(tank.getStoredDeepNull()).points() == 20, "3 mobs for 3 XP");
        vault(helper, dex).makeDue(NullUpgrade.DUPLICATOR, helper.getLevel().getGameTime());
        run(helper, dock, NullUpgrade.DUPLICATOR);
        int copies = vault(helper, dex).mobs().stream().filter(mob -> mob.type() == EntityType.ZOMBIE).mapToInt(StoredMob::count).sum();
        helper.assertTrue(copies == 3 && Drain.of(tank.getStoredDeepNull()).points() == 0, "2 copies for 20 XP, got " + copies);
        ServerPlayer player = SharedGameTests.player(helper, "Farmer");
        player.setItemInHand(InteractionHand.MAIN_HAND, carried);
        vault(helper, carried).makeDue(NullUpgrade.FARM, helper.getLevel().getGameTime());
        ((DexNullItem) carried.getItem()).inventoryTick(carried, helper.getLevel(), player, 0, false);
        helper.assertValueEqual(cows.count(), 17, "It does nothing while carried");
        helper.succeed();
    }

    static void duplicatorCopiesHostileMobs(GameTestHelper helper) {
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.EMERALD);
        install(helper, dex, NullUpgrade.DUPLICATOR, NullUpgrade.ENERGY);
        setEnergy(helper, dex, 100_000);
        StoredMob cows = mobs(helper, dex, EntityType.COW, 2);
        cows.setCopyUpTo(100);
        Mob armed = helper.spawnWithNoFreeWill(EntityType.SKELETON, DOCK.above(2));
        armed.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
        CompoundTag data = dev.deepdaddyttv.nullexpansion.dex.Mobs.dataOf(armed);
        armed.discard();
        StoredMob skeleton = vault(helper, dex).add(EntityType.getKey(EntityType.SKELETON), data, 1);
        skeleton.setCopyUpTo(8);
        var dock = dock(helper, DOCK, dex);
        run(helper, dock, NullUpgrade.DUPLICATOR);
        run(helper, dock, NullUpgrade.DUPLICATOR);
        run(helper, dock, NullUpgrade.DUPLICATOR);
        helper.assertValueEqual(cows.count(), 2, "Animals are for Breeding");
        helper.assertValueEqual(skeleton.count(), 1, "The one with the sword stays the only one");
        StoredMob plain = vault(helper, dex).mobs().stream().filter(mob -> mob.type() == EntityType.SKELETON && mob != skeleton).findFirst().orElseThrow();
        helper.assertTrue(plain.count() == 8 && !plain.data().toString().contains("diamond_sword"), "Plain copies up to the set amount");
        helper.assertValueEqual(energy(helper, dex), 100_000 - 8 * 2_560, "At ten times what farming costs");
        helper.succeed();
    }

    static void hostileMobsNeedDanger(GameTestHelper helper) {
        for (DeepNullTier tier : new DeepNullTier[]{DeepNullTier.REDSTONE, DeepNullTier.GOLD}) {
            helper.assertFalse(((UpgradableNull) of(ModItems.DEX_NULLS, tier).getItem()).takes(NullUpgrade.DANGER, card(NullUpgrade.DANGER)), "Not in " + tier);
        }
        ServerPlayer player = SharedGameTests.player(helper, "Danger");
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.DIAMOND);
        player.setItemInHand(InteractionHand.MAIN_HAND, dex);
        player.getInventory().setItem(20, new ItemStack(ModItems.BAIT.get(), 5));
        Mob zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, DOCK);
        SharedGameTests.click(player, zombie);
        helper.assertTrue(zombie.isAlive() && player.getInventory().getItem(20).getCount() == 5, "A Zombie is refused");
        install(helper, dex, NullUpgrade.DANGER);
        SharedGameTests.click(player, zombie);
        helper.assertTrue(zombie.isRemoved() && vault(helper, dex).mobs().size() == 1, "With Danger it goes in");
        ((UpgradableNull) dex.getItem()).setUpgrade(server(helper), dex, NullUpgrade.DANGER, ItemStack.EMPTY);
        helper.assertValueEqual(vault(helper, dex).mobs().size(), 1, "It stays without the upgrade");
        helper.succeed();
    }

    static void farmCountsAsAPlayersKill(GameTestHelper helper) {
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.EMERALD);
        install(helper, dex, NullUpgrade.FARM, NullUpgrade.ENERGY, NullUpgrade.BEHEADING);
        StoredMob blazes = mobs(helper, dex, EntityType.BLAZE, 61);
        blazes.setFarmAbove(1);
        var dock = dock(helper, DOCK, dex);
        var deep = dock(helper, DOCK.east(), deepNull(helper));
        for (int i = 0; i < 12; i++) {
            setEnergy(helper, dex, 10_000);
            run(helper, dock, NullUpgrade.FARM);
        }
        helper.assertValueEqual(blazes.count(), 1, "All but one are farmed");
        helper.assertTrue(stored(deep, Items.BLAZE_ROD) > 10, "About 30 Blaze Rods from 60 Blazes, got " + stored(deep, Items.BLAZE_ROD));
        StoredMob skeletons = mobs(helper, dex, EntityType.WITHER_SKELETON, 1_001);
        skeletons.setFarmAbove(1);
        double again = NullExpansionConfig.DEX_BEHEADING.get();
        NullExpansionConfig.DEX_BEHEADING.set(1.0D);
        try {
            for (int i = 0; i < 200; i++) {
                setEnergy(helper, dex, 10_000);
                run(helper, dock, NullUpgrade.FARM);
            }
        } finally {
            NullExpansionConfig.DEX_BEHEADING.set(again);
        }
        int skulls = stored(deep, Items.WITHER_SKELETON_SKULL);
        helper.assertTrue(skeletons.count() == 1 && skulls > 10, "About 50 skulls from 1000, half of them from the second roll, got " + skulls + ", left " + skeletons.count());
        helper.succeed();
    }

    static void beheadingDropsHeads(GameTestHelper helper) {
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.EMERALD);
        install(helper, dex, NullUpgrade.FARM, NullUpgrade.ENERGY);
        setEnergy(helper, dex, 10_000);
        StoredMob zombies = mobs(helper, dex, EntityType.ZOMBIE, 20);
        zombies.setFarmAbove(1);
        var dock = dock(helper, DOCK, dex);
        var deep = dock(helper, DOCK.east(), deepNull(helper));
        double chance = NullExpansionConfig.DEX_HEAD_CHANCE.get();
        NullExpansionConfig.DEX_HEAD_CHANCE.set(1.0D);
        try {
            run(helper, dock, NullUpgrade.FARM);
            helper.assertValueEqual(stored(deep, Items.ZOMBIE_HEAD), 0, "No heads without the upgrade");
            install(helper, dex, NullUpgrade.BEHEADING);
            run(helper, dock, NullUpgrade.FARM);
            helper.assertValueEqual(stored(deep, Items.ZOMBIE_HEAD), 5, "A head each at a chance of 100%");
        } finally {
            NullExpansionConfig.DEX_HEAD_CHANCE.set(chance);
        }
        helper.assertTrue(chance > 0.032D && chance < 0.033D, "Normally it is 3.25%, got " + chance);
        helper.succeed();
    }

    static void theDexScreenSetsAmounts(GameTestHelper helper) {
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.EMERALD);
        install(helper, dex, NullUpgrade.FARM);
        StoredMob cows = mobs(helper, dex, EntityType.COW, 20);
        var dock = dock(helper, DOCK, dex);
        ServerPlayer player = SharedGameTests.player(helper, "Amounts");
        ((DexNullItem) dex.getItem()).openDocked(player, dock, null);
        DexMenu menu = (DexMenu) player.containerMenu;
        menu.setAmount(cows.id(), false, 15);
        menu.setAmount(cows.id(), true, 30);
        helper.assertTrue(cows.farmAbove() == 15 && cows.copyUpTo() == 30, "Each mob has both amounts");
        menu.setAmount(cows.id(), false, -5);
        helper.assertValueEqual(cows.farmAbove(), 0, "Never below nothing");
        menu.setAmount(12345, false, 5);
        helper.succeed();
    }

    // ---- energy ----

    static void cablesChargeADockedNull(GameTestHelper helper) {
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.GOLD);
        var dock = dock(helper, DOCK, dex);
        BlockPos pos = dock.getBlockPos();
        helper.assertTrue(EnergyStorage.SIDED.find(helper.getLevel(), pos, Direction.UP) == null, "Nothing to fill without the upgrade");
        install(helper, dock.getStoredDeepNull(), NullUpgrade.ENERGY);
        var cable = EnergyStorage.SIDED.find(helper.getLevel(), pos, Direction.UP);
        helper.assertValueEqual(cable.getCapacity(), 50_000L, "Gold holds 50,000 FE");
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertTrue(cable.insert(1_000_000, transaction) > 0, "It takes some");
        }
        helper.assertValueEqual(energy(helper, dock.getStoredDeepNull()), 0, "A cancelled transfer leaves nothing behind");
        for (int i = 0; i < 10_000 && cable.getAmount() < 50_000; i++) {
            try (Transaction transaction = Transaction.openOuter()) {
                cable.insert(1_000_000, transaction);
                transaction.commit();
            }
        }
        helper.assertValueEqual(energy(helper, dock.getStoredDeepNull()), 50_000, "It fills up and no further");
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertValueEqual(cable.extract(1_000, transaction), 0L, "None comes out");
        }
        dock.setSideMode(Direction.UP, DockSideMode.BLOCKED);
        helper.assertTrue(EnergyStorage.SIDED.find(helper.getLevel(), pos, Direction.UP) == null, "A blocked side takes none");
        helper.succeed();
    }

    static void deepEnergyNeedsEmerald(GameTestHelper helper) {
        ItemStack deepCard = new ItemStack(dev.deepdaddyttv.deepnullreforged.registry.ModItems.DEEP_ENERGY_UPGRADE.get());
        for (var nulls : java.util.List.of(ModItems.DEX_NULLS, ModItems.DRIP_NULLS, ModItems.DIY_NULLS)) {
            helper.assertFalse(((UpgradableNull) nulls.get(DeepNullTier.DIAMOND).get()).takes(NullUpgrade.ENERGY, deepCard), "Not in Diamond");
            UpgradableNull emerald = (UpgradableNull) nulls.get(DeepNullTier.EMERALD).get();
            helper.assertTrue(emerald.takes(NullUpgrade.ENERGY, deepCard), "In Emerald");
            ItemStack stack = new ItemStack(nulls.get(DeepNullTier.EMERALD).get());
            emerald.setUpgrade(server(helper), stack, NullUpgrade.ENERGY, deepCard.copy());
            helper.assertValueEqual(emerald.energyCapacity(emerald.upgrades(server(helper), stack, false)), DeepNullTier.EMERALD.deepEnergyCapacity(), "As much as a DeepNull");
        }
        helper.succeed();
    }

    static void energyChargesWhatIsInside(GameTestHelper helper) {
        ItemStack drip = of(ModItems.DRIP_NULLS, DeepNullTier.DIAMOND);
        ItemStack diy = of(ModItems.DIY_NULLS, DeepNullTier.DIAMOND);
        ServerPlayer player = SharedGameTests.player(helper, "Charge");
        install(helper, drip, NullUpgrade.ENERGY);
        install(helper, diy, NullUpgrade.ENERGY);
        setEnergy(helper, drip, 30_000);
        setEnergy(helper, diy, 30_000);
        DripVault gear = DripVaults.open(player, drip);
        gear.loadout(0).set(0, new ItemStack(BATTERY));
        DiyVault tools = DiyVaults.open(server(helper), diy);
        tools.setTool(0, new ItemStack(BATTERY));
        helper.runAfterDelay(alignment(helper, 20), () -> {
            for (int round = 0; round < 3; round++) {
                drip.getItem().inventoryTick(drip, helper.getLevel(), player, 0, false);
                diy.getItem().inventoryTick(diy, helper.getLevel(), player, 0, false);
            }
            long inGear = gear.loadout(0).get(0).getOrDefault(EnergyStorage.ENERGY_COMPONENT, 0L);
            long inTool = tools.tool(0).getOrDefault(EnergyStorage.ENERGY_COMPONENT, 0L);
            helper.assertTrue(inGear > 0 && energy(helper, drip) == 30_000 - inGear, "Gear is charged and paid for: " + inGear);
            helper.assertTrue(inTool > 0 && energy(helper, diy) == 30_000 - inTool, "Tools too: " + inTool);
            helper.succeed();
        });
    }

    /** The new loadouts of a higher tier come with the first tick, not with the first opening. */
    static void energyChargesAfterATierUpgrade(GameTestHelper helper) {
        ItemStack diamond = of(ModItems.DRIP_NULLS, DeepNullTier.DIAMOND);
        ServerPlayer player = SharedGameTests.player(helper, "Charge");
        install(helper, diamond, NullUpgrade.ENERGY);
        setEnergy(helper, diamond, 30_000);
        DripVault gear = DripVaults.open(player, diamond);
        int before = gear.size();
        gear.loadout(0).set(0, new ItemStack(BATTERY));
        ItemStack emerald = of(ModItems.DRIP_NULLS, DeepNullTier.EMERALD);
        emerald.set(ModComponents.DRIP_LINK.get(), diamond.get(ModComponents.DRIP_LINK.get()));
        helper.runAfterDelay(alignment(helper, 20), () -> {
            emerald.getItem().inventoryTick(emerald, helper.getLevel(), player, 0, false);
            long charged = gear.loadout(0).get(0).getOrDefault(EnergyStorage.ENERGY_COMPONENT, 0L);
            helper.assertTrue(charged > 0 && energy(helper, emerald) == 30_000 - charged, "Charged and paid for: " + charged);
            helper.assertTrue(gear.size() > before, "All loadouts are there: " + gear.size());
            helper.succeed();
        });
    }

    static void chargingCanBeTurnedOff(GameTestHelper helper) {
        ItemStack drip = of(ModItems.DRIP_NULLS, DeepNullTier.DIAMOND);
        ItemStack diy = of(ModItems.DIY_NULLS, DeepNullTier.DIAMOND);
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.DIAMOND);
        ServerPlayer player = SharedGameTests.player(helper, "Charge");
        DripVault gear = DripVaults.open(player, drip);
        gear.loadout(0).set(0, new ItemStack(BATTERY));
        DiyVault tools = DiyVaults.open(server(helper), diy);
        tools.setTool(0, new ItemStack(BATTERY));
        for (ItemStack stack : new ItemStack[]{drip, diy, dex}) {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            UpgradableNull item = (UpgradableNull) stack.getItem();
            item.open(player, new NullPlace.Held(player, player.getInventory().selected));
            NullMenu menu = (NullMenu) player.containerMenu;
            menu.broadcastChanges();
            helper.assertTrue(menu.info().charging().isEmpty(), "No Charging tab without an Energy Upgrade: " + stack);
            install(helper, stack, NullUpgrade.ENERGY);
            setEnergy(helper, stack, 30_000);
            menu.broadcastChanges();
            helper.assertValueEqual(menu.info().charging(), stack == dex ? Optional.empty() : Optional.of(true), "On at first, and only where there is something to charge");
            menu.act(player, NullMenu.Action.CHARGING, 0);
            menu.broadcastChanges();
            helper.assertValueEqual(menu.info().charging(), stack == dex ? Optional.empty() : Optional.of(false), "Turned off");
            player.closeContainer();
        }
        helper.runAfterDelay(alignment(helper, 20), () -> {
            for (ItemStack stack : new ItemStack[]{drip, diy}) {
                stack.getItem().inventoryTick(stack, helper.getLevel(), player, 0, false);
                helper.assertValueEqual(energy(helper, stack), 30_000, "Nothing is charged while it is off");
                ((UpgradableNull) stack.getItem()).upgrades(server(helper), stack, true).setCharging(true);
                stack.getItem().inventoryTick(stack, helper.getLevel(), player, 0, false);
                helper.assertTrue(energy(helper, stack) < 30_000, "It goes on when it is turned on again");
            }
            helper.succeed();
        });
    }

    /** Ticks until the game time is a multiple of this. */
    private static int alignment(GameTestHelper helper, int interval) {
        return interval - (int) (helper.getLevel().getGameTime() % interval);
    }

    // ---- Mend ----

    static void drainNullMendsGear(GameTestHelper helper) {
        ItemStack drain = of(ModItems.DRAIN_NULLS, DeepNullTier.IRON);
        Drain.EMPTY.plusPoints(6).set(drain);
        ServerPlayer player = SharedGameTests.player(helper, "Mend");
        player.getInventory().setItem(20, drain);
        ItemStack helmet = new ItemStack(Items.IRON_HELMET);
        helmet.setDamageValue(50);
        player.setItemSlot(EquipmentSlot.HEAD, helmet);
        helper.runAfterDelay(alignment(helper, 20), () -> {
            drain.getItem().inventoryTick(drain, helper.getLevel(), player, 0, false);
            helper.assertValueEqual(helmet.getDamageValue(), 50, "Not without the upgrade");
            install(helper, drain, NullUpgrade.MEND);
            drain.getItem().inventoryTick(drain, helper.getLevel(), player, 0, false);
            helper.assertTrue(helmet.getDamageValue() == 40 && Drain.of(drain).points() == 1, "2 for each XP, 5 XP at a time");
            drain.getItem().inventoryTick(drain, helper.getLevel(), player, 0, false);
            drain.getItem().inventoryTick(drain, helper.getLevel(), player, 0, false);
            helper.assertTrue(helmet.getDamageValue() == 38 && Drain.of(drain).points() == 0, "Until the XP is gone");
            helper.succeed();
        });
    }

    // ---- Ender ----

    /** Shift+right-clicks the dock the way the server does it for a real click, events included. */
    private static void crouchClick(GameTestHelper helper, ServerPlayer player, ItemStack held) {
        BlockPos pos = helper.absolutePos(DOCK);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.setShiftKeyDown(true);
        player.gameMode.useItemOn(player, helper.getLevel(), held, InteractionHand.MAIN_HAND, new BlockHitResult(pos.getCenter(), Direction.UP, pos, false));
        player.setShiftKeyDown(false);
    }

    static void enderLinksAtEveryDock(GameTestHelper helper) {
        ServerPlayer player = SharedGameTests.player(helper, "Linker");
        for (var nulls : List.of(ModItems.DRIP_NULLS, ModItems.DEX_NULLS, ModItems.DEPOT_NULLS, ModItems.DRINK_NULLS, ModItems.DESK_NULLS, ModItems.DRAIN_NULLS)) {
            ItemStack docked = of(nulls, DeepNullTier.DIAMOND);
            dock(helper, DOCK, docked);
            ItemStack card = card(NullUpgrade.ENDER);
            crouchClick(helper, player, card);
            helper.assertTrue(Ender.target(card) != null && Ender.target(card).item().equals(BuiltInRegistries.ITEM.getKey(docked.getItem())), "Linked at " + docked);
            helper.assertTrue(player.getMainHandItem() == card && card.getCount() == 1, "The card stays in the hand at " + docked);
        }
        helper.succeed();
    }

    static void enderCardsStayWithOneMod(GameTestHelper helper) {
        ServerPlayer player = SharedGameTests.player(helper, "Mixer");
        dock(helper, DOCK, of(ModItems.DEPOT_NULLS, DeepNullTier.IRON));
        ItemStack ours = card(NullUpgrade.ENDER);
        crouchClick(helper, player, ours);
        Ender.Target target = Ender.target(ours);
        dock(helper, DOCK, deepNull(helper));
        crouchClick(helper, player, ours);
        helper.assertTrue(target != null && target.equals(Ender.target(ours)) && !EnderUpgradeItem.isLinked(ours), "A docked DeepNull refuses a DepotNull's card");
        ItemStack theirs = card(NullUpgrade.ENDER);
        crouchClick(helper, player, theirs);
        helper.assertTrue(EnderUpgradeItem.isLinked(theirs), "It still links a new card");
        dock(helper, DOCK, of(ModItems.DEPOT_NULLS, DeepNullTier.IRON));
        crouchClick(helper, player, theirs);
        helper.assertTrue(EnderUpgradeItem.isLinked(theirs) && Ender.target(theirs) == null, "And a docked DepotNull refuses a DeepNull's card");
        helper.succeed();
    }

    static void enderSharesContents(GameTestHelper helper) {
        ItemStack first = of(ModItems.DEPOT_NULLS, DeepNullTier.IRON);
        ItemStack second = of(ModItems.DEPOT_NULLS, DeepNullTier.IRON);
        ShelfVault firstVault = ShelfVaults.open(server(helper), first);
        ShelfVault secondVault = ShelfVaults.open(server(helper), second);
        firstVault.shelf().add(ItemVariant.of(Items.IRON_SWORD), 3);
        secondVault.shelf().add(ItemVariant.of(Items.BOW), 2);
        var dock = dock(helper, DOCK, first);
        ServerPlayer player = SharedGameTests.player(helper, "Ender");
        ItemStack card = card(NullUpgrade.ENDER);
        crouchClick(helper, player, card);
        helper.assertTrue(card.getCount() == 1 && ((UpgradableNull) first.getItem()).upgrade(server(helper), dock.getStoredDeepNull(), NullUpgrade.ENDER).isEmpty(), "The card is linked and stays in the hand");
        UpgradableNull item = (UpgradableNull) second.getItem();
        helper.assertFalse(((UpgradableNull) of(ModItems.DEPOT_NULLS, DeepNullTier.GOLD).getItem()).takes(NullUpgrade.ENDER, card), "Another tier refuses it");
        helper.assertFalse(((UpgradableNull) of(ModItems.DRINK_NULLS, DeepNullTier.IRON).getItem()).takes(NullUpgrade.ENDER, card), "So does another kind");
        helper.assertTrue(item.takes(NullUpgrade.ENDER, card), "The same kind and tier takes it");
        item.setUpgrade(server(helper), second, NullUpgrade.ENDER, card.copy());
        helper.assertTrue(ShelfVaults.open(server(helper), second) == firstVault, "Both show the same items");
        ShelfVaults.open(server(helper), second).shelf().add(ItemVariant.of(Items.IRON_AXE), 1);
        helper.assertValueEqual(ShelfVaults.open(server(helper), dock.getStoredDeepNull()).shelf().total(), 4, "And stay the same");
        ItemStack out = item.upgrade(server(helper), second, NullUpgrade.ENDER).copy();
        item.setUpgrade(server(helper), second, NullUpgrade.ENDER, ItemStack.EMPTY);
        helper.assertTrue(ShelfVaults.open(server(helper), second) == secondVault && secondVault.shelf().total() == 2, "Without the card its own bows are back");
        helper.assertTrue(item.takes(NullUpgrade.ENDER, out) && firstVault.shelf().total() == 4, "The card still works");
        helper.succeed();
    }

    static void enderSharesXp(GameTestHelper helper) {
        ItemStack first = of(ModItems.DRAIN_NULLS, DeepNullTier.IRON);
        ItemStack second = of(ModItems.DRAIN_NULLS, DeepNullTier.IRON);
        Drain.EMPTY.plusPoints(100).set(first);
        Drain.EMPTY.plusPoints(7).set(second);
        UpgradableNull item = (UpgradableNull) first.getItem();
        item.setUpgrade(server(helper), first, NullUpgrade.ENDER, card(NullUpgrade.ENDER));
        ItemStack linked = item.upgrade(server(helper), first, NullUpgrade.ENDER).copy();
        item.setUpgrade(server(helper), second, NullUpgrade.ENDER, linked);
        helper.assertValueEqual(Drain.of(second).points(), 100L, "The XP is shared, not added");
        Drain.of(second).plusPoints(-60).set(second);
        helper.assertValueEqual(Drain.of(first).points(), 40L, "Spending it in one takes it from both");
        item.setUpgrade(server(helper), second, NullUpgrade.ENDER, ItemStack.EMPTY);
        helper.assertTrue(Drain.of(second).points() == 7 && Drain.of(first).points() == 40, "Its own XP comes back");
        item.setUpgrade(server(helper), second, NullUpgrade.MEND, card(NullUpgrade.MEND));
        item.setUpgrade(server(helper), second, NullUpgrade.ENDER, linked);
        helper.assertTrue(!Drain.of(second).mend(), "Linked DrainNulls share their upgrades");
        Drain.of(second).withCollect(false).set(second);
        helper.assertTrue(!Drain.of(first).collect(), "And their settings");
        item.setUpgrade(server(helper), second, NullUpgrade.ENDER, ItemStack.EMPTY);
        helper.assertTrue(Drain.of(second).mend() && Drain.of(second).collect(), "Its own Mend Upgrade and settings come back");
        helper.succeed();
    }

    // ---- DepotNull ----

    static void fuzzyDestroysWornJunk(GameTestHelper helper) {
        ItemStack depot = of(ModItems.DEPOT_NULLS, DeepNullTier.IRON);
        ShelfVault vault = ShelfVaults.open(server(helper), depot);
        vault.destroyed().set(0, new ItemStack(Items.BOW));
        var dock = dock(helper, DOCK, depot);
        var pipe = (SlottedStorage<ItemVariant>) ItemStorage.SIDED.find(helper.getLevel(), dock.getBlockPos(), Direction.UP);
        ItemStack worn = new ItemStack(Items.BOW);
        worn.setDamageValue(30);
        ItemStack named = worn.copy();
        named.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Mine"));
        insert(pipe, worn);
        insert(pipe, worn);
        helper.assertValueEqual(vault.shelf().total(), 2, "Without the upgrade both are stored");
        install(helper, dock.getStoredDeepNull(), NullUpgrade.FUZZY);
        helper.assertValueEqual(insert(pipe, worn), 1, "Now a third is taken");
        helper.assertValueEqual(vault.shelf().total(), 2, "But not kept");
        insert(pipe, new ItemStack(Items.BOW));
        insert(pipe, named);
        helper.assertValueEqual(vault.shelf().total(), 4, "Unworn and named bows are kept");
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(5);
        insert(pipe, sword);
        insert(pipe, sword);
        helper.assertValueEqual(vault.shelf().total(), 6, "And everything that isn't on the list");
        helper.succeed();
    }

    private static int insert(SlottedStorage<ItemVariant> pipe, ItemStack stack) {
        try (Transaction transaction = Transaction.openOuter()) {
            int inserted = (int) pipe.insert(ItemVariant.of(stack), stack.getCount(), transaction);
            transaction.commit();
            return inserted;
        }
    }

    // ---- DrinkNull ----

    private static ItemStack potion(Item bottle, net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion> potion) {
        return PotionContents.createItemStack(bottle, potion);
    }

    static void autoBrewMakesPotions(GameTestHelper helper) {
        ItemStack drink = of(ModItems.DRINK_NULLS, DeepNullTier.EMERALD);
        install(helper, drink, NullUpgrade.AUTO_BREW);
        var dock = dock(helper, DOCK, drink);
        var deep = dock(helper, DOCK.east(), deepNull(helper, new ItemStack(Items.GLASS_BOTTLE, 7), new ItemStack(Items.NETHER_WART, 10), new ItemStack(Items.SUGAR, 10)));
        ItemStack water = new ItemStack(dev.deepdaddyttv.deepnullreforged.registry.ModItems.IRON_DAMP_NULL.get());
        var damp = dock(helper, DOCK.west(), water);
        ServerPlayer player = SharedGameTests.player(helper, "Brewer");
        DrinkNullItem item = (DrinkNullItem) drink.getItem();
        item.openDocked(player, dock, null);
        DrinkMenu menu = (DrinkMenu) player.containerMenu;
        ItemStack swiftness = potion(Items.POTION, Potions.SWIFTNESS);
        ShelfVault vault = ShelfVaults.open(server(helper), dock.getStoredDeepNull());
        menu.askBrew(player, swiftness, 6, true);
        helper.assertFalse(vault.brew().running(), "It can't start without water");
        damp.createInventory().fillFluid(new FluidStack(Fluids.WATER, 1000), false);
        menu.askBrew(player, new ItemStack(Items.DIRT), 6, true);
        helper.assertFalse(vault.brew().running(), "Dirt is no potion");
        helper.runAfterDelay(alignment(helper, 10), () -> {
            menu.askBrew(player, swiftness, 6, true);
            helper.assertTrue(vault.brew().running(), "With everything there it starts");
            brew(helper, item, dock, 79);
            helper.assertTrue(stored(deep, Items.NETHER_WART) == 10 && stored(deep, Items.GLASS_BOTTLE) == 7, "Nothing is used before a step is done");
            brew(helper, item, dock, 1);
            helper.assertTrue(stored(deep, Items.NETHER_WART) == 9 && stored(deep, Items.GLASS_BOTTLE) == 4 && vault.shelf().total() == 0, "The first step");
            brew(helper, item, dock, 80);
            helper.assertTrue(vault.shelf().count(ItemVariant.of(swiftness)) == 3 && stored(deep, Items.SUGAR) == 9, "Three potions after the second");
            brew(helper, item, dock, 1000);
            helper.assertValueEqual(vault.shelf().count(ItemVariant.of(swiftness)), 6, "It stops at the set amount");
            helper.assertTrue(stored(deep, Items.GLASS_BOTTLE) == 1 && stored(deep, Items.SUGAR) == 8, "Three bottles and one of each ingredient a batch");
            helper.assertValueEqual(damp.createInventory().drainFluid(new FluidStack(Fluids.WATER, 5000), true).getAmount(), 1000, "The water is never used up");
            menu.askBrew(player, swiftness, 0, true);
            helper.assertFalse(vault.brew().running(), "It can be stopped");
            helper.succeed();
        });
    }

    private static void brew(GameTestHelper helper, DrinkNullItem item, DeepNullDockBlockEntity dock, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            item.dockedTick(helper.getLevel(), dock.getBlockPos(), dock, dock.getStoredDeepNull());
        }
    }

    /** Two docked DrinkNulls share one brew. The one without ingredients must not stop the other. */
    static void linkedDrinkNullsBrewTogether(GameTestHelper helper) {
        ItemStack drink = of(ModItems.DRINK_NULLS, DeepNullTier.EMERALD);
        install(helper, drink, NullUpgrade.AUTO_BREW);
        ShelfVault vault = ShelfVaults.open(server(helper), drink);
        var alone = dock(helper, DOCK, drink.copy());
        var stocked = dock(helper, new BlockPos(5, 1, 5), drink.copy());
        var deep = dock(helper, new BlockPos(6, 1, 5), deepNull(helper, new ItemStack(Items.NETHER_WART, 10), new ItemStack(Items.SUGAR, 10)));
        vault.shelf().add(ItemVariant.of(potion(Items.POTION, Potions.WATER)), 6);
        ItemStack swiftness = potion(Items.POTION, Potions.SWIFTNESS);
        vault.brew().setPotion(swiftness);
        vault.brew().setRunning(true);
        DrinkNullItem item = (DrinkNullItem) drink.getItem();
        helper.runAfterDelay(alignment(helper, 10), () -> {
            for (int tick = 0; tick < 160; tick++) {
                brew(helper, item, alone, 1);
                brew(helper, item, stocked, 1);
            }
            helper.assertValueEqual(vault.shelf().count(ItemVariant.of(swiftness)), 3, "One batch in the usual time, not twice as fast");
            helper.assertTrue(stored(deep, Items.NETHER_WART) == 9 && stored(deep, Items.SUGAR) == 9, "Paid for once");
            helper.assertValueEqual(vault.shelf().count(ItemVariant.of(potion(Items.POTION, Potions.WATER))), 3, "The other bottles wait");
            helper.succeed();
        });
    }

    static void changingThePotionKeepsTheBottles(GameTestHelper helper) {
        ItemStack drink = of(ModItems.DRINK_NULLS, DeepNullTier.EMERALD);
        install(helper, drink, NullUpgrade.AUTO_BREW);
        var dock = dock(helper, DOCK, drink);
        var deep = dock(helper, DOCK.east(), deepNull(helper, new ItemStack(Items.NETHER_WART, 10), new ItemStack(Items.SUGAR, 10)));
        ShelfVault vault = ShelfVaults.open(server(helper), dock.getStoredDeepNull());
        vault.shelf().add(ItemVariant.of(potion(Items.POTION, Potions.WATER)), 3);
        vault.brew().setPotion(potion(Items.POTION, Potions.SWIFTNESS));
        vault.brew().setRunning(true);
        DrinkNullItem item = (DrinkNullItem) drink.getItem();
        helper.runAfterDelay(alignment(helper, 10), () -> {
            brew(helper, item, dock, 80);
            helper.assertTrue(vault.shelf().total() == 0 && stored(deep, Items.NETHER_WART) == 9, "Stored Water Bottles are used first");
            vault.brew().setRunning(false);
            brew(helper, item, dock, 1);
            helper.assertValueEqual(vault.shelf().count(ItemVariant.of(potion(Items.POTION, Potions.AWKWARD))), 3, "The half-brewed bottles are stored");
            helper.succeed();
        });
    }

    static void everyCardIsDescribed(GameTestHelper helper) {
        for (NullUpgrade upgrade : NullUpgrade.values()) {
            helper.assertTrue(Language.getInstance().has(upgrade.descriptionKey()), "There is no text " + upgrade.descriptionKey());
        }
        helper.succeed();
    }

    static void minecraftsPotionsCanBeBrewed(GameTestHelper helper) {
        var brewing = helper.getLevel().potionBrewing();
        for (Item bottle : new Item[]{Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION}) {
            for (var potion : java.util.List.of(Potions.HEALING, Potions.STRONG_HARMING, Potions.LONG_NIGHT_VISION, Potions.TURTLE_MASTER, Potions.WEAKNESS)) {
                helper.assertFalse(Brewing.stepsTo(brewing, potion(bottle, potion)).isEmpty(), bottle + " of " + potion.getRegisteredName());
            }
        }
        helper.assertTrue(Brewing.stepsTo(brewing, potion(Items.POTION, Potions.LUCK)).isEmpty(), "Luck can't be brewed");
        helper.assertValueEqual(Brewing.stepsTo(brewing, potion(Items.POTION, Potions.STRONG_HEALING)).size(), 3, "Wart, melon, glowstone");
        helper.succeed();
    }

    static void autoThrowHitsMonsters(GameTestHelper helper) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        ItemStack drink = of(ModItems.DRINK_NULLS, DeepNullTier.IRON);
        ServerPlayer player = SharedGameTests.player(helper, "Thrower");
        player.setItemInHand(InteractionHand.MAIN_HAND, drink);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setInvulnerable(false);
        player.setPos(helper.absoluteVec(new Vec3(1.5D, 1.0D, 1.5D)));
        ShelfVault vault = ShelfVaults.open(server(helper), drink);
        ItemVariant slowness = ItemVariant.of(potion(Items.SPLASH_POTION, Potions.SLOWNESS));
        vault.shelf().add(slowness, 5);
        vault.setDrinkRule(slowness, DrinkRule.AT_MONSTER);
        Mob zombie = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(6, 1, 5));
        zombie.setTarget(player);
        Runnable tick = () -> {
            player.getCooldowns().removeCooldown(drink.getItem());
            player.tickCount = 5;
            drink.getItem().inventoryTick(drink, helper.getLevel(), player, 0, false);
        };
        tick.run();
        helper.assertValueEqual(vault.shelf().total(), 5, "Not without the upgrade");
        install(helper, drink, NullUpgrade.AUTO_THROW);
        Mob villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(6, 1, 6));
        tick.run();
        helper.assertValueEqual(vault.shelf().total(), 5, "Not while a villager would be hit");
        villager.discard();
        zombie.setTarget(null);
        tick.run();
        helper.assertValueEqual(vault.shelf().total(), 5, "Not at a monster that isn't after the player");
        zombie.setTarget(player);
        tick.run();
        helper.assertValueEqual(vault.shelf().total(), 4, "Now one flies");
        var thrown = helper.getLevel().getEntitiesOfClass(ThrownPotion.class, player.getBoundingBox().inflate(3), potion -> potion.getOwner() == player);
        helper.assertTrue(thrown.size() == 1 && thrown.getFirst().getDeltaMovement().dot(zombie.position().subtract(player.position())) > 0, "Towards the monster");
        thrown.getFirst().discard();
        helper.succeed();
    }

    // ---- the Upgrades page ----

    static void thePageTakesAndGivesUpgrades(GameTestHelper helper) {
        for (Map<DeepNullTier, ? extends DeferredItem<? extends Item>> nulls : java.util.List.of(ModItems.DRIP_NULLS, ModItems.DEX_NULLS, ModItems.DIY_NULLS,
                ModItems.DEPOT_NULLS, ModItems.DRINK_NULLS, ModItems.DESK_NULLS, ModItems.DRAIN_NULLS)) {
            ItemStack stack = of(nulls, DeepNullTier.EMERALD);
            UpgradableNull item = (UpgradableNull) stack.getItem();
            var dock = dock(helper, DOCK, stack);
            ServerPlayer player = SharedGameTests.player(helper, "Page");
            item.open(player, new dev.deepdaddyttv.nullexpansion.menu.NullPlace.Docked(dock, null));
            ((NullMenu) player.containerMenu).act(player, NullMenu.Action.OPEN_UPGRADES, 0);
            UpgradeMenu menu = (UpgradeMenu) player.containerMenu;
            helper.assertValueEqual(menu.upgrades(), item.upgradeSlots(), "Emerald has every slot: " + stack);
            for (int slot = 0; slot < menu.upgrades().size(); slot++) {
                NullUpgrade upgrade = menu.upgrades().get(slot);
                player.getInventory().setItem(9, card(upgrade).copyWithCount(2));
                menu.clicked(menu.upgrades().size(), 0, ClickType.QUICK_MOVE, player);
                helper.assertTrue(menu.getSlot(slot).hasItem() && menu.has(upgrade), upgrade + " goes in " + stack);
                helper.assertValueEqual(player.getInventory().getItem(9).getCount(), 1, "One of them");
                player.getInventory().setItem(9, ItemStack.EMPTY);
            }
            player.getInventory().setItem(9, new ItemStack(Items.DIAMOND));
            menu.clicked(menu.upgrades().size(), 0, ClickType.QUICK_MOVE, player);
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 1, "A diamond doesn't");
            player.getInventory().clearContent();
            for (int slot = 0; slot < menu.upgrades().size(); slot++) {
                NullUpgrade upgrade = menu.upgrades().get(slot);
                menu.clicked(slot, 0, ClickType.PICKUP, player);
                helper.assertTrue(upgrade.matches(menu.getCarried()) && menu.getCarried().getCount() == 1 && !menu.has(upgrade), upgrade + " comes out of " + stack);
                menu.setCarried(ItemStack.EMPTY);
            }
            menu.act(player, NullMenu.Action.OPEN, 0);
            helper.assertFalse(player.containerMenu instanceof UpgradeMenu, "Back goes to its own screen");
        }
        helper.succeed();
    }

    static void lowTiersHaveFewerSlots(GameTestHelper helper) {
        UpgradableNull redstone = (UpgradableNull) of(ModItems.DEX_NULLS, DeepNullTier.REDSTONE).getItem();
        for (NullUpgrade upgrade : new NullUpgrade[]{NullUpgrade.FARM, NullUpgrade.DUPLICATOR, NullUpgrade.DANGER, NullUpgrade.BEHEADING, NullUpgrade.ENERGY}) {
            helper.assertFalse(redstone.shownUpgrades().contains(upgrade), "Redstone has no " + upgrade);
        }
        UpgradableNull gold = (UpgradableNull) of(ModItems.DEX_NULLS, DeepNullTier.GOLD).getItem();
        helper.assertTrue(gold.shownUpgrades().contains(NullUpgrade.FARM) && gold.shownUpgrades().contains(NullUpgrade.ENERGY)
                && !gold.shownUpgrades().contains(NullUpgrade.DUPLICATOR), "Gold farms");
        helper.assertFalse(((UpgradableNull) of(ModItems.DRINK_NULLS, DeepNullTier.GOLD).getItem()).shownUpgrades().contains(NullUpgrade.AUTO_BREW), "Auto-Brew starts at Diamond");
        helper.succeed();
    }

    static void thePageClosesWithTheNull(GameTestHelper helper) {
        ItemStack dex = of(ModItems.DEX_NULLS, DeepNullTier.EMERALD);
        install(helper, dex, NullUpgrade.NET);
        var dock = dock(helper, DOCK, dex);
        ServerPlayer player = SharedGameTests.player(helper, "Closing");
        ((DexNullItem) dex.getItem()).openDocked(player, dock, null);
        ((NullMenu) player.containerMenu).act(player, NullMenu.Action.OPEN_UPGRADES, 0);
        UpgradeMenu menu = (UpgradeMenu) player.containerMenu;
        NetMode before = menu.netMode();
        helper.assertTrue(menu.clickMenuButton(player, UpgradeMenu.BUTTON_NET) && menu.netMode() != before, "Net can be changed here");
        DockSideMode side = dock.getSideMode(DockFace.byId(0));
        menu.act(player, NullMenu.Action.SIDE, 0);
        helper.assertTrue(dock.getSideMode(DockFace.byId(0)) != side, "Dock Sides work");
        dock.setStoredDeepNull(ItemStack.EMPTY);
        helper.assertFalse(menu.stillValid(player), "It closes when the Null is taken");
        helper.assertFalse(menu.clickMenuButton(player, UpgradeMenu.BUTTON_NET), "And does nothing more");
        helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "The card isn't there to take");
        helper.succeed();
    }
}
