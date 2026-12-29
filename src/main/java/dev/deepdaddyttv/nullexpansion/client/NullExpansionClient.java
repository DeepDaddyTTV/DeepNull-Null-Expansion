package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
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
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import org.jetbrains.annotations.Nullable;

@Mod(value = NullExpansion.MODID, dist = Dist.CLIENT)
public final class NullExpansionClient {
    private static RecipeMap recipes = RecipeMap.EMPTY;

    public NullExpansionClient(IEventBus modEventBus) {
        Screens.TYPES.register(modEventBus);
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
            recipes = RecipeMap.EMPTY;
        });
        NeoForge.EVENT_BUS.addListener((RecipesReceivedEvent event) -> recipes = event.getRecipeMap());
    }

    /** The recipes that mods asked the server for, the brewing ones among them. */
    static RecipeMap recipes() {
        return recipes;
    }

    private static void onScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.gui.screen() != null || !minecraft.player.isShiftKeyDown() || event.getScrollDeltaY() == 0.0D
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
        lines.add(at, Component.translatable("nullexpansion.ender.linked", new ItemStack(BuiltInRegistries.ITEM.getValue(target.item())).getHoverName()).withStyle(ChatFormatting.DARK_AQUA));
    }

    /** Apart, so that nothing here loads before the game's own client registries are there. */
    private static final class Screens {
        private static final DeferredRegister<MenuScreens.ScreenConstructor<?, ?>> TYPES = DeferredRegister.create(ClientRegistries.MENU_SCREEN, NullExpansion.MODID);

        static {
            add(ModMenus.DRIP_NULL, DripNullScreen::new);
            add(ModMenus.UPGRADES, UpgradeScreen::new);
            add(ModMenus.DEX_NULL, DexNullScreen::new);
            add(ModMenus.DIY_NULL, DiyNullScreen::new);
            add(ModMenus.DEPOT_NULL, DepotNullScreen::new);
            add(ModMenus.DRINK_NULL, DrinkNullScreen::new);
            add(ModMenus.DRAIN_NULL, DrainNullScreen::new);
            add(ModMenus.DISC_NULL, DiscNullScreen::new);
            Screens.<DraftMenu, DraftScreen>add(ModMenus.DRAFT_NULL, DraftNullScreen::create);
            Screens.<DeskMenu, DeskScreen>add(ModMenus.DESK_NULL, (menu, inventory, title) ->
                    menu.makesBooks() ? new DeskMakingScreen(menu, inventory, title) : new DeskStorageScreen(menu, inventory, title));
        }

        private static <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void add(DeferredHolder<MenuType<?>, MenuType<M>> menu, MenuScreens.ScreenConstructor<M, S> screen) {
            TYPES.register(menu.getId().getPath(), () -> screen);
        }
    }

    /** The key mapping that alone gets this key press, or null when every mapping bound to the key does. */
    public static @Nullable KeyMapping claimKey(InputConstants.Key key) {
        return Minecraft.getInstance().player == null ? null : DraftNullClient.claim(key);
    }
}
