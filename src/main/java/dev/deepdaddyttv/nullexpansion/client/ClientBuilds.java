package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.draft.Build;
import dev.deepdaddyttv.nullexpansion.draft.BuildParts;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.deepnullreforged.client.gui.ClientPacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** The blocks of the builds this client draws, asked for when they are first needed. */
public final class ClientBuilds {
    private static final int KEPT = 160;
    private static final long ASK_AGAIN_MILLIS = 5_000L;

    /** The ones that weren't used for the longest time go first. */
    private static final Map<UUID, Build> BUILDS = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Build> eldest) {
            return size() > KEPT;
        }
    };
    private static final Map<UUID, Long> ASKED = new HashMap<>();
    private static final BuildParts INCOMING = new BuildParts();

    private ClientBuilds() {
    }

    /** The build, or null while it is on its way. */
    static @Nullable Build get(UUID id) {
        Build build = BUILDS.get(id);
        long now = System.currentTimeMillis();
        if (build == null && now - ASKED.getOrDefault(id, 0L) > ASK_AGAIN_MILLIS) {
            ASKED.put(id, now);
            ClientPacketDistributor.sendToServer(new ModPayloads.AskForBuild(id));
        }
        return build;
    }

    public static void receive(BuildParts.Part part) {
        byte[] packed = INCOMING.add(part);
        if (packed != null) {
            ASKED.remove(part.build());
            try {
                BUILDS.put(part.build(), Build.unpack(packed));
            } catch (IOException broken) {
                NullExpansion.LOGGER.error("The server sent a build that can't be read", broken);
            }
        }
    }

    static void clear() {
        BUILDS.clear();
        ASKED.clear();
    }
}
