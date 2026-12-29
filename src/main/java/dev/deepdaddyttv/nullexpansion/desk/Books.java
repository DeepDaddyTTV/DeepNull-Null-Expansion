package dev.deepdaddyttv.nullexpansion.desk;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import org.jetbrains.annotations.Nullable;

import java.util.stream.Stream;

/** How enchanted books count. Two books of a level make one of the next, so everything can be counted in level I books. */
public final class Books {
    public static final int MAX_LEVEL = 10;
    /** Far beyond any use, and safe to add to. */
    static final int MAX_COUNT = 1_000_000_000;

    private Books() {
    }

    static boolean isEnchantedBook(ItemStack stack) {
        return !enchantments(stack).isEmpty();
    }

    static ItemEnchantments enchantments(ItemStack stack) {
        return stack.is(Items.ENCHANTED_BOOK) ? stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY) : ItemEnchantments.EMPTY;
    }

    static boolean isPlainBook(ItemStack stack) {
        return stack.is(Items.BOOK) && stack.getComponentsPatch().isEmpty();
    }

    /** How a DeskNull that makes books counts an enchantment: as its level I book. */
    static ItemVariant key(Holder<Enchantment> enchantment) {
        return ItemVariant.of(EnchantmentHelper.createBook(new EnchantmentInstance(enchantment, 1)));
    }

    /** The enchantment of a {@link #key}. */
    public static Holder<Enchantment> enchantment(ItemStack key) {
        return enchantments(key).keySet().iterator().next();
    }

    /** How many level I books a level is worth. */
    public static int worth(int level) {
        return 1 << Math.clamp(level - 1, 0, 24);
    }

    /** The highest level these books make. An enchantment with a single level stays there. */
    public static int highestLevel(Holder<Enchantment> enchantment, int count) {
        return count <= 0 ? 0 : enchantment.value().getMaxLevel() == 1 ? 1 : Math.min(MAX_LEVEL, 32 - Integer.numberOfLeadingZeros(count));
    }

    /** An enchantment among these that doesn't go together with it, or null. */
    public static @Nullable Holder<Enchantment> clash(Holder<Enchantment> enchantment, Stream<Holder<Enchantment>> others) {
        return others.filter(other -> !Enchantment.areCompatible(enchantment, other)).findFirst().orElse(null);
    }

    /** XP points for a level of an enchantment, dearer for those that are dearer in an anvil. */
    public static long cost(Holder<Enchantment> enchantment, int level, int costPerLevel) {
        return (long) costPerLevel * level * level * Math.max(1, enchantment.value().getAnvilCost() / 2);
    }
}
