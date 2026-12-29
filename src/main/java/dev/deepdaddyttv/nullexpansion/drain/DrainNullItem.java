package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.api.StyleableNull;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.item.FrameColors;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
import net.neoforged.neoforge.transfer.access.ItemAccess;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/** Stores XP, picks up orbs, and is spent like the player's own levels while carried. */
public class DrainNullItem extends Item implements DockableNull, StyleableNull {
    private final DeepNullTier tier;

    public DrainNullItem(DeepNullTier tier, Properties properties) {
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
        return FrameColors.DRAIN;
    }

    /** In XP points. */
    public long capacity() {
        return NullExpansionConfig.DRAIN_CAPACITY.of(tier);
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (user instanceof ServerPlayer player) {
            DrainMenu.open(player, new NullPlace.Held(player, hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : Inventory.SLOT_OFFHAND));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void openDocked(ServerPlayer player, DeepNullDockBlockEntity dock, @Nullable BlockPos controllerPos) {
        DrainMenu.open(player, new NullPlace.Docked(dock, controllerPos));
    }

    /** A bucket or tank of liquid XP is emptied into it. */
    @Override
    public InteractionResult useItemOnDocked(Player player, InteractionHand hand, ItemStack held, DeepNullDockBlockEntity dock) {
        if (!LiquidXp.isIn(held)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer) {
            LiquidXp.empty(ItemAccess.forPlayerInteraction(player, hand), DrainTank.of(dock, null));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void dockedTick(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock, ItemStack docked) {
        LiquidXp.runDockSides(level, pos, dock);
    }

    /** Its XP changes while it is held; that should not replay the equip animation. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        long points = Drain.of(stack).points();
        builder.accept(Component.translatable("nullexpansion.drain.tooltip.levels", String.format("%,d", PlayerXp.levelForPoints(points))).withStyle(ChatFormatting.GREEN));
        builder.accept(Component.translatable("nullexpansion.drain.amount", String.format("%,d", points), String.format("%,d", capacity())).withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("nullexpansion.shelf.tooltip.open").withStyle(ChatFormatting.DARK_GRAY));
    }
}
