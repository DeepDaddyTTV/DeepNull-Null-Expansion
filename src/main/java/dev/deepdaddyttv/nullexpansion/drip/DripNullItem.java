package dev.deepdaddyttv.nullexpansion.drip;

import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.api.StyleableNull;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.item.FrameColors;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/** Holds sets of gear. Hold use to put the selected one on or take it off; sneak and use to open it. */
public class DripNullItem extends Item implements DockableNull, StyleableNull {
    private final DeepNullTier tier;

    public DripNullItem(DeepNullTier tier, Properties properties) {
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
        return FrameColors.DRIP;
    }

    public int loadouts() {
        return switch (tier) {
            case REDSTONE -> 1;
            case LAPIS -> 2;
            case IRON -> 3;
            case GOLD -> 4;
            case DIAMOND -> 6;
            case EMERALD, CREATIVE -> 9;
        };
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer serverPlayer) {
                int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : Inventory.SLOT_OFFHAND;
                DripMenu.open(serverPlayer, new NullPlace.Held(player, slot), DripMenu.View.LOADOUT);
            }
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            DripTimer.start(serverPlayer, DripVaults.open(serverPlayer, player.getItemInHand(hand)), true);
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void openDocked(ServerPlayer player, DeepNullDockBlockEntity dock, @Nullable BlockPos controllerPos) {
        DripMenu.open(player, new NullPlace.Docked(dock, controllerPos), DripMenu.View.LOADOUT);
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remainingTime) {
        if (entity instanceof ServerPlayer player && DripTimer.cancel(player)) {
            player.sendOverlayMessage(Component.translatable("nullexpansion.drip.cancelled"));
        }
        return false;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    /** The link's tooltip facts change while it is held; that should not replay the equip animation. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        DripLink link = stack.get(ModComponents.DRIP_LINK.get());
        if (link == null) {
            builder.accept(Component.translatable("nullexpansion.drip.tooltip.new", loadouts()).withStyle(ChatFormatting.GRAY));
        } else {
            builder.accept(Component.translatable("nullexpansion.drip.tooltip.selected", link.selected() + 1, loadouts(),
                    DripLink.displayName(link.selected(), link.name())).withStyle(ChatFormatting.GRAY));
            if (link.worn()) {
                builder.accept(Component.translatable("nullexpansion.drip.tooltip.worn").withStyle(ChatFormatting.GREEN));
            }
            if (link.returned() > 0) {
                builder.accept(Component.translatable("nullexpansion.drip.tooltip.returned", link.returned()).withStyle(ChatFormatting.GOLD));
            }
            if (flag.isAdvanced()) {
                builder.accept(Component.translatable("nullexpansion.drip.tooltip.id", link.id().toString().substring(0, 8)).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        builder.accept(Component.translatable("nullexpansion.drip.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
        builder.accept(Component.translatable("nullexpansion.drip.tooltip.open").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** Selects the next or previous loadout of the DripNull in the main hand. */
    public static void cycle(ServerPlayer player, boolean forward) {
        ItemStack stack = player.getMainHandItem();
        DripVault vault = DripVaults.open(player, stack);
        if (vault == null) {
            return;
        }
        if (DripTimer.cancel(player)) {
            player.stopUsingItem();
        }
        int count = ((DripNullItem) stack.getItem()).loadouts();
        vault.select(Math.floorMod(vault.selected() + (forward ? 1 : -1), count));
        DripVaults.save(player, stack, vault);
        Component name = DripLink.displayName(vault.selected(), vault.loadout(vault.selected()).name());
        player.sendOverlayMessage(Component.translatable(vault.worn() == vault.selected()
                ? "nullexpansion.drip.selected_worn" : "nullexpansion.drip.selected", vault.selected() + 1, count, name));
    }
}
