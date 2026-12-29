package dev.deepdaddyttv.nullexpansion.disc;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.item.FrameColors;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.shelf.Shelf;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfLink;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfNullItem;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Stores music discs by kind and plays them, in the hand or in a dock. */
public class DiscNullItem extends ShelfNullItem {
    /** Renamed discs are kinds of their own, so a world could otherwise hold any number of them. */
    private static final int MAX_KINDS = 1024;

    public DiscNullItem(DeepNullTier tier, Properties properties) {
        super(tier, properties);
    }

    @Override
    public int styleFrameColor(ItemStack stack) {
        return FrameColors.DISC;
    }

    @Override
    public boolean accepts(ShelfVault vault, ItemVariant item) {
        return Discs.isDisc(item.toStack(1));
    }

    @Override
    public int room(ShelfVault vault, ItemVariant item) {
        int stored = vault.shelf().count(item);
        return stored == 0 && vault.shelf().kinds() >= MAX_KINDS ? 0 : Math.max(0, NullExpansionConfig.DISC_CAPACITY.of(tier()) - stored);
    }

    /** Every disc of the game is called "Music Disc", so the song names it. */
    @Override
    protected Component nameOf(ItemVariant item) {
        return Discs.song(item.toStack(1));
    }

    @Override
    public void open(ServerPlayer player, NullPlace place) {
        DiscMenu.open(player, place);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        // The hand is asked afterwards, since the click can change what it holds.
        InteractionResult result = click(level, user, hand);
        return new InteractionResultHolder<>(result, user.getItemInHand(hand));
    }

    private InteractionResult click(Level level, Player user, InteractionHand hand) {
        if (user instanceof ServerPlayer player) {
            MinecraftServer server = player.level().getServer();
            ItemStack stack = player.getItemInHand(hand);
            ShelfVault vault = player.isShiftKeyDown() ? null : ShelfVaults.open(server, stack);
            Shelf.Entry selected = vault == null ? null : vault.selected();
            if (selected == null) {
                openHeld(player, hand);
            } else {
                playOrStop(vault, selected, DiscPlayback.Source.carried(player));
                ShelfVaults.save(server, stack, vault);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** Stops when this disc is the one that plays, and plays it otherwise. */
    static void playOrStop(ShelfVault vault, Shelf.Entry entry, DiscPlayback.Source source) {
        if (DiscPlayback.isPlaying(vault, entry)) {
            DiscPlayback.stop(vault, source.level().getServer());
        } else {
            DiscPlayback.play(vault, entry, source);
        }
    }

    @Override
    protected void carriedTick(ItemStack stack, ServerLevel level, Entity holder) {
        if (holder instanceof ServerPlayer player) {
            DiscPlayback.tick(stack, DiscPlayback.Source.carried(player));
        }
    }

    @Override
    public void dockedTick(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock, ItemStack docked) {
        super.dockedTick(level, pos, dock, docked);
        if (DiscPlayback.tick(docked, DiscPlayback.Source.docked(level, pos))) {
            dock.markStoredDeepNullChanged();
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> builder, TooltipFlag flag) {
        ShelfLink link = stack.get(ModComponents.SHELF_LINK.get());
        builder.add(Component.translatable("nullexpansion.disc.tooltip").withStyle(ChatFormatting.GRAY));
        if (link != null && link.selectedCount() > 0) {
            builder.add(Component.translatable("nullexpansion.disc.tooltip.selected", link.selected()).withStyle(ChatFormatting.GRAY));
            builder.add(Component.translatable("nullexpansion.disc.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
        }
        addCommonTooltip(stack, builder, flag, "nullexpansion.drink.tooltip.open");
    }
}
