package dev.deepdaddyttv.nullexpansion.diy;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.Dynamic;
import dev.deepdaddyttv.nullexpansion.upgrade.Upgrades;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Everything one DIYNull holds. It is saved with the world; the item only carries the ID. */
public final class DiyVault {
    public static final int MAX_SLOTS = 20;
    /** How many blocks a tool can be set to be picked for. */
    public static final int BLOCKS = 5;

    /** What a tool is picked for on top of the automatic match. It belongs to one kind of tool, not to the slot. */
    private static final class Rules {
        private static final Codec<Rules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("tool").forGetter(rules -> rules.tool),
                Codec.BOOL.optionalFieldOf("own_mod").forGetter(rules -> Optional.ofNullable(rules.ownMod)),
                Codec.STRING.listOf().optionalFieldOf("blocks", List.of()).forGetter(rules -> List.of(rules.blocks))
        ).apply(instance, Rules::new));

        private final ResourceLocation tool;
        private @Nullable Boolean ownMod;
        private final String[] blocks = new String[BLOCKS];

        private Rules(ResourceLocation tool) {
            this(tool, Optional.empty(), List.of());
        }

        private Rules(ResourceLocation tool, Optional<Boolean> ownMod, List<String> saved) {
            this.tool = tool;
            this.ownMod = ownMod.orElse(null);
            for (int i = 0; i < BLOCKS; i++) {
                blocks[i] = i < saved.size() ? saved.get(i) : "";
            }
        }
    }

    private static final class ToolSlot {
        private static final Codec<ItemStack> STACK = ItemStack.CODEC;
        private static final Codec<ToolSlot> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, MAX_SLOTS - 1).fieldOf("slot").forGetter(slot -> slot.index),
                // An item that can't be read (its mod was removed) is kept as raw data, so it returns with the mod.
                Codec.either(STACK, Codec.PASSTHROUGH).optionalFieldOf("tool").forGetter(ToolSlot::save),
                Rules.CODEC.optionalFieldOf("rules").forGetter(slot -> Optional.ofNullable(slot.rules))
        ).apply(instance, ToolSlot::new));

        private final int index;
        private ItemStack stack = ItemStack.EMPTY;
        private @Nullable Dynamic<?> unreadable;
        private @Nullable Rules rules;

        private ToolSlot(int index) {
            this.index = index;
        }

        private ToolSlot(int index, Optional<Either<ItemStack, Dynamic<?>>> saved, Optional<Rules> rules) {
            this.index = index;
            saved.ifPresent(tool -> tool.ifLeft(read -> stack = read).ifRight(raw -> unreadable = raw));
            this.rules = rules.orElse(null);
        }

        private Optional<Either<ItemStack, Dynamic<?>>> save() {
            if (!stack.isEmpty()) {
                return Optional.of(Either.left(stack));
            }
            return unreadable == null ? Optional.empty() : Optional.of(Either.right(unreadable));
        }
    }

    /** The tool the DIYNull has turned into: its slot, and the token of that change. */
    private record Out(int slot, UUID token) {
        private static final Codec<Out> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, MAX_SLOTS - 1).fieldOf("slot").forGetter(Out::slot),
                UUIDUtil.STRING_CODEC.fieldOf("token").forGetter(Out::token)
        ).apply(instance, Out::new));
    }

    public static final Codec<DiyVault> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(DiyVault::id),
            ToolSlot.CODEC.listOf().optionalFieldOf("tools", List.of()).forGetter(vault ->
                    vault.slots.stream().filter(slot -> slot.rules != null || slot.save().isPresent()).toList()),
            Codec.INT.optionalFieldOf("selected", 0).forGetter(DiyVault::selected),
            Out.CODEC.optionalFieldOf("out").forGetter(vault -> Optional.ofNullable(vault.out)),
            Upgrades.CODEC.optionalFieldOf("upgrades").forGetter(vault -> Optional.of(vault.upgrades))
    ).apply(instance, DiyVault::new));

    private final UUID id;
    private final List<ToolSlot> slots = new ArrayList<>();
    private int selected;
    private @Nullable Out out;
    private final Upgrades upgrades;

    public DiyVault(UUID id) {
        this(id, List.of(), 0, Optional.empty(), Optional.empty());
    }

    private DiyVault(UUID id, List<ToolSlot> saved, int selected, Optional<Out> out, Optional<Upgrades> upgrades) {
        this.id = id;
        for (int slot = 0; slot < MAX_SLOTS; slot++) {
            slots.add(new ToolSlot(slot));
        }
        saved.forEach(slot -> slots.set(slot.index, slot));
        this.selected = Math.clamp(selected, 0, MAX_SLOTS - 1);
        this.out = out.orElse(null);
        this.upgrades = upgrades.orElseGet(Upgrades::new);
    }

    public UUID id() {
        return id;
    }

    // ---- tools ----

    public ItemStack tool(int slot) {
        return slots.get(slot).stack;
    }

    /** Whether a slot holds an item of a missing mod, which nothing may replace. */
    boolean isUnreadable(int slot) {
        return slots.get(slot).unreadable != null;
    }

    public void setTool(int slot, ItemStack stack) {
        ToolSlot changed = slots.get(slot);
        changed.stack = stack;
        if (!stack.isEmpty() && (changed.rules == null || !changed.rules.tool.equals(BuiltInRegistries.ITEM.getKey(stack.getItem())))) {
            changed.rules = new Rules(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        }
    }

    public Upgrades upgrades() {
        return upgrades;
    }

    public int toolCount() {
        return (int) slots.stream().filter(slot -> !slot.stack.isEmpty()).count();
    }

    public int selected() {
        return selected;
    }

    public void select(int slot) {
        selected = slot;
    }

    /** Selects the next or previous slot that holds a tool. */
    void cycle(boolean forward) {
        for (int step = 1; step <= MAX_SLOTS; step++) {
            int slot = Math.floorMod(selected + (forward ? step : -step), MAX_SLOTS);
            if (!tool(slot).isEmpty()) {
                selected = slot;
                return;
            }
        }
    }

    // ---- turning into a tool ----

    /** Takes a tool out as the thing the DIYNull now is. */
    ItemStack takeOut(int slot, UUID token) {
        ItemStack stack = tool(slot);
        slots.get(slot).stack = ItemStack.EMPTY;
        out = new Out(slot, token);
        selected = slot;
        return stack;
    }

    boolean isOut(UUID token) {
        return out != null && out.token.equals(token);
    }

    /** Puts the tool back in its slot, or with an empty stack only notes that it is gone. */
    void putBack(ItemStack stack) {
        if (out != null) {
            if (!stack.isEmpty()) {
                setTool(out.slot, stack);
            }
            out = null;
        }
    }

    // ---- what a tool is picked for ----

    /** Whether the tool is picked for blocks of its own mod. Digging tools go by the block instead unless told otherwise. */
    public boolean ownMod(int slot) {
        Rules rules = slots.get(slot).rules;
        return rules != null && rules.ownMod != null ? rules.ownMod : ToolMatch.matchesOwnModByDefault(tool(slot));
    }

    void setOwnMod(int slot, boolean value) {
        Rules rules = slots.get(slot).rules;
        if (rules != null) {
            rules.ownMod = value;
        }
    }

    /** The ID of a block item the tool is always picked for, or an empty text. */
    public String block(int slot, int index) {
        Rules rules = slots.get(slot).rules;
        return rules == null || tool(slot).isEmpty() ? "" : rules.blocks[index];
    }

    public void setBlock(int slot, int index, String block) {
        Rules rules = slots.get(slot).rules;
        if (rules != null && !tool(slot).isEmpty()) {
            rules.blocks[index] = block;
        }
    }
}
