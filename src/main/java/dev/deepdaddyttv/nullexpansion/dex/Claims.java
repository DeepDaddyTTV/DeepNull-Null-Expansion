package dev.deepdaddyttv.nullexpansion.dex;

import com.mojang.authlib.GameProfile;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Asks claims mods, through the clicks they stop, whether someone may take a mob, let one out or place a block. A
 * stand-in with the player's ID asks, so that nobody gets a message about every mob or block that is left alone.
 */
public final class Claims {
    private Claims() {
    }

    /** Whether this player could use an item on the mob. */
    static boolean mayCatch(ServerLevel level, GameProfile user, Vec3 from, Mob mob) {
        FakePlayer asking = FakePlayer.get(level, user);
        asking.setPos(from);
        asking.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BAIT.get()));
        try {
            return level.mayInteract(asking, mob.blockPosition())
                    && UseEntityCallback.EVENT.invoker().interact(asking, level, InteractionHand.MAIN_HAND, mob, null) != InteractionResult.FAIL;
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
        ServerLevel level = player.serverLevel();
        return mayCatch(level, player.getGameProfile(), player.position(), mob)
                && mayClick(player, mob.blockPosition(), new ItemStack(ModItems.BAIT.get()));
    }

    /** Whether this player could place the block there. */
    public static boolean mayPlace(ServerPlayer player, BlockPos pos, BlockState state) {
        return mayClick(player, pos, new ItemStack(state.getBlock()));
    }

    private static boolean mayClick(ServerPlayer player, BlockPos pos, ItemStack held) {
        ServerLevel level = player.serverLevel();
        FakePlayer asking = FakePlayer.get(level, player.getGameProfile());
        asking.setPos(player.position());
        asking.setItemInHand(InteractionHand.MAIN_HAND, held);
        try {
            return level.mayInteract(asking, pos) && UseBlockCallback.EVENT.invoker().interact(asking, level, InteractionHand.MAIN_HAND,
                    new BlockHitResult(pos.getCenter(), Direction.UP, pos, false)) != InteractionResult.FAIL;
        } finally {
            asking.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
    }
}
