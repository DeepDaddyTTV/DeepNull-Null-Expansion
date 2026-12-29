package dev.deepdaddyttv.nullexpansion.shelf;

import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.api.StyleableNull;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import dev.deepdaddyttv.nullexpansion.upgrade.UpgradableNull;
import dev.deepdaddyttv.nullexpansion.upgrade.Upgrades;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** A Null that holds a long list of items of one sort, each kind once with a count. */
public abstract class ShelfNullItem extends Item implements DockableNull, StyleableNull, UpgradableNull {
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
    public abstract boolean accepts(ShelfVault vault, ItemVariant item);

    /** Whether this item is destroyed instead of stored when it comes in through a dock. */
    public boolean destroys(ShelfVault vault, ItemVariant item) {
        return false;
    }

    /** How many more of this item fit, whether or not it belongs here. */
    public abstract int room(ShelfVault vault, ItemVariant item);

    public abstract void open(ServerPlayer player, NullPlace place);

    /** What a kind is called in messages and in this Null's tooltip. */
    protected Component nameOf(ItemVariant item) {
        return item.toStack().getHoverName();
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
    public @Nullable SlottedStorage<ItemVariant> dockHandler(DeepNullDockBlockEntity dock, ServerLevel level, ItemStack docked, ShelfVault vault, @Nullable Direction side) {
        return new ShelfHandler(dock, level.getServer(), docked, vault, side);
    }

    /** Puts as much of a stack in as fits, and takes that off the stack. True when anything went in. */
    public boolean store(ShelfVault vault, ItemStack stack, int amount) {
        ItemVariant item = ItemVariant.of(stack);
        int stored = stack.isEmpty() || !accepts(vault, item) ? 0 : Math.min(Math.min(amount, stack.getCount()), room(vault, item));
        if (stored <= 0) {
            return false;
        }
        vault.shelf().add(item, stored);
        stack.shrink(stored);
        return true;
    }

    // ---- upgrades ----

    /** None unless the Null says so. */
    @Override
    public List<NullUpgrade> upgradeSlots() {
        return List.of();
    }

    @Override
    public @Nullable Upgrades upgrades(MinecraftServer server, ItemStack stack, boolean create) {
        ShelfVault vault = create ? ShelfVaults.open(server, stack) : ShelfVaults.peek(server, stack);
        return vault == null ? null : vault.upgrades();
    }

    @Override
    public void upgradesChanged(MinecraftServer server, ItemStack stack) {
        ShelfVault vault = ShelfVaults.peek(server, stack);
        if (vault != null) {
            ShelfVaults.save(server, stack, vault);
        }
    }

    @Override
    public UUID contentsId(MinecraftServer server, ItemStack stack) {
        return ShelfVaults.open(server, stack).id();
    }

    @Override
    public void useContents(MinecraftServer server, ItemStack stack, UUID id) {
        ShelfVault vault = ShelfVaults.byId(server, id);
        if (vault != null) {
            ShelfVaults.save(server, stack, vault);
        }
    }

    @Override
    public InteractionResult useItemOnDocked(Player user, InteractionHand hand, ItemStack held, DeepNullDockBlockEntity dock) {
        return installDocked(user, held, dock);
    }

    /** Called before the contents are looked up, for Nulls that can't always show the ones an Ender Upgrade is linked to. */
    protected void checkEnder(MinecraftServer server, ItemStack stack) {
    }

    /** Refreshes what the item says when another Null with an Ender Upgrade changed the contents. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level instanceof ServerLevel serverLevel) {
            carriedTick(stack, serverLevel, holder);
        }
    }

    protected void carriedTick(ItemStack stack, ServerLevel level, Entity holder) {
        ShelfVault vault = level.getGameTime() % 10 == 0 ? ShelfVaults.peek(level.getServer(), stack) : null;
        if (vault != null) {
            ShelfVaults.refresh(stack, vault);
        }
    }

    protected void openHeld(ServerPlayer player, InteractionHand hand) {
        int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
        open(player, new NullPlace.Held(player, slot));
    }

    /** Shift+Scroll: selects the next kind and says which. */
    public static void cycle(ServerPlayer player, boolean forward) {
        ItemStack stack = player.getMainHandItem();
        ShelfVault vault = ShelfVaults.open(player.level().getServer(), stack);
        if (vault != null) {
            Shelf.Entry selected = vault.cycle(forward);
            ShelfVaults.save(player.level().getServer(), stack, vault);
            player.displayClientMessage(selected == null ? Component.translatable("nullexpansion.shelf.message.empty", stack.getHoverName())
                    : Component.translatable("nullexpansion.shelf.message.selected", vault.shelf().entries().indexOf(selected) + 1, vault.shelf().kinds(),
                    ((ShelfNullItem) stack.getItem()).nameOf(selected.item()), String.format("%,d", selected.count())), true);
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
    public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
        return !ItemStack.isSameItem(oldStack, newStack);
    }

    /** The last lines of every tooltip: the ID with Advanced Tooltips, and how to open it. */
    protected static void addCommonTooltip(ItemStack stack, List<Component> builder, TooltipFlag flag, String openKey) {
        ShelfLink link = stack.get(ModComponents.SHELF_LINK.get());
        if (link != null && flag.isAdvanced()) {
            builder.add(Component.translatable("nullexpansion.drip.tooltip.id", link.id().toString().substring(0, 8)).withStyle(ChatFormatting.DARK_GRAY));
        }
        builder.add(Component.translatable(openKey).withStyle(ChatFormatting.DARK_GRAY));
    }
}
