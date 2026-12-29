package dev.deepdaddyttv.nullexpansion.upgrade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.nullexpansion.shelf.LenientItems;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;
import java.util.Map;

/** The upgrades in a Null, saved with its contents, and the energy an Energy Upgrade stores. The Ender Upgrade is kept on the item instead. */
public final class Upgrades {
    public static final Codec<Upgrades> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(NullUpgrade.CODEC, LenientItems.CODEC).optionalFieldOf("installed", Map.of()).forGetter(upgrades -> upgrades.installed),
            Codec.INT.optionalFieldOf("energy", 0).forGetter(Upgrades::energy)
    ).apply(instance, Upgrades::new));

    private final Map<NullUpgrade, ItemStack> installed = new EnumMap<>(NullUpgrade.class);
    private int energy;

    public Upgrades() {
    }

    private Upgrades(Map<NullUpgrade, ItemStack> installed, int energy) {
        installed.forEach(this::set);
        this.energy = Math.max(0, energy);
    }

    public ItemStack get(NullUpgrade upgrade) {
        return installed.getOrDefault(upgrade, ItemStack.EMPTY);
    }

    public void set(NullUpgrade upgrade, ItemStack stack) {
        if (stack.isEmpty()) {
            installed.remove(upgrade);
        } else {
            installed.put(upgrade, stack);
        }
    }

    public boolean has(NullUpgrade upgrade) {
        return !get(upgrade).isEmpty();
    }

    public int energy() {
        return energy;
    }

    public void setEnergy(int amount) {
        energy = Math.max(0, amount);
    }
}
