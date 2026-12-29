package dev.deepdaddyttv.nullexpansion.diy;

import net.minecraft.world.item.Item;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.item.DeepNullItem;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Which items a DIYNull holds, and which of them suits a block. */
public final class ToolMatch {
    /** Fabric API has no name for this common tag yet. */
    private static final TagKey<Item> WRENCHES = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"));

    private ToolMatch() {
    }

    /**
     * Whether a DIYNull can hold this. Mods don't mark their wrenches in one way, so it takes anything that doesn't stack
     * and isn't clearly something else: worn, eaten, placed, thrown, or a container.
     */
    public static boolean isTool(ItemStack stack) {
        return !stack.isEmpty() && stack.getMaxStackSize() == 1
                && !(stack.getItem() instanceof DeepNullItem) && !(stack.getItem() instanceof DockableNull)
                && !(stack.getItem() instanceof BlockItem) && !(stack.getItem() instanceof BucketItem) && !(stack.getItem() instanceof ProjectileItem)
                && !stack.has(ModComponents.TOOL_FORM.get())
                && !(stack.getItem() instanceof Equipable) && !isEatenOrDrunk(stack) && !stack.has(DataComponents.POTION_CONTENTS)
                && !stack.has(DataComponents.BUNDLE_CONTENTS) && !stack.has(DataComponents.CONTAINER) && !stack.has(DataComponents.BUCKET_ENTITY_DATA)
                && !stack.has(DataComponents.STORED_ENCHANTMENTS) && !stack.has(DataComponents.JUKEBOX_PLAYABLE)
                && !stack.has(DataComponents.WRITABLE_BOOK_CONTENT) && !stack.has(DataComponents.WRITTEN_BOOK_CONTENT);
    }

    private static boolean isEatenOrDrunk(ItemStack stack) {
        UseAnim use = stack.getUseAnimation();
        return stack.has(DataComponents.FOOD) || use == UseAnim.EAT || use == UseAnim.DRINK;
    }

    static boolean matchesOwnModByDefault(ItemStack tool) {
        return !tool.isEmpty() && !tool.has(DataComponents.TOOL) && hasOwnMod(tool);
    }

    public static boolean hasOwnMod(ItemStack tool) {
        return !BuiltInRegistries.ITEM.getKey(tool.getItem()).getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE);
    }

    /**
     * The slot of the tool for a block, or -1: first a tool set to be picked for it, then a tool of the block's mod, then
     * any wrench for another mod's machine, then the tool that digs it best. Between equals the first slot wins.
     */
    public static int find(DiyVault vault, BlockState state) {
        String block = BuiltInRegistries.ITEM.getKey(state.getBlock().asItem()).toString();
        for (int slot = 0; slot < DiyVault.MAX_SLOTS; slot++) {
            for (int index = 0; index < DiyVault.BLOCKS && !state.getBlock().asItem().equals(net.minecraft.world.item.Items.AIR); index++) {
                if (vault.block(slot, index).equals(block)) {
                    return slot;
                }
            }
        }
        String mod = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace();
        boolean modded = !mod.equals(ResourceLocation.DEFAULT_NAMESPACE);
        int own = -1;
        int wrench = -1;
        int digger = -1;
        float best = 1.0F;
        for (int slot = 0; slot < DiyVault.MAX_SLOTS; slot++) {
            ItemStack tool = vault.tool(slot);
            if (tool.isEmpty()) {
                continue;
            }
            // Add-ons are often named after their mod, such as mekanismgenerators.
            if (own < 0 && modded && vault.ownMod(slot) && mod.startsWith(BuiltInRegistries.ITEM.getKey(tool.getItem()).getNamespace())) {
                own = slot;
            }
            if (wrench < 0 && modded && state.hasBlockEntity() && tool.is(WRENCHES)) {
                wrench = slot;
            }
            if (!digs(tool)) {
                continue;
            }
            float speed = tool.getDestroySpeed(state);
            if (speed > 1.0F && state.requiresCorrectToolForDrops() && tool.isCorrectToolForDrops(state)) {
                // Getting the drops matters more than speed.
                speed += 10000.0F;
            }
            if (speed > best) {
                best = speed;
                digger = slot;
            }
        }
        return own >= 0 ? own : wrench >= 0 ? wrench : digger;
    }

    /**
     * Whether a tool is for digging at all. Some wrenches claim a huge speed on every block, to take their machines down at
     * once, but unlike a real tool for everything they get no drops from stone.
     */
    private static boolean digs(ItemStack tool) {
        if (tool.is(ItemTags.PICKAXES) || tool.is(ItemTags.AXES) || tool.is(ItemTags.SHOVELS) || tool.is(ItemTags.HOES)) {
            return true;
        }
        BlockState stone = Blocks.STONE.defaultBlockState();
        return !tool.is(WRENCHES) && (tool.has(DataComponents.TOOL)
                || tool.getDestroySpeed(stone) <= 1.0F || tool.isCorrectToolForDrops(stone));
    }
}
