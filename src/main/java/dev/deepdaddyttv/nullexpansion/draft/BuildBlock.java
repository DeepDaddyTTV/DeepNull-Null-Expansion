package dev.deepdaddyttv.nullexpansion.draft;

import com.mojang.serialization.Dynamic;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.TreeMap;

/**
 * One kind of block in a build, by name, so that blocks of a missing mod aren't lost.
 *
 * @param state the block in this game, or null when no mod adds it
 */
public record BuildBlock(Identifier id, Map<String, String> properties, @Nullable BlockState state) {
    /** Blocks were renamed often since Building Gadgets' first codes. This is the data version of Minecraft 1.13, the oldest with today's kind of names. */
    private static final int OLDEST_NAMES = 1519;

    public static BuildBlock of(BlockState state) {
        Map<String, String> properties = new TreeMap<>();
        state.getProperties().forEach(property -> properties.put(property.getName(), valueName(state, property)));
        return new BuildBlock(BuiltInRegistries.BLOCK.getKey(state.getBlock()), properties, state);
    }

    public static BuildBlock of(Identifier id, Map<String, String> properties) {
        Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        if (block == null) {
            return new BuildBlock(id, Map.copyOf(properties), null);
        }
        BlockState state = block.defaultBlockState();
        for (Map.Entry<String, String> entry : properties.entrySet()) {
            Property<?> property = block.getStateDefinition().getProperty(entry.getKey());
            state = property == null ? state : with(state, property, entry.getValue());
        }
        return of(state);
    }

    /** Reads a block from a code, under the name it has today. */
    static BuildBlock read(CompoundTag tag, boolean from1_12) {
        CompoundTag current = oldKeys(tag);
        if (from1_12) {
            current = (CompoundTag) BlockStateData.upgradeBlockStateTag(new Dynamic<>(NbtOps.INSTANCE, tag)).convert(NbtOps.INSTANCE).getValue();
        }
        if (!isCurrent(current)) {
            Dynamic<?> fixed = DataFixers.getDataFixer().update(References.BLOCK_STATE, new Dynamic<>(NbtOps.INSTANCE, current),
                    OLDEST_NAMES, SharedConstants.getCurrentVersion().dataVersion().version());
            if (fixed.getValue() instanceof CompoundTag renamed && isKnown(oldKeys(renamed))) {
                current = oldKeys(renamed);
            }
        }
        Identifier id = Identifier.tryParse(current.getStringOr("Name", ""));
        return id == null || id.getPath().isEmpty() ? null : of(id, properties(current));
    }

    /** Minecraft 26.3 renamed the keys of a saved block. The codes keep the old ones, so that every version can read them. */
    private static CompoundTag oldKeys(CompoundTag tag) {
        if (!tag.contains("id")) {
            return tag;
        }
        CompoundTag old = new CompoundTag();
        old.putString("Name", tag.getStringOr("id", ""));
        old.put("Properties", tag.getCompoundOrEmpty("properties"));
        return old;
    }

    private static Map<String, String> properties(CompoundTag tag) {
        Map<String, String> properties = new TreeMap<>();
        CompoundTag saved = tag.getCompoundOrEmpty("Properties");
        saved.keySet().forEach(name -> saved.getString(name).ifPresent(value -> properties.put(name, value)));
        return properties;
    }

    private static boolean isKnown(CompoundTag tag) {
        Identifier id = Identifier.tryParse(tag.getStringOr("Name", ""));
        return id != null && BuiltInRegistries.BLOCK.containsKey(id);
    }

    /** Whether this game has the block with just these properties. If not, an older version may have written it. */
    private static boolean isCurrent(CompoundTag tag) {
        if (!isKnown(tag)) {
            return false;
        }
        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(tag.getStringOr("Name", "")));
        return properties(tag).entrySet().stream().allMatch(entry -> {
            Property<?> property = block.getStateDefinition().getProperty(entry.getKey());
            return property != null && property.getValue(entry.getValue()).isPresent();
        });
    }

    CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", id.toString());
        if (!properties.isEmpty()) {
            CompoundTag saved = new CompoundTag();
            properties.forEach(saved::putString);
            tag.put("Properties", saved);
        }
        return tag;
    }

    public boolean isMissing() {
        return state == null;
    }

    public Component name() {
        if (state != null) {
            return state.getBlock().getName();
        }
        StringBuilder name = new StringBuilder();
        for (String word : id.getPath().split("[_/]+")) {
            if (!word.isEmpty()) {
                name.append(name.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return Component.literal(name.toString());
    }

    /** This block turned into another, facing the same way as far as the new one can. */
    BuildBlock swappedFor(Block block) {
        return of(BuiltInRegistries.BLOCK.getKey(block), properties);
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(parsed -> state.setValue(property, parsed)).orElse(state);
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /** The state is only what the name means here, so it doesn't count. */
    @Override
    public boolean equals(Object other) {
        return other instanceof BuildBlock block && block.id.equals(id) && block.properties.equals(properties);
    }

    @Override
    public int hashCode() {
        return 31 * id.hashCode() + properties.hashCode();
    }
}
