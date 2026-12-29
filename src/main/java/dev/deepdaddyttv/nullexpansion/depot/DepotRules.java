package dev.deepdaddyttv.nullexpansion.depot;

import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.item.DeepNullItem;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

/** What a DepotNull takes: everything that doesn't stack, except books and potions, then the config and the Filter Upgrade. */
public final class DepotRules {
    private DepotRules() {
    }

    public static boolean accepts(ShelfVault vault, ItemStack stack) {
        if (stack.isEmpty() || holdsItems(stack) || listed(NullExpansionConfig.DEPOT_BLOCK.get(), stack)) {
            return false;
        }
        boolean filtered = vault.upgrades().has(NullUpgrade.FILTER);
        if (filtered && named(vault.blocked(), stack)) {
            return false;
        }
        return stack.getMaxStackSize() == 1 && !isBookOrPotion(stack)
                || listed(NullExpansionConfig.DEPOT_ACCEPT.get(), stack) || filtered && named(vault.allowed(), stack);
    }

    /**
     * Whether the Fuzzy Upgrade destroys this item instead of storing it: it is on the list, worn, and there is one in
     * here already. Anything enchanted, named or trimmed is stored as usual.
     */
    static boolean destroys(ShelfVault vault, ItemStack stack) {
        if (!vault.upgrades().has(NullUpgrade.FUZZY) || !stack.isDamaged() || !named(vault.destroyed(), stack)) {
            return false;
        }
        // Back to what a new one has. Removing these would itself count as a change.
        ItemStack plain = stack.copy();
        plain.set(DataComponents.DAMAGE, 0);
        plain.set(DataComponents.REPAIR_COST, 0);
        return plain.getComponentsPatch().isEmpty() && vault.shelf().first(item -> item.isOf(stack.getItem())) != null;
    }

    /** Nulls, shulker boxes and filled containers never go in, whatever the lists say: storage inside storage grows without end. */
    private static boolean holdsItems(ItemStack stack) {
        return stack.getItem() instanceof DockableNull || stack.getItem() instanceof DeepNullItem || !stack.getItem().canFitInsideContainerItems()
                || stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().findAny().isPresent()
                || !stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).isEmpty();
    }

    private static boolean isBookOrPotion(ItemStack stack) {
        return stack.has(DataComponents.STORED_ENCHANTMENTS) || stack.has(DataComponents.WRITTEN_BOOK_CONTENT)
                || stack.has(DataComponents.WRITABLE_BOOK_CONTENT) || stack.is(Items.KNOWLEDGE_BOOK) || stack.has(DataComponents.POTION_CONTENTS);
    }

    private static boolean named(List<ItemStack> list, ItemStack stack) {
        return list.stream().anyMatch(entry -> !entry.isEmpty() && ItemStack.isSameItem(entry, stack));
    }

    /** Whether a config list names the item or one of its tags. */
    private static boolean listed(List<? extends String> list, ItemStack stack) {
        for (String entry : list) {
            boolean tag = entry.startsWith("#");
            ResourceLocation id = ResourceLocation.tryParse(tag ? entry.substring(1) : entry);
            if (id != null && (tag ? stack.is(TagKey.<Item>create(Registries.ITEM, id)) : BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(id))) {
                return true;
            }
        }
        return false;
    }
}
