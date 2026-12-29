package dev.deepdaddyttv.nullexpansion;

import com.mojang.logging.LogUtils;
import dev.deepdaddyttv.nullexpansion.dex.DexNullItem;
import dev.deepdaddyttv.nullexpansion.dex.MobLoot;
import dev.deepdaddyttv.nullexpansion.disc.DiscPlayback;
import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import dev.deepdaddyttv.nullexpansion.draft.DraftPlacing;
import dev.deepdaddyttv.nullexpansion.drain.CarriedXp;
import dev.deepdaddyttv.nullexpansion.drain.LiquidXp;
import dev.deepdaddyttv.nullexpansion.drip.DripTimer;
import dev.deepdaddyttv.nullexpansion.gametest.ModGameTests;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.recipe.NullUpgradeRecipe;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfHandler;
import dev.deepdaddyttv.nullexpansion.upgrade.Ender;
import dev.deepdaddyttv.nullexpansion.upgrade.NullEnergy;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import org.slf4j.Logger;

@Mod(NullExpansion.MODID)
public final class NullExpansion {
    public static final String MODID = "nullexpansion";
    public static final Logger LOGGER = LogUtils.getLogger();

    public NullExpansion(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.LOCAL, NullExpansionConfig.SPEC, MODID + "-common.toml");
        ModComponents.COMPONENTS.register(modEventBus);
        ModFluids.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModItems.TABS.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        NullUpgradeRecipe.SERIALIZERS.register(modEventBus);
        ModGameTests.register(modEventBus);
        modEventBus.addListener(ModPayloads::register);
        modEventBus.addListener(EventPriority.HIGHEST, ShelfHandler::register);
        modEventBus.addListener(EventPriority.HIGHEST, LiquidXp::register);
        modEventBus.addListener(EventPriority.HIGHEST, NullEnergy::register);

        // The Milk Upgrade puts milk in DampNulls, and NeoForge only has milk as a fluid when a mod asks for it.
        NeoForgeMod.enableMilkFluid();

        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Ender::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(DexNullItem::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MobLoot::onDrops);
        NeoForge.EVENT_BUS.addListener(DiyForms::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(DiyForms::onServerTick);
        NeoForge.EVENT_BUS.addListener(DiyForms::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(DiyForms::onLogout);
        NeoForge.EVENT_BUS.addListener(DiyForms::onItemEntity);
        // The DrinkNull's screen shows what can be brewed, and clients only get the recipes that are asked for.
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> event.sendRecipes(RecipeType.BREWING));
        NeoForge.EVENT_BUS.addListener(DripTimer::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(DripTimer::onLogout);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CarriedXp::onOrbPickup);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CarriedXp::onXpGain);
        NeoForge.EVENT_BUS.addListener(DiscPlayback::onServerTick);
        NeoForge.EVENT_BUS.addListener(DiscPlayback::onServerStopped);
        NeoForge.EVENT_BUS.addListener(DraftPlacing::onServerTick);
        NeoForge.EVENT_BUS.addListener(DraftPlacing::onLogout);
        NeoForge.EVENT_BUS.addListener(DraftPlacing::onServerStopped);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
