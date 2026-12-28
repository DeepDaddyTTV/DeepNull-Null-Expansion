package dev.deepdaddyttv.nullexpansion.draft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.nullexpansion.shelf.LenientItems;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The builds in one DraftNull, and what lies in its In and Out slots. */
public final class DraftVault {
    static final Codec<DraftVault> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(DraftVault::id),
            BuildRef.CODEC.listOf().optionalFieldOf("builds", List.of()).forGetter(vault -> vault.builds),
            Codec.INT.optionalFieldOf("selected", 0).forGetter(vault -> vault.selected),
            LenientItems.CODEC.optionalFieldOf("in", ItemStack.EMPTY).forGetter(vault -> vault.in),
            LenientItems.CODEC.optionalFieldOf("out", ItemStack.EMPTY).forGetter(vault -> vault.out)
    ).apply(instance, DraftVault::new));

    private final UUID id;
    private final List<BuildRef> builds;
    private int selected;
    private ItemStack in;
    private ItemStack out;
    private int revision;

    DraftVault(UUID id) {
        this(id, List.of(), 0, ItemStack.EMPTY, ItemStack.EMPTY);
    }

    private DraftVault(UUID id, List<BuildRef> builds, int selected, ItemStack in, ItemStack out) {
        this.id = id;
        this.builds = new ArrayList<>(builds);
        this.in = in;
        this.out = out;
        select(selected);
    }

    public UUID id() {
        return id;
    }

    public List<BuildRef> builds() {
        return builds;
    }

    /** Where the selected build is in the list. 0 when there are none. */
    public int selectedIndex() {
        return selected;
    }

    public @Nullable BuildRef selected() {
        return builds.isEmpty() ? null : builds.get(selected);
    }

    public void select(int index) {
        selected = Mth.clamp(index, 0, Math.max(0, builds.size() - 1));
        revision++;
    }

    /** Adds a build at the end and selects it. */
    public void add(BuildRef build) {
        builds.add(build);
        select(builds.size() - 1);
    }

    public void replace(int index, BuildRef build) {
        builds.set(index, build);
        revision++;
    }

    public void remove(int index) {
        builds.remove(index);
        select(index < selected ? selected - 1 : selected);
    }

    /** The first "Build 3" that isn't taken. */
    public String freeName(String pattern) {
        for (int number = builds.size() + 1; ; number++) {
            String name = pattern.formatted(number);
            if (builds.stream().noneMatch(build -> build.name().equals(name))) {
                return name;
            }
        }
    }

    ItemStack in() {
        return in;
    }

    void setIn(ItemStack stack) {
        in = stack;
    }

    ItemStack out() {
        return out;
    }

    void setOut(ItemStack stack) {
        out = stack;
    }

    /** Goes up with every change to the list. */
    int revision() {
        return revision;
    }
}
