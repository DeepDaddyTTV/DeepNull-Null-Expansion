package dev.deepdaddyttv.nullexpansion.drip;

import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The Mend Upgrade: experience from orbs repairs the gear stored in carried DripNulls. Mending on worn gear takes its
 * share first; this uses what is left before the player gets it.
 */
public final class DripMending {
    private static final int CARRIED_REPAIR_PER_XP = 2;
    private static final int HELD_REPAIR_PER_XP = 4;

    private DripMending() {
    }

    /** Repairs stored gear with {@code xp} and returns what is left of it. A DripNull in hand goes first. */
    public static int repairStored(ServerPlayer player, int xp) {
        int left = repairWith(player, player.getMainHandItem(), xp, HELD_REPAIR_PER_XP);
        left = repairWith(player, player.getOffhandItem(), left, HELD_REPAIR_PER_XP);
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack != player.getMainHandItem() && stack != player.getOffhandItem()) {
                left = repairWith(player, stack, left, CARRIED_REPAIR_PER_XP);
            }
        }
        return left;
    }

    private static int repairWith(ServerPlayer player, ItemStack stack, int xp, int repairPerXp) {
        DripVault vault = xp > 0 ? DripVaults.open(player, stack) : null;
        if (vault == null || !vault.upgrade().is(ModItems.DRIP_MEND_UPGRADE.get())) {
            return xp;
        }
        int left = xp;
        for (ItemStack stored : vault.storedStacks()) {
            if (left <= 0) {
                break;
            }
            if (stored.isDamaged()) {
                int repair = Math.min(stored.getDamageValue(), left * repairPerXp);
                stored.setDamageValue(stored.getDamageValue() - repair);
                left -= (repair + repairPerXp - 1) / repairPerXp;
            }
        }
        return left;
    }
}
