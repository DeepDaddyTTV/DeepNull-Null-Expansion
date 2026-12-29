package dev.deepdaddyttv.nullexpansion.diy;

import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.api.StyleableNull;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.item.FrameColors;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Holds tools and turns into them. */
public class DiyNullItem extends Item implements DockableNull, StyleableNull {
    private final DeepNullTier tier;

    public DiyNullItem(DeepNullTier tier, Properties properties) {
        super(properties.stacksTo(1).rarity(tier.rarity()));
        this.tier = tier;
    }

    public DeepNullTier tier() {
        return tier;
    }

    @Override
    public DeepNullTier styleTier(ItemStack stack) {
        return tier;
    }

    @Override
    public int styleFrameColor(ItemStack stack) {
        return FrameColors.DIY;
    }

    public static int slots(DeepNullTier tier) {
        return switch (tier) {
            case REDSTONE -> 3;
            case LAPIS -> 5;
            case IRON -> 7;
            case GOLD -> 10;
            case DIAMOND -> 15;
            case EMERALD, CREATIVE -> DiyVault.MAX_SLOTS;
        };
    }

    /** Right-click turns it into the selected tool; crouching opens its screen. */
    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (user instanceof ServerPlayer player) {
            if (player.isShiftKeyDown()) {
                int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : Inventory.SLOT_OFFHAND;
                DiyMenu.open(player, new NullPlace.Held(player, slot));
                return InteractionResult.SUCCESS_SERVER;
            }
            ItemStack held = player.getItemInHand(hand);
            MinecraftServer server = player.level().getServer();
            DiyVault vault = DiyVaults.open(server, held);
            if (vault.tool(vault.selected()).isEmpty()) {
                vault.cycle(true);
            }
            ItemStack tool = DiyForms.toTool(server, held, vault.selected());
            if (tool == null) {
                player.sendOverlayMessage(Component.translatable("nullexpansion.diy.message.empty"));
                return InteractionResult.SUCCESS_SERVER;
            }
            // The result carries the new stack: the game puts the used one back in the hand otherwise.
            return InteractionResult.SUCCESS_SERVER.heldItemTransformedTo(tool);
        }
        return InteractionResult.SUCCESS;
    }

    /** Selects the next or previous tool of the DIYNull in the main hand and shows them above the hotbar. */
    public static void cycle(ServerPlayer player, boolean forward) {
        ItemStack stack = player.getMainHandItem();
        MinecraftServer server = player.level().getServer();
        DiyVault vault = DiyVaults.open(server, stack);
        if (vault == null) {
            return;
        }
        if (vault.toolCount() == 0) {
            player.sendOverlayMessage(Component.translatable("nullexpansion.diy.message.empty"));
            return;
        }
        vault.cycle(forward);
        DiyVaults.save(server, stack, vault);
        List<ItemStack> tools = new ArrayList<>();
        int selected = 0;
        for (int slot = 0; slot < DiyVault.MAX_SLOTS; slot++) {
            if (!vault.tool(slot).isEmpty()) {
                selected = slot == vault.selected() ? tools.size() : selected;
                tools.add(vault.tool(slot).copy());
            }
        }
        if (!player.isFakePlayer()) {
            PacketDistributor.sendToPlayer(player, new ModPayloads.ToolStrip(tools, selected));
        }
    }

    @Override
    public void openDocked(ServerPlayer player, DeepNullDockBlockEntity dock, @Nullable BlockPos controllerPos) {
        DiyMenu.open(player, new NullPlace.Docked(dock, controllerPos));
    }

    /** The link's tooltip facts change while it is held; that should not replay the equip animation. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        DiyLink link = stack.get(ModComponents.DIY_LINK.get());
        if (link == null || link.tools() == 0) {
            builder.accept(Component.translatable("nullexpansion.diy.tooltip.new", slots(tier)).withStyle(ChatFormatting.GRAY));
        } else {
            if (!link.selected().getString().isEmpty()) {
                builder.accept(Component.translatable("nullexpansion.diy.tooltip.selected", link.selected()).withStyle(ChatFormatting.GRAY));
            }
            builder.accept(Component.translatable("nullexpansion.diy.tooltip.tools", link.tools(), slots(tier)).withStyle(ChatFormatting.GRAY));
        }
        if (link != null && flag.isAdvanced()) {
            builder.accept(Component.translatable("nullexpansion.drip.tooltip.id", link.id().toString().substring(0, 8)).withStyle(ChatFormatting.DARK_GRAY));
        }
        builder.accept(Component.translatable("nullexpansion.diy.tooltip.pick").withStyle(ChatFormatting.DARK_GRAY));
        builder.accept(Component.translatable("nullexpansion.diy.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
        builder.accept(Component.translatable("nullexpansion.drip.tooltip.open").withStyle(ChatFormatting.DARK_GRAY));
    }
}
