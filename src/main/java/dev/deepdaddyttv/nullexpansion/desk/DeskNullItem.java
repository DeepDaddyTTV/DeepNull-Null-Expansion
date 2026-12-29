package dev.deepdaddyttv.nullexpansion.desk;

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
import dev.deepdaddyttv.nullexpansion.upgrade.Ender;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Stores enchanted books. From Diamond up it takes them apart into enchantments and makes new books from those. */
public class DeskNullItem extends ShelfNullItem {
    private static final List<NullUpgrade> UPGRADES = List.of(NullUpgrade.ENDER);

    public DeskNullItem(DeepNullTier tier, Properties properties) {
        super(tier, properties);
    }

    @Override
    public int styleFrameColor(ItemStack stack) {
        return FrameColors.DESK;
    }

    public static boolean makesBooks(DeepNullTier tier) {
        return tier.ordinal() >= DeepNullTier.DIAMOND.ordinal();
    }

    @Override
    public boolean accepts(ShelfVault vault, ItemVariant item) {
        ItemStack stack = item.toStack(1);
        return Books.isEnchantedBook(stack) || makesBooks(tier()) && Books.isPlainBook(stack);
    }

    /** Enchanted books always fit in a DeskNull that makes books. When its plain books are full, the menu hands the emptied book back. */
    @Override
    public int room(ShelfVault vault, ItemVariant item) {
        if (!makesBooks(tier())) {
            return Math.max(0, NullExpansionConfig.DESK_CAPACITY.of(tier()) - vault.shelf().total());
        }
        return Books.isPlainBook(item.toStack(1)) ? Math.max(0, capacity() - vault.desk().plainBooks()) : Integer.MAX_VALUE;
    }

    /** Enchanted books up to Gold, plain books from Diamond. */
    int capacity() {
        return NullExpansionConfig.DESK_CAPACITY.of(tier());
    }

    @Override
    public boolean store(ShelfVault vault, ItemStack stack, int amount) {
        if (!makesBooks(tier())) {
            return super.store(vault, stack, amount);
        }
        ItemVariant item = ItemVariant.of(stack);
        int stored = stack.isEmpty() || !accepts(vault, item) ? 0 : Math.min(Math.min(amount, stack.getCount()), room(vault, item));
        if (stored <= 0) {
            return false;
        }
        if (Books.isEnchantedBook(stack)) {
            takeApart(vault, stack, stored);
        }
        vault.desk().setPlainBooks(vault.desk().plainBooks() + stored);
        stack.shrink(stored);
        return true;
    }

    private static void takeApart(ShelfVault vault, ItemStack books, int count) {
        Books.enchantments(books).entrySet().forEach(entry -> {
            ItemVariant key = Books.key(entry.getKey());
            long added = (long) count * Books.worth(entry.getIntValue());
            vault.shelf().add(key, (int) Math.min(added, Books.MAX_COUNT - vault.shelf().count(key)));
        });
    }

    @Override
    public List<NullUpgrade> upgradeSlots() {
        return UPGRADES;
    }

    /**
     * From Diamond up the contents are enchantments, below that books. When only one of two linked DeskNulls was
     * upgraded to Diamond, the one with the Ender Upgrade shows its own contents until both match again.
     */
    @Override
    protected void checkEnder(MinecraftServer server, ItemStack stack) {
        Ender.Installed installed = stack.get(ModComponents.ENDER_INSTALLED.get());
        Ender.Target target = installed == null ? null : installed.card().get(ModComponents.ENDER_TARGET.get());
        ShelfVault linked = target == null ? null : ShelfVaults.byId(server, target.contents());
        if (linked == null) {
            return;
        }
        java.util.UUID wanted = linked.takenApart() == makesBooks(tier()) ? linked.id() : installed.own();
        ShelfLink link = stack.get(ModComponents.SHELF_LINK.get());
        if (link == null || !link.id().equals(wanted)) {
            useContents(server, stack, wanted);
        }
    }

    /** After the upgrade to Diamond, the whole books from the tiers below are taken apart. */
    @Override
    public void opened(ShelfVault vault) {
        if (!makesBooks(tier()) || vault.takenApart()) {
            return;
        }
        vault.desk().setPlainBooks(vault.shelf().total());
        for (Shelf.Entry entry : vault.shelf().entries()) {
            ItemStack book = entry.item().toStack(1);
            if (!Books.isEnchantedBook(book) || !entry.item().equals(Books.key(Books.enchantment(book)))) {
                takeApart(vault, book, vault.shelf().remove(entry.item(), entry.count()));
            }
        }
        vault.setTakenApart();
    }

    @Override
    public @Nullable SlottedStorage<ItemVariant> dockHandler(DeepNullDockBlockEntity dock, ServerLevel level, ItemStack docked, ShelfVault vault, @Nullable Direction side) {
        return makesBooks(tier()) ? new DeskHandler(dock, level.getServer(), docked, this, vault, side) : super.dockHandler(dock, level, docked, vault, side);
    }

    @Override
    protected ShelfLink link(ShelfVault vault) {
        return new ShelfLink(vault.id(), CommonComponents.EMPTY, 0, makesBooks(tier()) ? vault.shelf().kinds() : vault.shelf().total());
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
        DeskMenu.open(player, place);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> builder, TooltipFlag flag) {
        ShelfLink link = stack.get(ModComponents.SHELF_LINK.get());
        boolean makes = makesBooks(tier());
        builder.add(Component.translatable(makes ? "nullexpansion.desk.tooltip.makes" : "nullexpansion.desk.tooltip").withStyle(ChatFormatting.GRAY));
        if (link != null) {
            builder.add(Component.translatable(makes ? "nullexpansion.desk.tooltip.enchantments" : "nullexpansion.shelf.tooltip.total",
                    String.format("%,d", link.total())).withStyle(ChatFormatting.GRAY));
        }
        addCommonTooltip(stack, builder, flag, "nullexpansion.shelf.tooltip.open");
    }
}
