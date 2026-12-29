package dev.deepdaddyttv.nullexpansion;

import com.mojang.logging.LogUtils;
import dev.deepdaddyttv.nullexpansion.compat.PayloadRegistrar;
import dev.deepdaddyttv.nullexpansion.dex.DexNullItem;
import dev.deepdaddyttv.nullexpansion.dex.Milk;
import dev.deepdaddyttv.nullexpansion.disc.DiscPlayback;
import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import dev.deepdaddyttv.nullexpansion.draft.BlueprintItem;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import dev.deepdaddyttv.nullexpansion.draft.DraftPlacing;
import dev.deepdaddyttv.nullexpansion.drip.DripTimer;
import dev.deepdaddyttv.nullexpansion.gametest.ModGameTests;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.recipe.NullUpgradeRecipe;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import dev.deepdaddyttv.nullexpansion.upgrade.Ender;
import dev.deepdaddyttv.nullexpansion.upgrade.NullEnergy;
import fuzs.forgeconfigapiport.fabric.api.v6.ConfigRegistry;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.BrewingRecipe;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import fuzs.forgeconfigapiport.fabric.fml.config.ModConfig;
import org.slf4j.Logger;

/** The other half of the events is in the mixins, where Fabric has none. */
public final class NullExpansion implements ModInitializer {
    public static final String MODID = "nullexpansion";
    public static final Logger LOGGER = LogUtils.getLogger();
    /** Clicks that must be seen before other mods use them up, DeepNull's dock included. */
    private static final Identifier EARLY = id("early");
    private static final Identifier LATE = id("late");
    public static final PayloadRegistrar PAYLOADS = new PayloadRegistrar();

    @Override
    public void onInitialize() {
        ConfigRegistry.INSTANCE.register(MODID, ModConfig.Type.LOCAL, NullExpansionConfig.SPEC, MODID + "-common.toml");
        // For the DrinkNull's Auto-Brew screen.
        RecipeSynchronization.synchronizeRecipeSerializer(BrewingRecipe.SERIALIZER);
        ModComponents.COMPONENTS.register();
        ModFluids.register();
        ModItems.ITEMS.register();
        ModFluids.registerDispensing();
        ModItems.TABS.register();
        ModMenus.MENUS.register();
        NullUpgradeRecipe.SERIALIZERS.register();
        Milk.register();
        ModPayloads.register(PAYLOADS);
        NullEnergy.register();
        if (System.getProperty("fabric-api.gametest") != null) {
            ModGameTests.register();
        }

        UseBlockCallback.EVENT.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(EARLY, (player, level, hand, hit) -> {
            if (level instanceof ServerLevel serverLevel && !player.isSpectator()) {
                DiyForms.onRightClickBlock(serverLevel, player.getItemInHand(hand), hit.getBlockPos());
            }
            InteractionResult result = player.isSpectator() ? InteractionResult.PASS : Ender.onRightClickBlock(player, level, hand, hit);
            return result != InteractionResult.PASS || player.isSpectator() ? result : useFirst(player, hand, hit);
        });
        // After claims mods had their say.
        UseEntityCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, LATE);
        UseEntityCallback.EVENT.register(LATE, DexNullItem::onEntityInteract);
        ServerTickEvents.START_SERVER_TICK.register(DiyForms::onServerTick);
        ServerTickEvents.END_SERVER_TICK.register(DiscPlayback::onServerTick);
        ServerTickEvents.END_SERVER_TICK.register(DraftPlacing::onServerTick);
        ServerEntityEvents.ENTITY_LOAD.register(DiyForms::onItemEntity);
        ServerPlayerEvents.LEAVE.register(player -> {
            DiyForms.onLogout(player);
            DripTimer.onLogout(player);
            DraftPlacing.onLogout(player);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(DiscPlayback::onServerStopped);
        ServerLifecycleEvents.SERVER_STOPPED.register(DraftPlacing::onServerStopped);
    }

    /** What some items do before the block's own right-click. */
    private static InteractionResult useFirst(Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        UseOnContext context = new UseOnContext(player, hand, hit);
        return stack.getItem() instanceof DraftNullItem draftNull ? draftNull.onItemUseFirst(stack, context)
                : stack.getItem() instanceof BlueprintItem blueprint ? blueprint.onItemUseFirst(stack, context) : InteractionResult.PASS;
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
