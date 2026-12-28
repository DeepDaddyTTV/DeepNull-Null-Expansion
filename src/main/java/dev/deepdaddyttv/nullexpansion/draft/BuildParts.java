package dev.deepdaddyttv.nullexpansion.draft;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Puts a packed build back together that came in several messages. Those from a client can only be 32 KB long. */
public final class BuildParts {
    private static final int PART = 30_000;

    /** @param build the ID of the build the bytes belong to */
    public record Part(UUID build, int index, int count, byte[] bytes) {
        public static final StreamCodec<ByteBuf, Part> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Part::build,
                ByteBufCodecs.VAR_INT, Part::index,
                ByteBufCodecs.VAR_INT, Part::count,
                ByteBufCodecs.byteArray(PART), Part::bytes,
                Part::new);
    }

    private UUID build;
    private byte[] bytes;
    private int next;

    public static List<Part> split(UUID build, byte[] packed) {
        int count = Math.max(1, (packed.length + PART - 1) / PART);
        List<Part> parts = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            parts.add(new Part(build, index, count, Arrays.copyOfRange(packed, index * PART, Math.min(packed.length, (index + 1) * PART))));
        }
        return parts;
    }

    public static List<Part> split(Build build) {
        byte[] packed = build.pack();
        return split(Build.idOf(packed), packed);
    }

    /** Adds the next part, and returns all bytes after the last one. A part out of order drops what came before. */
    public byte @Nullable [] add(Part part) {
        if (part.index == 0) {
            build = part.build;
            bytes = new byte[0];
            next = 0;
        }
        if (bytes == null || !part.build.equals(build) || part.index != next || part.count <= part.index || bytes.length + part.bytes.length > Build.MAX_PACKED) {
            bytes = null;
            return null;
        }
        int old = bytes.length;
        bytes = Arrays.copyOf(bytes, old + part.bytes.length);
        System.arraycopy(part.bytes, 0, bytes, old, part.bytes.length);
        next++;
        byte[] all = next == part.count ? bytes : null;
        bytes = all == null ? bytes : null;
        return all;
    }
}
