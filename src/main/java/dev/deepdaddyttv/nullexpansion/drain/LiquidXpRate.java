package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalFluidTags;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/**
 * How a fluid's millibuckets turn into those a DrainNull counts in, {@link Drain#MILLIBUCKETS_PER_POINT} for a point.
 * They only turn over in whole steps, so that nothing is lost or made up.
 *
 * @param fluid millibuckets of the fluid in one step
 * @param stored millibuckets the DrainNull counts for it
 */
public record LiquidXpRate(int fluid, int stored) {
    private static final LiquidXpRate SAME = new LiquidXpRate(1, 1);
    /** Fabric's rate for the fluids that mods share, 10 mB for a point. */
    private static final LiquidXpRate SHARED = new LiquidXpRate(1, Drain.MILLIBUCKETS_PER_POINT / 10);

    static LiquidXpRate of(Fluid fluid) {
        for (String entry : NullExpansionConfig.LIQUID_XP_RATES.get()) {
            int split = entry.lastIndexOf('=');
            Integer amount = amount(entry);
            if (amount != null && matches(fluid, entry.substring(0, split).trim())) {
                int shared = BigInteger.valueOf(amount).gcd(BigInteger.valueOf(Drain.MILLIBUCKETS_PER_POINT)).intValue();
                return new LiquidXpRate(amount / shared, Drain.MILLIBUCKETS_PER_POINT / shared);
            }
        }
        return fluid.builtInRegistryHolder().is(ConventionalFluidTags.EXPERIENCE) ? SHARED : SAME;
    }

    /** Whether an entry is this fluid's ID or, with a # in front, a tag it has. */
    static boolean matches(Fluid fluid, String entry) {
        var holder = BuiltInRegistries.FLUID.wrapAsHolder(fluid);
        boolean tag = entry.startsWith("#");
        ResourceLocation id = ResourceLocation.tryParse(tag ? entry.substring(1) : entry);
        return id != null && (tag ? holder.is(TagKey.create(Registries.FLUID, id)) : holder.is(id));
    }

    /** The fluids an entry stands for, without the flowing ones. */
    static List<Fluid> fluids(String entry) {
        boolean tag = entry.startsWith("#");
        ResourceLocation id = ResourceLocation.tryParse(tag ? entry.substring(1) : entry);
        List<Fluid> fluids = new ArrayList<>();
        if (id != null && tag) {
            BuiltInRegistries.FLUID.getTagOrEmpty(TagKey.create(Registries.FLUID, id)).forEach(fluid -> fluids.add(fluid.value()));
        } else if (id != null) {
            BuiltInRegistries.FLUID.getOptional(id).ifPresent(fluids::add);
        }
        fluids.removeIf(fluid -> !fluid.isSource(fluid.defaultFluidState()));
        return fluids;
    }

    /** For the config: a fluid or tag, "=" and an amount that makes a bucket hold a whole number of steps. */
    public static boolean isValid(Object entry) {
        return entry instanceof String text && amount(text) != null;
    }

    private static @Nullable Integer amount(String entry) {
        int split = entry.lastIndexOf('=');
        try {
            int amount = split < 1 ? 0 : Integer.parseInt(entry.substring(split + 1).trim());
            return amount > 0 && 1000 * Drain.MILLIBUCKETS_PER_POINT % amount == 0 ? amount : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /** What an amount of the fluid counts for, or less when it isn't a whole number of steps. */
    long toStored(long amount) {
        return amount / fluid * stored;
    }

    /** How much of the fluid that is, or less when it isn't a whole number of steps. */
    long toFluid(long amount) {
        return amount / stored * fluid;
    }
}
