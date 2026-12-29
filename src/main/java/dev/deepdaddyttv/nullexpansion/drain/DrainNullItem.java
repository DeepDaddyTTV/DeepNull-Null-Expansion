package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.api.StyleableNull;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.item.DeepNullItem;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.item.FrameColors;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import dev.deepdaddyttv.nullexpansion.upgrade.UpgradableNull;
import dev.deepdaddyttv.nullexpansion.upgrade.Upgrades;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Stores XP, picks up orbs, and is spent like the player's own levels while carried. */
public class DrainNullItem extends Item implements DockableNull, StyleableNull, UpgradableNull {
    private static final List<NullUpgrade> UPGRADES = List.of(NullUpgrade.MEND, NullUpgrade.ENDER);
    private static final int REPAIR_INTERVAL = 20;
    /** The most XP one item gets in a repair. */
    private static final int REPAIR_POINTS = 5;
    /** The same as an orb gives an item with Mending. */
    private static final int REPAIR_PER_POINT = 2;

    private final DeepNullTier tier;

    public DrainNullItem(DeepNullTier tier, Properties properties) {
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
        return FrameColors.DRAIN;
    }

    /** In XP points. */
    public long capacity() {
        return NullExpansionConfig.DRAIN_CAPACITY.of(tier);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        // The hand is asked afterwards, since the click can change what it holds.
        InteractionResult result = click(level, user, hand);
        return new InteractionResultHolder<>(result, user.getItemInHand(hand));
    }

    private InteractionResult click(Level level, Player user, InteractionHand hand) {
        if (user instanceof ServerPlayer player) {
            DrainMenu.open(player, new NullPlace.Held(player, hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void openDocked(ServerPlayer player, DeepNullDockBlockEntity dock, @Nullable BlockPos controllerPos) {
        DrainMenu.open(player, new NullPlace.Docked(dock, controllerPos));
    }

    /** A bucket or tank of liquid XP is emptied into it, and an empty one is filled. */
    @Override
    public InteractionResult useItemOnDocked(Player player, InteractionHand hand, ItemStack held, DeepNullDockBlockEntity dock) {
        boolean pours = LiquidXp.isIn(held);
        // Another Null in hand is not meant as a container.
        if (!pours && (held.getItem() instanceof DeepNullItem || !LiquidXp.fitsIn(held))) {
            return installDocked(player, held, dock);
        }
        if (player instanceof ServerPlayer) {
            ContainerItemContext container = ContainerItemContext.forPlayerInteraction(player, hand);
            if (pours) {
                LiquidXp.empty(container, DrainTank.of(dock, null));
            } else {
                LiquidXp.fill(container, DrainTank.of(dock, null));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void dockedTick(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock, ItemStack docked) {
        LiquidXp.runDockSides(level, pos, dock);
        if (level.getGameTime() % 10 == 0 && Drain.refresh(docked)) {
            dock.markStoredDeepNullChanged();
        }
    }

    // ---- upgrades ----

    @Override
    public List<NullUpgrade> upgradeSlots() {
        return UPGRADES;
    }

    /** Its upgrades are saved with its XP, in {@link Drain}. */
    @Override
    public @Nullable Upgrades upgrades(MinecraftServer server, ItemStack stack, boolean create) {
        Upgrades upgrades = new Upgrades();
        upgrades.set(NullUpgrade.MEND, upgrade(server, stack, NullUpgrade.MEND));
        return upgrades;
    }

    @Override
    public void open(ServerPlayer player, NullPlace place) {
        DrainMenu.open(player, place);
    }

    @Override
    public void upgradesChanged(MinecraftServer server, ItemStack stack) {
    }

    @Override
    public ItemStack upgrade(MinecraftServer server, ItemStack stack, NullUpgrade upgrade) {
        if (upgrade == NullUpgrade.MEND) {
            return Drain.of(stack).mend() ? new ItemStack(NullUpgrade.MEND.item()) : ItemStack.EMPTY;
        }
        return UpgradableNull.super.upgrade(server, stack, upgrade);
    }

    @Override
    public void setUpgrade(MinecraftServer server, ItemStack stack, NullUpgrade upgrade, ItemStack card) {
        if (upgrade == NullUpgrade.MEND) {
            Drain.of(stack).withMend(!card.isEmpty()).set(stack);
        } else {
            UpgradableNull.super.setUpgrade(server, stack, upgrade, card);
        }
    }

    @Override
    public UUID contentsId(MinecraftServer server, ItemStack stack) {
        Drain.of(stack).set(stack);
        return Drain.of(stack).id().orElseThrow();
    }

    @Override
    public void useContents(MinecraftServer server, ItemStack stack, UUID id) {
        Drain drain = DrainVaults.get().find(id);
        if (drain != null) {
            drain.set(stack);
        }
    }

    /** The Mend Upgrade: repairs what its owner wears and holds with the stored XP. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level instanceof ServerLevel serverLevel) {
            carriedTick(stack, serverLevel, holder);
        }
    }

    private void carriedTick(ItemStack stack, ServerLevel level, Entity holder) {
        if (level.getGameTime() % 10 == 0) {
            Drain.refresh(stack);
        }
        if (level.getGameTime() % REPAIR_INTERVAL != 0 || !(holder instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        Drain drain = Drain.of(stack);
        long left = drain.mend() ? drain.points() : 0;
        for (EquipmentSlot worn : EquipmentSlot.values()) {
            ItemStack gear = player.getItemBySlot(worn);
            // Gear in use keeps its damage until the use is over, or the game would take it for another item.
            if (left > 0 && gear.isDamaged() && gear != player.getUseItem()) {
                int points = (int) Math.min(Math.min(left, REPAIR_POINTS), (gear.getDamageValue() + REPAIR_PER_POINT - 1) / REPAIR_PER_POINT);
                gear.setDamageValue(gear.getDamageValue() - points * REPAIR_PER_POINT);
                left -= points;
            }
        }
        if (drain.mend() && left < drain.points()) {
            drain.plusPoints(left - drain.points()).set(stack);
        }
    }

    // ---- for other Nulls ----

    /** The XP in the DrainNulls of these docks, counting XP they share once. */
    public static long pointsIn(List<DeepNullDockBlockEntity> docks) {
        Set<UUID> seen = new HashSet<>();
        long points = 0;
        for (DeepNullDockBlockEntity dock : docks) {
            if (dock.getStoredDeepNull().getItem() instanceof DrainNullItem) {
                Drain drain = Drain.of(dock.getStoredDeepNull());
                points += drain.id().isEmpty() || seen.add(drain.id().get()) ? drain.points() : 0;
            }
        }
        return points;
    }

    /** Takes XP that {@link #pointsIn} found. */
    public static void spendFrom(List<DeepNullDockBlockEntity> docks, long points) {
        long left = points;
        for (DeepNullDockBlockEntity dock : docks) {
            if (left > 0 && dock.getStoredDeepNull().getItem() instanceof DrainNullItem) {
                Drain drain = Drain.of(dock.getStoredDeepNull());
                long paid = Math.min(left, drain.points());
                if (paid > 0) {
                    drain.plusPoints(-paid).set(dock.getStoredDeepNull());
                    dock.markStoredDeepNullChanged();
                    left -= paid;
                }
            }
        }
    }

    /** Its XP changes while it is held; that should not replay the equip animation. */
    @Override
    public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
        return !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> builder, TooltipFlag flag) {
        long points = Drain.of(stack).points();
        builder.add(Component.translatable("nullexpansion.drain.tooltip.levels", String.format("%,d", PlayerXp.levelForPoints(points))).withStyle(ChatFormatting.GREEN));
        builder.add(Component.translatable("nullexpansion.drain.amount", String.format("%,d", points), String.format("%,d", capacity())).withStyle(ChatFormatting.GRAY));
        builder.add(Component.translatable("nullexpansion.shelf.tooltip.open").withStyle(ChatFormatting.DARK_GRAY));
    }
}
