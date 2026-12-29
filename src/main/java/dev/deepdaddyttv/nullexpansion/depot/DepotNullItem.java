package dev.deepdaddyttv.nullexpansion.depot;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.item.FrameColors;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfLink;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfNullItem;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Holds gear and everything else that doesn't stack. */
public class DepotNullItem extends ShelfNullItem {
    private static final List<NullUpgrade> UPGRADES = List.of(NullUpgrade.FILTER, NullUpgrade.FUZZY, NullUpgrade.ENDER);

    public DepotNullItem(DeepNullTier tier, Properties properties) {
        super(tier, properties);
    }

    @Override
    public int styleFrameColor(ItemStack stack) {
        return FrameColors.DEPOT;
    }

    @Override
    public boolean accepts(ShelfVault vault, ItemVariant item) {
        return DepotRules.accepts(vault, item.toStack(1));
    }

    @Override
    public boolean destroys(ShelfVault vault, ItemVariant item) {
        return DepotRules.destroys(vault, item.toStack(1));
    }

    @Override
    public int room(ShelfVault vault, ItemVariant item) {
        return Math.max(0, NullExpansionConfig.DEPOT_CAPACITY.of(tier()) - vault.shelf().total());
    }

    @Override
    protected ShelfLink link(ShelfVault vault) {
        return new ShelfLink(vault.id(), CommonComponents.EMPTY, 0, vault.shelf().total());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        // The hand is asked afterwards, since the click can change what it holds.
        InteractionResult result = click(level, user, hand);
        return new InteractionResultHolder<>(result, user.getItemInHand(hand));
    }

    private InteractionResult click(Level level, Player user, InteractionHand hand) {
        if (user instanceof ServerPlayer player) {
            openHeld(player, hand);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void open(ServerPlayer player, NullPlace place) {
        DepotMenu.open(player, place, DepotMenu.View.ITEMS);
    }

    @Override
    public List<NullUpgrade> upgradeSlots() {
        return UPGRADES;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> builder, TooltipFlag flag) {
        ShelfLink link = stack.get(ModComponents.SHELF_LINK.get());
        builder.add(Component.translatable("nullexpansion.depot.tooltip").withStyle(ChatFormatting.GRAY));
        if (link != null) {
            builder.add(Component.translatable("nullexpansion.shelf.tooltip.total", String.format("%,d", link.total())).withStyle(ChatFormatting.GRAY));
        }
        addCommonTooltip(stack, builder, flag, "nullexpansion.shelf.tooltip.open");
    }
}
