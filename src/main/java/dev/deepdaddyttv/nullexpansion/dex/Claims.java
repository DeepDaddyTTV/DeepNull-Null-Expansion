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
                    && !NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(asking, InteractionHand.MAIN_HAND, mob, new Vec3(0.0D, mob.getBbHeight() / 2.0D, 0.0D))).isCanceled();
        } finally {
            asking.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
    }

    /**
     * Whether this player could build there, and use an item on the mob once it is there. Some claims mods only answer
     * the second question, because no block is placed.
     *
     * @param mob the mob at the place it would get, not in the world yet
     */
    static boolean mayRelease(ServerPlayer player, Mob mob) {
        ServerLevel level = player.level();
        BlockPos pos = mob.blockPosition();
        return mayCatch(level, player.getGameProfile(), player.position(), mob) && !EventHooks.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, pos), Direction.UP);
    }
}
