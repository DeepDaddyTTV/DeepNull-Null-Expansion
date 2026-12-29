package dev.deepdaddyttv.nullexpansion.upgrade;

import com.mojang.serialization.Codec;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.inventory.DisabledItems;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;
import java.util.List;
import java.util.Locale;

/** Every upgrade a Null of this mod can have. Some are DeepNull's own cards. */
public enum NullUpgrade implements StringRepresentable {
    NET("dex_net_upgrade", DeepNullTier.REDSTONE),
    BREEDING("dex_breeding_upgrade", DeepNullTier.REDSTONE),
    MILK("dex_milk_upgrade", DeepNullTier.REDSTONE),
    SHEAR("dex_shear_upgrade", DeepNullTier.REDSTONE),
    FARM("dex_farm_upgrade", DeepNullTier.GOLD),
    DUPLICATOR("dex_duplicator_upgrade", DeepNullTier.DIAMOND),
    DANGER("dex_danger_upgrade", DeepNullTier.DIAMOND),
    BEHEADING("dex_beheading_upgrade", DeepNullTier.DIAMOND),
    AUTO_DRINK("drink_auto_drink_upgrade", DeepNullTier.REDSTONE),
    AUTO_THROW("drink_auto_throw_upgrade", DeepNullTier.REDSTONE),
    AUTO_BREW("drink_auto_brew_upgrade", DeepNullTier.DIAMOND),
    MEND("mend_upgrade", DeepNullTier.REDSTONE),
    ENERGY(DeepNullTier.DIAMOND, () -> dev.deepdaddyttv.deepnullreforged.registry.ModItems.ENERGY_UPGRADE.get()),
    FILTER(DeepNullTier.IRON, () -> dev.deepdaddyttv.deepnullreforged.registry.ModItems.FILTER_UPGRADE.get()),
    FUZZY(DeepNullTier.REDSTONE, () -> dev.deepdaddyttv.deepnullreforged.registry.ModItems.FUZZY_UPGRADE.get()),
    ENDER(DeepNullTier.REDSTONE, () -> dev.deepdaddyttv.deepnullreforged.registry.ModItems.ENDER_UPGRADE.get());

    public static final Codec<NullUpgrade> CODEC = StringRepresentable.fromEnum(NullUpgrade::values);
    /** The upgrades that are items of this mod. */
    public static final List<NullUpgrade> OWN = List.of(NET, BREEDING, MILK, SHEAR, FARM, DUPLICATOR, DANGER, BEHEADING, AUTO_DRINK, AUTO_THROW, AUTO_BREW, MEND);

    private final String id;
    private final DeepNullTier lowest;
    private final Supplier<Item> item;

    NullUpgrade(String id, DeepNullTier lowest) {
        this.id = id;
        this.lowest = lowest;
        this.item = () -> ModItems.UPGRADES.get(this).get();
    }

    NullUpgrade(DeepNullTier lowest, Supplier<Item> item) {
        this.id = "";
        this.lowest = lowest;
        this.item = item;
    }

    /** The item ID of an upgrade of this mod. */
    public String id() {
        return id;
    }

    /** The lowest tier that takes it. */
    public DeepNullTier lowest() {
        return lowest;
    }

    public Item item() {
        return item.get();
    }

    /** What the card does. DeepNull keeps the texts of its own cards under another name. */
    public String descriptionKey() {
        return id.isEmpty() ? "upgrade." + BuiltInRegistries.ITEM.getKey(item()).getPath() + ".desc" : item().getDescriptionId() + ".desc";
    }

    public boolean matches(ItemStack stack) {
        return stack.is(item()) || this == ENERGY && isDeepEnergy(stack);
    }

    /** Whether this card may go in now, which a card turned off in DeepNull's config may not. */
    boolean canInstall(ItemStack stack, DeepNullTier tier) {
        return matches(stack) && !DisabledItems.isDisabled(stack) && (!isDeepEnergy(stack) || tier.supportsDeepEnergyUpgrade() || tier.creative());
    }

    static boolean isDeepEnergy(ItemStack stack) {
        return stack.is(dev.deepdaddyttv.deepnullreforged.registry.ModItems.DEEP_ENERGY_UPGRADE.get());
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
