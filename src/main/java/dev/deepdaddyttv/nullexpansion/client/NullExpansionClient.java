package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.google.common.collect.Multimaps;
import dev.deepdaddyttv.deepnullreforged.DeepNullConfig;
import dev.deepdaddyttv.nullexpansion.compat.DeferredHolder;
import dev.deepdaddyttv.nullexpansion.compat.PayloadRegistrar;
import dev.deepdaddyttv.nullexpansion.desk.DeskMenu;
import dev.deepdaddyttv.nullexpansion.dex.DexNullItem;
import dev.deepdaddyttv.nullexpansion.dex.Milk;
import dev.deepdaddyttv.nullexpansion.disc.DiscNullItem;
import dev.deepdaddyttv.nullexpansion.diy.DiyNullItem;
import dev.deepdaddyttv.nullexpansion.draft.DraftMenu;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import dev.deepdaddyttv.nullexpansion.drink.DrinkNullItem;
import dev.deepdaddyttv.nullexpansion.drip.DripNullItem;
import dev.deepdaddyttv.nullexpansion.mixin.RecipeMapInvoker;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import dev.deepdaddyttv.nullexpansion.upgrade.Ender;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderingRegistry;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.ChatFormatting;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

public final class NullExpansionClient implements ClientModInitializer {
    private static final Identifier LATE = NullExpansion.id("late");
    private static RecipeMap recipes = RecipeMap.EMPTY;

    @Override
    public void onInitializeClient() {
        NullExpansion.PAYLOADS.toClient().forEach(NullExpansionClient::listen);
        screen(ModMenus.DRIP_NULL, DripNullScreen::new);
        screen(ModMenus.UPGRADES, UpgradeScreen::new);
        screen(ModMenus.DEX_NULL, DexNullScreen::new);
        screen(ModMenus.DIY_NULL, DiyNullScreen::new);
        screen(ModMenus.DEPOT_NULL, DepotNullScreen::new);
        screen(ModMenus.DRINK_NULL, DrinkNullScreen::new);
        screen(ModMenus.DRAIN_NULL, DrainNullScreen::new);
        screen(ModMenus.DISC_NULL, DiscNullScreen::new);
        NullExpansionClient.<DraftMenu, DraftScreen>screen(ModMenus.DRAFT_NULL, DraftNullScreen::create);
        NullExpansionClient.<DeskMenu, DeskScreen>screen(ModMenus.DESK_NULL, (menu, inventory, title) ->
                menu.makesBooks() ? new DeskMakingScreen(menu, inventory, title) : new DeskStorageScreen(menu, inventory, title));
        DraftMenu.setClientWidth(DraftScreen::fittingWidth);
        FluidRenderingRegistry.register(Milk.FLUID, new FluidModel.Unbaked(new Material(NullExpansion.id("block/milk_still")),
                new Material(NullExpansion.id("block/milk_still")), null, null));
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> LiquidXpClient.checkSodium());
        DripNullClient.register();
        LiquidXpClient.register();
        DiyNullClient.register();
        DraftNullClient.register();
        // After DeepNull has added its lines, one of which is replaced.
        ItemTooltipCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, LATE);
        ItemTooltipCallback.EVENT.register(LATE, (stack, context, flag, lines) -> addEnderTooltip(stack, lines));
        ClientPlayConnectionEvents.DISCONNECT.register((connection, minecraft) -> minecraft.execute(() -> {
            DiscSounds.clear();
            DraftNullClient.clear();
            recipes = RecipeMap.EMPTY;
        }));
        ClientRecipeSynchronizedEvent.EVENT.register((minecraft, received) -> recipes = RecipeMapInvoker.nullexpansion$create(
                Multimaps.index(received.recipes(), holder -> holder.value().getType()), Map.of()));
    }

    private static <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void screen(DeferredHolder<MenuType<?>, MenuType<M>> menu, MenuScreens.ScreenConstructor<M, S> screen) {
        Registry.register(BuiltInClientRegistries.MENU_SCREEN, menu.getId(), screen);
    }

    /** The recipes that mods asked the server for, the brewing ones among them. */
    static RecipeMap recipes() {
        return recipes;
    }

    private static <T extends CustomPacketPayload> void listen(PayloadRegistrar.ToClient<T> message) {
        ClientPlayNetworking.registerGlobalReceiver(message.type(), (payload, context) ->
                message.handler().handle(payload, new PayloadRegistrar.Context(context.player())));
    }

    /** Shift+Scroll with one of this mod's Nulls in the main hand. True when it was used. */
    public static boolean scroll(double amount) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.gui.screen() != null || !minecraft.player.isShiftKeyDown() || amount == 0.0D
                || !DeepNullConfig.isShiftScrollSelectionEnabled()
                || !scrolls(minecraft.player.getMainHandItem().getItem())) {
            return false;
        }
        ClientPlayNetworking.send(new ModPayloads.CycleSelection(amount < 0.0D));
        return true;
    }

    /** Whether this is the player's figure on an open DripNull's screen. */
    public static boolean isFigure(Entity entity) {
        return DripNullScreen.isFigure(entity);
    }

    private static boolean scrolls(Item item) {
        return item instanceof DripNullItem || item instanceof DexNullItem || item instanceof DiyNullItem || item instanceof DrinkNullItem
                || item instanceof DiscNullItem || item instanceof DraftNullItem;
    }

    /** An Ender Upgrade linked at a Null of this mod says so, where DeepNull would call it unlinked. */
    private static void addEnderTooltip(ItemStack stack, List<Component> lines) {
        Ender.Target target = Ender.target(stack);
        if (target == null) {
            return;
        }
        String unlinked = Component.translatable("upgrade.ender_upgrade.unlinked").getString();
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

    /** The key mapping that alone gets this key press, or null when every mapping bound to the key does. */
    public static @Nullable KeyMapping claimKey(InputConstants.Key key) {
        return Minecraft.getInstance().player == null ? null : DraftNullClient.claim(key);
    }
}
