package dev.deepdaddyttv.nullexpansion.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.drip.DripMending;
import dev.deepdaddyttv.nullexpansion.drip.DripMenu;
import dev.deepdaddyttv.nullexpansion.drip.DripNullItem;
import dev.deepdaddyttv.nullexpansion.drip.DripSwap;
import dev.deepdaddyttv.nullexpansion.drip.DripTimer;
import dev.deepdaddyttv.nullexpansion.drip.DripVault;
import dev.deepdaddyttv.nullexpansion.drip.DripVaults;
import dev.deepdaddyttv.nullexpansion.drip.Loadout;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.function.Consumer;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

final class DripNullGameTests {
    private static final int NULL_SLOT = 8;
    private static final int HELMET = 39;

    private DripNullGameTests() {
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "DripTest")) {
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

    private static ItemStack giveNull(ServerPlayer player, DeepNullTier tier) {
        ItemStack stack = new ItemStack(ModItems.DRIP_NULLS.get(tier).get());
        player.getInventory().setItem(NULL_SLOT, stack);
        return stack;
    }

    private static void put(ServerPlayer player, int slot, Item item) {
        player.getInventory().setItem(slot, new ItemStack(item));
    }

    private static boolean has(ServerPlayer player, int slot, Item item) {
        return player.getInventory().getItem(slot).is(item);
    }

    private static DripMenu openMenu(ServerPlayer player, DripMenu.View view) {
        DripMenu.open(player, new NullPlace.Held(player, NULL_SLOT), view);
        return (DripMenu) player.containerMenu;
    }

    private static void toggle(GameTestHelper helper, ServerPlayer player, DripVault vault) {
        DripSwap.Result result = DripSwap.toggleSelected(player, vault);
        helper.assertTrue(result.success(), "Change should work: " + result.message().getString());
    }

    private static void select(ServerPlayer player, int index) {
        openMenu(player, DripMenu.View.LOADOUT).clickMenuButton(player, DripMenu.BUTTON_SELECT + index);
    }

    /** Copies of an item on the player, on the cursor and in the vault. */
    private static int countEverywhere(ServerPlayer player, DripVault vault, Item item) {
        int count = player.containerMenu.getCarried().is(item) ? player.containerMenu.getCarried().getCount() : 0;
        for (int slot = 0; slot < Loadout.SIZE; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            count += stack.is(item) ? stack.getCount() : 0;
            for (int i = 0; i < vault.size(); i++) {
                ItemStack stored = vault.loadout(i).get(slot);
                count += stored.is(item) ? stored.getCount() : 0;
            }
        }
        for (int slot = 0; slot < DripVault.RETURNED_SLOTS; slot++) {
            count += vault.returned(slot).is(item) ? vault.returned(slot).getCount() : 0;
        }
        return count;
    }

    static void savingKeepsGearOnAndTakingOffStoresIt(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DripVault vault = DripVaults.open(player, giveNull(player, DeepNullTier.REDSTONE));
        put(player, 0, Items.IRON_PICKAXE);
        put(player, HELMET, Items.IRON_HELMET);
        put(player, 20, Items.DIRT);

        toggle(helper, player, vault);
        helper.assertTrue(vault.worn() == 0 && has(player, 0, Items.IRON_PICKAXE), "Saving keeps the gear on");
        toggle(helper, player, vault);
        helper.assertTrue(player.getInventory().getItem(0).isEmpty() && player.getInventory().getItem(HELMET).isEmpty(), "Gear leaves the player");
        helper.assertTrue(vault.loadout(0).get(0).is(Items.IRON_PICKAXE) && vault.loadout(0).get(HELMET).is(Items.IRON_HELMET), "Gear is stored");
        helper.assertTrue(has(player, 20, Items.DIRT), "The main inventory is off by default");
        helper.assertTrue(player.getInventory().getItem(NULL_SLOT).getItem() instanceof DripNullItem, "The DripNull never stores itself");
        toggle(helper, player, vault);
        helper.assertTrue(has(player, 0, Items.IRON_PICKAXE) && has(player, HELMET, Items.IRON_HELMET), "Wearing brings it back");
        helper.succeed();
    }

    /** In the May code, saving a second loadout while the first was worn broke the first. */
    static void newLoadoutWhileAnotherIsWornKeepsBoth(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DripVault vault = DripVaults.open(player, giveNull(player, DeepNullTier.LAPIS));
        put(player, 0, Items.WOODEN_HOE);
        toggle(helper, player, vault);
        select(player, 1);
        toggle(helper, player, vault);
        helper.assertTrue(player.getInventory().getItem(0).isEmpty() && vault.worn() == 1, "The first loadout is stored, the empty one worn");
        put(player, 0, Items.IRON_PICKAXE);
        select(player, 0);
        toggle(helper, player, vault);
        helper.assertTrue(has(player, 0, Items.WOODEN_HOE), "The first loadout still works");
        select(player, 1);
        toggle(helper, player, vault);
        helper.assertTrue(has(player, 0, Items.IRON_PICKAXE), "The second loadout holds what was put on while it was worn");
        helper.assertTrue(vault.returnedStacks() == 0, "Nothing had to move aside");
        helper.succeed();
    }

    static void itemsInTheWayAreReturned(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DripVault vault = DripVaults.open(player, giveNull(player, DeepNullTier.REDSTONE));
        put(player, 0, Items.IRON_SWORD);
        toggle(helper, player, vault);
        toggle(helper, player, vault);
        put(player, 0, Items.APPLE);
        put(player, 1, Items.BREAD);
        toggle(helper, player, vault);
        helper.assertTrue(has(player, 0, Items.IRON_SWORD) && vault.returned(0).is(Items.APPLE), "The apple moves to Returned Items");
        helper.assertTrue(has(player, 1, Items.BREAD), "An item that isn't in the way stays");
        DripSwap.takeAllReturned(player, vault);
        helper.assertTrue(vault.returnedStacks() == 0 && countEverywhere(player, vault, Items.APPLE) == 1, "Take all gives it back once");
        helper.succeed();
    }

    static void fullReturnedItemsStopsTheChange(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DripVault vault = DripVaults.open(player, giveNull(player, DeepNullTier.REDSTONE));
        put(player, 0, Items.IRON_SWORD);
        toggle(helper, player, vault);
        toggle(helper, player, vault);
        for (int slot = 0; slot < DripVault.RETURNED_SLOTS; slot++) {
            vault.setReturned(slot, new ItemStack(Items.WOODEN_AXE));
        }
        put(player, 0, Items.APPLE);
        helper.assertTrue(!DripSwap.toggleSelected(player, vault).success(), "There is no room for the apple");
        helper.assertTrue(has(player, 0, Items.APPLE) && vault.loadout(0).get(0).is(Items.IRON_SWORD) && vault.worn() == -1, "Nothing changed");
        helper.succeed();
    }

    static void bindingCurseStopsTheChange(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DripVault vault = DripVaults.open(player, giveNull(player, DeepNullTier.REDSTONE));
        ItemStack cursed = new ItemStack(Items.IRON_HELMET);
        cursed.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.BINDING_CURSE), 1);
        put(player, 0, Items.IRON_SWORD);
        player.getInventory().setItem(HELMET, cursed);
        toggle(helper, player, vault);
        helper.assertTrue(!DripSwap.toggleSelected(player, vault).success(), "A bound helmet can't be taken off");
        helper.assertTrue(has(player, 0, Items.IRON_SWORD) && has(player, HELMET, Items.IRON_HELMET), "Nothing changed");
        helper.succeed();
    }

    static void dripNullInTheWayKeepsTheItemInside(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = giveNull(player, DeepNullTier.REDSTONE);
        DripVault vault = DripVaults.open(player, stack);
        vault.loadout(0).set(NULL_SLOT, new ItemStack(Items.IRON_SWORD));
        toggle(helper, player, vault);
        helper.assertTrue(player.getInventory().getItem(NULL_SLOT) == stack, "The DripNull stays");
        player.getInventory().setItem(3, stack);
        put(player, NULL_SLOT, Items.APPLE);
        toggle(helper, player, vault);
        helper.assertTrue(countEverywhere(player, vault, Items.IRON_SWORD) == 1 && countEverywhere(player, vault, Items.APPLE) == 1, "Both items are kept");
        helper.succeed();
    }

    static void anotherPlayerDoesNotLoseGear(GameTestHelper helper) {
        ServerPlayer first = player(helper);
        ItemStack stack = giveNull(first, DeepNullTier.REDSTONE);
        put(first, 0, Items.IRON_SWORD);
        toggle(helper, first, DripVaults.open(first, stack));
        ServerPlayer second = player(helper);
        second.getInventory().setItem(NULL_SLOT, stack);
        put(second, 0, Items.APPLE);
        DripVault vault = DripVaults.open(second, stack);
        helper.assertTrue(vault.worn() == -1, "The new owner wears nothing from it");
        helper.assertTrue(has(first, 0, Items.IRON_SWORD) && has(second, 0, Items.APPLE), "Both keep their gear");
        helper.succeed();
    }

    static void menuEditsWornAndStoredGear(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DripVault vault = DripVaults.open(player, giveNull(player, DeepNullTier.LAPIS));
        put(player, 10, Items.IRON_HELMET);
        DripMenu menu = openMenu(player, DripMenu.View.LOADOUT);
        int helmetBelow = DripMenu.LOADOUT_SLOTS + 1;
        menu.clicked(helmetBelow, 0, ContainerInput.QUICK_MOVE, player);
        helper.assertTrue(vault.loadout(0).get(HELMET).is(Items.IRON_HELMET), "Shift-click stores armor in its slot");
        helper.assertTrue(!menu.getSlot(1).mayPlace(new ItemStack(Items.IRON_HELMET)), "A helmet doesn't go in the chest slot");
        toggle(helper, player, vault);
        helper.assertTrue(has(player, HELMET, Items.IRON_HELMET), "It is worn");
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        helper.assertTrue(player.getInventory().getItem(HELMET).isEmpty() && menu.getCarried().is(Items.IRON_HELMET), "Taking it from the worn loadout takes it off");
        helper.assertTrue(countEverywhere(player, vault, Items.IRON_HELMET) == 1, "There is still one helmet");
        helper.succeed();
    }

    /** A worn loadout's hotbar slots are the same slots as the hotbar below, so every kind of click must keep the count. */
    static void wornHotbarNeverDuplicates(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DripVault vault = DripVaults.open(player, giveNull(player, DeepNullTier.REDSTONE));
        player.getInventory().setItem(0, new ItemStack(Items.DIRT, 10));
        toggle(helper, player, vault);
        DripMenu menu = openMenu(player, DripMenu.View.LOADOUT);
        for (ContainerInput input : new ContainerInput[]{ContainerInput.QUICK_MOVE, ContainerInput.SWAP, ContainerInput.PICKUP, ContainerInput.PICKUP_ALL}) {
            for (int button = 0; button < 2; button++) {
                for (Slot slot : menu.slots) {
                    menu.clicked(slot.index, button, input, player);
                    int count = countEverywhere(player, vault, Items.DIRT);
                    helper.assertTrue(count == 10, input + " on slot " + slot.index + " left " + count + " dirt");
                }
            }
        }
        // Drag the whole stack over a hotbar slot and its twin above.
        while (menu.getCarried().isEmpty()) {
            for (Slot slot : menu.slots) {
                if (slot.getItem().is(Items.DIRT) && menu.getCarried().isEmpty()) {
                    menu.clicked(slot.index, 0, ContainerInput.PICKUP, player);
                }
            }
        }
        int below = DripMenu.LOADOUT_SLOTS + 27 + 4;
        menu.clicked(-999, 0, ContainerInput.QUICK_CRAFT, player);
        menu.clicked(DripMenu.HOTBAR_START + 4, 1, ContainerInput.QUICK_CRAFT, player);
        menu.clicked(below, 1, ContainerInput.QUICK_CRAFT, player);
        menu.clicked(-999, 2, ContainerInput.QUICK_CRAFT, player);
        int count = countEverywhere(player, vault, Items.DIRT);
        helper.assertTrue(count == 10, "Dragging left " + count + " dirt");
        helper.succeed();
    }

    static void nullCannotMoveWhileOpen(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = giveNull(player, DeepNullTier.REDSTONE);
        DripVault vault = DripVaults.open(player, stack);
        toggle(helper, player, vault);
        DripMenu menu = openMenu(player, DripMenu.View.LOADOUT);
        for (Slot slot : menu.slots) {
            menu.clicked(slot.index, NULL_SLOT, ContainerInput.SWAP, player);
            menu.clicked(slot.index, 0, ContainerInput.QUICK_MOVE, player);
            menu.clicked(slot.index, 0, ContainerInput.PICKUP, player);
        }
        helper.assertTrue(player.getInventory().getItem(NULL_SLOT) == stack && menu.getCarried().isEmpty(), "The open DripNull stays in its slot");
        helper.succeed();
    }

    static void closingAnOldScreenLeavesAnotherNullAlone(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DripVault vault = DripVaults.open(player, giveNull(player, DeepNullTier.REDSTONE));
        DripMenu menu = openMenu(player, DripMenu.View.LOADOUT);
        ItemStack other = giveNull(player, DeepNullTier.REDSTONE);
        menu.removed(player);
        helper.assertTrue(!menu.stillValid(player), "The screen closes when its DripNull is gone");
        helper.assertTrue(DripVaults.open(player, other) != vault, "The other DripNull keeps its own contents");
        helper.succeed();
    }

    static void turningPartsOnAndOffLosesNothing(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DripVault vault = DripVaults.open(player, giveNull(player, DeepNullTier.REDSTONE));
        put(player, HELMET, Items.IRON_HELMET);
        toggle(helper, player, vault);
        toggle(helper, player, vault);
        DripMenu menu = openMenu(player, DripMenu.View.LOADOUT);
        int armor = DripMenu.BUTTON_PART + Loadout.Part.ARMOR.ordinal();
        menu.clickMenuButton(player, menu.on(armor));
        toggle(helper, player, vault);
        helper.assertTrue(player.getInventory().getItem(HELMET).isEmpty() && vault.loadout(0).get(HELMET).is(Items.IRON_HELMET), "Armor is off, so it stays stored");
        put(player, HELMET, Items.GOLDEN_HELMET);
        menu.clickMenuButton(player, menu.on(armor));
        helper.assertTrue(has(player, HELMET, Items.GOLDEN_HELMET) && vault.returned(0).is(Items.IRON_HELMET), "The stored helmet has no free slot, so it is returned");
        helper.succeed();
    }

    static void changeWaitsAndMovingCancels(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = giveNull(player, DeepNullTier.LAPIS);
        DripVault vault = DripVaults.open(player, stack);
        vault.loadout(0).set(0, new ItemStack(Items.IRON_SWORD));
        DripMenu menu = openMenu(player, DripMenu.View.LOADOUT);
        var event = new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player);
        menu.clickMenuButton(player, menu.on(DripMenu.BUTTON_WEAR));
        for (int i = 0; i < DripTimer.TICKS - 1; i++) {
            DripTimer.onPlayerTick(event);
        }
        helper.assertTrue(vault.worn() == -1 && DripTimer.secondsLeft(player) == 1, "It waits the full time");
        player.setPos(player.position().add(1, 0, 0));
        DripTimer.onPlayerTick(event);
        helper.assertTrue(vault.worn() == -1 && DripTimer.secondsLeft(player) == 0, "Moving cancels it");
        menu.clickMenuButton(player, menu.on(DripMenu.BUTTON_WEAR));
        ServerPlayer other = player(helper);
        menu.clickMenuButton(other, DripMenu.BUTTON_SELECT + 1);
        DripTimer.onPlayerTick(event);
        helper.assertTrue(DripTimer.secondsLeft(player) == 0, "So does another player who selects another loadout");
        menu.clickMenuButton(other, DripMenu.BUTTON_SELECT);
        menu.clickMenuButton(player, menu.on(DripMenu.BUTTON_WEAR));
        for (int i = 0; i < DripTimer.TICKS; i++) {
            DripTimer.onPlayerTick(event);
        }
        helper.assertTrue(vault.worn() == 0 && has(player, 0, Items.IRON_SWORD), "It is worn after the wait");
        helper.succeed();
    }

    static void mendUpgradeRepairsStoredGear(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DripVault vault = DripVaults.open(player, giveNull(player, DeepNullTier.REDSTONE));
        ItemStack damaged = new ItemStack(Items.IRON_PICKAXE);
        damaged.setDamageValue(10);
        vault.loadout(0).set(0, damaged);
        helper.assertTrue(DripMending.repairStored(player, 3) == 3, "Without the upgrade experience is untouched");
        vault.upgrades().set(NullUpgrade.MEND, new ItemStack(ModItems.UPGRADES.get(NullUpgrade.MEND).get()));
        ExperienceOrb orb = new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 7);
        player.takeXpDelay = 0;
        orb.playerTouch(player);
        helper.assertTrue(damaged.getDamageValue() == 0, "The stored pickaxe is repaired");
        helper.assertTrue(player.totalExperience == 2, "The rest goes to the player, got " + player.totalExperience);
        damaged.setDamageValue(10);
        player.giveExperiencePoints(5);
        helper.assertTrue(damaged.getDamageValue() == 10 && player.totalExperience == 7, "Experience that isn't from an orb is left alone");
        helper.succeed();
    }

    static void contentsSurviveSavingAndUnknownItems(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        DripVault vault = DripVaults.open(player, giveNull(player, DeepNullTier.REDSTONE));
        vault.loadout(0).rename("Mining");
        vault.loadout(0).set(0, new ItemStack(Items.IRON_PICKAXE));
        vault.loadout(0).set(HELMET, new ItemStack(Items.IRON_HELMET));
        vault.setReturned(0, new ItemStack(Items.APPLE, 3));
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        String saved = DripVault.CODEC.encodeStart(ops, vault).getOrThrow().toString();
        String broken = saved.replace("minecraft:iron_helmet", "removedmod:helmet");
        DripVault loaded = DripVault.CODEC.parse(ops, com.google.gson.JsonParser.parseString(broken)).getOrThrow();
        helper.assertTrue(loaded.loadout(0).name().equals("Mining") && loaded.loadout(0).get(0).is(Items.IRON_PICKAXE)
                && loaded.returned(0).getCount() == 3, "Everything readable loads");
        String again = DripVault.CODEC.encodeStart(ops, loaded).getOrThrow().toString();
        helper.assertTrue(again.contains("removedmod:helmet"), "An item from a removed mod is kept for when it returns");
        helper.succeed();
    }

    static void tierUpgradeKeepsContents(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = giveNull(player, DeepNullTier.REDSTONE);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Wardrobe"));
        DripVault vault = DripVaults.open(player, stack);
        ItemStack panel = new ItemStack(dev.deepdaddyttv.deepnullreforged.registry.ModItems.LAPIS_PANEL.get());
        ItemStack leather = new ItemStack(Items.LEATHER);
        CraftingInput input = CraftingInput.of(3, 3, List.of(leather, panel, leather, panel, stack, panel, leather, panel, leather));
        ItemStack result = helper.getLevel().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .orElseThrow().value().assemble(input);
        helper.assertTrue(result.is(ModItems.DRIP_NULLS.get(DeepNullTier.LAPIS).get()), "It becomes the next tier");
        helper.assertTrue(result.getHoverName().getString().equals("Wardrobe"), "It keeps its name");
        helper.assertTrue(result.get(ModComponents.DRIP_LINK.get()).id().equals(vault.id()), "It keeps its contents");
        helper.assertTrue(DripVaults.open(player, result) == vault && vault.size() == 2, "It gains a loadout");
        helper.succeed();
    }
}
