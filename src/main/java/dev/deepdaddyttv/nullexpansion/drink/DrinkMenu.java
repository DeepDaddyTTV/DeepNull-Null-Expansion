package dev.deepdaddyttv.nullexpansion.drink;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.dex.NearbyNulls;
import dev.deepdaddyttv.nullexpansion.menu.MenuOpening;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import dev.deepdaddyttv.nullexpansion.shelf.Shelf;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import dev.deepdaddyttv.nullexpansion.shelf.SplitMenu;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionBrewing;
import org.jetbrains.annotations.Nullable;

/** A DrinkNull's screen: its potions, and what to do with the selected one. */
public class DrinkMenu extends SplitMenu {
    public static final int BUTTON_REOPEN = 0;
    public static final int BUTTON_RULE = 1;
    public static final int BUTTON_USE = 2;

    private ModPayloads.@Nullable BrewNeeds needs;
    private ModPayloads.@Nullable BrewState brew;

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
        MenuOpening.open(player, new SimpleMenuProvider((containerId, inventory, ignored) ->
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
    public boolean clickMenuButton(Player clicker, int sent) {
        if (!(clicker instanceof ServerPlayer serverPlayer) || vault == null || serverPlayer.isSpectator() || !stillValid(clicker)) {
            return false;
        }
        int button = button(sent);
        Shelf.Entry selected = vault.selected();
        if (button == BUTTON_REOPEN) {
            open(serverPlayer, place);
            return true;
        }
        if (selected == null || !isCurrent(sent)) {
            return false;
        }
        boolean drinkable = Potions.isDrinkable(selected.item().toStack(1));
        if (button == BUTTON_RULE && vault.upgrades().has(drinkable ? NullUpgrade.AUTO_DRINK : NullUpgrade.AUTO_THROW)) {
            vault.setDrinkRule(selected.item(), vault.drinkRule(selected.item()).next(drinkable));
            save();
            return true;
        }
        if (button == BUTTON_USE && !clicker.getCooldowns().isOnCooldown(place.stack().getItem())) {
            clicker.getCooldowns().addCooldown(place.stack().getItem(), Potions.DRINK_TICKS);
            DrinkNullItem.useSelected(serverPlayer, place.stack());
            place.changed();
            return true;
        }
        return false;
    }

    // ---- Auto-Brew ----

    /** Client side: what the server last said about the potion that was asked for, or null. */
    public ModPayloads.@Nullable BrewNeeds needs() {
        return needs;
    }

    public void receiveNeeds(ModPayloads.BrewNeeds told) {
        needs = told;
    }

    /** What is being brewed, or null while nothing is. */
    public ModPayloads.@Nullable BrewState brew() {
        return brew == null || brew.potion().isEmpty() ? null : brew;
    }

    public void receiveBrew(ModPayloads.BrewState told) {
        brew = told;
    }

    /** The dock it is in, or null when it is carried. */
    private @Nullable DeepNullDockBlockEntity dock() {
        return place instanceof NullPlace.Docked docked ? docked.dock() : null;
    }

    public void askBrew(ServerPlayer user, ItemStack potion, int amount, boolean confirmed) {
        if (vault == null || user.isSpectator() || !(place.stack().getItem() instanceof DrinkNullItem item) || !Brewing.canBrew(item, vault)) {
            return;
        }
        PotionBrewing brewing = user.level().potionBrewing();
        if (confirmed && amount <= 0) {
            vault.brew().setRunning(false);
            save();
            return;
        }
        if (Brewing.stepsTo(brewing, potion).isEmpty()) {
            return;
        }
        DeepNullDockBlockEntity dock = dock();
        ModPayloads.BrewNeeds answer = new ModPayloads.BrewNeeds(containerId, potion.copyWithCount(1), dock != null,
                Brewing.needs(brewing, potion, vault, dock == null ? null : NearbyNulls.around(dock)));
        boolean changesAmount = vault.brew().running() && ItemStack.isSameItemSameComponents(vault.brew().potion(), potion);
        if (confirmed && (changesAmount || dock != null && answer.needs().stream().allMatch(ModPayloads.BrewNeeds.Need::enough))) {
            vault.brew().setAmount(amount);
            if (!changesAmount) {
                vault.brew().setPotion(potion);
                vault.brew().setRunning(true);
            }
            save();
        } else if (!confirmed) {
            send(user, answer);
        }
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (vault == null || !(player instanceof ServerPlayer user) || !(place.stack().getItem() instanceof DrinkNullItem item)) {
            return;
        }
        Brew now = vault.brew();
        ModPayloads.BrewState state = !now.running() || !Brewing.canBrew(item, vault) ? new ModPayloads.BrewState(containerId, ItemStack.EMPTY, now.amount(), 0, ModPayloads.BrewStatus.DONE)
                : new ModPayloads.BrewState(containerId, now.potion(), now.amount(), Brewing.percent(user.level().potionBrewing(), tier(), now), Brewing.status(item, vault, dock()));
        if (brew == null || !ItemStack.matches(brew.potion(), state.potion()) || brew.amount() != state.amount() || brew.percent() != state.percent() || brew.status() != state.status()) {
            brew = state;
            send(user, state);
        }
    }

    private static void send(ServerPlayer user, CustomPacketPayload payload) {
        if (user.connection != null && !(user instanceof FakePlayer)) {
            ServerPlayNetworking.send(user, payload);
        }
    }
}
