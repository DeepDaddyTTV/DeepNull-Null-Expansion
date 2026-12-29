package dev.deepdaddyttv.nullexpansion.dex;

import com.mojang.authlib.GameProfile;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.EventHooks;

/** Asks claims mods, through the events they stop, whether someone may take a mob or let one out at a place. */
final class Claims {
    private Claims() {
    }

    /**
     * Whether this player could use an item on the mob. A stand-in with the player's ID asks, so that nobody gets a
     * message about every mob that a Net Upgrade leaves alone.
     */
    static boolean mayCatch(ServerLevel level, GameProfile user, Vec3 from, Mob mob) {
        FakePlayer asking = FakePlayerFactory.get(level, user);
        asking.setPos(from);
        asking.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BAIT.get()));
        try {
            return level.mayInteract(asking, mob.blockPosition())
                    && !NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(asking, InteractionHand.MAIN_HAND, mob)).isCanceled();
        } finally {
            asking.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
    }

    /** Whether this player could build there. */
    static boolean mayRelease(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.level();
        return level.mayInteract(player, pos) && !EventHooks.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, pos), Direction.UP);
    }
}
