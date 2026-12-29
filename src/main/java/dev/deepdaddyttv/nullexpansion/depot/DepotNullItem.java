package dev.deepdaddyttv.nullexpansion.depot;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.item.FrameColors;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfLink;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfNullItem;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.function.Consumer;

/** Holds gear and everything else that doesn't stack. */
public class DepotNullItem extends ShelfNullItem {
    public DepotNullItem(DeepNullTier tier, Properties properties) {
        super(tier, properties);
    }

    @Override
    public int styleFrameColor(ItemStack stack) {
        return FrameColors.DEPOT;
    }

    @Override
    public boolean accepts(ShelfVault vault, ItemResource item) {
        return DepotRules.accepts(vault, item.toStack(1));
    }

    @Override
    public int room(ShelfVault vault, ItemResource item) {
        return Math.max(0, NullExpansionConfig.DEPOT_CAPACITY.of(tier()) - vault.shelf().total());
    }

    @Override
    protected ShelfLink link(ShelfVault vault) {
        return new ShelfLink(vault.id(), CommonComponents.EMPTY, 0, vault.shelf().total());
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (user instanceof ServerPlayer player) {
            openHeld(player, hand);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void open(ServerPlayer player, NullPlace place) {
        DepotMenu.open(player, place, DepotMenu.View.ITEMS);
    }

    /** Crouch right-click with a Filter Upgrade installs it, as with a DeepNull. */
    @Override
    public InteractionResult useItemOnDocked(Player user, InteractionHand hand, ItemStack held, DeepNullDockBlockEntity dock) {
        if (!user.isShiftKeyDown() || !DepotRules.isFilterUpgrade(held) || !tier().supportsFilterUpgrade()) {
            return InteractionResult.PASS;
        }
        if (user instanceof ServerPlayer player) {
            ItemStack docked = dock.getStoredDeepNull();
            ShelfVault vault = ShelfVaults.open(player.level().getServer(), docked);
            if (vault.filterUpgrade().isEmpty()) {
                vault.setFilterUpgrade(held.copyWithCount(1));
                ShelfVaults.save(player.level().getServer(), docked, vault);
                dock.markStoredDeepNullChanged();
                player.sendOverlayMessage(Component.translatable("nullexpansion.dex.message.installed", held.getHoverName()));
                held.consume(1, player);
            }
        }
        return user.level().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS_SERVER;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        ShelfLink link = stack.get(ModComponents.SHELF_LINK.get());
        builder.accept(Component.translatable("nullexpansion.depot.tooltip").withStyle(ChatFormatting.GRAY));
        if (link != null) {
            builder.accept(Component.translatable("nullexpansion.shelf.tooltip.total", String.format("%,d", link.total())).withStyle(ChatFormatting.GRAY));
        }
        addCommonTooltip(stack, builder, flag, "nullexpansion.shelf.tooltip.open");
    }
}
