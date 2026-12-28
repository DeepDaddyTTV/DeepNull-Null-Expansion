package dev.deepdaddyttv.nullexpansion.drink;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import dev.deepdaddyttv.nullexpansion.shelf.Shelf;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import dev.deepdaddyttv.nullexpansion.shelf.SplitMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** A DrinkNull's screen: its potions, and what to do with the selected one. */
public class DrinkMenu extends SplitMenu {
    public static final int BUTTON_REOPEN = 0;
    public static final int BUTTON_RULE = 1;
    public static final int BUTTON_USE = 2;

    public DrinkMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, DeepNullTier.byId(buffer.readVarInt()), buffer.readVarInt(), null, null, NullLayout.client());
    }

    private DrinkMenu(int containerId, Inventory inventory, DeepNullTier tier, int lockedSlot, @Nullable NullPlace place, @Nullable ShelfVault vault, NullLayout layout) {
        super(ModMenus.DRINK_NULL.get(), containerId, inventory, tier, lockedSlot, place, vault, layout);
    }

    static void open(ServerPlayer player, NullPlace place) {
        ItemStack stack = place.stack();
        if (!(stack.getItem() instanceof DrinkNullItem item)) {
            return;
        }
        ShelfVault vault = ShelfVaults.open(player.level().getServer(), stack);
        place.changed();
        player.openMenu(new SimpleMenuProvider((containerId, inventory, ignored) ->
                new DrinkMenu(containerId, inventory, item.tier(), place.lockedSlot(), place, vault, NullLayout.LEGACY), stack.getHoverName()), buffer -> {
            buffer.writeVarInt(item.tier().ordinalId());
            buffer.writeVarInt(place.lockedSlot());
        });
    }

    /** The client learns each potion's rule from its note. */
    @Override
    protected int note(Shelf.Entry entry) {
        return vault.drinkRule(entry.item()).ordinal();
    }

    @Override
    public boolean clickMenuButton(Player clicker, int button) {
        if (!(clicker instanceof ServerPlayer serverPlayer) || vault == null || serverPlayer.isSpectator() || !stillValid(clicker)) {
            return false;
        }
        Shelf.Entry selected = vault.selected();
        if (button == BUTTON_REOPEN) {
            open(serverPlayer, place);
            return true;
        }
        if (selected == null) {
            return false;
        }
        if (button == BUTTON_RULE && Potions.isDrinkable(selected.item().toStack(1))) {
            vault.setDrinkRule(selected.item(), vault.drinkRule(selected.item()).next());
            save();
            return true;
        }
        if (button == BUTTON_USE && !clicker.getCooldowns().isOnCooldown(place.stack())) {
            clicker.getCooldowns().addCooldown(place.stack(), Potions.DRINK_TICKS);
            DrinkNullItem.useSelected(serverPlayer, place.stack());
            place.changed();
            return true;
        }
        return false;
    }
}
