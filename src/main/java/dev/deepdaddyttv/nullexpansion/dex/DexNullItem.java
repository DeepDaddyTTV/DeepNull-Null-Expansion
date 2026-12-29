package dev.deepdaddyttv.nullexpansion.dex;

import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.api.StyleableNull;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.item.FrameColors;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import dev.deepdaddyttv.nullexpansion.upgrade.UpgradableNull;
import dev.deepdaddyttv.nullexpansion.upgrade.Upgrades;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** Catches mobs and lets them out again. */
public class DexNullItem extends Item implements DockableNull, StyleableNull, UpgradableNull {
    private static final List<NullUpgrade> UPGRADES = List.of(NullUpgrade.NET, NullUpgrade.BREEDING, NullUpgrade.MILK, NullUpgrade.SHEAR, NullUpgrade.ENDER,
            NullUpgrade.FARM, NullUpgrade.DUPLICATOR, NullUpgrade.DANGER, NullUpgrade.BEHEADING, NullUpgrade.ENERGY);

    private final DeepNullTier tier;

    public DexNullItem(DeepNullTier tier, Properties properties) {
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
        return FrameColors.DEX;
    }

    // ---- in the hand ----

    /**
     * Right-clicking a mob catches it. This comes before the mob's own reaction, so a villager is caught rather than
     * traded with and a horse is caught rather than ridden.
     */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof DexNullItem item) || !(event.getTarget() instanceof Mob mob)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(event.getLevel().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player && !player.isSpectator()) {
            item.catchByHand(player, stack, mob);
        }
    }

    private void catchByHand(ServerPlayer player, ItemStack stack, Mob mob) {
        MinecraftServer server = player.level().getServer();
        DexVault vault = DexVaults.open(server, stack);
        Component problem = MobTransfer.catchMob(vault, tier, mob, player,
                () -> player.hasInfiniteMaterials() || NearbyNulls.carriedBy(player).takeOne(DexWork::isBait));
        DexVaults.save(server, stack, vault);
        StoredMob selected = vault.selected();
        player.displayClientMessage(problem != null || selected == null ? problem
                : MobTransfer.message("caught", Mobs.view(player.level(), selected).name(), selected.count()), true);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getPlayer() instanceof ServerPlayer player)) {
            return context.getPlayer() == null ? InteractionResult.PASS : InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown()) {
            open(player, context.getHand());
        } else {
            BlockPos clicked = context.getClickedPos();
            boolean inside = context.getLevel().getBlockState(clicked).getCollisionShape(context.getLevel(), clicked).isEmpty();
            BlockPos target = inside ? clicked : clicked.relative(context.getClickedFace());
            releaseSelected(player, context.getItemInHand(), target.getBottomCenter(), false);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        // The hand is asked afterwards, since the click can change what it holds.
        InteractionResult result = click(level, user, hand);
        return new InteractionResultHolder<>(result, user.getItemInHand(hand));
    }

    private InteractionResult click(Level level, Player user, InteractionHand hand) {
        if (user instanceof ServerPlayer player) {
            if (player.isShiftKeyDown()) {
                open(player, hand);
            } else {
                releaseSelected(player, player.getItemInHand(hand), MobTransfer.inFrontOf(player), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static void open(ServerPlayer player, InteractionHand hand) {
        int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
        DexMenu.open(player, new NullPlace.Held(player, slot));
    }

    private void releaseSelected(ServerPlayer player, ItemStack stack, Vec3 position, boolean inFront) {
        DexVault vault = DexVaults.open(player.level().getServer(), stack);
        StoredMob selected = vault.selected();
        if (selected == null) {
            player.displayClientMessage(MobTransfer.message("empty"), true);
            return;
        }
        player.displayClientMessage(release(player, stack, vault, tier, selected, position, inFront), true);
    }

    /** Releases one mob and says how it went. */
    static Component release(ServerPlayer player, ItemStack stack, DexVault vault, DeepNullTier tier, StoredMob mob, Vec3 position, boolean inFront) {
        Component name = Mobs.view(player.level(), mob).name();
        Component problem = MobTransfer.release(vault, tier, mob, player, position, inFront);
        DexVaults.save(player.level().getServer(), stack, vault);
        return problem != null ? problem : MobTransfer.message("released", name, Math.max(0, mob.count()));
    }

    /** Selects the next or previous kind in the DexNull in the main hand. */
    public static void cycle(ServerPlayer player, boolean forward) {
        ItemStack stack = player.getMainHandItem();
        MinecraftServer server = player.level().getServer();
        DexVault vault = DexVaults.open(server, stack);
        if (vault == null) {
            return;
        }
        vault.cycle(forward);
        DexVaults.save(server, stack, vault);
        StoredMob selected = vault.selected();
        player.displayClientMessage(selected == null ? MobTransfer.message("empty")
                : MobTransfer.message("selected", vault.mobs().indexOf(selected) + 1, vault.mobs().size(),
                Mobs.view(player.level(), selected).name(), selected.count()), true);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level instanceof ServerLevel serverLevel) {
            carriedTick(stack, serverLevel, holder);
        }
    }

    private void carriedTick(ItemStack stack, ServerLevel level, Entity holder) {
        if (!(holder instanceof ServerPlayer player) || player.isSpectator()) {
            return;
        }
        DexVault vault = DexVaults.peek(level.getServer(), stack);
        // Another DexNull with an Ender Upgrade may have changed what this one shows.
        if (vault != null && (DexWork.tick(level, player.position(), vault, this, player, () -> NearbyNulls.carriedBy(player)) || level.getGameTime() % 10 == 0)) {
            DexVaults.save(level.getServer(), stack, vault);
        }
    }

    // ---- in a Docking Station ----

    @Override
    public void openDocked(ServerPlayer player, DeepNullDockBlockEntity dock, @Nullable BlockPos controllerPos) {
        DexMenu.open(player, new NullPlace.Docked(dock, controllerPos));
    }

    @Override
    public void dockedTick(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock, ItemStack docked) {
        DexVault vault = DexVaults.peek(level.getServer(), docked);
        if (vault != null && DexWork.tick(level, pos.getCenter(), vault, this, null, () -> NearbyNulls.around(dock))
                && DexVaults.save(level.getServer(), docked, vault)) {
            dock.markStoredDeepNullChanged();
        }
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
        DexVault vault = create ? DexVaults.open(server, stack) : DexVaults.peek(server, stack);
        return vault == null ? null : vault.upgrades();
    }

    @Override
    public void upgradesChanged(MinecraftServer server, ItemStack stack) {
        DexVault vault = DexVaults.peek(server, stack);
        if (vault != null) {
            DexVaults.save(server, stack, vault);
        }
    }

    @Override
    public UUID contentsId(MinecraftServer server, ItemStack stack) {
        return DexVaults.open(server, stack).id();
    }

    @Override
    public void useContents(MinecraftServer server, ItemStack stack, UUID id) {
        DexVault vault = DexVaults.byId(server, id);
        if (vault != null) {
            DexVaults.save(server, stack, vault);
        }
    }

    @Override
    public void open(ServerPlayer player, NullPlace place) {
        DexMenu.open(player, place);
    }

    /** What its Net Upgrade catches. */
    public static NetMode netMode(MinecraftServer server, ItemStack stack) {
        DexVault vault = DexVaults.peek(server, stack);
        return vault == null ? NetMode.values()[0] : vault.netMode();
    }

    public static void nextNetMode(MinecraftServer server, ItemStack stack) {
        DexVault vault = DexVaults.open(server, stack);
        if (vault != null) {
            vault.setNetMode(vault.netMode().next());
            DexVaults.save(server, stack, vault);
        }
    }

    /** Farm starts at Gold, so its energy does too. */
    @Override
    public DeepNullTier lowestTier(NullUpgrade upgrade) {
        return upgrade == NullUpgrade.ENERGY ? DeepNullTier.GOLD : upgrade.lowest();
    }

    @Override
    public int energyCapacity(Upgrades upgrades) {
        return tier == DeepNullTier.GOLD && upgrades.has(NullUpgrade.ENERGY) ? NullExpansionConfig.DEX_GOLD_ENERGY.get() : UpgradableNull.super.energyCapacity(upgrades);
    }

    @Override
    public int energyTransfer(Upgrades upgrades) {
        return tier == DeepNullTier.GOLD && upgrades.has(NullUpgrade.ENERGY) ? Math.max(1, energyCapacity(upgrades) / 50) : UpgradableNull.super.energyTransfer(upgrades);
    }

    // ---- tooltip ----

    /** The link's tooltip facts change while it is held; that should not replay the equip animation. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> builder, TooltipFlag flag) {
        DexLink link = stack.get(ModComponents.DEX_LINK.get());
        if (link == null || link.kinds() == 0) {
            builder.add(Component.translatable("nullexpansion.dex.tooltip.new", tier.slotCount()).withStyle(ChatFormatting.GRAY));
        } else {
            builder.add(Component.translatable("nullexpansion.dex.tooltip.selected", link.selected(), link.selectedCount()).withStyle(ChatFormatting.GRAY));
            builder.add(Component.translatable("nullexpansion.dex.tooltip.kinds", link.kinds(), tier.slotCount()).withStyle(ChatFormatting.GRAY));
        }
        if (link != null && flag.isAdvanced()) {
            builder.add(Component.translatable("nullexpansion.drip.tooltip.id", link.id().toString().substring(0, 8)).withStyle(ChatFormatting.DARK_GRAY));
        }
        builder.add(Component.translatable("nullexpansion.dex.tooltip.catch").withStyle(ChatFormatting.DARK_GRAY));
        builder.add(Component.translatable("nullexpansion.dex.tooltip.release").withStyle(ChatFormatting.DARK_GRAY));
        builder.add(Component.translatable("nullexpansion.drip.tooltip.open").withStyle(ChatFormatting.DARK_GRAY));
    }
}
