package dev.deepdaddyttv.nullexpansion.dex;

import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** The DexNull's upgrades, in the order of their slots. */
public enum DexUpgrade {
    NET(20), BREEDING(1200), MILK(200), SHEAR(600);

    /** Ticks between two runs. */
    private final int interval;

    DexUpgrade(int interval) {
        this.interval = interval;
    }

    public int interval() {
        return interval;
    }

    public String id() {
        return "dex_" + name().toLowerCase(java.util.Locale.ROOT) + "_upgrade";
    }

    public boolean matches(ItemStack stack) {
        return stack.is(ModItems.DEX_UPGRADES.get(this).get());
    }

    public static @Nullable DexUpgrade of(ItemStack stack) {
        for (DexUpgrade upgrade : values()) {
            if (upgrade.matches(stack)) {
                return upgrade;
            }
        }
        return null;
    }
}
