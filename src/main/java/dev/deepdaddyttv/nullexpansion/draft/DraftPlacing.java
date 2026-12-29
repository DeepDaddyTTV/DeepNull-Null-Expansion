package dev.deepdaddyttv.nullexpansion.draft;

import dev.deepdaddyttv.nullexpansion.dex.NearbyNulls;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Places a build a few blocks at a time, from the bottom up, with blocks from the player's inventory and DeepNulls. */
public final class DraftPlacing {
    private static final Map<UUID, DraftPlacing> RUNNING = new HashMap<>();
    /** Neighbours keep their shape until the whole build stands, so that nothing falls off in between. */
    private static final int WITHOUT_NEIGHBOURS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private enum Result {
        /** Nothing to do here: no block, or the other half of one. */
        NOTHING("nothing"),
        PLACED("placed"),
        THERE("there"),
        /** Needs another block to hold on to, which may still come. */
        WAITS("unsupported"),
        NOT_ENOUGH("not_enough"),
        IN_THE_WAY("in_the_way"),
        NEEDS_WATER("needs_water"),
        MISSING_MOD("missing"),
        FORBIDDEN("forbidden");

        private final String key;

        Result(String key) {
            this.key = "nullexpansion.draft.placed." + key;
        }
    }

    private final ServerPlayer user;
    private final ServerLevel level;
    private final Build build;
    private final BlockPos corner;
    private final IntArrayFIFOQueue waiting = new IntArrayFIFOQueue();
    /** Placed blocks whose neighbours still have to hear of them. */
    private final LongArrayFIFOQueue unsettled = new LongArrayFIFOQueue();
    /** Items the player has run out of, so that a large build doesn't search for them again and again. */
    private final Set<Item> usedUp = new HashSet<>();
    private final int[] results = new int[Result.values().length];
    private int next;
    private int sinceLastPlaced;

    private DraftPlacing(ServerPlayer player, Build build, BlockPos corner) {
        this.user = player;
        this.level = player.level();
        this.build = build;
        this.corner = corner;
    }

    /** Starts placing a build with its lowest corner here. A player can have one build going at a time. */
    static void start(ServerPlayer player, Build build, BlockPos corner) {
        if (RUNNING.containsKey(player.getUUID())) {
            player.sendOverlayMessage(Component.translatable("nullexpansion.draft.message.busy"));
        } else if (!player.mayBuild()) {
            player.sendOverlayMessage(Component.translatable("nullexpansion.draft.placed.not_allowed"));
        } else {
            RUNNING.put(player.getUUID(), new DraftPlacing(player, build, corner));
        }
    }

    public static boolean isPlacing(ServerPlayer player) {
        return RUNNING.containsKey(player.getUUID());
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (!RUNNING.isEmpty()) {
            RUNNING.values().removeIf(DraftPlacing::tick);
        }
    }

    /** A player who leaves stops placing; what stands gets its last updates now. */
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        DraftPlacing placing = RUNNING.remove(event.getEntity().getUUID());
        if (placing != null) {
            placing.settle(Integer.MAX_VALUE);
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        RUNNING.clear();
    }

    /** True when the build is done, or the player died or went to another dimension. */
    private boolean tick() {
        if (user.isRemoved() || !user.isAlive() || user.level() != level) {
            settle(Integer.MAX_VALUE);
            return true;
        }
        int left = NullExpansionConfig.DRAFT_SPEED.get();
        NearbyNulls materials = NearbyNulls.carriedBy(user);
        // Empty positions are cheap, but a tick shouldn't go through a million of them either.
        BlockPos sound = null;
        for (int looked = 0; left > 0 && looked < 50_000 && next < build.volume(); looked++) {
            int cell = bottomUp(next++);
            Result result = place(materials, cell);
            if (result == Result.WAITS) {
                waiting.enqueue(cell);
            } else {
                results[result.ordinal()]++;
            }
            sound = result == Result.PLACED ? corner.offset(build.position(cell)) : sound;
            left -= result == Result.NOTHING ? 0 : 1;
        }
        // Then the blocks that had nothing to hold on to, for as long as that helps any of them.
        while (next >= build.volume() && left > 0 && !waiting.isEmpty() && sinceLastPlaced <= waiting.size()) {
            int cell = waiting.dequeueInt();
            Result result = place(materials, cell);
            if (result == Result.WAITS) {
                waiting.enqueue(cell);
                sinceLastPlaced++;
            } else {
                results[result.ordinal()]++;
                sinceLastPlaced = result == Result.PLACED ? 0 : sinceLastPlaced;
                sound = result == Result.PLACED ? corner.offset(build.position(cell)) : sound;
            }
            left--;
        }
        if (sound != null) {
            BlockSoundSet sounds = level.getBlockState(sound).getSounds(level, sound, user);
            if (sounds.placeSound().isPresent()) {
                level.playSound(null, sound, sounds.placeSound().get(), SoundSource.BLOCKS, (sounds.volume() + 1.0F) / 2.0F, sounds.pitch() * 0.8F);
            }
        }
        if (next < build.volume() || !waiting.isEmpty() && sinceLastPlaced <= waiting.size() || !settle(left)) {
            return false;
        }
        results[Result.WAITS.ordinal()] = waiting.size();
        user.sendSystemMessage(summary());
        return true;
    }

    /** The cells sorted by height. */
    private int bottomUp(int index) {
        int width = build.size().getX();
        int height = build.size().getY();
        int depth = build.size().getZ();
        int y = index / (width * depth);
        int z = index % (width * depth) / width;
        return index % width + width * (y + height * z);
    }

    private Result place(NearbyNulls materials, int cell) {
        BuildBlock block = build.palette().get(build.cell(cell));
        if (block == null || block.state() != null && BuildRules.isSecondHalf(block.state())) {
            return Result.NOTHING;
        }
        if (!BuildRules.isPlaceable(block)) {
            return Result.MISSING_MOD;
        }
        BlockPos pos = corner.offset(build.position(cell));
        if (!level.isInWorldBounds(pos) || !level.isLoaded(pos) || !level.mayInteract(user, pos)) {
            return Result.FORBIDDEN;
        }
        BlockState state = BuildRules.placed(block.state());
        BlockState current = level.getBlockState(pos);
        if (current.is(state.getBlock())) {
            return Result.THERE;
        }
        BlockPos other = otherHalf(state, pos);
        if (isInTheWay(level, block, pos) || !level.isUnobstructed(state, pos, CollisionContext.empty())) {
            return Result.IN_THE_WAY;
        }
        if (BuildRules.growsInWater(state) && !(level.getFluidState(pos).is(Fluids.WATER) && (other == null || level.getFluidState(other).is(Fluids.WATER)))) {
            return Result.NEEDS_WATER;
        }
        if (!state.canSurvive(level, pos)) {
            return Result.WAITS;
        }
        List<ItemStack> cost = user.hasInfiniteMaterials() ? List.of() : BuildRules.itemsFor(block.state());
        for (ItemStack needed : cost) {
            if (usedUp.contains(needed.getItem())) {
                return Result.NOT_ENOUGH;
            }
            if (materials.available(stack -> isPlain(stack, needed.getItem()), needed.getCount()) < needed.getCount()) {
                usedUp.add(needed.getItem());
                return Result.NOT_ENOUGH;
            }
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            state = state.setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(pos).is(Fluids.WATER));
        }
        List<BlockSnapshot> before = other == null ? List.of(BlockSnapshot.create(level.dimension(), level, pos))
                : List.of(BlockSnapshot.create(level.dimension(), level, pos), BlockSnapshot.create(level.dimension(), level, other));
        if (!level.setBlock(pos, state, WITHOUT_NEIGHBOURS)) {
            return Result.FORBIDDEN;
        }
        if (other == null ? EventHooks.onBlockPlace(user, before.getFirst(), Direction.UP) : EventHooks.onMultiBlockPlace(user, before, Direction.UP)) {
            before.forEach(snapshot -> snapshot.restore(WITHOUT_NEIGHBOURS));
            return Result.FORBIDDEN;
        }
        for (ItemStack needed : cost) {
            for (int taken = 0; taken < needed.getCount(); taken++) {
                materials.takeOne(stack -> isPlain(stack, needed.getItem()));
                if (needed.getItem() instanceof SolidBucketItem) {
                    user.getInventory().placeItemBackInInventory(new ItemStack(Items.BUCKET), Prediction.SERVER_ONLY);
                }
            }
        }
        // Lets the block set its owner, and doors and beds add their other half.
        // Signs would open their text screen for the player.
        state.getBlock().setPlacedBy(level, pos, state, state.getBlock() instanceof SignBlock ? null : user, new ItemStack(state.getBlock()));
        unsettled.enqueue(pos.asLong());
        return Result.PLACED;
    }

    /** Items with a name or something inside are never used up. */
    public static boolean isPlain(ItemStack stack, Item item) {
        return stack.is(item) && stack.isComponentsPatchEmpty();
    }

    /** Whether other blocks are where this one should go. */
    public static boolean isInTheWay(Level level, BuildBlock block, BlockPos pos) {
        if (!BuildRules.isPlaceable(block) || BuildRules.isSecondHalf(block.state())) {
            return false;
        }
        BlockState state = BuildRules.placed(block.state());
        BlockState current = level.getBlockState(pos);
        if (current.is(state.getBlock())) {
            return false;
        }
        BlockPos other = otherHalf(state, pos);
        return !current.canBeReplaced() || other != null && (!level.isInWorldBounds(other) || !level.getBlockState(other).canBeReplaced());
    }

    private static @Nullable BlockPos otherHalf(BlockState state, BlockPos pos) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            return pos.above();
        }
        return state.hasProperty(BlockStateProperties.BED_PART) && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING)) : null;
    }

    /** Joins placed blocks to their neighbours, up to this many. True when all are done. */
    private boolean settle(int limit) {
        for (int done = 0; done < limit && !unsettled.isEmpty(); done++) {
            BlockPos pos = BlockPos.of(unsettled.dequeueLong());
            if (level.isLoaded(pos)) {
                BlockState state = level.getBlockState(pos);
                Block.updateOrDestroy(state, Block.updateFromNeighbourShapes(state, level, pos), level, pos, WITHOUT_NEIGHBOURS);
                level.updateNeighborsAt(pos, state.getBlock());
                // Named as air, because a door ignores changes that come from the same kind of door.
                level.neighborChanged(pos, Blocks.AIR, null);
            }
        }
        return unsettled.isEmpty();
    }

    /** "Placed 175 blocks. Not enough items: 19. In the way: 2." */
    private Component summary() {
        MutableComponent text = Component.translatable(Result.PLACED.key, String.format("%,d", results[Result.PLACED.ordinal()]));
        for (Result result : new Result[]{Result.THERE, Result.NOT_ENOUGH, Result.IN_THE_WAY, Result.NEEDS_WATER, Result.MISSING_MOD, Result.WAITS, Result.FORBIDDEN}) {
            if (results[result.ordinal()] > 0) {
                text.append(" ").append(Component.translatable(result.key, String.format("%,d", results[result.ordinal()])));
            }
        }
        return text;
    }
}
