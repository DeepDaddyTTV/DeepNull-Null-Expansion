package dev.deepdaddyttv.nullexpansion.draft;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.ItemStack;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Building Gadgets' codes. Reads those of every version, and writes the one of Minecraft 1.20 and up. */
public final class BuildCodes {
    private static final long MAX_NBT = 256L << 20;

    /** A build from a code, and its name, which is empty when the code has none. */
    public record Named(String name, Build build) {
    }

    /** The code isn't one, or its build is too large. */
    public static final class BadCode extends Exception {
        /** The size of a build that is too large for any DraftNull, or null. */
        public final Vec3i size;

        private BadCode(Vec3i size) {
            super(size == null ? "Not a build" : "Too large: " + size);
            this.size = size;
        }
    }

    private BuildCodes() {
    }

    public static String write(String name, Build build) {
        JsonObject code = new JsonObject();
        code.addProperty("name", name);
        code.addProperty("statePosArrayList", writeTag(build).toString());
        // Building Gadgets lists the blocks for people who read the code. It counts them again itself.
        JsonObject items = new JsonObject();
        for (ItemStack stack : BuildRules.itemsFor(build)) {
            items.addProperty(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount());
        }
        code.add("requiredItems", items);
        return code.toString();
    }

    static CompoundTag writeTag(Build build) {
        // Building Gadgets has no "nothing here", so its list always starts with air here.
        ListTag states = new ListTag();
        CompoundTag air = new CompoundTag();
        air.putString("Name", "minecraft:air");
        states.add(air);
        build.palette().stream().skip(1).forEach(block -> states.add(block.write()));
        int[] cells = new int[build.volume()];
        for (int cell = 0; cell < cells.length; cell++) {
            cells[cell] = build.cell(cell);
        }
        CompoundTag tag = new CompoundTag();
        tag.put("startpos", writePos(BlockPos.ZERO));
        tag.put("endpos", writePos(build.size().offset(-1, -1, -1)));
        tag.put("blockstatemap", states);
        tag.putIntArray("statelist", cells);
        return tag;
    }

    public static Named read(String text) throws BadCode {
        String code = text.strip();
        try {
            CompoundTag old = code.startsWith("{") && code.contains("posIntArray") ? TagParser.parseTag(code) : null;
            if (old != null) {
                return new Named("", read1_12(old));
            }
            JsonElement parsed = JsonParser.parseString(code);
            if (!parsed.isJsonObject()) {
                throw new BadCode(null);
            }
            JsonObject json = parsed.getAsJsonObject();
            if (json.has("statePosArrayList")) {
                return new Named(string(json.get("name")), readTag(TagParser.parseTag(json.get("statePosArrayList").getAsString())));
            }
            JsonObject header = json.getAsJsonObject("header");
            byte[] body = Base64.getMimeDecoder().decode(json.get("body").getAsString());
            CompoundTag tag = NbtIo.readCompressed(new ByteArrayInputStream(body), NbtAccounter.create(MAX_NBT));
            return new Named(string(header.get("name")), read1_14(header.getAsJsonObject("bounding_box"), tag));
        } catch (IOException | RuntimeException | CommandSyntaxException broken) {
            throw new BadCode(null);
        }
    }

    private static String string(JsonElement element) {
        return element == null || !element.isJsonPrimitive() ? "" : element.getAsString();
    }

    /** Minecraft 1.20 and up. Building Gadgets keeps its templates in this form too. */
    static Build readTag(CompoundTag tag) throws BadCode {
        BlockPos start = readPos(tag, "startpos");
        BlockPos end = readPos(tag, "endpos");
        Build.Builder builder = builder(size(start, end));
        List<BuildBlock> states = readStates(tag.getList("blockstatemap", Tag.TAG_COMPOUND));
        int[] cells = ints(tag, "statelist");
        if (states.isEmpty() || cells.length != builder.volume()) {
            throw new BadCode(null);
        }
        for (int cell = 0; cell < cells.length; cell++) {
            builder.set(cell, cells[cell] < 0 || cells[cell] >= states.size() ? null : states.get(cells[cell]));
        }
        return builder.build();
    }

    private static List<BuildBlock> readStates(ListTag list) {
        List<BuildBlock> states = new ArrayList<>();
        for (int index = 0; index < list.size(); index++) {
            states.add(BuildBlock.read(list.getCompound(index), false));
        }
        return states;
    }

    /** Minecraft 1.14 to 1.19: every position is one number, with 24 bits for the block, 16 for X, 8 for Y and 16 for Z. */
    private static Build read1_14(JsonObject box, CompoundTag tag) throws BadCode {
        BlockPos start = new BlockPos(box.get("min_x").getAsInt(), box.get("min_y").getAsInt(), box.get("min_z").getAsInt());
        BlockPos end = new BlockPos(box.get("max_x").getAsInt(), box.get("max_y").getAsInt(), box.get("max_z").getAsInt());
        Build.Builder builder = builder(size(start, end));
        ListTag data = tag.getList("data", Tag.TAG_COMPOUND);
        List<BuildBlock> states = new ArrayList<>();
        for (int index = 0; index < data.size(); index++) {
            states.add(BuildBlock.read(data.getCompound(index).getCompound("state"), false));
        }
        for (Tag entry : tag.getList("pos", Tag.TAG_LONG)) {
            long packed = ((LongTag) entry).getAsLong();
            int state = (int) (packed >> 40 & 0xFFFFFF);
            if (state < states.size()) {
                // The positions count from the lowest corner, except in codes whose box doesn't start at 0.
                builder.set((int) (packed >> 24 & 0xFFFF) - start.getX(), (int) (packed >> 16 & 0xFF) - start.getY(), (int) (packed & 0xFFFF) - start.getZ(), states.get(state));
            }
        }
        return builder.build();
    }

    /** Minecraft 1.12: positions count from the corner the player marked first, with 8 bits for each direction. */
    private static Build read1_12(CompoundTag tag) throws BadCode {
        BlockPos start = readPos(tag, "startPos");
        BlockPos end = readPos(tag, "endPos");
        Build.Builder builder = builder(size(start, end));
        Map<Integer, BuildBlock> states = new HashMap<>();
        ListTag saved = tag.getList("mapIntState", Tag.TAG_COMPOUND);
        for (int index = 0; index < saved.size(); index++) {
            CompoundTag entry = saved.getCompound(index);
            states.put(entry.getInt("mapSlot"), BuildBlock.read(entry.getCompound("mapState"), true));
        }
        int[] positions = ints(tag, "posIntArray");
        int[] blocks = ints(tag, "stateIntArray");
        int cornerX = Math.min(0, end.getX() - start.getX());
        int cornerY = Math.min(0, end.getY() - start.getY());
        int cornerZ = Math.min(0, end.getZ() - start.getZ());
        for (int index = 0; index < Math.min(positions.length, blocks.length); index++) {
            int packed = positions[index];
            // Each direction wraps around at 256, and no side of these builds was longer.
            builder.set((packed >> 16) - cornerX & 0xFF, (packed >> 8) - cornerY & 0xFF, packed - cornerZ & 0xFF, states.get(blocks[index]));
        }
        return builder.build();
    }

    private static Vec3i size(BlockPos start, BlockPos end) {
        return new Vec3i(Math.abs(end.getX() - start.getX()) + 1, Math.abs(end.getY() - start.getY()) + 1, Math.abs(end.getZ() - start.getZ()) + 1);
    }

    private static Build.Builder builder(Vec3i size) throws BadCode {
        if (!Build.isAllowed(size)) {
            throw new BadCode(size);
        }
        return new Build.Builder(size);
    }

    private static int[] ints(CompoundTag tag, String name) throws BadCode {
        if (!tag.contains(name, Tag.TAG_INT_ARRAY)) {
            throw new BadCode(null);
        }
        return tag.getIntArray(name);
    }

    private static CompoundTag writePos(Vec3i pos) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("X", pos.getX());
        tag.putInt("Y", pos.getY());
        tag.putInt("Z", pos.getZ());
        return tag;
    }

    private static BlockPos readPos(CompoundTag tag, String name) throws BadCode {
        if (!tag.contains(name, Tag.TAG_COMPOUND)) {
            throw new BadCode(null);
        }
        CompoundTag pos = tag.getCompound(name);
        return new BlockPos(pos.getInt("X"), pos.getInt("Y"), pos.getInt("Z"));
    }
}
