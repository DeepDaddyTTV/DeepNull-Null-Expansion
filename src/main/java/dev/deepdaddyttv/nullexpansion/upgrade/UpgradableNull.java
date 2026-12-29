package dev.deepdaddyttv.nullexpansion.upgrade;

import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** A Null with upgrade slots. Implemented by the item. */
public interface UpgradableNull {
    DeepNullTier tier();

    /** Its upgrades, in the order of their slots. */
    List<NullUpgrade> upgradeSlots();

    /** The upgrades saved with this Null's contents, or null when it hasn't been used yet and {@code create} is false. */
    @Nullable Upgrades upgrades(MinecraftServer server, ItemStack stack, boolean create);

    /** Opens its own screen. */
    void open(ServerPlayer player, NullPlace place);

    /** Saves a change to the upgrades. */
    void upgradesChanged(MinecraftServer server, ItemStack stack);

    /** The ID of its saved contents, made on first use. */
    UUID contentsId(MinecraftServer server, ItemStack stack);

    /** Makes the item show other saved contents. */
    void useContents(MinecraftServer server, ItemStack stack, UUID id);

    default DeepNullTier lowestTier(NullUpgrade upgrade) {
        return upgrade.lowest();
    }

    default boolean supports(NullUpgrade upgrade) {
        return upgradeSlots().contains(upgrade) && tier().ordinal() >= lowestTier(upgrade).ordinal();
    }

    /** The upgrades this tier has a slot for. */
    default List<NullUpgrade> shownUpgrades() {
        return upgradeSlots().stream().filter(this::supports).toList();
    }

    default boolean takes(NullUpgrade upgrade, ItemStack card) {
        return supports(upgrade) && upgrade.canInstall(card, tier()) && (upgrade != NullUpgrade.ENDER || Ender.fits(card, (net.minecraft.world.item.Item) this));
    }

    default ItemStack upgrade(MinecraftServer server, ItemStack stack, NullUpgrade upgrade) {
        if (upgrade == NullUpgrade.ENDER) {
            return Ender.card(stack);
        }
        Upgrades upgrades = upgrades(server, stack, false);
        return upgrades == null ? ItemStack.EMPTY : upgrades.get(upgrade);
    }

    default void setUpgrade(MinecraftServer server, ItemStack stack, NullUpgrade upgrade, ItemStack card) {
        if (upgrade == NullUpgrade.ENDER) {
            Ender.setCard(server, stack, card);
        } else {
            upgrades(server, stack, true).set(upgrade, card);
            upgradesChanged(server, stack);
        }
    }

    /** Whether its energy charges what is inside, which can be turned off as on a DeepNull. */
    default boolean chargesContents() {
        return false;
    }

    /** How much energy its Energy Upgrade stores. */
    default int energyCapacity(Upgrades upgrades) {
        ItemStack card = supports(NullUpgrade.ENERGY) ? upgrades.get(NullUpgrade.ENERGY) : ItemStack.EMPTY;
        return card.isEmpty() ? 0 : NullUpgrade.isDeepEnergy(card) ? tier().deepEnergyCapacity() : tier().energyCapacity();
    }

    /** How much energy goes in or out of it in a tick. */
    default int energyTransfer(Upgrades upgrades) {
        ItemStack card = upgrades.get(NullUpgrade.ENERGY);
        return card.isEmpty() ? 0 : NullUpgrade.isDeepEnergy(card) ? tier().deepEnergyTransfer() : tier().energyTransfer();
    }

    /** Crouch right-click on a docked Null with an upgrade installs it, as with a DeepNull. An Ender Upgrade is linked instead and stays in the hand. */
    default InteractionResult installDocked(Player user, ItemStack held, DeepNullDockBlockEntity dock) {
        if (!user.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        NullUpgrade upgrade = upgradeSlots().stream().filter(slot -> slot.matches(held)).findFirst().orElse(null);
        if (upgrade == null) {
            return InteractionResult.PASS;
        }
        if (user instanceof ServerPlayer player) {
            MinecraftServer server = player.level().getServer();
            ItemStack docked = dock.getStoredDeepNull();
            if (upgrade == NullUpgrade.ENDER) {
                player.displayClientMessage(Ender.link(server, docked, held), true);
                dock.markStoredDeepNullChanged();
            } else if (!takes(upgrade, held)) {
                player.displayClientMessage(Component.translatable("nullexpansion.upgrade.wrong_tier", held.getHoverName(), docked.getHoverName()), true);
            } else if (upgrade(server, docked, upgrade).isEmpty()) {
                setUpgrade(server, docked, upgrade, held.copyWithCount(1));
                dock.markStoredDeepNullChanged();
                dock.invalidateCapabilities();
                player.displayClientMessage(Component.translatable("nullexpansion.upgrade.installed", held.getHoverName()), true);
                held.consume(1, player);
            }
        }
        return user.level().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS;
    }
}
