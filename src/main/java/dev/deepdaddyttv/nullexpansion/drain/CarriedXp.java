package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.nullexpansion.drip.DripMending;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The XP in the DrainNulls a player carries, spent before the player's own. */
public final class CarriedXp {
    private static @Nullable Player pickingUp;
    private static long pickupTime;

    private CarriedXp() {
    }

    private static List<ItemStack> carried(Player player) {
        List<ItemStack> found = new ArrayList<>();
        // Two DrainNulls with one Ender Upgrade share their XP, so only the first of them counts.
        Set<UUID> seen = new HashSet<>();
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() instanceof DrainNullItem && Drain.of(stack).pool().map(seen::add).orElse(true)) {
                found.add(stack);
            }
        }
        return found;
    }

    /** The points in carried DrainNulls that may be spent. */
    static long stored(Player player) {
        return carried(player).stream().map(Drain::of).filter(Drain::spend).mapToLong(Drain::points).sum();
    }

    /** What a player can pay with, stored XP included. */
    public static long available(Player player) {
        return PlayerXp.points(player) + stored(player);
    }

    /** The level a player counts as when something asks for levels. */
    public static int level(Player player, int own) {
        return stored(player) == 0 ? own : Math.max(own, PlayerXp.levelForPoints(available(player)));
    }

    /** Pays all of it, or nothing when it isn't there. Creative players pay nothing. */
    public static boolean spend(ServerPlayer player, long points) {
        if (player.hasInfiniteMaterials()) {
            return true;
        }
        if (available(player) < points) {
            return false;
        }
        long left = points;
        for (ItemStack stack : carried(player)) {
            Drain drain = Drain.of(stack);
            long paid = drain.spend() ? Math.min(left, drain.points()) : 0;
            if (paid > 0) {
                drain.plusPoints(-paid).set(stack);
                left -= paid;
            }
        }
        if (left > 0) {
            PlayerXp.set(player, PlayerXp.points(player) - left);
        }
        sync(player);
        return true;
    }

    /**
     * Pays levels with stored XP. Higher levels are dearer, so the price is counted down from the level that was needed,
     * not from everything the player has.
     *
     * @return false when nothing is stored, and the player pays as usual
     */
    public static boolean payLevels(Player player, int needed, int levels) {
        if (levels <= 0 || stored(player) == 0) {
            return false;
        }
        int from = Math.max(needed, levels);
        // The client waits for the server to tell it what is left.
        return !(player instanceof ServerPlayer payer) || spend(payer, PlayerXp.pointsForLevel(from) - PlayerXp.pointsForLevel(from - levels));
    }

    /** Pays points with stored XP first. Returns false when nothing is stored, and the player pays as usual. */
    public static boolean payPoints(Player player, int points) {
        return stored(player) > 0 && player instanceof ServerPlayer payer && spend(payer, points);
    }

    /** Puts XP in the carried DrainNulls that pick up orbs, and returns what is left. */
    static int collect(ServerPlayer player, int points) {
        int left = points;
        for (ItemStack stack : carried(player)) {
            Drain drain = Drain.of(stack);
            long room = ((DrainNullItem) stack.getItem()).capacity() - drain.points();
            if (drain.collect() && room > 0 && left > 0) {
                int stored = (int) Math.min(room, left);
                drain.plusPoints(stored).set(stack);
                left -= stored;
            }
        }
        if (left < points) {
            sync(player);
        }
        return left;
    }

    /** Another open screen doesn't have every inventory slot, so the client is told through the inventory's own. */
    private static void sync(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) {
            player.inventoryMenu.broadcastChanges();
        }
    }

    /** Remembers that the next XP this player gets comes from an orb, not from a command or a reward. */
    public static void onOrbPickup(PlayerXpEvent.PickupXp event) {
        pickingUp = event.getEntity();
        pickupTime = event.getEntity().level().getGameTime();
    }

    /** Mending on worn gear has had its share by now. The gear in DripNulls comes next, then DrainNulls, then the player. */
    public static void onXpGain(PlayerXpEvent.XpChange event) {
        Player player = event.getEntity();
        boolean fromOrb = player == pickingUp && player.level().getGameTime() == pickupTime;
        if (!(player instanceof ServerPlayer serverPlayer) || !fromOrb) {
            return;
        }
        pickingUp = null;
        if (event.getAmount() > 0) {
            event.setAmount(collect(serverPlayer, DripMending.repairStored(serverPlayer, event.getAmount())));
        }
    }
}
