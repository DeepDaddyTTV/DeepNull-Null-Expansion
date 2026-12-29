package dev.deepdaddyttv.nullexpansion.drip;

import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.api.StyleableNull;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.item.FrameColors;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.upgrade.NullEnergy;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import dev.deepdaddyttv.nullexpansion.upgrade.UpgradableNull;
import dev.deepdaddyttv.nullexpansion.upgrade.Upgrades;
import java.util.List;
import java.util.UUID;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Holds sets of gear. Hold use to put the selected one on or take it off; sneak and use to open it. */
public class DripNullItem extends Item implements DockableNull, StyleableNull, UpgradableNull {
    private static final List<NullUpgrade> UPGRADES = List.of(NullUpgrade.MEND, NullUpgrade.ENERGY, NullUpgrade.ENDER);
    /** Ticks between two rounds of charging, and between two looks at contents that another DripNull may have changed. */
    private static final int INTERVAL = 10;

    private final DeepNullTier tier;

    public DripNullItem(DeepNullTier tier, Properties properties) {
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

    @Override
    public int styleFrameColor(ItemStack stack) {
        return FrameColors.DRIP;
    }

    public int loadouts() {
        return switch (tier) {
            case REDSTONE -> 1;
            case LAPIS -> 2;
            case IRON -> 3;
            case GOLD -> 4;
            case DIAMOND -> 6;
            case EMERALD, CREATIVE -> 9;
        };
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        // The hand is asked afterwards, since the click can change what it holds.
        InteractionResult result = click(level, player, hand);
        return new InteractionResultHolder<>(result, player.getItemInHand(hand));
    }

    private InteractionResult click(Level level, Player player, InteractionHand hand) {
        if (player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer serverPlayer) {
                int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
                DripMenu.open(serverPlayer, new NullPlace.Held(player, slot), DripMenu.View.LOADOUT);
            }
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            DripTimer.start(serverPlayer, DripVaults.open(serverPlayer, player.getItemInHand(hand)), true);
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void openDocked(ServerPlayer player, DeepNullDockBlockEntity dock, @Nullable BlockPos controllerPos) {
        DripMenu.open(player, new NullPlace.Docked(dock, controllerPos), DripMenu.View.LOADOUT);
    }

    @Override
    public InteractionResult useItemOnDocked(Player user, InteractionHand hand, ItemStack held, DeepNullDockBlockEntity dock) {
        return installDocked(user, held, dock);
    }

    // ---- upgrades ----

    @Override
    public List<NullUpgrade> upgradeSlots() {
        return UPGRADES;
    }

    @Override
    public @Nullable Upgrades upgrades(MinecraftServer server, ItemStack stack, boolean create) {
        DripVault vault = create ? DripVaults.open(server, stack) : DripVaults.peek(server, stack);
        return vault == null ? null : vault.upgrades();
    }

    @Override
    public void open(ServerPlayer player, NullPlace place) {
        DripMenu.open(player, place, DripMenu.View.LOADOUT);
    }

    @Override
    public void upgradesChanged(MinecraftServer server, ItemStack stack) {
        DripVault vault = DripVaults.peek(server, stack);
        if (vault != null) {
            DripVaults.save(server, stack, vault);
        }
    }

    @Override
    public UUID contentsId(MinecraftServer server, ItemStack stack) {
        return DripVaults.open(server, stack).id();
    }

    @Override
    public void useContents(MinecraftServer server, ItemStack stack, UUID id) {
        DripVault vault = DripVaults.byId(server, id);
        if (vault != null) {
            vault.prepare(loadouts());
            DripVaults.save(server, stack, vault);
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level instanceof ServerLevel serverLevel) {
            carriedTick(stack, serverLevel, holder);
        }
    }

    private void carriedTick(ItemStack stack, ServerLevel level, Entity holder) {
        if (level.getGameTime() % INTERVAL == 0) {
            charge(level.getServer(), stack);
        }
    }

    @Override
    public void dockedTick(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock, ItemStack docked) {
        if (level.getGameTime() % INTERVAL == 0) {
            charge(level.getServer(), docked);
        }
    }

    @Override
    public boolean chargesContents() {
        return true;
    }

    /** The Energy Upgrade: charges the gear in the loadouts. */
    private void charge(MinecraftServer server, ItemStack stack) {
        DripVault vault = DripVaults.peek(server, stack);
        if (vault == null) {
            return;
        }
        // Just made from a lower tier: the new loadouts come with the first tick, not with the first opening.
        if (vault.size() < loadouts()) {
            vault.prepare(loadouts());
        }
        if (vault.upgrades().charging() && energyCapacity(vault.upgrades()) > 0 && vault.upgrades().energy() > 0) {
            vault.updateStored(stored -> NullEnergy.charge(this, vault.upgrades(), stored, INTERVAL));
        }
        DripVaults.save(server, stack, vault);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remainingTime) {
        if (entity instanceof ServerPlayer player && DripTimer.cancel(player)) {
            player.displayClientMessage(Component.translatable("nullexpansion.drip.cancelled"), true);
        }
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    /** The link's tooltip facts change while it is held; that should not replay the equip animation. */
    @Override
    public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
        return !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> builder, TooltipFlag flag) {
        DripLink link = stack.get(ModComponents.DRIP_LINK.get());
        if (link == null) {
            builder.add(Component.translatable("nullexpansion.drip.tooltip.new", loadouts()).withStyle(ChatFormatting.GRAY));
        } else {
            builder.add(Component.translatable("nullexpansion.drip.tooltip.selected", link.selected() + 1, loadouts(),
                    DripLink.displayName(link.selected(), link.name())).withStyle(ChatFormatting.GRAY));
            if (link.worn()) {
                builder.add(Component.translatable("nullexpansion.drip.tooltip.worn").withStyle(ChatFormatting.GREEN));
            }
            if (link.returned() > 0) {
                builder.add(Component.translatable("nullexpansion.drip.tooltip.returned", link.returned()).withStyle(ChatFormatting.GOLD));
            }
            if (flag.isAdvanced()) {
                builder.add(Component.translatable("nullexpansion.drip.tooltip.id", link.id().toString().substring(0, 8)).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        builder.add(Component.translatable("nullexpansion.drip.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
        builder.add(Component.translatable("nullexpansion.drip.tooltip.open").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** Selects the next or previous loadout of the DripNull in the main hand. */
    public static void cycle(ServerPlayer player, boolean forward) {
        ItemStack stack = player.getMainHandItem();
        DripVault vault = DripVaults.open(player, stack);
        if (vault == null) {
            return;
        }
        if (DripTimer.cancel(player)) {
            player.stopUsingItem();
        }
        int count = ((DripNullItem) stack.getItem()).loadouts();
        vault.select(Math.floorMod(vault.selected() + (forward ? 1 : -1), count));
        DripVaults.save(player, stack, vault);
        Component name = DripLink.displayName(vault.selected(), vault.loadout(vault.selected()).name());
        player.displayClientMessage(Component.translatable(vault.worn() == vault.selected()
                ? "nullexpansion.drip.selected_worn" : "nullexpansion.drip.selected", vault.selected() + 1, count, name), true);
    }
}
