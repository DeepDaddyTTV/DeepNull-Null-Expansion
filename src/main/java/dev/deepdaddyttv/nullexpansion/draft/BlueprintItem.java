package dev.deepdaddyttv.nullexpansion.draft;

import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

/** Copies the blocks between two corners. A filled one goes in a DraftNull. */
public class BlueprintItem extends Item {
    public BlueprintItem(Properties properties) {
        super(properties.stacksTo(16));
    }

    public static ItemStack of(BuildRef build) {
        ItemStack stack = new ItemStack(ModItems.BLUEPRINT.get());
        stack.set(ModComponents.BLUEPRINT.get(), build);
        return stack;
    }

    /** Runs before the block's own right-click, so that chests and doors can be corners as well. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getPlayer() == null || context.isSecondaryUseActive() || stack.has(ModComponents.BLUEPRINT.get())) {
            return InteractionResult.PASS;
        }
        if (context.getPlayer() instanceof ServerPlayer player) {
            mark(player, stack, context.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }

    private static void mark(ServerPlayer player, ItemStack stack, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        GlobalPos first = stack.get(ModComponents.BLUEPRINT_CORNER.get());
        if (first == null || first.dimension() != level.dimension()) {
            stack.set(ModComponents.BLUEPRINT_CORNER.get(), GlobalPos.of(level.dimension(), pos.immutable()));
            player.displayClientMessage(Component.translatable("nullexpansion.blueprint.message.corner"), true);
            return;
        }
        BlockPos corner = BlockPos.min(first.pos(), pos);
        Vec3i size = BlockPos.max(first.pos(), pos).subtract(corner).offset(1, 1, 1);
        int largest = DraftNullItem.largestSize();
        if (size.getX() > Build.MAX_SIDE || size.getY() > Build.MAX_SIDE || size.getZ() > Build.MAX_SIDE || Build.volume(size) > largest) {
            player.displayClientMessage(DraftNullItem.tooLarge(size, largest), true);
            return;
        }
        if (!level.hasChunksAt(corner, BlockPos.max(first.pos(), pos))) {
            player.displayClientMessage(Component.translatable("nullexpansion.blueprint.message.too_far"), true);
            return;
        }
        Build build = Build.copy(level, corner, size);
        if (build.blocks() == 0) {
            player.displayClientMessage(Component.translatable("nullexpansion.blueprint.message.nothing"), true);
            return;
        }
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        ItemStack filled = of(Builds.save(level.getServer(), name == null ? "" : name.getString(), build));
        stack.remove(ModComponents.BLUEPRINT_CORNER.get());
        stack.shrink(1);
        // Only one of a stack is filled.
        if (stack.isEmpty()) {
            player.setItemInHand(player.getMainHandItem() == stack ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, filled);
        } else {
            player.getInventory().placeItemBackInInventory(filled);
        }
        player.displayClientMessage(Component.translatable("nullexpansion.blueprint.message.copied", String.format("%,d", build.blocks()), BuildRef.sizeText(size)), true);
    }

    /** Crouching clears the marked corner, or the copied build. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        // The hand is asked afterwards, since the click can change what it holds.
        InteractionResult result = click(level, user, hand);
        return new InteractionResultHolder<>(result, user.getItemInHand(hand));
    }

    private InteractionResult click(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!user.isShiftKeyDown() || !stack.has(ModComponents.BLUEPRINT.get()) && !stack.has(ModComponents.BLUEPRINT_CORNER.get())) {
            return InteractionResult.PASS;
        }
        if (user instanceof ServerPlayer player) {
            stack.remove(ModComponents.BLUEPRINT.get());
            stack.remove(ModComponents.BLUEPRINT_CORNER.get());
            player.displayClientMessage(Component.translatable("nullexpansion.blueprint.message.cleared"), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> builder, TooltipFlag flag) {
        BuildRef build = stack.get(ModComponents.BLUEPRINT.get());
        if (build == null) {
            builder.add(Component.translatable("nullexpansion.blueprint.tooltip.empty").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (!build.name().isEmpty()) {
            builder.add(Component.literal(build.name()).withStyle(ChatFormatting.GRAY));
        }
        builder.add(Component.translatable("nullexpansion.draft.size", build.sizeText(), String.format("%,d", build.blocks())).withStyle(ChatFormatting.GRAY));
        builder.add(Component.translatable("nullexpansion.blueprint.tooltip.filled").withStyle(ChatFormatting.DARK_GRAY));
        builder.add(Component.translatable("nullexpansion.blueprint.tooltip.clear").withStyle(ChatFormatting.DARK_GRAY));
    }
}
