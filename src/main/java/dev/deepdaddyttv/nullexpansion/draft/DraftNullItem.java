package dev.deepdaddyttv.nullexpansion.draft;

import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.api.StyleableNull;
import dev.deepdaddyttv.deepnullreforged.block.DeepNullDockBlock;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.item.FrameColors;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** Stores builds, previews one in the world and places it from the player's own blocks. */
public class DraftNullItem extends Item implements DockableNull, StyleableNull {
    /** How far away the preview can follow the crosshair. */
    private static final double RANGE = 48.0D;
    /** An anchored preview can be moved this far from its player. */
    private static final int MAX_DISTANCE = 256;

    /** What the menu on the held key does. */
    public enum Action {
        PREVIOUS, NEXT, ANCHOR, ROTATE, MIRROR, STOP, MOVE_X, MOVE_Y, MOVE_Z,
        /** Previews the selected build. */
        SHOW
    }

    private final DeepNullTier tier;

    public DraftNullItem(DeepNullTier tier, Properties properties) {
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
        return FrameColors.DRAFT;
    }

    // ---- limits ----

    /** Swapping blocks starts at Diamond. */
    public static boolean canSwap(DeepNullTier tier) {
        return tier.ordinal() >= DeepNullTier.DIAMOND.ordinal();
    }

    public static boolean fits(DeepNullTier tier, Vec3i size) {
        return Build.isAllowed(size) && Build.volume(size) <= NullExpansionConfig.DRAFT_SIZE.of(tier);
    }

    static int largestSize() {
        int largest = 0;
        for (DeepNullTier tier : DeepNullTier.values()) {
            largest = Math.max(largest, NullExpansionConfig.DRAFT_SIZE.of(tier));
        }
        return largest;
    }

    public static Component tooLarge(Vec3i size, int limit) {
        if (size.getX() > Build.MAX_SIDE || size.getY() > Build.MAX_SIDE || size.getZ() > Build.MAX_SIDE) {
            return Component.translatable("nullexpansion.draft.message.too_long", BuildRef.sizeText(size), Build.MAX_SIDE);
        }
        return Component.translatable("nullexpansion.draft.message.too_large", BuildRef.sizeText(size), String.format("%,d", Build.volume(size)), String.format("%,d", limit));
    }

    // ---- the preview ----

    /** The lowest corner of the preview: its anchor, or in front of the block the player looks at. Null when that is nowhere. */
    public static @Nullable BlockPos corner(Player player, DraftLink link) {
        if (link.placing().isEmpty()) {
            return null;
        }
        BlockPos anchor = link.anchorIn(player.level());
        if (anchor != null) {
            return anchor;
        }
        if (!(player.pick(RANGE, 1.0F, false) instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) {
            return null;
        }
        Vec3i size = link.size();
        BlockPos target = player.level().getBlockState(hit.getBlockPos()).canBeReplaced() ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
        BlockPos centred = target.offset(-(size.getX() / 2), 0, -(size.getZ() / 2));
        // The build stands against the face, not through it.
        return switch (hit.getDirection()) {
            case UP -> centred;
            case DOWN -> centred.below(size.getY() - 1);
            case EAST -> centred.east(size.getX() / 2);
            case WEST -> centred.east(size.getX() / 2 - size.getX() + 1);
            case SOUTH -> centred.south(size.getZ() / 2);
            case NORTH -> centred.south(size.getZ() / 2 - size.getZ() + 1);
        };
    }

    /** One of the actions in the menu on the held key, for the DraftNull in either hand. */
    public static void act(ServerPlayer player, Action action, int amount) {
        ItemStack stack = held(player);
        DraftVault vault = DraftVaults.open(player.level().getServer(), stack);
        if (vault == null) {
            return;
        }
        DraftLink link = stack.get(ModComponents.DRAFT_LINK.get());
        if (action == Action.PREVIOUS || action == Action.NEXT) {
            cycle(player, stack, vault, action == Action.NEXT);
            return;
        }
        if (link.placing().isEmpty()) {
            if (action == Action.SHOW && vault.selected() != null) {
                stack.set(ModComponents.DRAFT_LINK.get(), link.withPlacing(vault.selected()));
            } else if (action == Action.SHOW) {
                player.displayClientMessage(Component.translatable("nullexpansion.draft.message.empty"), true);
            }
            return;
        }
        int step = Mth.clamp(amount, -5, 5);
        DraftLink changed = switch (action) {
            case ANCHOR -> {
                if (link.anchorIn(player.level()) != null) {
                    yield link.withAnchor(null);
                }
                BlockPos corner = corner(player, link.withAnchor(null));
                if (corner == null) {
                    player.displayClientMessage(Component.translatable("nullexpansion.draft.message.look"), true);
                    yield link;
                }
                yield link.withAnchor(GlobalPos.of(player.level().dimension(), corner));
            }
            case ROTATE -> link.rotatedRight();
            case MIRROR -> link.flipped();
            case STOP -> link.stopped();
            case MOVE_X -> moved(player, link, step, 0, 0);
            case MOVE_Y -> moved(player, link, 0, step, 0);
            case MOVE_Z -> moved(player, link, 0, 0, step);
            case PREVIOUS, NEXT, SHOW -> link;
        };
        stack.set(ModComponents.DRAFT_LINK.get(), changed);
    }

    private static DraftLink moved(ServerPlayer player, DraftLink link, int x, int y, int z) {
        BlockPos anchor = link.anchorIn(player.level());
        if (anchor == null) {
            return link;
        }
        BlockPos next = anchor.offset(x, y, z);
        int distance = next.distManhattan(player.blockPosition());
        // Towards the player is always fine, so nobody is stuck with a preview that is out of reach.
        return distance <= MAX_DISTANCE || distance < anchor.distManhattan(player.blockPosition())
                ? link.withAnchor(GlobalPos.of(player.level().dimension(), next)) : link;
    }

    private static ItemStack held(Player player) {
        return player.getMainHandItem().getItem() instanceof DraftNullItem ? player.getMainHandItem() : player.getOffhandItem();
    }

    /** Shift+Scroll: selects the next build, and shows it when a preview is up. */
    public static void cycle(ServerPlayer player, boolean forward) {
        DraftVault vault = DraftVaults.open(player.level().getServer(), player.getMainHandItem());
        if (vault != null) {
            cycle(player, player.getMainHandItem(), vault, forward);
        }
    }

    private static void cycle(ServerPlayer player, ItemStack stack, DraftVault vault, boolean forward) {
        if (vault.builds().isEmpty()) {
            player.displayClientMessage(Component.translatable("nullexpansion.draft.message.empty"), true);
            return;
        }
        vault.select(Math.floorMod(vault.selectedIndex() + (forward ? 1 : -1), vault.builds().size()));
        BuildRef build = vault.selected();
        DraftLink link = stack.get(ModComponents.DRAFT_LINK.get());
        if (link.placing().isPresent()) {
            stack.set(ModComponents.DRAFT_LINK.get(), link.withPlacing(build));
        }
        DraftVaults.save(player.level().getServer(), stack, vault);
        player.displayClientMessage(Component.translatable("nullexpansion.draft.message.selected", vault.selectedIndex() + 1, vault.builds().size(), build.name(), build.sizeText()), true);
    }

    /** Sends a build the player's client has to draw, if one of the player's things holds it. */
    public static void sendBuild(ServerPlayer player, UUID id) {
        boolean known = player.containerMenu instanceof DraftMenu menu && menu.builds().stream().anyMatch(build -> build.id().equals(id));
        for (InteractionHand hand : InteractionHand.values()) {
            DraftLink link = player.getItemInHand(hand).get(ModComponents.DRAFT_LINK.get());
            known |= link != null && link.placing().filter(build -> build.id().equals(id)).isPresent();
        }
        byte[] packed = known ? Builds.packed(player.level().getServer(), id) : null;
        if (packed != null) {
            BuildParts.split(id, packed).forEach(part -> PacketDistributor.sendToPlayer(player, new ModPayloads.BuildData(part)));
        }
    }

    // ---- use ----

    private static boolean isPlacing(ItemStack stack) {
        DraftLink link = stack.get(ModComponents.DRAFT_LINK.get());
        return link != null && link.placing().isPresent();
    }

    /** With a preview up, a right-click places it whatever block is behind the crosshair. Docks still take the Null. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getPlayer() == null || context.isSecondaryUseActive() || !isPlacing(stack)
                || context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof DeepNullDockBlock) {
            return InteractionResult.PASS;
        }
        return use(context.getLevel(), context.getPlayer(), context.getHand()).getResult();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        // The hand is asked afterwards, since the click can change what it holds.
        InteractionResult result = click(level, user, hand);
        return new InteractionResultHolder<>(result, user.getItemInHand(hand));
    }

    private InteractionResult click(Level level, Player user, InteractionHand hand) {
        if (user instanceof ServerPlayer player) {
            ItemStack stack = player.getItemInHand(hand);
            if (player.isShiftKeyDown() || !isPlacing(stack)) {
                DraftMenu.open(player, new NullPlace.Held(player, hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND));
            } else {
                place(player, stack.get(ModComponents.DRAFT_LINK.get()));
            }
        }
        return InteractionResult.SUCCESS;
    }

    private void place(ServerPlayer player, DraftLink link) {
        BuildRef ref = link.placing().orElseThrow();
        BlockPos corner = corner(player, link);
        if (corner == null) {
            player.displayClientMessage(Component.translatable("nullexpansion.draft.message.look"), true);
            return;
        }
        // The Null could have been made with other limits, or its tier could be lower in a copied item.
        if (!fits(tier, ref.size())) {
            player.displayClientMessage(tooLarge(ref.size(), NullExpansionConfig.DRAFT_SIZE.of(tier)), true);
            return;
        }
        Build build = Builds.load(player.level().getServer(), ref.id());
        if (build == null) {
            player.displayClientMessage(Component.translatable("nullexpansion.draft.message.lost"), true);
            return;
        }
        DraftPlacing.start(player, build.turned(link.rotation(), link.mirrored()), corner);
    }

    @Override
    public void openDocked(ServerPlayer player, DeepNullDockBlockEntity dock, @Nullable BlockPos controllerPos) {
        DraftMenu.open(player, new NullPlace.Docked(dock, controllerPos));
    }

    /** The preview changes while it is held; that should not replay the equip animation. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> builder, TooltipFlag flag) {
        DraftLink link = stack.get(ModComponents.DRAFT_LINK.get());
        builder.add(Component.translatable("nullexpansion.draft.tooltip").withStyle(ChatFormatting.GRAY));
        if (link != null && link.builds() > 0) {
            builder.add(Component.translatable("nullexpansion.draft.tooltip.builds", link.builds(), NullExpansionConfig.DRAFT_CAPACITY.of(tier)).withStyle(ChatFormatting.GRAY));
        }
        if (link != null && link.placing().isPresent()) {
            builder.add(Component.translatable("nullexpansion.draft.tooltip.placing", link.placing().get().name()).withStyle(ChatFormatting.GRAY));
            builder.add(Component.translatable("nullexpansion.draft.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (link != null && flag.isAdvanced()) {
            builder.add(Component.translatable("nullexpansion.drip.tooltip.id", link.id().toString().substring(0, 8)).withStyle(ChatFormatting.DARK_GRAY));
        }
        builder.add(Component.translatable("nullexpansion.drip.tooltip.open").withStyle(ChatFormatting.DARK_GRAY));
    }
}
