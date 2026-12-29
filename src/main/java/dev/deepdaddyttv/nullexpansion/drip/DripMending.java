package dev.deepdaddyttv.nullexpansion.drip;

import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import dev.deepdaddyttv.nullexpansion.diy.DiyVault;
import dev.deepdaddyttv.nullexpansion.diy.DiyVaults;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The Mend Upgrade: experience from orbs repairs the gear stored in carried DripNulls and DIYNulls. Mending on worn gear takes its
 * share first; this uses what is left before the player gets it.
 */
public final class DripMending {
    private static final int CARRIED_REPAIR_PER_XP = 2;
    private static final int HELD_REPAIR_PER_XP = 4;

    private DripMending() {
    }

    /** Repairs stored gear with {@code xp} and returns what is left of it. A Null in hand goes first. */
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
        List<ItemStack> repaired = xp > 0 ? mended(player, stack) : List.of();
        int left = xp;
        for (ItemStack stored : repaired) {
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

    /** The gear that XP repairs in this Null, or the tool that a DIYNull has turned into with the ones left inside. */
    private static List<ItemStack> mended(ServerPlayer player, ItemStack stack) {
        MinecraftServer server = player.level().getServer();
        if (stack.getItem() instanceof DripNullItem) {
            DripVault vault = DripVaults.open(player, stack);
            return vault.upgrades().has(NullUpgrade.MEND) ? vault.storedStacks() : List.of();
        }
        DiyVault vault = DiyVaults.carriedBy(server, stack);
        if (vault == null || !vault.upgrades().has(NullUpgrade.MEND)) {
            return List.of();
        }
        List<ItemStack> tools = new ArrayList<>();
        if (DiyForms.isForm(stack)) {
            tools.add(stack);
        }
        for (int slot = 0; slot < DiyVault.MAX_SLOTS; slot++) {
            tools.add(vault.tool(slot));
        }
        DiyVaults.get(server).setDirty();
        return tools;
    }
}
