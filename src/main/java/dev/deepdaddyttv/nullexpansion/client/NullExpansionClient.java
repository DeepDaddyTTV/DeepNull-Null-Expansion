package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import dev.deepdaddyttv.deepnullreforged.DeepNullConfig;
import dev.deepdaddyttv.nullexpansion.desk.DeskMenu;
import dev.deepdaddyttv.nullexpansion.dex.DexNullItem;
import dev.deepdaddyttv.nullexpansion.disc.DiscNullItem;
import dev.deepdaddyttv.nullexpansion.diy.DiyNullItem;
import dev.deepdaddyttv.nullexpansion.draft.DraftMenu;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import dev.deepdaddyttv.nullexpansion.drink.DrinkNullItem;
import dev.deepdaddyttv.nullexpansion.drip.DripNullItem;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import dev.deepdaddyttv.nullexpansion.upgrade.Ender;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import dev.deepdaddyttv.deepnullreforged.client.gui.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;
import org.jetbrains.annotations.Nullable;

@Mod(value = NullExpansion.MODID, dist = Dist.CLIENT)
public final class NullExpansionClient {
    public NullExpansionClient(IEventBus modEventBus) {
        modEventBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> ItemProperties.register(ModItems.BLUEPRINT.get(), NullExpansion.id("filled"),
                (stack, level, entity, seed) -> stack.has(ModComponents.BLUEPRINT.get()) ? 1.0F : 0.0F)));
        modEventBus.addListener((RegisterMenuScreensEvent event) -> {
            event.register(ModMenus.DRIP_NULL.get(), DripNullScreen::new);
            event.register(ModMenus.UPGRADES.get(), UpgradeScreen::new);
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
        DraftMenu.setClientWidth(DraftScreen::fittingWidth);
        DripNullClient.register();
        LiquidXpClient.register(modEventBus);
        DiyNullClient.register(modEventBus);
        DraftNullClient.register(modEventBus);
        // Before DeepNull's own Shift+Scroll, which would otherwise also act on a DeepNull in the offhand.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, NullExpansionClient::onScroll);
        NeoForge.EVENT_BUS.addListener(DripNullScreen::onNameTag);
        NeoForge.EVENT_BUS.addListener(NullExpansionClient::onEnderTooltip);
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

    /** An Ender Upgrade linked at a Null of this mod says so, where DeepNull would call it unlinked. */
    private static void onEnderTooltip(ItemTooltipEvent event) {
        Ender.Target target = Ender.target(event.getItemStack());
        if (target == null) {
            return;
        }
        String unlinked = Component.translatable("upgrade.ender_upgrade.unlinked").getString();
        List<Component> lines = event.getToolTip();
        int at = lines.size();
        for (int line = lines.size() - 1; line > 0; line--) {
            // DeepNull breaks that text into several lines.
            String text = lines.get(line).getString().strip();
            if (!text.isEmpty() && unlinked.contains(text)) {
                lines.remove(line);
                at = line;
            }
        }
        lines.add(at, Component.translatable("nullexpansion.ender.linked", new ItemStack(BuiltInRegistries.ITEM.get(target.item())).getHoverName()).withStyle(ChatFormatting.DARK_AQUA));
    }

    /** The key mapping that alone gets this key press, or null when every mapping bound to the key does. */
    public static @Nullable KeyMapping claimKey(InputConstants.Key key) {
        return Minecraft.getInstance().player == null ? null : DraftNullClient.claim(key);
    }
}
