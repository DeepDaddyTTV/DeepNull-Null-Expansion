package dev.deepdaddyttv.nullexpansion.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.controller.NullControllerBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullInventory;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.item.DeepNullItem;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlocks;
import dev.deepdaddyttv.nullexpansion.dex.DexMenu;
import dev.deepdaddyttv.nullexpansion.dex.DexNullItem;
import dev.deepdaddyttv.nullexpansion.dex.DexVault;
import dev.deepdaddyttv.nullexpansion.dex.DexVaults;
import dev.deepdaddyttv.nullexpansion.dex.StoredMob;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.menu.UpgradeMenu;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.server.loading.ServerModLoader;

import java.util.function.Consumer;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

final class DexNullGameTests {
    private static final BlockPos MOB = new BlockPos(3, 1, 3);
    /** An animal that gives a fluid other than milk. It exists only on the GameTest server. */
    private static final Identifier FLUID_COW = Identifier.fromNamespaceAndPath("nullexpansion", "test_fluid_cow");
    private static final BlockPos DOCK = new BlockPos(1, 1, 1);

    private DexNullGameTests() {
    }

    // ---- set-up ----

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "DexTest")) {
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

    private static ItemStack hold(ServerPlayer player, DeepNullTier tier) {
        ItemStack stack = new ItemStack(ModItems.DEX_NULLS.get(tier).get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return stack;
    }

    private static DexVault vault(GameTestHelper helper, ItemStack stack) {
        return DexVaults.open(helper.getLevel().getServer(), stack);
    }

    private static ItemStack bait(ServerPlayer player, int count) {
        ItemStack bait = new ItemStack(ModItems.BAIT.get(), count);
        player.getInventory().setItem(20, bait);
        return bait;
    }

    private static <T extends Mob> T spawn(GameTestHelper helper, EntityType<T> type) {
        floor(helper);
        T mob = helper.spawnWithNoFreeWill(type, MOB);
        if (mob instanceof net.minecraft.world.entity.AgeableMob ageable) {
            ageable.setAge(0);
        }
        return mob;
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
    }

    private static void click(ServerPlayer player, Mob mob) {
        player.interactOn(mob, InteractionHand.MAIN_HAND, Vec3.ZERO);
    }

    /** Right-clicks the top of a floor block. */
    private static void clickFloor(GameTestHelper helper, ServerPlayer player, BlockPos above) {
        BlockPos floor = helper.absolutePos(above.below());
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0.0D, 0.5D, 0.0D), Direction.UP, floor, false));
    }

    private static Identifier id(String path) {
        return Identifier.withDefaultNamespace(path);
    }

    private static int count(DexVault vault) {
        return vault.mobs().stream().mapToInt(StoredMob::count).sum();
    }

    private static DeepNullInventory inventory(GameTestHelper helper, ItemStack stack) {
        return new DeepNullInventory(((DeepNullItem) stack.getItem()).tier(), stack, helper.getLevel().registryAccess(), null);
    }

    private static ItemStack deepNull(GameTestHelper helper, Item item, int count) {
        ItemStack stack = new ItemStack(dev.deepdaddyttv.deepnullreforged.registry.ModItems.IRON_DEEP_NULL.get());
        if (count > 0) {
            inventory(helper, stack).insertForAutomation(new ItemStack(item, count), false);
        }
        return stack;
    }

    private static ItemStack dampNull() {
        return new ItemStack(dev.deepdaddyttv.deepnullreforged.registry.ModItems.IRON_DAMP_NULL.get());
    }

    private static int stored(DeepNullInventory inventory, Item item) {
        int total = 0;
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            total += stack.is(item) ? stack.getCount() : 0;
        }
        return total;
    }

    private static int milk(DeepNullInventory inventory) {
        return fluid(inventory, NeoForgeMod.MILK.get());
    }

    private static int fluid(DeepNullInventory inventory, Fluid fluid) {
        return inventory.drainFluid(new FluidStack(fluid, Integer.MAX_VALUE), true).getAmount();
    }

    private static DeepNullDockBlockEntity dock(GameTestHelper helper, BlockPos pos, ItemStack docked) {
        helper.setBlock(pos, ModBlocks.DEEP_NULL_DOCK.get());
        var dock = (DeepNullDockBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        dock.setStoredDeepNull(docked);
        return dock;
    }

    /** A DexNull with one upgrade and some mobs, ready to dock or carry. */
    private static ItemStack worker(GameTestHelper helper, NullUpgrade upgrade, String mob, int count) {
        ItemStack stack = new ItemStack(ModItems.DEX_NULLS.get(DeepNullTier.IRON).get());
        DexVault vault = vault(helper, stack);
        if (count > 0) {
            vault.add(id(mob), new CompoundTag(), count);
        }
        vault.setUpgrade(upgrade, new ItemStack(ModItems.UPGRADES.get(upgrade).get()));
        return stack;
    }

    /** Ticks a carried DexNull through one full interval of an upgrade without waiting for it. */
    private static void run(GameTestHelper helper, ServerPlayer player, ItemStack stack, NullUpgrade upgrade) {
        vault(helper, stack).makeDue(upgrade, helper.getLevel().getGameTime());
        ((DexNullItem) stack.getItem()).inventoryTick(stack, helper.getLevel(), player, null);
    }

    private static void run(GameTestHelper helper, DeepNullDockBlockEntity dock, NullUpgrade upgrade) {
        ItemStack stack = dock.getStoredDeepNull();
        vault(helper, stack).makeDue(upgrade, helper.getLevel().getGameTime());
        ((DexNullItem) stack.getItem()).dockedTick(helper.getLevel(), dock.getBlockPos(), dock, stack);
    }

    // ---- catching and releasing ----

    static void catchingUsesBaitAndReleasingBringsTheMobBack(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = hold(player, DeepNullTier.REDSTONE);
        Sheep sheep = spawn(helper, EntityTypes.SHEEP);
        sheep.setColor(DyeColor.LIME);
        click(player, sheep);
        helper.assertTrue(sheep.isAlive() && count(vault(helper, stack)) == 0, "Without Bait nothing is caught");
        ItemStack bait = bait(player, 2);
        click(player, sheep);
        helper.assertTrue(sheep.isRemoved() && bait.getCount() == 1, "It is caught for one Bait");
        helper.assertTrue(count(vault(helper, stack)) == 1, "It is stored");
        helper.assertTrue(stack.get(ModComponents.DEX_LINK.get()).kinds() == 1, "The tooltip knows");
        clickFloor(helper, player, MOB);
        helper.assertTrue(count(vault(helper, stack)) == 0, "It leaves the DexNull");
        List<Sheep> back = helper.getEntities(EntityTypes.SHEEP, MOB, 2.0D);
        helper.assertTrue(back.size() == 1 && back.getFirst().getColor() == DyeColor.LIME, "The lime sheep is back once");
        helper.assertTrue(!back.getFirst().getUUID().equals(sheep.getUUID()), "It has an identity of its own");
        clickFloor(helper, player, MOB);
        helper.assertTrue(helper.getEntities(EntityTypes.SHEEP, MOB, 2.0D).size() == 1, "An empty DexNull releases nothing");
        helper.succeed();
    }

    static void equalMobsShareASlot(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = hold(player, DeepNullTier.REDSTONE);
        bait(player, 20);
        for (EntityType<? extends Mob> type : List.of(EntityTypes.COW, EntityTypes.CHICKEN, EntityTypes.PIG, EntityTypes.RABBIT)) {
            int before = vault(helper, stack).mobs().size();
            for (int i = 0; i < 3; i++) {
                Mob mob = spawn(helper, type);
                mob.setHealth(mob.getMaxHealth() - i);
                mob.setYRot(40.0F * i);
                mob.tickCount += 50 * i;
                click(player, mob);
            }
            helper.assertTrue(vault(helper, stack).mobs().size() == before + 1, "Three alike share one slot: " + type.toShortString());
        }
        Sheep red = spawn(helper, EntityTypes.SHEEP);
        red.setColor(DyeColor.RED);
        click(player, red);
        Sheep blue = spawn(helper, EntityTypes.SHEEP);
        blue.setColor(DyeColor.BLUE);
        click(player, blue);
        helper.assertTrue(vault(helper, stack).mobs().size() == 6, "Sheep of two colours are two kinds");
        helper.succeed();
    }

    static void bossesPetsAndRiddenMobsAreRefused(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = hold(player, DeepNullTier.REDSTONE);
        ItemStack bait = bait(player, 5);
        Mob wither = spawn(helper, EntityTypes.WITHER);
        click(player, wither);
        helper.assertTrue(wither.isAlive(), "A boss stays");
        wither.discard();
        TamableAnimal wolf = spawn(helper, EntityTypes.WOLF);
        wolf.tame(player(helper));
        click(player, wolf);
        helper.assertTrue(wolf.isAlive(), "Another player's pet stays");
        wolf.tame(player);
        Mob rider = spawn(helper, EntityTypes.CHICKEN);
        rider.startRiding(wolf, true, true);
        click(player, wolf);
        click(player, rider);
        helper.assertTrue(wolf.isAlive() && rider.isAlive(), "A ridden mob and its rider stay");
        helper.assertTrue(bait.getCount() == 5, "No Bait is used");
        rider.stopRiding();
        click(player, wolf);
        helper.assertTrue(wolf.isRemoved() && count(vault(helper, stack)) == 1, "The player's own pet can be caught");
        clickFloor(helper, player, MOB);
        var back = helper.getEntities(EntityTypes.WOLF, MOB, 2.0D);
        helper.assertTrue(back.size() == 1 && back.getFirst().getOwnerReference().getUUID().equals(player.getUUID()), "It still belongs to them");
        helper.succeed();
    }

    static void aDonkeysChestIsNeverCopied(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = hold(player, DeepNullTier.REDSTONE);
        bait(player, 5);
        Donkey donkey = spawn(helper, EntityTypes.DONKEY);
        donkey.setTamed(true);
        donkey.getSlot(499).set(new ItemStack(Items.CHEST));
        donkey.getSlot(500).set(new ItemStack(Items.DIAMOND, 5));
        click(player, donkey);
        helper.assertTrue(donkey.isRemoved() && helper.getEntities(EntityTypes.ITEM, MOB, 6.0D).isEmpty(), "Nothing drops");
        clickFloor(helper, player, MOB);
        var back = helper.getEntities(EntityTypes.DONKEY, MOB, 2.0D);
        helper.assertTrue(back.size() == 1 && back.getFirst().hasChest(), "The donkey has its chest");
        int diamonds = 0;
        for (int slot = 0; slot < 15; slot++) {
            var access = back.getFirst().getSlot(500 + slot);
            diamonds += access != null && access.get().is(Items.DIAMOND) ? access.get().getCount() : 0;
        }
        helper.assertTrue(diamonds == 5, "With the five diamonds in it, got " + diamonds);
        helper.assertTrue(count(vault(helper, stack)) == 0, "None is left inside");
        helper.succeed();
    }

    static void slotsAndCapacityAreLimits(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = hold(player, DeepNullTier.REDSTONE);
        ItemStack bait = bait(player, 5);
        DexVault vault = vault(helper, stack);
        for (int i = 0; i < DeepNullTier.REDSTONE.slotCount(); i++) {
            CompoundTag data = new CompoundTag();
            data.putInt("test", i);
            vault.add(id("pig"), data, 1);
        }
        Mob cow = spawn(helper, EntityTypes.COW);
        click(player, cow);
        helper.assertTrue(cow.isAlive() && bait.getCount() == 5, "No slot is free");
        ItemStack second = hold(player, DeepNullTier.REDSTONE);
        click(player, cow);
        StoredMob cows = vault(helper, second).mobs().getFirst();
        vault(helper, second).add(cows.typeId(), cows.data(), DeepNullTier.REDSTONE.perSlotCapacity() - 1);
        Mob another = spawn(helper, EntityTypes.COW);
        click(player, another);
        helper.assertTrue(another.isAlive() && cows.count() == DeepNullTier.REDSTONE.perSlotCapacity(), "A full slot stays at its limit");
        helper.succeed();
    }

    /** Every way round next to the room's wall, where a cow only fits closer to the player. */
    static void releasesNextToAWall(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = hold(player, DeepNullTier.CREATIVE);
        floor(helper);
        vault(helper, stack).add(id("cow"), new CompoundTag(), 1);
        for (int x = 0; x < 3; x++) {
            helper.setBlock(new BlockPos(x, 1, 0), Blocks.STONE);
        }
        for (int angle = 0; angle < 360; angle += 5) {
            player.setYRot(angle);
            stack.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            List<Cow> cows = helper.getEntities(EntityTypes.COW, DOCK, 5.0D);
            helper.assertTrue(cows.size() == 1, "A cow comes out facing " + angle + ", not " + cows.size());
            helper.assertTrue(helper.getLevel().noCollision(cows.getFirst()), "It isn't inside a block, facing " + angle);
            cows.getFirst().discard();
        }
        helper.succeed();
    }

    /** The click is on the wall itself, so the mob belongs in the block next to it, where a wide one needs more room. */
    static void releasesWhenTheWallIsClicked(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = hold(player, DeepNullTier.REDSTONE);
        floor(helper);
        DexVault vault = vault(helper, stack);
        for (int x = 0; x < 7; x++) {
            helper.setBlock(new BlockPos(x, 1, 0), Blocks.STONE);
            helper.setBlock(new BlockPos(x, 2, 0), Blocks.STONE);
        }
        for (String kind : List.of("cow", "horse", "spider")) {
            vault.add(id(kind), new CompoundTag(), 1);
            clickWall(helper, player, new BlockPos(3, 1, 0));
            helper.assertTrue(count(vault(helper, stack)) == 0, "The " + kind + " comes out next to the wall");
            List<Mob> mobs = helper.getLevel().getEntitiesOfClass(Mob.class, new AABB(helper.absolutePos(new BlockPos(3, 1, 1))).inflate(2.0D));
            helper.assertTrue(mobs.size() == 1, "There is one " + kind + ", not " + mobs.size());
            helper.assertTrue(helper.getLevel().noCollision(mobs.getFirst()), "The " + kind + " isn't inside a block");
            mobs.getFirst().discard();
        }
        // One block of room between walls: it stays inside, and doesn't end up behind one of them.
        for (BlockPos wall : List.of(new BlockPos(2, 1, 1), new BlockPos(4, 1, 1), new BlockPos(3, 1, 2))) {
            helper.setBlock(wall, Blocks.STONE);
            helper.setBlock(wall.above(), Blocks.STONE);
        }
        vault.add(id("horse"), new CompoundTag(), 1);
        clickWall(helper, player, new BlockPos(3, 1, 0));
        helper.assertTrue(count(vault(helper, stack)) == 1, "Without room the horse stays stored");
        helper.succeed();
    }

    private static void clickWall(GameTestHelper helper, ServerPlayer player, BlockPos wall) {
        BlockPos at = helper.absolutePos(wall);
        // Which side of the wall faces the room depends on how the test is turned.
        BlockPos room = helper.absolutePos(wall.south()).subtract(at);
        Direction side = Direction.getApproximateNearest(room.getX(), room.getY(), room.getZ());
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(at).relative(side, 0.5D), side, at, false);
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    static void noRoomKeepsTheMobInside(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = hold(player, DeepNullTier.REDSTONE);
        floor(helper);
        vault(helper, stack).add(id("iron_golem"), new CompoundTag(), 1);
        helper.setBlock(MOB.above(2), Blocks.STONE);
        clickFloor(helper, player, MOB);
        helper.assertTrue(count(vault(helper, stack)) == 1, "It doesn't fit under the block, so it stays");
        helper.setBlock(MOB.above(2), Blocks.AIR);
        clickFloor(helper, player, MOB);
        helper.assertTrue(count(vault(helper, stack)) == 0, "With room it comes out");
        ItemStack creative = hold(player, DeepNullTier.CREATIVE);
        vault(helper, creative).add(id("pig"), new CompoundTag(), 1);
        clickFloor(helper, player, new BlockPos(1, 1, 6));
        helper.assertTrue(count(vault(helper, creative)) == 1, "The creative DexNull doesn't run out");
        helper.succeed();
    }

    static void menuSelectsReleasesAndTakesUpgrades(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = hold(player, DeepNullTier.REDSTONE);
        floor(helper);
        DexVault vault = vault(helper, stack);
        vault.add(id("pig"), new CompoundTag(), 2);
        vault.add(id("cow"), new CompoundTag(), 2);
        player.setShiftKeyDown(true);
        stack.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        DexMenu menu = (DexMenu) player.containerMenu;
        menu.broadcastChanges();
        helper.assertTrue(menu.mobs().size() == 2, "The screen gets both kinds");
        menu.select(menu.mobs().get(1).id());
        menu.release(player, menu.mobs().get(1).id());
        menu.broadcastChanges();
        helper.assertTrue(menu.selected().count() == 1 && helper.getEntities(EntityTypes.COW, DOCK, 5.0D).size() == 1, "A cow comes out");
        menu.release(player, menu.mobs().get(1).id());
        menu.release(player, 999);
        helper.assertTrue(vault.mobs().size() == 1 && vault.selected().typeId().equals(id("pig")), "The last cow frees its slot");

        menu.act(player, NullMenu.Action.OPEN_UPGRADES, 0);
        UpgradeMenu upgrades = (UpgradeMenu) player.containerMenu;
        player.getInventory().setItem(12, new ItemStack(ModItems.UPGRADES.get(NullUpgrade.MILK).get()));
        for (int slot = 0; slot < upgrades.slots.size(); slot++) {
            if (upgrades.slots.get(slot).container == player.getInventory() && upgrades.slots.get(slot).getContainerSlot() == 12) {
                upgrades.quickMoveStack(player, slot);
            }
        }
        helper.assertTrue(vault.has(NullUpgrade.MILK) && player.getInventory().getItem(12).isEmpty(), "Shift-click installs an upgrade in its own slot");
        helper.succeed();
    }

    // ---- upgrades ----

    static void netCatchesWhatItMayWithBait(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = worker(helper, NullUpgrade.NET, "cow", 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        ItemStack bait = bait(player, 1);
        Mob cow = spawn(helper, EntityTypes.COW);
        Mob named = spawn(helper, EntityTypes.COW);
        named.setCustomName(net.minecraft.network.chat.Component.literal("Bessie"));
        run(helper, player, stack, NullUpgrade.NET);
        helper.assertTrue(cow.isAlive(), "By default only stored kinds are caught");
        vault(helper, stack).add(id("cow"), new CompoundTag(), 1);
        run(helper, player, stack, NullUpgrade.NET);
        helper.assertTrue(cow.isRemoved() && bait.isEmpty(), "A stored kind is caught for a Bait");
        helper.assertTrue(named.isAlive(), "A named one is left alone");
        Mob other = spawn(helper, EntityTypes.COW);
        run(helper, player, stack, NullUpgrade.NET);
        helper.assertTrue(other.isAlive(), "Not without Bait");
        helper.succeed();
    }

    /** Claims mods stop these two events. */
    static void claimsKeepTheirMobs(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = worker(helper, NullUpgrade.NET, "cow", 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        ItemStack bait = bait(player, 2);
        Mob cow = spawn(helper, EntityTypes.COW);
        BlockPos claimed = helper.absolutePos(MOB);
        Consumer<PlayerInteractEvent.EntityInteract> guard = event -> {
            if (event.getTarget() == cow) {
                helper.assertTrue(event.getEntity().getUUID().equals(player.getUUID()) && event.getItemStack().is(ModItems.BAIT.get()), "It asks for the player with Bait");
                event.setCanceled(true);
            }
        };
        Consumer<BlockEvent.EntityPlaceEvent> land = event -> event.setCanceled(event.isCanceled() || event.getPos().equals(claimed));
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.EntityInteract.class, guard);
        NeoForge.EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, land);
        try {
            run(helper, player, stack, NullUpgrade.NET);
            helper.assertTrue(cow.isAlive() && bait.getCount() == 2 && count(vault(helper, stack)) == 1, "A claimed mob stays, and so does the Bait");
            clickFloor(helper, player, MOB);
            helper.assertTrue(count(vault(helper, stack)) == 1 && helper.getLevel().getBlockState(claimed).isAir(), "No mob is let out in a claim");
        } finally {
            NeoForge.EVENT_BUS.unregister(guard);
            NeoForge.EVENT_BUS.unregister(land);
        }
        // Some only look at mobs, since no block is placed.
        Consumer<PlayerInteractEvent.EntityInteract> mobsOnly = event -> event.setCanceled(event.isCanceled() || event.getTarget().blockPosition().equals(claimed));
        cow.setPos(cow.position().add(2.0D, 0.0D, 0.0D));
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.EntityInteract.class, mobsOnly);
        try {
            clickFloor(helper, player, MOB);
            helper.assertTrue(count(vault(helper, stack)) == 1, "Not when the claim only protects mobs either");
        } finally {
            NeoForge.EVENT_BUS.unregister(mobsOnly);
        }
        run(helper, player, stack, NullUpgrade.NET);
        helper.assertTrue(cow.isRemoved() && bait.getCount() == 1 && count(vault(helper, stack)) == 2, "Without the claim it is caught");
        clickFloor(helper, player, MOB);
        helper.assertTrue(count(vault(helper, stack)) == 1, "And can be let out");
        helper.succeed();
    }

    /** Two docked copies share the mobs. Only one of them has food next to it. */
    static void linkedNullsTakeTurns(GameTestHelper helper) {
        ItemStack stack = worker(helper, NullUpgrade.BREEDING, "cow", 2);
        var alone = dock(helper, DOCK, stack.copy());
        var fed = dock(helper, new BlockPos(5, 1, 5), stack.copy());
        var food = dock(helper, new BlockPos(6, 1, 5), deepNull(helper, Items.WHEAT, 11));
        DexVault vault = vault(helper, stack);
        vault.makeDue(NullUpgrade.BREEDING, helper.getLevel().getGameTime());
        for (int round = 0; round < 3; round++) {
            for (var dock : List.of(alone, fed)) {
                ItemStack docked = dock.getStoredDeepNull();
                ((DexNullItem) docked.getItem()).dockedTick(helper.getLevel(), dock.getBlockPos(), dock, docked);
            }
        }
        helper.assertValueEqual(count(vault), 3, "The one with food bred once, although the other was asked first");
        helper.assertValueEqual(stored(food.createInventory(), Items.WHEAT), 9, "For two wheat");
        helper.succeed();
    }

    static void breedingUsesFoodFromCarriedDeepNulls(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = worker(helper, NullUpgrade.BREEDING, "cow", 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        run(helper, player, stack, NullUpgrade.BREEDING);
        helper.assertTrue(count(vault(helper, stack)) == 2, "Nothing without food");
        ItemStack wheat = deepNull(helper, Items.WHEAT, 4);
        player.getInventory().setItem(10, wheat);
        run(helper, player, stack, NullUpgrade.BREEDING);
        helper.assertTrue(count(vault(helper, stack)) == 3, "One pair has one young, got " + count(vault(helper, stack)));
        helper.assertTrue(stored(inventory(helper, wheat), Items.WHEAT) == 2, "For two wheat");
        run(helper, player, stack, NullUpgrade.BREEDING);
        helper.assertTrue(count(vault(helper, stack)) == 3 && stored(inventory(helper, wheat), Items.WHEAT) == 2, "The last item of a slot is kept, so two aren't free");
        helper.succeed();
    }

    static void breedingUsesTouchingAndControllerDocks(GameTestHelper helper) {
        var dex = dock(helper, DOCK, worker(helper, NullUpgrade.BREEDING, "pig", 2));
        var far = dock(helper, new BlockPos(5, 1, 5), deepNull(helper, Items.CARROT, 10));
        run(helper, dex, NullUpgrade.BREEDING);
        helper.assertTrue(count(vault(helper, dex.getStoredDeepNull())) == 2, "A dock that isn't connected gives nothing");
        BlockPos controllerPos = new BlockPos(1, 1, 5);
        helper.setBlock(controllerPos, ModBlocks.NULL_CONTROLLER.get());
        var controller = (NullControllerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(controllerPos));
        controller.link(dex.getBlockPos());
        controller.link(far.getBlockPos());
        run(helper, dex, NullUpgrade.BREEDING);
        helper.assertTrue(count(vault(helper, dex.getStoredDeepNull())) == 3 && stored(far.createInventory(), Items.CARROT) == 8, "The controller connects them");
        var near = dock(helper, DOCK.east(), deepNull(helper, Items.POTATO, 10));
        run(helper, dex, NullUpgrade.BREEDING);
        helper.assertTrue(count(vault(helper, dex.getStoredDeepNull())) == 4 && stored(near.createInventory(), Items.POTATO) == 8, "A touching dock works too");
        helper.succeed();
    }

    static void milkGoesIntoADampNull(GameTestHelper helper) {
        var dex = dock(helper, DOCK, worker(helper, NullUpgrade.MILK, "cow", 3));
        vault(helper, dex.getStoredDeepNull()).add(id("pig"), new CompoundTag(), 3);
        var damp = dock(helper, DOCK.east(), dampNull());
        run(helper, dex, NullUpgrade.MILK);
        helper.assertTrue(milk(damp.createInventory()) == 3000, "Three cows give three buckets, got " + milk(damp.createInventory()));
        ServerPlayer player = player(helper);
        ItemStack carried = worker(helper, NullUpgrade.MILK, "goat", 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, carried);
        ItemStack carriedDamp = dampNull();
        player.getInventory().setItem(9, carriedDamp);
        run(helper, player, carried, NullUpgrade.MILK);
        helper.assertTrue(milk(inventory(helper, carriedDamp)) == 1000, "Carried works too");
        helper.succeed();
    }

    @SuppressWarnings("unchecked")
    static void registerMob(IEventBus modEventBus) {
        modEventBus.addListener((RegisterEvent event) -> {
            if (ServerModLoader.isGameTestServer()) {
                event.register(Registries.ENTITY_TYPE, FLUID_COW, () -> EntityType.Builder.<Cow>of(FluidCow::new, MobCategory.CREATURE)
                        .noLootTable().build(ResourceKey.create(Registries.ENTITY_TYPE, FLUID_COW)));
            }
        });
        modEventBus.addListener((EntityAttributeCreationEvent event) -> {
            if (ServerModLoader.isGameTestServer()) {
                event.put((EntityType<Cow>) BuiltInRegistries.ENTITY_TYPE.getValue(FLUID_COW), Cow.createAttributes().build());
            }
        });
    }

    /** Fills a bucket with lava, like the cows of fluid cow mods. */
    private static final class FluidCow extends Cow {
        private FluidCow(EntityType<? extends Cow> type, Level level) {
            super(type, level);
        }

        @Override
        public InteractionResult mobInteract(Player player, InteractionHand hand) {
            if (!player.getItemInHand(hand).is(Items.BUCKET)) {
                return InteractionResult.PASS;
            }
            player.setItemInHand(hand, ItemUtils.createFilledResult(player.getItemInHand(hand), player, new ItemStack(Items.LAVA_BUCKET)));
            return InteractionResult.SUCCESS;
        }
    }

    static void otherFluidsGoIntoADampNullToo(GameTestHelper helper) {
        ItemStack stack = worker(helper, NullUpgrade.MILK, "cow", 1);
        vault(helper, stack).add(FLUID_COW, new CompoundTag(), 3);
        var dex = dock(helper, DOCK, stack);
        var damp = dock(helper, DOCK.east(), dampNull());
        run(helper, dex, NullUpgrade.MILK);
        var tanks = damp.createInventory();
        helper.assertTrue(fluid(tanks, Fluids.LAVA) == 1000 && milk(tanks) == 1000, "One bucket of lava and one of milk");
        run(helper, dex, NullUpgrade.MILK);
        helper.assertTrue(fluid(damp.createInventory(), Fluids.LAVA) == 2000, "Another bucket every run");
        helper.succeed();
    }

    static void woolGoesIntoADeepNull(GameTestHelper helper) {
        CompoundTag lime = new CompoundTag();
        lime.putByte("Color", (byte) DyeColor.LIME.getId());
        var dex = dock(helper, DOCK, worker(helper, NullUpgrade.SHEAR, "sheep", 0));
        vault(helper, dex.getStoredDeepNull()).add(id("sheep"), lime, 4);
        vault(helper, dex.getStoredDeepNull()).add(id("mooshroom"), new CompoundTag(), 4);
        var deep = dock(helper, DOCK.east(), deepNull(helper, Items.AIR, 0));
        run(helper, dex, NullUpgrade.SHEAR);
        int wool = stored(deep.createInventory(), Items.WOOL.lime());
        helper.assertTrue(wool >= 4 && wool <= 12, "Four sheep give one to three wool each, got " + wool);
        helper.assertTrue(count(vault(helper, dex.getStoredDeepNull())) == 8, "The animals stay");
        helper.assertTrue(helper.getEntities(EntityTypes.ITEM, DOCK, 6.0D).isEmpty(), "Nothing drops");
        run(helper, dex, NullUpgrade.SHEAR);
        helper.assertTrue(stored(deep.createInventory(), Items.WOOL.lime()) >= wool + 4, "The wool grows back");
        helper.succeed();
    }

    static void upgradesRunOnTheirOwnInADock(GameTestHelper helper) {
        var dex = dock(helper, DOCK, worker(helper, NullUpgrade.NET, "chicken", 1));
        var deep = dock(helper, DOCK.east(), deepNull(helper, ModItems.BAIT.get(), 3));
        spawn(helper, EntityTypes.CHICKEN);
        helper.succeedWhen(() -> {
            helper.assertTrue(count(vault(helper, dex.getStoredDeepNull())) == 2, "The docked Net Upgrade catches the chicken");
            helper.assertTrue(stored(deep.createInventory(), ModItems.BAIT.get()) == 2, "With Bait from the DeepNull next to it");
        });
    }

    // ---- keeping things ----

    static void contentsSurviveSavingAndMissingMods(GameTestHelper helper) {
        ItemStack stack = worker(helper, NullUpgrade.SHEAR, "sheep", 7);
        DexVault vault = vault(helper, stack);
        vault.add(Identifier.fromNamespaceAndPath("removedmod", "beast"), new CompoundTag(), 2);
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        DexVault loaded = DexVault.CODEC.parse(ops, DexVault.CODEC.encodeStart(ops, vault).getOrThrow()).getOrThrow();
        helper.assertTrue(loaded.id().equals(vault.id()) && count(loaded) == 9 && loaded.has(NullUpgrade.SHEAR), "Everything loads again");
        ServerPlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        floor(helper);
        vault.select(vault.mobs().get(1).id());
        clickFloor(helper, player, MOB);
        helper.assertTrue(vault.mobs().get(1).count() == 2, "A mob whose mod is missing stays inside");
        helper.succeed();
    }

    static void tierUpgradeKeepsMobs(GameTestHelper helper) {
        ItemStack stack = new ItemStack(ModItems.DEX_NULLS.get(DeepNullTier.REDSTONE).get());
        DexVault vault = vault(helper, stack);
        vault.add(id("pig"), new CompoundTag(), 5);
        ItemStack panel = new ItemStack(dev.deepdaddyttv.deepnullreforged.registry.ModItems.LAPIS_PANEL.get());
        ItemStack bait = new ItemStack(ModItems.BAIT.get());
        CraftingInput input = CraftingInput.of(3, 3, List.of(bait, panel, bait, panel, stack, panel, bait, panel, bait));
        ItemStack result = helper.getLevel().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .orElseThrow().value().assemble(input);
        helper.assertTrue(result.is(ModItems.DEX_NULLS.get(DeepNullTier.LAPIS).get()), "It becomes the next tier");
        helper.assertTrue(vault(helper, result) == vault && count(vault) == 5, "With the same mobs inside");
        helper.succeed();
    }

    static void everythingCanBeCrafted(GameTestHelper helper) {
        var recipes = helper.getLevel().getServer().getRecipeManager();
        for (String name : List.of("bait", "dex_null_0", "dex_null_5", "dex_net_upgrade", "dex_breeding_upgrade", "dex_milk_upgrade", "dex_shear_upgrade")) {
            helper.assertTrue(recipes.byKey(ResourceKey.create(Registries.RECIPE,
                    dev.deepdaddyttv.nullexpansion.NullExpansion.id(name))).isPresent(), "Recipe loads: " + name);
        }
        helper.succeed();
    }

    static void dockedScreensOpenAndCloseWithTheNull(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        for (ItemStack stack : List.of(new ItemStack(ModItems.DEX_NULLS.get(DeepNullTier.IRON).get()), new ItemStack(ModItems.DRIP_NULLS.get(DeepNullTier.IRON).get()))) {
            var dock = dock(helper, DOCK, stack);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.gameMode.useItemOn(player, helper.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(dock.getBlockPos()), Direction.UP, dock.getBlockPos(), false));
            helper.assertTrue(player.containerMenu instanceof dev.deepdaddyttv.nullexpansion.menu.NullMenu && player.containerMenu.stillValid(player),
                    "Clicking the dock opens it: " + stack.getHoverName().getString());
            dock.setStoredDeepNull(ItemStack.EMPTY);
            helper.assertTrue(!player.containerMenu.stillValid(player), "It closes once the Null is gone");
            player.closeContainer();
        }
        helper.succeed();
    }
}
