package dev.deepdaddyttv.nullexpansion.gametest;

import com.mojang.serialization.JsonOps;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlocks;
import dev.deepdaddyttv.nullexpansion.disc.DiscMenu;
import dev.deepdaddyttv.nullexpansion.disc.DiscNullItem;
import dev.deepdaddyttv.nullexpansion.disc.DiscPlayback;
import dev.deepdaddyttv.nullexpansion.disc.DiscSettings;
import dev.deepdaddyttv.nullexpansion.disc.Discs;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfNullItem;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.JukeboxSong;


final class DiscNullGameTests {
    private static final Item[] DISCS = {Items.MUSIC_DISC_13, Items.MUSIC_DISC_CAT, Items.MUSIC_DISC_PIGSTEP, Items.MUSIC_DISC_OTHERSIDE};
    private static final BlockPos DOCK = new BlockPos(3, 1, 3);

    private DiscNullGameTests() {
    }

    private static ItemStack disc(DeepNullTier tier) {
        return new ItemStack(ModItems.DISC_NULLS.get(tier).get());
    }

    private static ShelfVault vault(GameTestHelper helper, ItemStack stack) {
        return ShelfVaults.open(helper.getLevel().getServer(), stack);
    }

    /** A player with a DiscNull in the main hand that holds four discs, the first one selected. */
    private static ServerPlayer holding(GameTestHelper helper, ItemStack stack) {
        ServerPlayer player = SharedGameTests.player(helper, "Disc");
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        ShelfVault vault = vault(helper, stack);
        for (Item disc : DISCS) {
            vault.shelf().add(ItemVariant.of(disc), 1);
        }
        vault.select(vault.shelf().entry(ItemVariant.of(DISCS[0])).id());
        return player;
    }

    private static void rightClick(GameTestHelper helper, ServerPlayer player) {
        player.getMainHandItem().getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
    }

    private static boolean plays(ShelfVault vault, Item disc) {
        return DiscPlayback.isPlaying(vault, vault.shelf().entry(ItemVariant.of(disc)));
    }

    /** Lets the playing disc run to its end. */
    private static void finish(ShelfVault vault, DiscPlayback.Source source) {
        var song = JukeboxSong.fromStack(source.level().registryAccess(), vault.selected().item().toStack(1)).orElseThrow().value();
        for (int tick = 0; tick < song.lengthInTicks() + 20 && DiscPlayback.of(vault) != null; tick++) {
            DiscPlayback.of(vault).advance(vault, source);
        }
    }

    static void onlyDiscsGoIn(GameTestHelper helper) {
        ItemStack stack = disc(DeepNullTier.REDSTONE);
        ShelfVault vault = vault(helper, stack);
        ShelfNullItem item = (ShelfNullItem) stack.getItem();
        for (Item disc : DISCS) {
            helper.assertTrue(item.accepts(vault, ItemVariant.of(disc)), "It takes " + disc);
        }
        for (Item other : new Item[]{Items.DISC_FRAGMENT_5, Items.JUKEBOX, Items.GOAT_HORN, Items.IRON_SWORD}) {
            helper.assertFalse(item.accepts(vault, ItemVariant.of(other)), "It leaves out " + other);
        }
        // Any item that plays in a jukebox is a disc, whichever mod it is from.
        ItemStack modded = new ItemStack(Items.PAPER);
        modded.set(DataComponents.JUKEBOX_PLAYABLE, new ItemStack(Items.MUSIC_DISC_CAT).get(DataComponents.JUKEBOX_PLAYABLE));
        helper.assertTrue(item.accepts(vault, ItemVariant.of(modded)), "It takes other mods' discs");
        vault.shelf().add(ItemVariant.of(DISCS[0]), 64);
        helper.assertTrue(item.room(vault, ItemVariant.of(DISCS[0])) == 0 && item.room(vault, ItemVariant.of(DISCS[1])) == 64, "Each disc has its own room");
        helper.succeed();
    }

    static void discsAreCalledByTheirSong(GameTestHelper helper) {
        ItemStack stack = disc(DeepNullTier.IRON);
        ShelfVault vault = vault(helper, stack);
        vault.shelf().add(ItemVariant.of(Items.MUSIC_DISC_PIGSTEP), 1);
        ShelfVaults.save(helper.getLevel().getServer(), stack, vault);
        helper.assertTrue(stack.get(ModComponents.SHELF_LINK.get()).selected().getContents()
                .equals(Discs.song(new ItemStack(Items.MUSIC_DISC_PIGSTEP)).getContents()), "The tooltip names the song");
        ItemStack odd = new ItemStack(Items.STICK);
        helper.assertTrue(Discs.artist(odd).isEmpty() && Discs.title(odd).equals(odd.getHoverName().getString()), "No song, no artist");
        helper.succeed();
    }

    static void rightClickPlaysAndStops(GameTestHelper helper) {
        ItemStack stack = disc(DeepNullTier.IRON);
        ServerPlayer player = holding(helper, stack);
        ShelfVault vault = vault(helper, stack);
        rightClick(helper, player);
        helper.assertTrue(plays(vault, DISCS[0]), "The selected disc plays");
        helper.assertTrue(DiscPlayback.of(vault).listeners().equals(Set.of(player.getUUID())), "Only its owner hears it");
        ShelfNullItem.cycle(player, true);
        helper.assertTrue(plays(vault, DISCS[0]), "Scrolling only selects");
        rightClick(helper, player);
        helper.assertTrue(plays(vault, DISCS[1]) && !plays(vault, DISCS[0]), "Another disc takes over");
        rightClick(helper, player);
        helper.assertTrue(DiscPlayback.of(vault) == null, "The same disc stops");
        helper.succeed();
    }

    static void theListPlaysThroughAndStops(GameTestHelper helper) {
        ItemStack stack = disc(DeepNullTier.IRON);
        ServerPlayer player = holding(helper, stack);
        ShelfVault vault = vault(helper, stack);
        var source = DiscPlayback.Source.carried(player);
        rightClick(helper, player);
        for (int i = 0; i < DISCS.length; i++) {
            helper.assertTrue(plays(vault, DISCS[i]) && vault.selected().item().isOf(DISCS[i]), "Disc " + i + " plays and is selected");
            finish(vault, source);
            helper.assertTrue(i == DISCS.length - 1 == (DiscPlayback.of(vault) == null), "The music goes on until the last disc");
            if (DiscPlayback.of(vault) != null) {
                helper.assertTrue(DiscPlayback.of(vault).progress() == 0, "Each disc starts at its beginning");
            }
        }
        vault.setDiscs(DiscSettings.DEFAULT.withRepeat(true));
        rightClick(helper, player);
        finish(vault, source);
        helper.assertTrue(plays(vault, DISCS[0]), "Repeat starts over");
        DiscPlayback.stop(vault, helper.getLevel().getServer());
        helper.succeed();
    }

    static void shufflePlaysEachDiscOnce(GameTestHelper helper) {
        ItemStack stack = disc(DeepNullTier.IRON);
        ServerPlayer player = holding(helper, stack);
        ShelfVault vault = vault(helper, stack);
        vault.setDiscs(DiscSettings.DEFAULT.withShuffle(true));
        rightClick(helper, player);
        Set<Item> heard = new HashSet<>();
        for (int i = 0; i < DISCS.length; i++) {
            helper.assertTrue(heard.add(vault.selected().item().getItem()), "No disc twice");
            finish(vault, DiscPlayback.Source.carried(player));
        }
        helper.assertTrue(DiscPlayback.of(vault) == null, "It ends after a round");
        rightClick(helper, player);
        Item first = vault.selected().item().getItem();
        DiscPlayback.skip(vault, true);
        Item second = vault.selected().item().getItem();
        DiscPlayback.skip(vault, true);
        DiscPlayback.skip(vault, false);
        helper.assertTrue(plays(vault, second), "Previous goes back to the disc before");
        DiscPlayback.skip(vault, false);
        helper.assertTrue(plays(vault, first), "And to the one before that");
        DiscPlayback.stop(vault, helper.getLevel().getServer());
        helper.succeed();
    }

    static void takingTheDiscStopsTheMusic(GameTestHelper helper) {
        ItemStack stack = disc(DeepNullTier.IRON);
        ServerPlayer player = holding(helper, stack);
        ShelfVault vault = vault(helper, stack);
        rightClick(helper, player);
        vault.shelf().remove(ItemVariant.of(DISCS[0]), 1);
        DiscPlayback.of(vault).advance(vault, DiscPlayback.Source.carried(player));
        helper.assertTrue(DiscPlayback.of(vault) == null, "No disc, no music");
        helper.succeed();
    }

    static void theScreenControlsTheMusic(GameTestHelper helper) {
        ItemStack stack = disc(DeepNullTier.IRON);
        ServerPlayer player = holding(helper, stack);
        ShelfVault vault = vault(helper, stack);
        player.setShiftKeyDown(true);
        rightClick(helper, player);
        helper.assertTrue(player.containerMenu instanceof DiscMenu, "Shift+right-click opens it");
        DiscMenu menu = (DiscMenu) player.containerMenu;
        menu.clickMenuButton(player, DiscMenu.BUTTON_NEXT);
        helper.assertTrue(DiscPlayback.of(vault) == null && vault.selected().item().isOf(DISCS[1]), "Next only selects while nothing plays");
        menu.clickMenuButton(player, menu.on(DiscMenu.BUTTON_PLAY));
        menu.clickMenuButton(player, DiscMenu.BUTTON_PREVIOUS);
        menu.clickMenuButton(player, DiscMenu.BUTTON_PREVIOUS);
        helper.assertTrue(plays(vault, DISCS[3]), "Previous goes round at the start of the list");
        menu.broadcastChanges();
        helper.assertTrue(menu.selected().note() == 1 && menu.selected().item().is(DISCS[3]), "The screen shows which disc plays");
        menu.clickMenuButton(player, DiscMenu.BUTTON_SHUFFLE);
        menu.clickMenuButton(player, DiscMenu.BUTTON_REPEAT);
        menu.clickMenuButton(player, DiscMenu.BUTTON_HEARD);
        DiscSettings all = new DiscSettings(true, true, true);
        helper.assertTrue(vault.discs().equals(all) && menu.settings().equals(all), "The three settings are on");
        menu.clickMenuButton(player, menu.on(DiscMenu.BUTTON_PLAY));
        helper.assertTrue(DiscPlayback.of(vault) == null, "Stop");
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        ShelfVault loaded = ShelfVault.CODEC.parse(ops, ShelfVault.CODEC.encodeStart(ops, vault).getOrThrow()).getOrThrow();
        helper.assertTrue(loaded.discs().equals(all) && loaded.selected().item().isOf(DISCS[3]), "Settings and selection are saved");
        helper.succeed();
    }

    static void nearbyPlayersHearItWhenAllowed(GameTestHelper helper) {
        ItemStack stack = disc(DeepNullTier.IRON);
        ServerPlayer player = holding(helper, stack);
        ShelfVault vault = vault(helper, stack);
        ServerPlayer other = SharedGameTests.player(helper, "Listener");
        // Listeners are the players of the world, which these two only join for this moment.
        helper.getLevel().players().add(other);
        try {
            rightClick(helper, player);
            helper.assertFalse(DiscPlayback.of(vault).listeners().contains(other.getUUID()), "Only me");
            vault.setDiscs(DiscSettings.DEFAULT.withEveryone(true));
            for (int i = 0; i < 10; i++) {
                DiscPlayback.of(vault).advance(vault, DiscPlayback.Source.carried(player));
            }
            helper.assertTrue(DiscPlayback.of(vault).listeners().contains(other.getUUID()), "Everyone nearby");
            other.setPos(other.position().add(0, 65, 0));
            rightClick(helper, player);
            rightClick(helper, player);
            helper.assertFalse(DiscPlayback.of(vault).listeners().contains(other.getUUID()), "But not from further away than a jukebox");
        } finally {
            helper.getLevel().players().remove(other);
            DiscPlayback.stop(vault, helper.getLevel().getServer());
        }
        helper.succeed();
    }

    static void theMusicFollowsItIntoADock(GameTestHelper helper) {
        ItemStack stack = disc(DeepNullTier.IRON);
        ServerPlayer player = holding(helper, stack);
        ShelfVault vault = vault(helper, stack);
        rightClick(helper, player);
        helper.setBlock(DOCK, ModBlocks.DEEP_NULL_DOCK.get());
        var dock = (DeepNullDockBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(DOCK));
        dock.setStoredDeepNull(stack.copy());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(plays(vault, DISCS[0]) && DiscPlayback.of(vault).progress() > 0, "It goes on in the dock");
            ((DiscNullItem) stack.getItem()).openDocked(player, dock, null);
            DiscMenu menu = (DiscMenu) player.containerMenu;
            helper.assertTrue(menu.docked() && !menu.clickMenuButton(player, DiscMenu.BUTTON_HEARD), "A dock is heard by everyone");
            dock.setStoredDeepNull(ItemStack.EMPTY);
        });
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(DiscPlayback.of(vault) == null, "Put away, it falls silent");
            helper.succeed();
        });
    }

    static void hoppersFillAndEmptyIt(GameTestHelper helper) {
        ItemStack stack = disc(DeepNullTier.IRON);
        helper.setBlock(DOCK, ModBlocks.DEEP_NULL_DOCK.get());
        var dock = (DeepNullDockBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(DOCK));
        dock.setStoredDeepNull(stack);
        var handler = (SlottedStorage<ItemVariant>) ItemStorage.SIDED.find(helper.getLevel(), helper.absolutePos(DOCK), Direction.UP);
        helper.assertTrue(handler != null, "The dock has storage");
        try (var transaction = Transaction.openOuter()) {
            helper.assertValueEqual(handler.insert(ItemVariant.of(DISCS[2]), 2, transaction), 2L, "Discs go in");
            helper.assertValueEqual(handler.insert(ItemVariant.of(Items.DIRT), 1, transaction), 0L, "Dirt doesn't");
            helper.assertValueEqual(handler.extract(ItemVariant.of(DISCS[2]), 1, transaction), 1L, "And come out");
            transaction.commit();
        }
        helper.assertValueEqual(vault(helper, dock.getStoredDeepNull()).shelf().total(), 1, "One stays");
        helper.succeed();
    }
}
