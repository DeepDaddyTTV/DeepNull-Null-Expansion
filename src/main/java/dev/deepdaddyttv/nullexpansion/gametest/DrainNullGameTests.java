package dev.deepdaddyttv.nullexpansion.gametest;

import dev.deepdaddyttv.deepnullreforged.block.DockFace;
import dev.deepdaddyttv.deepnullreforged.block.DockSideMode;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlocks;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import dev.deepdaddyttv.nullexpansion.drain.Drain;
import dev.deepdaddyttv.nullexpansion.drain.DrainMenu;
import dev.deepdaddyttv.nullexpansion.drain.DrainNullItem;
import dev.deepdaddyttv.nullexpansion.drain.LiquidXp;
import dev.deepdaddyttv.nullexpansion.drain.PlayerXp;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalFluidTags;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

final class DrainNullGameTests {
    private DrainNullGameTests() {
    }

    private static ItemStack drain(DeepNullTier tier, long points) {
        ItemStack stack = new ItemStack(ModItems.DRAIN_NULLS.get(tier).get());
        if (points > 0) {
            Drain.EMPTY.plusPoints(points).set(stack);
        }
        return stack;
    }

    private static long points(ItemStack stack) {
        return Drain.of(stack).points();
    }

    private static ServerPlayer carrying(GameTestHelper helper, ItemStack drain) {
        ServerPlayer player = SharedGameTests.player(helper, "Drain");
        player.setItemInHand(InteractionHand.MAIN_HAND, drain);
        return player;
    }

    private static DrainMenu opened(GameTestHelper helper, ServerPlayer player) {
        player.getMainHandItem().getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        return (DrainMenu) player.containerMenu;
    }

    private static DeepNullDockBlockEntity dock(GameTestHelper helper, BlockPos pos, ItemStack drain) {
        helper.setBlock(pos, ModBlocks.DEEP_NULL_DOCK.get());
        var dock = (DeepNullDockBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        dock.setStoredDeepNull(drain);
        return dock;
    }

    /** Runs with water taken as liquid XP, since no mod that has the real thing is around. */
    private static void withWaterAsXp(Runnable test) {
        List<? extends String> before = NullExpansionConfig.LIQUID_XP.get();
        NullExpansionConfig.LIQUID_XP.set(List.of("#c:experience", "minecraft:water"));
        try {
            test.run();
        } finally {
            NullExpansionConfig.LIQUID_XP.set(before);
        }
    }

    /** Gives out water, at a rate of its own, as if it were another mod's liquid XP. */
    static void anotherFluidComesOut(GameTestHelper helper) {
        String output = NullExpansionConfig.LIQUID_XP_OUTPUT.get();
        List<? extends String> rates = NullExpansionConfig.LIQUID_XP_RATES.get();
        FluidVariant own = FluidVariant.of(ModFluids.LIQUID_XP.get());
        FluidVariant water = FluidVariant.of(Fluids.WATER);
        final long droplets = FluidConstants.BUCKET / 1000;
        try {
            for (String unknown : List.of("gone:liquid_xp", "not an id", "", "minecraft:empty", "minecraft:flowing_water")) {
                NullExpansionConfig.LIQUID_XP_OUTPUT.set(unknown);
                helper.assertTrue(LiquidXp.output() == ModFluids.LIQUID_XP.get(), "Its own instead of \"" + unknown + "\"");
            }
            NullExpansionConfig.LIQUID_XP_OUTPUT.set("minecraft:water");
            for (int rate : new int[]{10, 20, 25, 8, 1}) {
                NullExpansionConfig.LIQUID_XP_RATES.set(List.of("broken", "minecraft:water=0", "minecraft:water=3", "#minecraft:water=" + rate));
                int each = 1000 / rate;
                ItemStack drain = drain(DeepNullTier.REDSTONE, 2 * each + 7);
                ServerPlayer player = SharedGameTests.player(helper, "Other");
                player.setItemInHand(InteractionHand.MAIN_HAND, drain);
                DrainMenu menu = opened(helper, player);
                helper.assertTrue(menu.fluid() == Fluids.WATER, "The screen shows it");
                menu.setCarried(new ItemStack(Items.BUCKET));
                helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_FILL) && menu.getCarried().is(Items.WATER_BUCKET) && points(drain) == each + 7, "A bucket takes " + each + " points");
                helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_POUR) && menu.getCarried().is(Items.BUCKET) && points(drain) == 2 * each + 7, "And gives them back");
                menu.setCarried(new ItemStack(ModFluids.LIQUID_XP_BUCKET.get()));
                helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_POUR) && points(drain) == 2 * each + 57, "Its own still goes in, 50 points a bucket");
                menu.setCarried(ItemStack.EMPTY);

                player.closeContainer();

                var dock = dock(helper, new BlockPos(1, 1, 1), drain);
                var tank = (SlottedStorage<FluidVariant>) FluidStorage.SIDED.find(helper.getLevel(), dock.getBlockPos(), Direction.UP);
                drain = dock.getStoredDeepNull();
                helper.assertTrue(tank.getSlot(0).getResource().equals(water) && tank.getSlot(0).getAmount() == (2L * each + 57) * rate * droplets, "Pipes see it, at its rate");
                helper.assertTrue(tank.getSlot(0).getCapacity() == 32_000L * rate * droplets, "The room depends on the fluid");
                long before = Drain.of(drain).millibuckets();
                try (Transaction transaction = Transaction.openOuter()) {
                    helper.assertValueEqual(tank.extract(own, 1000 * droplets, transaction), 0L, "Only what the config says comes out");
                    long out = 0;
                    long in = 0;
                    for (int amount = 1; amount <= 30; amount++) {
                        out += tank.extract(water, amount * droplets, transaction);
                        in += tank.insert(water, amount * droplets, transaction);
                    }
                    helper.assertTrue(out == in && out > 0 && Drain.of(drain).millibuckets() == before, "Small amounts neither make nor lose XP");
                    transaction.commit();
                }
            }
        } finally {
            NullExpansionConfig.LIQUID_XP_OUTPUT.set(output);
            NullExpansionConfig.LIQUID_XP_RATES.set(rates);
        }
        helper.succeed();
    }

    static void levelsAndPointsAgree(GameTestHelper helper) {
        for (int level : new int[]{0, 1, 15, 16, 17, 30, 31, 32, 100, 500}) {
            long points = PlayerXp.pointsForLevel(level);
            helper.assertValueEqual(PlayerXp.levelForPoints(points), level, "Level " + level);
            helper.assertTrue(level == 0 || PlayerXp.levelForPoints(points - 1) == level - 1, "One point below level " + level);
        }
        ServerPlayer player = SharedGameTests.player(helper, "Levels");
        player.giveExperiencePoints(1395);
        helper.assertTrue(player.experienceLevel == 30 && PlayerXp.points(player) == 1395, "The same as vanilla's own count");
        for (long points = 0; points < 3000; points += 7) {
            PlayerXp.set(player, points);
            helper.assertValueEqual(PlayerXp.points(player), points, "Setting and reading loses nothing");
        }
        helper.succeed();
    }

    static void storeAndTakeMoveLevels(GameTestHelper helper) {
        ItemStack drain = drain(DeepNullTier.GOLD, 0);
        ServerPlayer player = carrying(helper, drain);
        PlayerXp.set(player, PlayerXp.pointsForLevel(30) + 56);
        long total = PlayerXp.points(player);
        DrainMenu menu = opened(helper, player);
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_STORE), "Store 1");
        helper.assertTrue(player.experienceLevel == 29 && Math.abs(player.experienceProgress - 0.5F) < 0.02F, "One level less, with the bar as full as before");
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_STORE + 1) && player.experienceLevel == 19, "Store 10");
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_STORE + 2) && player.experienceLevel == 14, "Store 5");
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_TAKE + 1) && player.experienceLevel == 24, "Take 10");
        helper.assertValueEqual(PlayerXp.points(player) + points(drain), total, "No XP is lost or made");
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_STORE + 4) && PlayerXp.points(player) == 0 && points(drain) == total, "Store all");
        helper.assertFalse(menu.clickMenuButton(player, DrainMenu.BUTTON_STORE), "Nothing left to store");
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_TAKE + 3) && points(drain) == 0 && PlayerXp.points(player) == total, "Take 100 takes what is there");
        helper.assertFalse(menu.clickMenuButton(player, DrainMenu.BUTTON_TAKE + 4), "Nothing left to take");
        helper.succeed();
    }

    static void aFullDrainNullTakesNoMore(GameTestHelper helper) {
        ItemStack drain = drain(DeepNullTier.REDSTONE, 31_900);
        ServerPlayer player = carrying(helper, drain);
        PlayerXp.set(player, 1000);
        DrainMenu menu = opened(helper, player);
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_STORE + 4), "A part still fits");
        helper.assertTrue(points(drain) == 32_000 && PlayerXp.points(player) == 900, "The rest stays with the player");
        helper.succeed();
    }

    /** An Emerald DrainNull holds as much as a number in Minecraft can count. */
    static void aFullEmeraldDrainNullLosesNothing(GameTestHelper helper) {
        ItemStack drain = drain(DeepNullTier.EMERALD, Integer.MAX_VALUE - 1_000L);
        ServerPlayer player = carrying(helper, drain);
        PlayerXp.set(player, 1_500);
        DrainMenu menu = opened(helper, player);
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_STORE + 4) && points(drain) == Integer.MAX_VALUE && PlayerXp.points(player) == 500, "It fills up to the last point");
        helper.assertTrue(CarriedXp.level(player, player.experienceLevel) == 21_863, "All of it counts as levels");
        helper.assertTrue(CarriedXp.payLevels(player, 30, 3) && points(drain) == Integer.MAX_VALUE - 306L, "An enchantment costs what it always does");
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_TAKE + 4) && points(drain) == 0, "Everything comes out at once");
        helper.assertValueEqual(PlayerXp.points(player), Integer.MAX_VALUE - 306L + 500, "And reaches the player");
        helper.succeed();
    }

    static void theScreenShowsWhatIsStored(GameTestHelper helper) {
        ItemStack drain = drain(DeepNullTier.EMERALD, 987_654);
        ServerPlayer player = carrying(helper, drain);
        DrainMenu menu = opened(helper, player);
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_SPEND), "The option can be turned off");
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), helper.getLevel().registryAccess());
        buffer.writeVarInt(menu.tier().ordinalId()).writeVarInt(0).writeVarLong(menu.capacity()).writeBoolean(false);
        DrainMenu client = new DrainMenu(1, player.getInventory(), buffer);
        for (int i = 0; i < 5; i++) {
            // What a synced value looks like after its trip in a short.
            client.setData(i, (short) dataOf(menu, i));
        }
        Drain seen = client.drain();
        Drain stored = Drain.of(drain);
        helper.assertTrue(seen.millibuckets() == stored.millibuckets() && seen.collect() == stored.collect() && seen.spend() == stored.spend(), "The client sees all of it");
        helper.succeed();
    }

    private static int dataOf(DrainMenu menu, int index) {
        Drain drain = menu.drain();
        return index < 4 ? (int) (drain.millibuckets() >> index * 15) & 0x7FFF : (drain.collect() ? 1 : 0) | (drain.spend() ? 2 : 0);
    }

    static void orbsGoInFirst(GameTestHelper helper) {
        ItemStack drain = drain(DeepNullTier.REDSTONE, 31_990);
        ServerPlayer player = carrying(helper, drain);
        Runnable orb = () -> {
            player.takeXpDelay = 0;
            new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 7).playerTouch(player);
        };
        orb.run();
        helper.assertTrue(points(drain) == 31_997 && PlayerXp.points(player) == 0, "The orb goes in the DrainNull");
        orb.run();
        helper.assertTrue(points(drain) == 32_000 && PlayerXp.points(player) == 4, "The player gets what doesn't fit");
        player.giveExperiencePoints(3);
        helper.assertValueEqual(PlayerXp.points(player), 7L, "Other XP is the player's");
        new Drain(0, false, true, false, Optional.empty()).set(drain);
        orb.run();
        helper.assertTrue(points(drain) == 0 && PlayerXp.points(player) == 14, "Not when that is off");
        helper.succeed();
    }

    static void mendingComesBeforeTheDrainNull(GameTestHelper helper) {
        ItemStack drain = drain(DeepNullTier.REDSTONE, 0);
        ServerPlayer player = carrying(helper, drain);
        ItemStack shield = new ItemStack(Items.SHIELD);
        shield.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING), 1);
        shield.setDamageValue(4);
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 7).playerTouch(player);
        helper.assertTrue(shield.getDamageValue() == 0 && points(drain) == 5, "2 points repair the shield, 5 are stored");
        helper.succeed();
    }

    static void anvilsTakeStoredXp(GameTestHelper helper) {
        ItemStack drain = drain(DeepNullTier.GOLD, 1000);
        ServerPlayer player = carrying(helper, drain);
        AnvilMenu menu = new AnvilMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(BlockPos.ZERO)));
        player.containerMenu = menu;
        menu.getSlot(0).set(new ItemStack(Items.DIAMOND_SWORD));
        menu.setItemName("Drained");
        menu.createResult();
        int cost = menu.getCost();
        helper.assertTrue(cost > 0 && menu.getSlot(2).mayPickup(player), "Stored XP counts as levels");
        new Drain(20_000, true, false, false, Optional.empty()).set(drain);
        helper.assertFalse(menu.getSlot(2).mayPickup(player), "Not when that is off");
        new Drain(20_000, true, true, false, Optional.empty()).set(drain);
        menu.clicked(2, 0, ContainerInput.PICKUP, player);
        helper.assertTrue(menu.getCarried().getHoverName().equals(Component.literal("Drained")) || menu.getCarried().has(DataComponents.CUSTOM_NAME), "The sword is renamed");
        helper.assertValueEqual(points(drain), 1000 - PlayerXp.pointsForLevel(cost), "It costs what those levels cost from zero");
        helper.assertValueEqual(player.experienceLevel, 0, "The player pays nothing");
        player.closeContainer();
        helper.succeed();
    }

    static void enchantingTablesTakeStoredXp(GameTestHelper helper) {
        ItemStack drain = drain(DeepNullTier.GOLD, 1300);
        ServerPlayer player = carrying(helper, drain);
        EnchantmentMenu menu = new EnchantmentMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(BlockPos.ZERO)));
        player.containerMenu = menu;
        menu.getSlot(0).set(new ItemStack(Items.DIAMOND_SWORD));
        menu.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 6));
        menu.costs[2] = 30;
        helper.assertFalse(menu.clickMenuButton(player, 2), "1,300 XP is below level 30");
        PlayerXp.set(player, 100);
        helper.assertTrue(menu.clickMenuButton(player, 2) && menu.getSlot(0).getItem().isEnchanted(), "With the player's 100 it is enough");
        helper.assertValueEqual(points(drain), 1300 - (PlayerXp.pointsForLevel(30) - PlayerXp.pointsForLevel(27)), "It costs the way from level 30 to 27");
        helper.assertValueEqual(PlayerXp.points(player), 100L, "The player keeps theirs");
        player.closeContainer();
        helper.succeed();
    }

    static void theRestComesFromThePlayer(GameTestHelper helper) {
        ItemStack drain = drain(DeepNullTier.GOLD, 40);
        ServerPlayer player = carrying(helper, drain);
        ItemStack other = drain(DeepNullTier.REDSTONE, 30);
        player.getInventory().setItem(20, other);
        PlayerXp.set(player, 50);
        helper.assertFalse(CarriedXp.spend(player, 121), "Not more than there is");
        helper.assertTrue(points(drain) == 40 && points(other) == 30 && PlayerXp.points(player) == 50, "Then nothing is taken");
        helper.assertTrue(CarriedXp.spend(player, 100) && points(drain) == 0 && points(other) == 0 && PlayerXp.points(player) == 20, "DrainNulls first, then the player");
        helper.assertFalse(CarriedXp.payLevels(player, 1, 1), "Empty ones leave paying to vanilla");
        helper.assertFalse(CarriedXp.payPoints(player, 5), "And to tables that take points");
        ItemStack filled = drain(DeepNullTier.REDSTONE, 30);
        player.getInventory().setItem(21, filled);
        helper.assertTrue(CarriedXp.payPoints(player, 25) && points(filled) == 5 && PlayerXp.points(player) == 20, "Points are paid from a DrainNull first");
        player.getInventory().setItem(21, ItemStack.EMPTY);
        player.setGameMode(GameType.CREATIVE);
        helper.assertTrue(CarriedXp.spend(player, 1_000_000) && PlayerXp.points(player) == 20, "Creative players pay nothing");
        helper.succeed();
    }

    static void pipesFillADockedDrainNull(GameTestHelper helper) {
        var dock = dock(helper, new BlockPos(1, 1, 1), drain(DeepNullTier.REDSTONE, 31_999));
        var pipe = (SlottedStorage<FluidVariant>) FluidStorage.SIDED.find(helper.getLevel(), dock.getBlockPos(), Direction.UP);
        FluidVariant water = FluidVariant.of(Fluids.WATER);
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertValueEqual(pipe.insert(water, 100, transaction), 0L, "Water is no liquid XP");
        }
        withWaterAsXp(() -> {
            try (Transaction transaction = Transaction.openOuter()) {
                helper.assertValueEqual(pipe.insert(water, 7 * 81, transaction), 7L * 81, "Small amounts count too");
            }
            helper.assertValueEqual(Drain.of(dock.getStoredDeepNull()).millibuckets(), 31_999L * 20, "A cancelled transfer leaves nothing");
            try (Transaction transaction = Transaction.openOuter()) {
                helper.assertValueEqual(pipe.insert(water, 7 * 81, transaction) + pipe.insert(water, 100 * 81, transaction), 20L * 81, "Until it is full");
                transaction.commit();
            }
            helper.assertValueEqual(points(dock.getStoredDeepNull()), 32_000L, "20 mB are 1 point");
            dock.setSideMode(Direction.UP, DockSideMode.BLOCKED);
            helper.assertTrue((SlottedStorage<FluidVariant>) FluidStorage.SIDED.find(helper.getLevel(), dock.getBlockPos(), Direction.UP) == null && pipe.getSlotCount() == 0, "Not through a blocked side");
        });
        helper.succeed();
    }

    static void pullSidesEmptyTanks(GameTestHelper helper) {
        var dock = dock(helper, new BlockPos(1, 1, 1), drain(DeepNullTier.REDSTONE, 0));
        helper.setBlock(new BlockPos(2, 1, 1), Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        Direction side = helper.getTestRotation().rotate(Direction.EAST);
        withWaterAsXp(() -> {
            var item = (DrainNullItem) dock.getStoredDeepNull().getItem();
            dock.setAllSideModes(DockSideMode.NEUTRAL);
            item.dockedTick(helper.getLevel(), dock.getBlockPos(), dock, dock.getStoredDeepNull());
            helper.assertValueEqual(points(dock.getStoredDeepNull()), 0L, "Neutral sides don't pull");
            dock.setSideMode(side, DockSideMode.PULL);
            item.dockedTick(helper.getLevel(), dock.getBlockPos(), dock, dock.getStoredDeepNull());
        });
        helper.assertValueEqual(points(dock.getStoredDeepNull()), 50L, "A bucket is 50 points");
        helper.succeed();
    }

    static void bucketsAreEmptiedIntoIt(GameTestHelper helper) {
        ItemStack drain = drain(DeepNullTier.REDSTONE, 0);
        ServerPlayer player = carrying(helper, drain);
        DrainMenu menu = opened(helper, player);
        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        helper.assertFalse(menu.clickMenuButton(player, DrainMenu.BUTTON_FILL), "Water is no liquid XP");
        withWaterAsXp(() -> {
            helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_FILL), "Clicking the tank empties the bucket");
            helper.assertTrue(menu.getCarried().is(Items.BUCKET) && points(drain) == 50, "The bucket stays");
            player.closeContainer();
            var dock = dock(helper, new BlockPos(1, 1, 1), drain(DeepNullTier.REDSTONE, 0));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            ((DrainNullItem) dock.getStoredDeepNull().getItem()).useItemOnDocked(player, InteractionHand.MAIN_HAND, player.getMainHandItem(), dock);
            helper.assertTrue(points(dock.getStoredDeepNull()) == 50 && player.getMainHandItem().is(Items.BUCKET), "At a dock too");
        });
        helper.succeed();
    }

    static void liquidXpComesOut(GameTestHelper helper) {
        var dock = dock(helper, new BlockPos(1, 1, 1), drain(DeepNullTier.REDSTONE, 60));
        var other = dock(helper, new BlockPos(2, 1, 1), drain(DeepNullTier.IRON, 5));
        FluidVariant xp = FluidVariant.of(ModFluids.LIQUID_XP.get());
        helper.assertFalse(xp.getFluid().builtInRegistryHolder().is(ConventionalFluidTags.EXPERIENCE), "Other mods would count it at 10 mB for a point, and make two of one");
        helper.assertValueEqual(FluidVariantAttributes.getName(xp).getString(), "Liquid XP", "Its name");
        var pipe = (SlottedStorage<FluidVariant>) FluidStorage.SIDED.find(helper.getLevel(), dock.getBlockPos(), Direction.UP);
        helper.assertTrue(pipe.getSlot(0).getResource().equals(xp) && pipe.getSlot(0).getAmount() == 1200 * 81, "Pipes see what is stored");
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertValueEqual(pipe.extract(xp, 5000 * 81, transaction), 1200L * 81, "Not more than there is");
        }
        helper.assertValueEqual(points(dock.getStoredDeepNull()), 60L, "A cancelled transfer takes nothing");
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertValueEqual(pipe.extract(FluidVariant.of(Fluids.WATER), 100 * 81, transaction) + pipe.extract(xp, 210 * 81, transaction), 210L * 81, "Only liquid XP");
            transaction.commit();
        }
        helper.assertValueEqual(Drain.of(dock.getStoredDeepNull()).millibuckets(), 990L, "Half points are kept");
        Direction side = helper.getTestRotation().rotate(Direction.EAST);
        dock.setAllSideModes(DockSideMode.NEUTRAL);
        other.setAllSideModes(DockSideMode.NEUTRAL);
        dock.setSideMode(side, DockSideMode.PUSH);
        for (int i = 0; i < 5; i++) {
            ((DrainNullItem) dock.getStoredDeepNull().getItem()).dockedTick(helper.getLevel(), dock.getBlockPos(), dock, dock.getStoredDeepNull());
        }
        helper.assertTrue(Drain.of(dock.getStoredDeepNull()).millibuckets() == 0 && Drain.of(other.getStoredDeepNull()).millibuckets() == 1090, "Push sides fill tanks and lose nothing");
        helper.succeed();
    }

    /** Counts any liquid XP of its own or in the shared tag at 10 mB for a point and gives it back as its own, here water, like Energized Power's XP Storages. */
    private static final class OtherStorage extends SnapshotParticipant<Long> implements SingleSlotStorage<FluidVariant> {
        private static final long EACH = 10 * FluidConstants.BUCKET / 1000;
        private static final Map<BlockPos, OtherStorage> PLACED = new ConcurrentHashMap<>();
        private long points;

        static {
            FluidStorage.SIDED.registerForBlocks((level, pos, state, entity, side) -> PLACED.get(pos), Blocks.CHISELED_BOOKSHELF);
        }

        static OtherStorage place(GameTestHelper helper, BlockPos pos) {
            helper.setBlock(pos, Blocks.CHISELED_BOOKSHELF);
            OtherStorage storage = new OtherStorage();
            PLACED.put(helper.absolutePos(pos), storage);
            return storage;
        }

        private static boolean takes(FluidVariant resource) {
            return resource.getFluid() == Fluids.WATER || resource.getFluid().builtInRegistryHolder().is(ConventionalFluidTags.EXPERIENCE);
        }

        @Override
        public long insert(FluidVariant resource, long amount, TransactionContext transaction) {
            long taken = takes(resource) ? amount / EACH : 0;
            updateSnapshots(transaction);
            points += taken;
            return taken * EACH;
        }

        @Override
        public long extract(FluidVariant resource, long amount, TransactionContext transaction) {
            long taken = takes(resource) ? Math.min(points, amount / EACH) : 0;
            updateSnapshots(transaction);
            points -= taken;
            return taken * EACH;
        }

        @Override
        public boolean isResourceBlank() {
            return points == 0;
        }

        @Override
        public FluidVariant getResource() {
            return points == 0 ? FluidVariant.blank() : FluidVariant.of(Fluids.WATER);
        }

        @Override
        public long getAmount() {
            return points * EACH;
        }

        @Override
        public long getCapacity() {
            return Long.MAX_VALUE / 2;
        }

        @Override
        protected Long createSnapshot() {
            return points;
        }

        @Override
        protected void readSnapshot(Long before) {
            points = before;
        }
    }

    static void otherRatesMakeNoXp(GameTestHelper helper) {
        var dock = dock(helper, new BlockPos(1, 1, 1), drain(DeepNullTier.REDSTONE, 2_001));
        OtherStorage storage = OtherStorage.place(helper, new BlockPos(2, 1, 1));
        Direction side = helper.getTestRotation().rotate(Direction.EAST);
        FluidVariant own = FluidVariant.of(ModFluids.LIQUID_XP.get());
        String output = NullExpansionConfig.LIQUID_XP_OUTPUT.get();
        List<? extends String> rates = NullExpansionConfig.LIQUID_XP_RATES.get();
        withWaterAsXp(() -> {
            try {
                NullExpansionConfig.LIQUID_XP_RATES.set(List.of("minecraft:water=10"));
                for (String given : List.of(output, "minecraft:water")) {
                    NullExpansionConfig.LIQUID_XP_OUTPUT.set(given);
                    for (int round = 0; round < 4; round++) {
                        for (DockSideMode mode : List.of(DockSideMode.PUSH, DockSideMode.PULL)) {
                            dock.setAllSideModes(DockSideMode.NEUTRAL);
                            dock.setSideMode(side, mode);
                            for (int tick = 0; tick < 200; tick++) {
                                ((DrainNullItem) dock.getStoredDeepNull().getItem()).dockedTick(helper.getLevel(), dock.getBlockPos(), dock, dock.getStoredDeepNull());
                                helper.assertValueEqual(points(dock.getStoredDeepNull()) + storage.points, 2_001L, "XP with " + given + " in round " + round);
                            }
                            helper.assertValueEqual(storage.points, mode == DockSideMode.PUSH ? 2_001L : 0L, "All of it moves on " + mode);
                        }
                    }
                }
                // Pipes and buckets carry the liquid itself, so a storage that counts it in another way must refuse it.
                NullExpansionConfig.LIQUID_XP_OUTPUT.set(output);
                try (Transaction transaction = Transaction.openOuter()) {
                    helper.assertValueEqual(storage.insert(own, FluidConstants.BUCKET, transaction), 0L, "It takes none of the DrainNull's own liquid");
                }
                NullExpansionConfig.LIQUID_XP_OUTPUT.set("minecraft:water");
                dock.setAllSideModes(DockSideMode.NEUTRAL);
                var pipe = (SlottedStorage<FluidVariant>) FluidStorage.SIDED.find(helper.getLevel(), dock.getBlockPos(), Direction.UP);
                helper.assertValueEqual(StorageUtil.move(pipe, storage, resource -> true, FluidConstants.BUCKET, null), FluidConstants.BUCKET, "A pipe with the storage's own liquid");
                helper.assertTrue(points(dock.getStoredDeepNull()) == 1_901 && storage.points == 100, "A bucket of it is 100 points on both sides");
            } finally {
                NullExpansionConfig.LIQUID_XP_OUTPUT.set(output);
                NullExpansionConfig.LIQUID_XP_RATES.set(rates);
                OtherStorage.PLACED.remove(dock.getBlockPos().relative(side));
            }
        });
        helper.succeed();
    }

    static void bucketsAreFilledFromIt(GameTestHelper helper) {
        ItemStack drain = drain(DeepNullTier.REDSTONE, 149);
        ServerPlayer player = carrying(helper, drain);
        DrainMenu menu = opened(helper, player);
        menu.setCarried(new ItemStack(Items.BUCKET));
        helper.assertFalse(menu.clickMenuButton(player, DrainMenu.BUTTON_POUR), "There is nothing to pour");
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_FILL) && menu.getCarried().is(ModFluids.LIQUID_XP_BUCKET.get()) && points(drain) == 99, "A bucket takes 50 points");
        helper.assertTrue(menu.clickMenuButton(player, DrainMenu.BUTTON_POUR) && menu.getCarried().is(Items.BUCKET) && points(drain) == 149, "And gives them back");
        menu.setCarried(new ItemStack(Items.BUCKET, 3));
        int filled = 0;
        for (int i = 0; i < 5; i++) {
            menu.clickMenuButton(player, DrainMenu.BUTTON_FILL);
        }
        for (ItemStack stack : player.getInventory()) {
            filled += stack.is(ModFluids.LIQUID_XP_BUCKET.get()) ? stack.getCount() : 0;
        }
        filled += menu.getCarried().is(ModFluids.LIQUID_XP_BUCKET.get()) ? 1 : 0;
        helper.assertTrue(points(drain) == 49 && filled == 2, "Less than a bucket stays in, got " + filled + " buckets and " + points(drain));
        player.closeContainer();
        player.getInventory().clearContent();
        var dock = dock(helper, new BlockPos(1, 1, 1), drain(DeepNullTier.REDSTONE, 70));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        var item = (DrainNullItem) dock.getStoredDeepNull().getItem();
        item.useItemOnDocked(player, InteractionHand.MAIN_HAND, player.getMainHandItem(), dock);
        helper.assertTrue(points(dock.getStoredDeepNull()) == 20 && player.getMainHandItem().is(ModFluids.LIQUID_XP_BUCKET.get()), "At a dock too");
        item.useItemOnDocked(player, InteractionHand.MAIN_HAND, player.getMainHandItem(), dock);
        helper.assertTrue(points(dock.getStoredDeepNull()) == 70 && player.getMainHandItem().is(Items.BUCKET), "In both directions");
        helper.succeed();
    }

    static void liquidXpIsPlacedInTheWorld(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 4, 1, 2)) {
            boolean trough = pos.getY() == 1 && pos.getZ() == 1 && pos.getX() > 0 && pos.getX() < 4;
            helper.setBlock(pos, trough ? Blocks.AIR : Blocks.STONE);
        }
        ServerPlayer player = SharedGameTests.player(helper, "Pourer");
        for (int x : new int[]{1, 3}) {
            helper.assertTrue(ModFluids.LIQUID_XP_BUCKET.get().emptyContents(player, helper.getLevel(), helper.absolutePos(new BlockPos(x, 1, 1)), null), "It is placed");
        }
        helper.runAfterDelay(50, () -> {
            var middle = helper.getBlockState(new BlockPos(2, 1, 1)).getFluidState();
            helper.assertTrue(middle.getType() == ModFluids.FLOWING_LIQUID_XP.get() && !middle.isSource(), "It flows, but two sources make no third one");
            var state = helper.getBlockState(new BlockPos(1, 1, 1));
            ItemStack bucket = ((BucketPickup) state.getBlock()).pickupBlock(player, helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), state);
            helper.assertTrue(bucket.is(ModFluids.LIQUID_XP_BUCKET.get()), "A bucket picks it up again");
            helper.succeed();
        });
    }

    static void liquidXpSlowsAndCarries(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 2, 3, 2)) {
            helper.setBlock(pos, pos.getY() > 0 && pos.getX() == 1 && pos.getZ() == 1 ? ModFluids.LIQUID_XP_BLOCK.get() : Blocks.STONE);
        }
        var pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(1, 4, 1));
        pig.fallDistance = 30;
        ItemEntity item = helper.spawnItem(Items.DIAMOND, 1.5F, 1.1F, 1.5F);
        item.setDeltaMovement(Vec3.ZERO);
        helper.runAfterDelay(15, () -> {
            double sunk = helper.relativeVec(pig.position()).y;
            helper.assertTrue(pig.getHealth() == pig.getMaxHealth(), "It breaks a fall");
            helper.assertTrue(sunk > 1.5 && sunk < 4, "It sinks slowly, now at " + sunk);
            helper.assertTrue(helper.relativeVec(item.position()).y > 1.3, "Items float up, now at " + helper.relativeVec(item.position()).y);
            helper.succeed();
        });
    }

    static void theDockSidesCanBeSet(GameTestHelper helper) {
        var dock = dock(helper, new BlockPos(1, 1, 1), drain(DeepNullTier.REDSTONE, 5));
        ServerPlayer player = SharedGameTests.player(helper, "Sides");
        player.snapTo(Vec3.atCenterOf(dock.getBlockPos()));
        ((DrainNullItem) dock.getStoredDeepNull().getItem()).openDocked(player, dock, null);
        DrainMenu menu = (DrainMenu) player.containerMenu;
        DockSideMode before = dock.getSideMode(DockFace.TOP);
        menu.act(player, NullMenu.Action.SIDE, DockFace.TOP.ordinal());
        helper.assertTrue(dock.getSideMode(DockFace.TOP) == before.next(), "Forward");
        menu.act(player, NullMenu.Action.SIDE_BACK, DockFace.TOP.ordinal());
        helper.assertTrue(dock.getSideMode(DockFace.TOP) == before, "And back");
        menu.act(player, NullMenu.Action.SIDE, 99);
        dock.setStoredDeepNull(ItemStack.EMPTY);
        helper.assertFalse(menu.stillValid(player) || menu.clickMenuButton(player, DrainMenu.BUTTON_TAKE + 4), "Without the Null the screen does nothing");
        helper.assertValueEqual(PlayerXp.points(player), 0L, "And gives nothing");
        helper.succeed();
    }

    /** Like every other Null: what copies the item doesn't copy what is in it. */
    static void theXpIsInTheWorld(GameTestHelper helper) {
        ItemStack stack = new ItemStack(ModItems.DRAIN_NULLS.get(DeepNullTier.IRON).get());
        Drain.EMPTY.plusPoints(100).set(stack);
        ItemStack copy = stack.copy();
        helper.assertTrue(Drain.of(copy).id().isPresent(), "It has an ID");
        Drain.of(copy).plusPoints(-60).set(copy);
        helper.assertValueEqual(Drain.of(stack).points(), 40L, "A copy of the item has the same XP, not more");
        ItemStack other = new ItemStack(ModItems.DRAIN_NULLS.get(DeepNullTier.IRON).get());
        Drain.EMPTY.plusPoints(7).set(other);
        helper.assertValueEqual(Drain.of(stack).points(), 40L, "Another DrainNull has its own");
        helper.succeed();
    }
}
