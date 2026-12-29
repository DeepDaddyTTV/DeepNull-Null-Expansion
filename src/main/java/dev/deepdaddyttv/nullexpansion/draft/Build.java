package dev.deepdaddyttv.nullexpansion.draft;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** The blocks of a build. It never changes; turning it or swapping blocks makes another one. */
public final class Build {
    /** What Building Gadgets allows in each direction. */
    public static final int MAX_SIDE = 500;
    /** The most positions the config can allow. */
    public static final int MAX_VOLUME = 1_000_000;
    /** No build comes near this; it bounds what a client can send. */
    static final int MAX_PACKED = 8 << 20;
    private static final int MAX_KINDS = 1 << 15;
    private static final int MAX_NAME = 256;
    private static final int MAX_PROPERTIES = 64;

    private final Vec3i size;
    /** The first one is null and stands for no block. */
    private final List<BuildBlock> palette;
    /** For each position an index in the palette: X runs fastest, then Y, then Z, the order Building Gadgets uses. */
    private final int[] cells;
    private final int blocks;

    private Build(Vec3i size, List<BuildBlock> palette, int[] cells) {
        // Equal blocks share one entry and unused ones go, so that equal builds are always equal in every byte.
        Map<BuildBlock, Integer> used = new LinkedHashMap<>();
        int[] merged = new int[palette.size()];
        this.palette = new ArrayList<>();
        this.palette.add(null);
        this.cells = new int[cells.length];
        int count = 0;
        for (int cell = 0; cell < cells.length; cell++) {
            BuildBlock block = palette.get(cells[cell]);
            if (block == null) {
                continue;
            }
            if (merged[cells[cell]] == 0) {
                merged[cells[cell]] = used.computeIfAbsent(block, added -> {
                    this.palette.add(added);
                    return this.palette.size() - 1;
                });
            }
            this.cells[cell] = merged[cells[cell]];
            count++;
        }
        this.size = size;
        this.blocks = count;
    }

    /** Collects blocks for a new build. */
    static final class Builder {
        private final Vec3i size;
        private final int[] cells;
        private final List<BuildBlock> palette = new ArrayList<>();
        private final Map<BuildBlock, Integer> indices = new LinkedHashMap<>();
        private final Map<BlockState, BuildBlock> states = new LinkedHashMap<>();

        Builder(Vec3i size) {
            if (!isAllowed(size)) {
                throw new IllegalArgumentException("Too large: " + size);
            }
            this.size = size;
            this.cells = new int[size.getX() * size.getY() * size.getZ()];
            palette.add(null);
        }

        int volume() {
            return cells.length;
        }

        void set(int x, int y, int z, BuildBlock block) {
            if (x >= 0 && y >= 0 && z >= 0 && x < size.getX() && y < size.getY() && z < size.getZ()) {
                set(x + size.getX() * (y + size.getY() * z), block);
            }
        }

        void set(int cell, BuildBlock block) {
            cells[cell] = block == null || block.state() != null && BuildRules.isLeftOut(block.state()) ? 0 : indices.computeIfAbsent(block, added -> {
                palette.add(added);
                return palette.size() - 1;
            });
        }

        void set(int x, int y, int z, BlockState state) {
            set(x, y, z, states.computeIfAbsent(state, BuildBlock::of));
        }

        Build build() {
            return new Build(size, palette, cells);
        }
    }

    public static boolean isAllowed(Vec3i size) {
        return size.getX() > 0 && size.getY() > 0 && size.getZ() > 0 && size.getX() <= MAX_SIDE && size.getY() <= MAX_SIDE && size.getZ() <= MAX_SIDE
                && volume(size) <= MAX_VOLUME;
    }

    public static long volume(Vec3i size) {
        return (long) size.getX() * size.getY() * size.getZ();
    }

    /** Copies the blocks between two corners, both included. */
    public static Build copy(BlockGetter level, BlockPos corner, Vec3i size) {
        Builder builder = new Builder(size);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = 0; z < size.getZ(); z++) {
            for (int y = 0; y < size.getY(); y++) {
                for (int x = 0; x < size.getX(); x++) {
                    builder.set(x, y, z, level.getBlockState(pos.setWithOffset(corner, x, y, z)));
                }
            }
        }
        return builder.build();
    }

    // ---- content ----

    public Vec3i size() {
        return size;
    }

    public int volume() {
        return cells.length;
    }

    /** How many positions hold a block. */
    public int blocks() {
        return blocks;
    }

    /** Every kind of block. The first one is null and stands for no block. */
    public List<BuildBlock> palette() {
        return palette;
    }

    /** Where a position's block is in the palette. Positions count along X, then Y, then Z. */
    public int cell(int position) {
        return cells[position];
    }

    public int cell(int x, int y, int z) {
        return x < 0 || y < 0 || z < 0 || x >= size.getX() || y >= size.getY() || z >= size.getZ() ? 0 : cells[x + size.getX() * (y + size.getY() * z)];
    }

    public BlockPos position(int position) {
        return new BlockPos(position % size.getX(), position / size.getX() % size.getY(), position / (size.getX() * size.getY()));
    }

    /** How often each entry of the palette is used. */
    public int[] counts() {
        int[] counts = new int[palette.size()];
        for (int cell : cells) {
            counts[cell]++;
        }
        return counts;
    }

    // ---- changes ----

    /** Every block of this name becomes the other one. */
    public Build swap(ResourceLocation from, Block to) {
        return withPalette(block -> block.id().equals(from) ? block.swappedFor(to) : block, size, cells);
    }

    private Build withPalette(UnaryOperator<BuildBlock> change, Vec3i newSize, int[] newCells) {
        List<BuildBlock> changed = new ArrayList<>();
        palette.forEach(block -> changed.add(block == null ? null : change.apply(block)));
        return new Build(newSize, changed, newCells);
    }

    /** The build mirrored from side to side first, then turned. */
    public Build turned(Rotation rotation, boolean mirrored) {
        if (rotation == Rotation.NONE && !mirrored) {
            return this;
        }
        Vec3i turned = size(rotation);
        int[] moved = new int[cells.length];
        int cell = 0;
        for (int z = 0; z < size.getZ(); z++) {
            for (int y = 0; y < size.getY(); y++) {
                for (int x = 0; x < size.getX(); x++) {
                    int fromX = mirrored ? size.getX() - 1 - x : x;
                    int toX = switch (rotation) {
                        case NONE -> fromX;
                        case CLOCKWISE_90 -> size.getZ() - 1 - z;
                        case CLOCKWISE_180 -> size.getX() - 1 - fromX;
                        case COUNTERCLOCKWISE_90 -> z;
                    };
                    int toZ = switch (rotation) {
                        case NONE -> z;
                        case CLOCKWISE_90 -> fromX;
                        case CLOCKWISE_180 -> size.getZ() - 1 - z;
                        case COUNTERCLOCKWISE_90 -> size.getX() - 1 - fromX;
                    };
                    moved[toX + turned.getX() * (y + turned.getY() * toZ)] = cells[cell++];
                }
            }
        }
        return withPalette(block -> block.state() == null ? block
                : BuildBlock.of((mirrored ? block.state().mirror(Mirror.FRONT_BACK) : block.state()).rotate(rotation)), turned, moved);
    }

    public Vec3i size(Rotation rotation) {
        return turnedSize(size, rotation);
    }

    public static Vec3i turnedSize(Vec3i size, Rotation rotation) {
        return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90 ? new Vec3i(size.getZ(), size.getY(), size.getX()) : size;
    }

    // ---- saving and sending ----

    /** The build as compressed bytes. */
    public byte[] pack() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeVarInt(size.getX()).writeVarInt(size.getY()).writeVarInt(size.getZ());
        buffer.writeVarInt(palette.size() - 1);
        for (BuildBlock block : palette.subList(1, palette.size())) {
            buffer.writeUtf(block.id().toString(), MAX_NAME);
            buffer.writeVarInt(block.properties().size());
            new TreeMap<>(block.properties()).forEach((name, value) -> buffer.writeUtf(name, MAX_NAME).writeUtf(value, MAX_NAME));
        }
        for (int cell = 0; cell < cells.length; ) {
            int end = cell + 1;
            while (end < cells.length && cells[end] == cells[cell]) {
                end++;
            }
            buffer.writeVarInt(cells[cell]).writeVarInt(end - cell);
            cell = end;
        }
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (GZIPOutputStream zip = new GZIPOutputStream(packed)) {
            buffer.readBytes(zip, buffer.readableBytes());
        } catch (IOException impossible) {
            throw new IllegalStateException(impossible);
        }
        return packed.toByteArray();
    }

    /** Reads packed bytes, which may come from a client, so nothing in them is taken on trust. */
    public static Build unpack(byte[] packed) throws IOException {
        if (packed.length > MAX_PACKED) {
            throw new IOException("Too long");
        }
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(unzip(packed)));
        try {
            Vec3i size = new Vec3i(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
            int kinds = buffer.readVarInt();
            if (!isAllowed(size) || kinds < 0 || kinds > Math.min(MAX_KINDS, volume(size))) {
                throw new IOException("Too large");
            }
            Builder builder = new Builder(size);
            List<BuildBlock> blocks = new ArrayList<>();
            blocks.add(null);
            for (int kind = 0; kind < kinds; kind++) {
                ResourceLocation id = ResourceLocation.parse(buffer.readUtf(MAX_NAME));
                int count = buffer.readVarInt();
                if (count < 0 || count > MAX_PROPERTIES) {
                    throw new IOException("Too many properties");
                }
                Map<String, String> properties = new TreeMap<>();
                for (int property = 0; property < count; property++) {
                    properties.put(buffer.readUtf(MAX_NAME), buffer.readUtf(MAX_NAME));
                }
                blocks.add(BuildBlock.of(id, properties));
            }
            int cells = builder.cells.length;
            for (int cell = 0; cell < cells; ) {
                BuildBlock block = blocks.get(buffer.readVarInt());
                int run = buffer.readVarInt();
                if (run <= 0 || run > cells - cell) {
                    throw new IOException("Too many blocks");
                }
                for (int end = cell + run; cell < end; cell++) {
                    builder.set(cell, block);
                }
            }
            return builder.build();
        } catch (RuntimeException broken) {
            throw new IOException(broken);
        }
    }

    /** At most 32 MB, several times what the largest build needs. */
    private static byte[] unzip(byte[] packed) throws IOException {
        int limit = 32 << 20;
        try (InputStream zip = new GZIPInputStream(new ByteArrayInputStream(packed))) {
            byte[] content = zip.readNBytes(limit + 1);
            if (content.length > limit) {
                throw new IOException("Too long");
            }
            return content;
        }
    }

    /** The same for equal packed bytes, and for no others. */
    static UUID idOf(byte[] packed) {
        try {
            ByteBuffer digest = ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(packed));
            return new UUID(digest.getLong(), digest.getLong());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
