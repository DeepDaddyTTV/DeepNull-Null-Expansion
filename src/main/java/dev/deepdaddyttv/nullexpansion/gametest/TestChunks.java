package dev.deepdaddyttv.nullexpansion.gametest;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.function.Consumer;

/**
 * Starts a test once every chunk round it runs. Minecraft waits only for the chunks the test's structure is in, and most
 * tests reach past theirs: near a chunk edge, blocks next door wouldn't tick yet and mobs there wouldn't be found.
 */
final class TestChunks {
    /** How long a test may wait for its chunks: 30 seconds. */
    static final int WAIT_TICKS = 1200;
    private static final long WAITING_TICK_MILLIS = 25L;
    private static final double REACH = 16.0D;
    private static int lastSlowedTick = -1;

    private TestChunks() {
    }

    static void run(GameTestHelper helper, Consumer<GameTestHelper> body) {
        forEach(helper, (level, x, z) -> level.setChunkForced(x, z, true));
        helper.startSequence()
                .thenWaitUntil(() -> forEach(helper, (level, x, z) -> assertRunning(helper, level, x, z)))
                .thenExecute(() -> {
                    try {
                        body.accept(helper);
                    } catch (GameTestAssertException exception) {
                        throw exception;
                    } catch (RuntimeException exception) {
                        // A sequence only catches failed assertions; anything else would stop the server.
                        NullExpansion.LOGGER.error("A test threw an exception", exception);
                        helper.fail(exception.toString());
                    }
                });
    }

    private static void assertRunning(GameTestHelper helper, ServerLevel level, int x, int z) {
        BlockPos inside = new BlockPos(SectionPos.sectionToBlockCoord(x), helper.absolutePos(BlockPos.ZERO).getY(), SectionPos.sectionToBlockCoord(z));
        if (!level.isPositionEntityTicking(inside) || !level.areEntitiesLoaded(ChunkPos.asLong(x, z))) {
            slowDown(level);
            helper.fail("Chunk " + x + ", " + z + " isn't running yet");
        }
    }

    /** The test server doesn't pause between ticks, so hundreds could pass in the time a chunk takes to load. */
    private static void slowDown(ServerLevel level) {
        int tick = level.getServer().getTickCount();
        if (tick == lastSlowedTick) {
            return;
        }
        lastSlowedTick = tick;
        try {
            Thread.sleep(WAITING_TICK_MILLIS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static void forEach(GameTestHelper helper, ChunkAction action) {
        var bounds = helper.getBounds().inflate(REACH);
        for (int x = SectionPos.blockToSectionCoord(bounds.minX); x <= SectionPos.blockToSectionCoord(bounds.maxX); x++) {
            for (int z = SectionPos.blockToSectionCoord(bounds.minZ); z <= SectionPos.blockToSectionCoord(bounds.maxZ); z++) {
                action.accept(helper.getLevel(), x, z);
            }
        }
    }

    private interface ChunkAction {
        void accept(ServerLevel level, int x, int z);
    }
}
