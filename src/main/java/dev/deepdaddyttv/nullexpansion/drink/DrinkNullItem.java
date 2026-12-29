package dev.deepdaddyttv.nullexpansion.drink;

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
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** Stores potions by kind, and drinks or throws them for its owner. */
public class DrinkNullItem extends ShelfNullItem {
    private static final List<NullUpgrade> UPGRADES = List.of(NullUpgrade.AUTO_DRINK, NullUpgrade.AUTO_THROW, NullUpgrade.AUTO_BREW, NullUpgrade.ENDER);

    /** Renamed potions are kinds of their own, so a world could otherwise hold any number of them. */
    private static final int MAX_KINDS = 1024;
    private static final int RULE_INTERVAL = 5;

    public DrinkNullItem(DeepNullTier tier, Properties properties) {
        super(tier, properties);
    }

    @Override
    public int styleFrameColor(ItemStack stack) {
        return FrameColors.DRINK;
    }

    @Override
    public boolean accepts(ShelfVault vault, ItemVariant item) {
        return Potions.isPotion(item.toStack(1));
    }

    @Override
    public int room(ShelfVault vault, ItemVariant item) {
        int stored = vault.shelf().count(item);
        return stored == 0 && vault.shelf().kinds() >= MAX_KINDS ? 0 : Math.max(0, NullExpansionConfig.DRINK_CAPACITY.of(tier()) - stored);
    }

    @Override
    protected ShelfLink link(ShelfVault vault) {
        ShelfLink link = super.link(vault);
        Shelf.Entry selected = vault.selected();
        return selected != null && Potions.isDrinkable(selected.item().toStack(1)) ? link.asDrinkable() : link;
    }

    @Override
    public void open(ServerPlayer player, NullPlace place) {
        DrinkMenu.open(player, place);
    }

    @Override
    public List<NullUpgrade> upgradeSlots() {
        return UPGRADES;
    }

    @Override
    public void dockedTick(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock, ItemStack docked) {
        super.dockedTick(level, pos, dock, docked);
        ShelfVault vault = ShelfVaults.peek(level.getServer(), docked);
        if (vault != null && Brewing.tick(level, dock, this, vault) && ShelfVaults.save(level.getServer(), docked, vault)) {
            dock.markStoredDeepNullChanged();
        }
    }

    // ---- by hand ----

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        // The hand is asked afterwards, since the click can change what it holds.
        InteractionResult result = click(level, user, hand);
        return new InteractionResultHolder<>(result, user.getItemInHand(hand));
    }

    private InteractionResult click(Level level, Player user, InteractionHand hand) {
        ShelfLink link = user.getItemInHand(hand).get(ModComponents.SHELF_LINK.get());
        if (user.isShiftKeyDown() || link == null || link.selectedCount() == 0) {
            if (user instanceof ServerPlayer player) {
                openHeld(player, hand);
            }
            return InteractionResult.SUCCESS;
        }
        if (link.drinkable()) {
            user.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }
        if (user instanceof ServerPlayer player) {
            useSelected(player, player.getItemInHand(hand));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return Potions.DRINK_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int ticksRemaining) {
        if (ticksRemaining < Potions.DRINK_TICKS - 7 && ticksRemaining % 4 == 0) {
            user.playSound(SoundEvents.GENERIC_DRINK, 0.5F, 0.9F + 0.1F * level.getRandom().nextFloat());
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (user instanceof ServerPlayer player) {
            useSelected(player, stack);
        }
        return stack;
    }

    /** Drinks or throws the selected potion of this DrinkNull. */
    static void useSelected(ServerPlayer player, ItemStack stack) {
        ShelfVault vault = ShelfVaults.open(player.level().getServer(), stack);
        Shelf.Entry selected = vault.selected();
        if (selected == null) {
            return;
        }
        Component name = selected.item().toStack().getHoverName();
        if (Potions.isDrinkable(selected.item().toStack(1))) {
            Potions.drink(player, vault, selected);
        } else {
            Potions.throwOne(player, vault, selected);
        }
        ShelfVaults.save(player.level().getServer(), stack, vault);
        if (selected.count() == 0) {
            player.displayClientMessage(Component.translatable("nullexpansion.drink.message.last", name), true);
        }
    }

    /** The Auto-Drink and Auto-Throw Upgrades: follows its rules for whoever carries it. */
    @Override
    protected void carriedTick(ItemStack stack, ServerLevel level, Entity holder) {
        super.carriedTick(stack, level, holder);
        if (!(holder instanceof ServerPlayer player) || player.tickCount % RULE_INTERVAL != 0 || !player.isAlive() || player.isSpectator()
                || player.getCooldowns().isOnCooldown(stack.getItem())) {
            return;
        }
        ShelfVault vault = ShelfVaults.peek(level.getServer(), stack);
        if (vault == null || vault.drinkRules().isEmpty()) {
            return;
        }
        if (vault.upgrades().has(NullUpgrade.AUTO_THROW)) {
            Component thrown = AutoThrow.tick(player, vault);
            if (thrown != null) {
                player.getCooldowns().addCooldown(stack.getItem(), Potions.DRINK_TICKS);
                ShelfVaults.save(level.getServer(), stack, vault);
                player.displayClientMessage(thrown, true);
                return;
            }
        }
        Shelf.Entry wanted = vault.upgrades().has(NullUpgrade.AUTO_DRINK) ? Potions.wantedNow(player, vault) : null;
        if (wanted == null) {
            return;
        }
        Component name = wanted.item().toStack().getHoverName();
        player.getCooldowns().addCooldown(stack.getItem(), Potions.DRINK_TICKS);
        Potions.drink(player, vault, wanted);
        ShelfVaults.save(level.getServer(), stack, vault);
        player.displayClientMessage(Component.translatable("nullexpansion.drink.message.drank", name, wanted.count()), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> builder, TooltipFlag flag) {
        ShelfLink link = stack.get(ModComponents.SHELF_LINK.get());
        builder.add(Component.translatable("nullexpansion.drink.tooltip").withStyle(ChatFormatting.GRAY));
        if (link != null && link.selectedCount() > 0) {
            builder.add(Component.translatable("nullexpansion.shelf.tooltip.selected", link.selected(), String.format("%,d", link.selectedCount())).withStyle(ChatFormatting.GRAY));
            builder.add(Component.translatable("nullexpansion.drink.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
        }
        addCommonTooltip(stack, builder, flag, "nullexpansion.drink.tooltip.open");
    }
}
