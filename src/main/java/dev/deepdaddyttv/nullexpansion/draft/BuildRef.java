package dev.deepdaddyttv.nullexpansion.draft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.nullexpansion.compat.MoreCodecs;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.Vec3i;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

/** A saved build with its name. The ID stands for the blocks themselves, so builds with equal blocks share it. */
public record BuildRef(UUID id, String name, Vec3i size, int blocks) {
    public static final int MAX_NAME = 32;

    public static final Codec<BuildRef> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(BuildRef::id),
            Codec.STRING.optionalFieldOf("name", "").forGetter(BuildRef::name),
            Vec3i.CODEC.fieldOf("size").forGetter(BuildRef::size),
            Codec.INT.optionalFieldOf("blocks", 0).forGetter(BuildRef::blocks)
    ).apply(instance, BuildRef::new));
    public static final StreamCodec<ByteBuf, BuildRef> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, BuildRef::id,
            ByteBufCodecs.STRING_UTF8, BuildRef::name,
            MoreCodecs.VEC3I, BuildRef::size,
            ByteBufCodecs.VAR_INT, BuildRef::blocks,
            BuildRef::new);

    public BuildRef {
        name = name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name;
    }

    public BuildRef named(String newName) {
        return new BuildRef(id, newName, size, blocks);
    }

    /** Width x height x depth. */
    public String sizeText() {
        return sizeText(size);
    }

    public static String sizeText(Vec3i size) {
        return size.getX() + " x " + size.getY() + " x " + size.getZ();
    }
}
