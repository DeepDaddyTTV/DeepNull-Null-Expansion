package dev.deepdaddyttv.nullexpansion.gametest;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.registry.ModItems;
import net.minecraft.gametest.framework.GameTestHelper;

final class SetupGameTests {
    private SetupGameTests() {
    }

    /** DeepNull is present and its items and server config are usable from this mod. */
    static void deepNullIsLoaded(GameTestHelper helper) {
        helper.assertTrue(!new net.minecraft.world.item.ItemStack(ModItems.DIAMOND_DEEP_NULL.get()).isEmpty(), "DeepNull items should be registered");
        helper.assertTrue(DeepNullTier.DIAMOND.perSlotCapacity() > 0, "DeepNull config should be loaded");
        helper.succeed();
    }
}
