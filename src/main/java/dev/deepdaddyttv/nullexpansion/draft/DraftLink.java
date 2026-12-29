package dev.deepdaddyttv.nullexpansion.draft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.nullexpansion.compat.MoreCodecs;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.Vec3i;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * What a DraftNull item carries: the ID of its vault, how many builds it holds, and the preview of the build being placed.
 *
 * @param placing the build in the preview, if there is one
 * @param anchor  the preview's lowest corner once it is anchored; without one it follows the crosshair
 */
public record DraftLink(UUID id, int builds, Optional<BuildRef> placing, Rotation rotation, boolean mirrored, Optional<GlobalPos> anchor) {
    public static final Codec<DraftLink> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(DraftLink::id),
            Codec.INT.optionalFieldOf("builds", 0).forGetter(DraftLink::builds),
            BuildRef.CODEC.optionalFieldOf("placing").forGetter(DraftLink::placing),
            Rotation.CODEC.optionalFieldOf("rotation", Rotation.NONE).forGetter(DraftLink::rotation),
            Codec.BOOL.optionalFieldOf("mirrored", false).forGetter(DraftLink::mirrored),
            GlobalPos.CODEC.optionalFieldOf("anchor").forGetter(DraftLink::anchor)
    ).apply(instance, DraftLink::new));
    public static final StreamCodec<ByteBuf, DraftLink> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, DraftLink::id,
            ByteBufCodecs.VAR_INT, DraftLink::builds,
            ByteBufCodecs.optional(BuildRef.STREAM_CODEC), DraftLink::placing,
            MoreCodecs.ROTATION, DraftLink::rotation,
            ByteBufCodecs.BOOL, DraftLink::mirrored,
            ByteBufCodecs.optional(GlobalPos.STREAM_CODEC), DraftLink::anchor,
            DraftLink::new);

    DraftLink(UUID id) {
        this(id, 0, Optional.empty(), Rotation.NONE, false, Optional.empty());
    }

    /** Follows the list: a renamed build keeps its preview, a deleted one loses it. */
    DraftLink withBuilds(List<BuildRef> list) {
        Optional<BuildRef> still = placing.flatMap(build -> list.contains(build) ? placing
                : list.stream().filter(other -> other.id().equals(build.id())).findFirst());
        return new DraftLink(id, list.size(), still, still.isEmpty() ? Rotation.NONE : rotation, still.isPresent() && mirrored, still.isEmpty() ? Optional.empty() : anchor);
    }

    /** Shows another build at the same place, turned the same way. */
    DraftLink withPlacing(BuildRef build) {
        return new DraftLink(id, builds, Optional.of(build), rotation, mirrored, anchor);
    }

    DraftLink stopped() {
        return new DraftLink(id, builds, Optional.empty(), Rotation.NONE, false, Optional.empty());
    }

    DraftLink withAnchor(@Nullable GlobalPos corner) {
        return new DraftLink(id, builds, placing, rotation, mirrored, Optional.ofNullable(corner));
    }

    /** Turned a quarter to the right around its middle. */
    DraftLink rotatedRight() {
        Rotation next = rotation.getRotated(Rotation.CLOCKWISE_90);
        Vec3i before = size();
        Vec3i after = Build.turnedSize(before, Rotation.CLOCKWISE_90);
        return new DraftLink(id, builds, placing, next, mirrored, anchor.map(corner -> GlobalPos.of(corner.dimension(),
                corner.pos().offset(Math.floorDiv(before.getX() - after.getX(), 2), 0, Math.floorDiv(before.getZ() - after.getZ(), 2)))));
    }

    /** Mirrored from side to side as it stands. */
    DraftLink flipped() {
        // The mirror comes before the turn, so a build that stands crosswise has to turn half around as well.
        boolean crosswise = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        return new DraftLink(id, builds, placing, crosswise ? rotation.getRotated(Rotation.CLOCKWISE_180) : rotation, !mirrored, anchor);
    }

    /** The size of the previewed build the way it is turned. */
    public Vec3i size() {
        return placing.map(build -> Build.turnedSize(build.size(), rotation)).orElse(Vec3i.ZERO);
    }

    /** The lowest corner of an anchored preview in this level, or null. */
    public @Nullable BlockPos anchorIn(Level level) {
        return anchor.filter(corner -> corner.dimension() == level.dimension()).map(GlobalPos::pos).orElse(null);
    }
}
