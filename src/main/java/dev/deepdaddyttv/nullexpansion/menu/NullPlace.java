package dev.deepdaddyttv.nullexpansion.menu;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.controller.NullControllerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Where the Null behind an open screen sits: in an inventory slot, or in a Docking Station. */
public sealed interface NullPlace {
    ItemStack stack();

    /** The player inventory slot that must not change while the screen is open, or -1. */
    default int lockedSlot() {
        return -1;
    }

    /** Whether the player can still use a screen opened from here. The caller checks that the stack is still the same Null. */
    boolean reachable(Player player);

    /** Call after changing the stack's components. */
    default void changed() {
    }

    record Held(Player player, int slot) implements NullPlace {
        @Override
        public ItemStack stack() {
            return player.getInventory().getItem(slot);
        }

        @Override
        public int lockedSlot() {
            return slot;
        }

        @Override
        public boolean reachable(Player user) {
            return user == player;
        }
    }

    /** @param controllerPos the Null Controller the screen was opened from, or null at the dock itself */
    record Docked(DeepNullDockBlockEntity dock, @Nullable BlockPos controllerPos) implements NullPlace {
        @Override
        public ItemStack stack() {
            return dock.isRemoved() ? ItemStack.EMPTY : dock.getStoredDeepNull();
        }

        @Override
        public boolean reachable(Player player) {
            if (controllerPos != null) {
                return NullControllerBlockEntity.reaches(player, controllerPos, GlobalPos.of(dock.getLevel().dimension(), dock.getBlockPos()));
            }
            return player.level() == dock.getLevel() && player.distanceToSqr(Vec3.atCenterOf(dock.getBlockPos())) <= 64.0D && dock.allowsPlayer(player);
        }

        @Override
        public void changed() {
            dock.markStoredDeepNullChanged();
        }
    }
}
