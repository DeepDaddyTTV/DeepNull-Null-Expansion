package dev.deepdaddyttv.nullexpansion.shelf;

import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.api.StyleableNull;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/** A Null that holds a long list of items of one sort, each kind once with a count. */
public abstract class ShelfNullItem extends Item implements DockableNull, StyleableNull {
    private final DeepNullTier tier;

    protected ShelfNullItem(DeepNullTier tier, Properties properties) {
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

    /** Whether this item belongs in the Null. Room is a separate question. */
    public abstract boolean accepts(ShelfVault vault, ItemResource item);

    /** How many more of this item fit, whether or not it belongs here. */
    public abstract int room(ShelfVault vault, ItemResource item);

    protected abstract void open(ServerPlayer player, NullPlace place);

    /** What a kind is called in messages and in this Null's tooltip. */
    protected Component nameOf(ItemResource item) {
        return item.getHoverName();
    }

    protected ShelfLink link(ShelfVault vault) {
        Shelf.Entry selected = vault.selected();
        return selected == null ? new ShelfLink(vault.id(), net.minecraft.network.chat.CommonComponents.EMPTY, 0, 0)
                : new ShelfLink(vault.id(), nameOf(selected.item()), selected.count(), vault.shelf().total());
    }

    /** Called whenever this Null's contents are looked up, before anything is done with them. */
    public void opened(ShelfVault vault) {
    }

    /** What pipes at a dock with this Null use. */
    public @Nullable ResourceHandler<ItemResource> dockHandler(DeepNullDockBlockEntity dock, ServerLevel level, ItemStack docked, ShelfVault vault, @Nullable Direction side) {
        return new ShelfHandler(dock, level.getServer(), docked, vault, side);
    }

    /** Puts as much of a stack in as fits, and takes that off the stack. True when anything went in. */
    public boolean store(ShelfVault vault, ItemStack stack, int amount) {
        ItemResource item = ItemResource.of(stack);
        int stored = stack.isEmpty() || !accepts(vault, item) ? 0 : Math.min(Math.min(amount, stack.getCount()), room(vault, item));
        if (stored <= 0) {
            return false;
        }
        vault.shelf().add(item, stored);
        stack.shrink(stored);
        return true;
    }

    protected void openHeld(ServerPlayer player, InteractionHand hand) {
        int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : Inventory.SLOT_OFFHAND;
        open(player, new NullPlace.Held(player, slot));
    }

    /** Shift+Scroll: selects the next kind and says which. */
    public static void cycle(ServerPlayer player, boolean forward) {
        ItemStack stack = player.getMainHandItem();
        ShelfVault vault = ShelfVaults.open(player.level().getServer(), stack);
        if (vault != null) {
            Shelf.Entry selected = vault.cycle(forward);
            ShelfVaults.save(player.level().getServer(), stack, vault);
            player.sendOverlayMessage(selected == null ? Component.translatable("nullexpansion.shelf.message.empty", stack.getHoverName())
                    : Component.translatable("nullexpansion.shelf.message.selected", vault.shelf().entries().indexOf(selected) + 1, vault.shelf().kinds(),
                    ((ShelfNullItem) stack.getItem()).nameOf(selected.item()), String.format("%,d", selected.count())));
        }
    }

    @Override
    public void openDocked(ServerPlayer player, DeepNullDockBlockEntity dock, @Nullable BlockPos controllerPos) {
        open(player, new NullPlace.Docked(dock, controllerPos));
    }

    @Override
    public void dockedTick(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock, ItemStack docked) {
        ShelfHandler.runDockSides(level, pos, dock);
    }

    /** The link's tooltip facts change while it is held; that should not replay the equip animation. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    /** The last lines of every tooltip: the ID with Advanced Tooltips, and how to open it. */
    protected static void addCommonTooltip(ItemStack stack, Consumer<Component> builder, TooltipFlag flag, String openKey) {
        ShelfLink link = stack.get(ModComponents.SHELF_LINK.get());
        if (link != null && flag.isAdvanced()) {
            builder.accept(Component.translatable("nullexpansion.drip.tooltip.id", link.id().toString().substring(0, 8)).withStyle(ChatFormatting.DARK_GRAY));
        }
        builder.accept(Component.translatable(openKey).withStyle(ChatFormatting.DARK_GRAY));
    }
}
