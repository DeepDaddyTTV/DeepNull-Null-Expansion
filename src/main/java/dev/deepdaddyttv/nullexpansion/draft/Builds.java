package dev.deepdaddyttv.nullexpansion.draft;

import com.mojang.serialization.Codec;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.lang.ref.SoftReference;
import java.nio.ByteBuffer;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

/**
 * One saved build, in a file of its own that never changes. DraftNulls and Blueprints only carry its ID. Files stay when
 * the last one that uses them is gone, because nobody can tell what lies in a chest somewhere.
 */
public final class Builds extends SavedData {
    private static final Codec<Builds> CODEC = Codec.BYTE_BUFFER.fieldOf("blocks").codec().xmap(saved -> {
        byte[] packed = new byte[saved.remaining()];
        saved.get(packed);
        return new Builds(packed);
    }, build -> ByteBuffer.wrap(build.packed));
    /** An ID always stands for the same blocks, whichever world they are saved in. */
    private static final Map<UUID, SoftReference<Build>> UNPACKED = new ConcurrentHashMap<>();

    private final byte[] packed;

    private Builds(byte[] packed) {
        this.packed = packed;
    }

    private static SavedDataType<Builds> type(UUID id) {
        return new SavedDataType<>(NullExpansion.id("builds/" + id), () -> new Builds(new byte[0]), CODEC, null);
    }

    /** Saves a build, unless the world has it already. */
    public static BuildRef save(MinecraftServer server, String name, Build build) {
        byte[] packed = build.pack();
        UUID id = Build.idOf(packed);
        var storage = server.overworld().getDataStorage();
        if (storage.get(type(id)) == null) {
            Builds saved = new Builds(packed);
            saved.setDirty();
            storage.set(type(id), saved);
        }
        UNPACKED.put(id, new SoftReference<>(build));
        return new BuildRef(id, name, build.size(), build.blocks());
    }

    public static byte @Nullable [] packed(MinecraftServer server, UUID id) {
        Builds saved = server.overworld().getDataStorage().get(type(id));
        return saved == null ? null : saved.packed;
    }

    /** The blocks of a saved build, or null when its file is gone or damaged. */
    public static @Nullable Build load(MinecraftServer server, UUID id) {
        SoftReference<Build> known = UNPACKED.get(id);
        Build build = known == null ? null : known.get();
        if (build == null) {
            byte[] packed = packed(server, id);
            if (packed == null) {
                return null;
            }
            try {
                build = Build.unpack(packed);
            } catch (IOException damaged) {
                NullExpansion.LOGGER.error("The saved build {} can't be read", id, damaged);
                return null;
            }
            UNPACKED.put(id, new SoftReference<>(build));
        }
        return build;
    }
}
