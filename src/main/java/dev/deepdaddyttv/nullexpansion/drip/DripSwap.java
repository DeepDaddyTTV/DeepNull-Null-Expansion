package dev.deepdaddyttv.nullexpansion.drip;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.List;

/**
 * Moves gear between the player and a DripNull. Every change is worked out on copies first and only then applied, so
 * it either happens completely or not at all.
 */
public final class DripSwap {
    public record Result(boolean success, Component message) {
    }

    private DripSwap() {
    }

    /** Puts on the selected loadout, or takes it off when it is already worn. */
    public static Result toggleSelected(ServerPlayer player, DripVault vault) {
        return change(player, vault, vault.worn() == vault.selected() ? -1 : vault.selected());
    }

    /** Wears a loadout, or takes the worn one off when {@code target} is -1. The caller saves the vault. */
    public static Result change(ServerPlayer player, DripVault vault, int target) {
        int worn = vault.worn();
        if (target == worn) {
            return new Result(false, Component.translatable("nullexpansion.drip.nothing_to_do"));
        }
        Inventory inventory = player.getInventory();
        ItemStack[] onPlayer = new ItemStack[Loadout.SIZE];
        for (int slot = 0; slot < Loadout.SIZE; slot++) {
            onPlayer[slot] = inventory.getItem(slot).copy();
        }
        List<ItemStack> returned = vault.copyReturned();
        ItemStack[] stored = new ItemStack[Loadout.SIZE];
        if (worn >= 0) {
            Loadout old = vault.loadout(worn);
            for (int slot = 0; slot < Loadout.SIZE; slot++) {
                ItemStack current = onPlayer[slot];
                if (!old.covers(slot) || current.isEmpty() || current.getItem() instanceof DripNullItem) {
                    continue;
                }
                if (isBound(player, slot, current)) {
                    return bound(current);
                }
                giveBack(returned, old.get(slot).copy());
                stored[slot] = current;
                onPlayer[slot] = ItemStack.EMPTY;
            }
        }
        boolean[] put = new boolean[Loadout.SIZE];
        int blocked = 0;
        if (target >= 0) {
            Loadout next = vault.loadout(target);
            for (int slot = 0; slot < Loadout.SIZE; slot++) {
                if (!next.covers(slot) || next.get(slot).isEmpty()) {
                    continue;
                }
                ItemStack current = onPlayer[slot];
                if (current.getItem() instanceof DripNullItem) {
                    // A DripNull never goes into a loadout, so this item waits inside until the slot is free.
                    blocked++;
                    continue;
                }
                if (isBound(player, slot, current)) {
                    return bound(current);
                }
                giveBack(returned, current);
                onPlayer[slot] = next.get(slot).copy();
                put[slot] = true;
            }
        }
        if (returned.size() > DripVault.RETURNED_SLOTS) {
            return new Result(false, Component.translatable("nullexpansion.drip.returned_full"));
        }

        for (int slot = 0; slot < Loadout.SIZE; slot++) {
            if (stored[slot] != null) {
                vault.loadout(worn).set(slot, stored[slot]);
            }
            if (put[slot]) {
                vault.loadout(target).set(slot, ItemStack.EMPTY);
            }
            if (stored[slot] != null || put[slot]) {
                inventory.setItem(slot, onPlayer[slot]);
            }
        }
        vault.replaceReturned(returned);
        vault.setWorn(target, player);
        syncInventory(player);
        player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.7F, 1.1F);

        int named = target >= 0 ? target : worn;
        Component name = DripLink.displayName(named, vault.loadout(named).name());
        if (blocked > 0) {
            return new Result(true, Component.translatable("nullexpansion.drip.worn_blocked", name, blocked));
        }
        return new Result(true, Component.translatable(target >= 0 ? "nullexpansion.drip.worn" : "nullexpansion.drip.taken_off", name));
    }

    /**
     * Turns one part of a loadout on or off. Turning a part on while the loadout is worn puts anything stored for it
     * on the player; turning it off leaves what is on the player alone.
     */
    public static Result togglePart(ServerPlayer player, DripVault vault, int index, Loadout.Part part) {
        Loadout loadout = vault.loadout(index);
        if (vault.worn() == index && !loadout.covers(part)) {
            List<ItemStack> returned = vault.copyReturned();
            Inventory inventory = player.getInventory();
            for (int slot = 0; slot < Loadout.SIZE; slot++) {
                if (Loadout.Part.of(slot) == part && !loadout.get(slot).isEmpty() && !inventory.getItem(slot).isEmpty()) {
                    giveBack(returned, loadout.get(slot).copy());
                }
            }
            if (returned.size() > DripVault.RETURNED_SLOTS) {
                return new Result(false, Component.translatable("nullexpansion.drip.returned_full"));
            }
            for (int slot = 0; slot < Loadout.SIZE; slot++) {
                if (Loadout.Part.of(slot) == part && !loadout.get(slot).isEmpty()) {
                    if (inventory.getItem(slot).isEmpty()) {
                        inventory.setItem(slot, loadout.get(slot));
                    }
                    loadout.set(slot, ItemStack.EMPTY);
                }
            }
            vault.replaceReturned(returned);
            syncInventory(player);
        }
        loadout.toggle(part);
        return new Result(true, Component.empty());
    }

    /** Moves as many Returned Items as fit into the player's inventory. */
    public static void takeAllReturned(ServerPlayer player, DripVault vault) {
        List<ItemStack> left = vault.copyReturned();
        for (ItemStack stack : left) {
            player.getInventory().add(stack);
        }
        left.removeIf(ItemStack::isEmpty);
        vault.replaceReturned(left);
        syncInventory(player);
    }

    /** Curse of Binding: worn armor that can't be taken off by hand can't be swapped off either. */
    public static boolean isBound(Player player, int slot, ItemStack stack) {
        return Loadout.Part.of(slot) == Loadout.Part.ARMOR && !stack.isEmpty() && !player.isCreative()
                && EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE);
    }

    private static Result bound(ItemStack stack) {
        return new Result(false, Component.translatable("nullexpansion.drip.bound", stack.getHoverName()));
    }

    private static void giveBack(List<ItemStack> returned, ItemStack stack) {
        for (ItemStack existing : returned) {
            if (stack.isEmpty()) {
                return;
            }
            if (ItemStack.isSameItemSameComponents(existing, stack)) {
                int moved = Math.min(stack.getCount(), existing.getMaxStackSize() - existing.getCount());
                if (moved > 0) {
                    existing.grow(moved);
                    stack.shrink(moved);
                }
            }
        }
        if (!stack.isEmpty()) {
            returned.add(stack);
        }
    }

    private static void syncInventory(ServerPlayer player) {
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
    }
}
