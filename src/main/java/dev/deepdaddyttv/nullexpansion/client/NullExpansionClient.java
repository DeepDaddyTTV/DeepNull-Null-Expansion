package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.DeepNullConfig;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.desk.DeskMenu;
import dev.deepdaddyttv.nullexpansion.dex.DexNullItem;
import dev.deepdaddyttv.nullexpansion.disc.DiscNullItem;
import dev.deepdaddyttv.nullexpansion.diy.DiyNullItem;
import dev.deepdaddyttv.nullexpansion.draft.DraftMenu;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import dev.deepdaddyttv.nullexpansion.drink.DrinkNullItem;
import dev.deepdaddyttv.nullexpansion.drip.DripNullItem;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = NullExpansion.MODID, dist = Dist.CLIENT)
public final class NullExpansionClient {
    public NullExpansionClient(IEventBus modEventBus) {
        modEventBus.addListener((RegisterMenuScreensEvent event) -> {
            event.register(ModMenus.DRIP_NULL.get(), DripNullScreen::new);
            event.register(ModMenus.DEX_NULL.get(), DexNullScreen::new);
            event.register(ModMenus.DIY_NULL.get(), DiyNullScreen::new);
            event.register(ModMenus.DEPOT_NULL.get(), DepotNullScreen::new);
            event.register(ModMenus.DRINK_NULL.get(), DrinkNullScreen::new);
            event.register(ModMenus.DRAIN_NULL.get(), DrainNullScreen::new);
            event.register(ModMenus.DISC_NULL.get(), DiscNullScreen::new);
            event.<DraftMenu, DraftScreen>register(ModMenus.DRAFT_NULL.get(), DraftNullScreen::create);
            event.<DeskMenu, DeskScreen>register(ModMenus.DESK_NULL.get(), (menu, inventory, title) ->
                    menu.makesBooks() ? new DeskMakingScreen(menu, inventory, title) : new DeskStorageScreen(menu, inventory, title));
        });
        DripNullClient.register();
        DiyNullClient.register(modEventBus);
        DraftNullClient.register(modEventBus);
        // Before DeepNull's own Shift+Scroll, which would otherwise also act on a DeepNull in the offhand.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, NullExpansionClient::onScroll);
        NeoForge.EVENT_BUS.addListener(DripNullScreen::onNameTag);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            DiscSounds.clear();
            DraftNullClient.clear();
        });
    }

    private static void onScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.screen != null || !minecraft.player.isShiftKeyDown() || event.getScrollDeltaY() == 0.0D
                || !DeepNullConfig.isShiftScrollSelectionEnabled()
                || !scrolls(minecraft.player.getMainHandItem().getItem())) {
            return;
        }
        ClientPacketDistributor.sendToServer(new ModPayloads.CycleSelection(event.getScrollDeltaY() < 0.0D));
        event.setCanceled(true);
    }

    private static boolean scrolls(Item item) {
        return item instanceof DripNullItem || item instanceof DexNullItem || item instanceof DiyNullItem || item instanceof DrinkNullItem
                || item instanceof DiscNullItem || item instanceof DraftNullItem;
    }
}
