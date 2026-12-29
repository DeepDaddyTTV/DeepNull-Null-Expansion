package dev.deepdaddyttv.nullexpansion.dex;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;

/** One kind of mob in a DexNull and how many of it are stored. The kind never changes, only the count. */
public final class StoredMob {
    public static final Codec<StoredMob> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("entry").forGetter(StoredMob::id),
            ResourceLocation.CODEC.fieldOf("type").forGetter(StoredMob::typeId),
            CompoundTag.CODEC.optionalFieldOf("data", new CompoundTag()).forGetter(StoredMob::data),
            Codec.INT.fieldOf("count").forGetter(StoredMob::count),
            Codec.INT.optionalFieldOf("farm_above", 0).forGetter(StoredMob::farmAbove),
            Codec.INT.optionalFieldOf("copy_up_to", 0).forGetter(StoredMob::copyUpTo)
    ).apply(instance, (id, type, data, count, farmAbove, copyUpTo) -> {
        StoredMob mob = new StoredMob(id, type, data, count);
        mob.farmAbove = Math.max(0, farmAbove);
        mob.copyUpTo = Math.max(0, copyUpTo);
        return mob;
    }));

    private final int id;
    private final ResourceLocation typeId;
    private final CompoundTag data;
    private int count;
    private int farmAbove;
    private int copyUpTo;

    // Worked out from the kind when first needed.
    private @Nullable MobView view;
    private @Nullable FluidStack milkedFluid;
    private @Nullable Boolean hasDrops;
    private @Nullable CompoundTag copy;

    StoredMob(int id, ResourceLocation typeId, CompoundTag data, int count) {
        this.id = id;
        this.typeId = typeId;
        this.data = data;
        this.count = count;
    }

    /** Names this kind within its DexNull, also after others come and go. */
    public int id() {
        return id;
    }

    public ResourceLocation typeId() {
        return typeId;
    }

    /** The mob's type, or null while its mod is missing. */
    public @Nullable EntityType<?> type() {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(typeId).orElse(null);
    }

    /** What sets this kind apart. Don't change it. */
    public CompoundTag data() {
        return data;
    }

    public int count() {
        return count;
    }

    void add(int amount) {
        count += amount;
    }

    /** The Farm Upgrade farms this kind down to this many, or not at all at 0. */
    public int farmAbove() {
        return farmAbove;
    }

    public void setFarmAbove(int amount) {
        farmAbove = Math.max(0, amount);
    }

    /** The Duplicator Upgrade copies this kind up to this many, or not at all at 0. */
    public int copyUpTo() {
        return copyUpTo;
    }

    public void setCopyUpTo(int amount) {
        copyUpTo = Math.max(0, amount);
    }

    @Nullable Boolean hasDrops() {
        return hasDrops;
    }

    void setHasDrops(boolean value) {
        hasDrops = value;
    }

    @Nullable CompoundTag copy() {
        return copy;
    }

    void setCopy(@Nullable CompoundTag data) {
        copy = data;
    }

    boolean isKind(ResourceLocation otherType, CompoundTag otherData) {
        return typeId.equals(otherType) && data.equals(otherData);
    }

    @Nullable MobView view() {
        return view;
    }

    void setView(MobView view) {
        this.view = view;
    }

    @Nullable FluidStack milkedFluid() {
        return milkedFluid;
    }

    void setMilkedFluid(FluidStack fluid) {
        milkedFluid = fluid;
    }
}
