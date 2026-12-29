package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import dev.deepdaddyttv.nullexpansion.diy.DiyNullItem;
import dev.deepdaddyttv.nullexpansion.diy.ToolForm;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import dev.deepdaddyttv.deepnullreforged.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import dev.deepdaddyttv.deepnullreforged.client.gui.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;
import java.util.Optional;

/** The DIYNull in the hand: pick block, the strip of tools above the hotbar, and the mark on a tool it has turned into. */
public final class DiyNullClient {
    private static final int SHOWN = 5;
    private static final int STEP = 21;
    private static final long STRIP_MILLIS = 2000L;

    private static List<ItemStack> stripTools = List.of();
    private static int stripSelected;
    private static long stripUntil;

    private DiyNullClient() {
    }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAbove(VanillaGuiLayers.SELECTED_ITEM_NAME, NullExpansion.id("tool_strip"), (raw, delta) -> drawStrip(new GuiGraphicsExtractor(raw))));
        modEventBus.addListener((RegisterItemDecorationsEvent event) ->
                BuiltInRegistries.ITEM.forEach(item -> event.register(item, DiyNullClient::drawMark)));
        NeoForge.EVENT_BUS.addListener(DiyNullClient::onTooltip);
    }

    /** True when the server decides what this press of pick block does. */
    public static boolean pick(Minecraft minecraft) {
        HitResult hit = minecraft.hitResult;
        if (minecraft.player == null || minecraft.player.isSpectator() || hit == null || hit.getType() == HitResult.Type.ENTITY) {
            return false;
        }
        ItemStack held = minecraft.player.getMainHandItem();
        if (!DiyForms.isForm(held) && !(held.getItem() instanceof DiyNullItem && hit.getType() == HitResult.Type.BLOCK)) {
            return false;
        }
        ClientPacketDistributor.sendToServer(new ModPayloads.PickTool(
                hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? Optional.of(block.getBlockPos()) : Optional.empty(),
                Screen.hasControlDown()));
        return true;
    }

    public static void showStrip(List<ItemStack> tools, int selected) {
        stripTools = tools;
        stripSelected = selected;
        stripUntil = Util.getMillis() + STRIP_MILLIS;
    }

    private static void drawStrip(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (stripTools.isEmpty() || Util.getMillis() > stripUntil || minecraft.player == null || minecraft.options.hideGui
                || !(minecraft.player.getMainHandItem().getItem() instanceof DiyNullItem diyNull)) {
            return;
        }
        int shown = Math.min(SHOWN, stripTools.size());
        int middle = shown / 2;
        int x = graphics.guiWidth() / 2 - (shown * STEP - 3) / 2 + 1;
        // Where vanilla shows a selected item's name, above the hearts and armor.
        int nameY = graphics.guiHeight() - 59;
        int y = nameY - 22;
        int color = tierColor(diyNull.tier());
        for (int i = 0; i < shown; i++) {
            ItemStack tool = stripTools.get(Math.floorMod(stripSelected + i - middle, stripTools.size()));
            int left = x + i * STEP;
            graphics.fill(left - 1, y - 1, left + 17, y + 17, 0xC0101418);
            graphics.outline(left - 1, y - 1, 18, 18, i == middle ? 0xFFFFFFFF : color);
            graphics.item(tool, left, y);
            graphics.itemDecorations(minecraft.font, tool, left, y);
        }
        Component name = stripTools.get(stripSelected).getHoverName();
        graphics.centeredText(minecraft.font, name, graphics.guiWidth() / 2, nameY, 0xFFFFFFFF);
    }

    /** A small square in the tier's colour in the corner, so a tool from a DIYNull can be told from a normal one. */
    private static boolean drawMark(GuiGraphics graphics, Font font, ItemStack stack, int x, int y) {
        ToolForm form = stack.get(ModComponents.TOOL_FORM.get());
        if (form == null || !(form.diyNull().item() instanceof DiyNullItem diyNull)) {
            return false;
        }
        graphics.pose().pushPose();
        // Over the item, where its count would be.
        graphics.pose().translate(0.0F, 0.0F, 200.0F);
        graphics.fill(x + 10, y + 7, x + 16, y + 13, 0xFF101418);
        graphics.fill(x + 11, y + 8, x + 15, y + 12, tierColor(diyNull.tier()));
        graphics.pose().popPose();
        return false;
    }

    /** A tier's colour, bright enough to be seen over the game. */
    static int tierColor(DeepNullTier tier) {
        return switch (tier) {
            case REDSTONE -> 0xFFE04848;
            case LAPIS -> 0xFF5B8DEB;
            case IRON -> 0xFFE0E0E0;
            case GOLD -> 0xFFF0DF4A;
            case DIAMOND -> 0xFF4FDDE4;
            case EMERALD -> 0xFF4BE394;
            case CREATIVE -> 0xFFC05BF0;
        };
    }

    private static void onTooltip(ItemTooltipEvent event) {
        ToolForm form = event.getItemStack().get(ModComponents.TOOL_FORM.get());
        if (form != null) {
            event.getToolTip().add(Component.translatable("nullexpansion.diy.tooltip.form", form.diyNull().create().getHoverName()).withStyle(ChatFormatting.GRAY));
        }
    }
}
