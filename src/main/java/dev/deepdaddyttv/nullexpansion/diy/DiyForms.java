package dev.deepdaddyttv.nullexpansion.diy;

import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Turns a DIYNull into its tools and back. A tool form only exists on a player: dropped or put in a container, it is the
 * DIYNull again, so using up the tool in an anvil or a recipe can't take the other tools with it.
 */
public final class DiyForms {
    /** DIYNulls whose tool just broke. The hand is only cleared after the break, so they come back at the end of the tick. */
    private static final Map<ServerPlayer, List<ItemStack>> BROKEN = new WeakHashMap<>();

    private DiyForms() {
    }

    public static boolean isForm(ItemStack stack) {
        return stack.has(ModComponents.TOOL_FORM.get());
    }

    /** The tool in a slot as the form of this DIYNull, or null when the slot is empty. */
    public static @Nullable ItemStack toTool(MinecraftServer server, ItemStack diyNull, int slot) {
        return toTool(server, diyNull, slot, UUID.randomUUID());
    }

    private static @Nullable ItemStack toTool(MinecraftServer server, ItemStack diyNull, int slot, UUID token) {
        DiyVault vault = DiyVaults.open(server, diyNull);
        if (vault == null || vault.tool(slot).isEmpty()) {
            return null;
        }
        ItemStack tool = vault.takeOut(slot, token);
        tool.set(ModComponents.TOOL_FORM.get(), new ToolForm(vault.id(), token, ItemStackTemplate.fromNonEmptyStack(diyNull)));
        DiyVaults.get(server).setDirty();
        return tool;
    }

    /** The DIYNull behind a tool, with the tool stored in it again. A copied tool only loses its mark. */
    public static ItemStack toNull(MinecraftServer server, ItemStack stack) {
        ToolForm form = stack.get(ModComponents.TOOL_FORM.get());
        if (form == null) {
            return stack;
        }
        ItemStack tool = stack.copy();
        tool.remove(ModComponents.TOOL_FORM.get());
        DiyVault vault = DiyVaults.byId(server, form.vault());
        if (vault != null && !vault.isOut(form.token())) {
            return tool;
        }
        ItemStack diyNull = form.diyNull().create();
        if (vault == null) {
            // The saved contents are gone; at least keep this tool.
            vault = DiyVaults.open(server, diyNull);
            vault.setTool(0, tool);
        } else {
            vault.putBack(tool);
        }
        DiyVaults.save(server, diyNull, vault);
        return diyNull;
    }

    // ---- pick block ----

    /**
     * Pick block with a DIYNull or one of its tools in the main hand.
     *
     * @param pos the block, or null for the air
     */
    public static void pick(ServerPlayer player, @Nullable BlockPos pos, boolean includeData) {
        ItemStack held = player.getMainHandItem();
        boolean form = isForm(held);
        if (player.isSpectator() || player.containerMenu != player.inventoryMenu || !form && !(held.getItem() instanceof DiyNullItem)) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        if (pos == null) {
            if (form) {
                hold(player, toNull(server, held));
            }
            return;
        }
        if (!player.isWithinBlockInteractionRange(pos, 1.0D) || !player.level().isLoaded(pos)) {
            return;
        }
        ToolForm mark = held.get(ModComponents.TOOL_FORM.get());
        ItemStack diyNull = toNull(server, held);
        DiyVault vault = DiyVaults.open(server, diyNull);
        if (vault == null) {
            hold(player, diyNull);
            return;
        }
        BlockState state = player.level().getBlockState(pos);
        int slot = ToolMatch.find(vault, state);
        int current = mark == null ? -1 : vault.selected();
        // Without a tool for the block it stays what it is, and pick block does what it always does.
        int next = slot >= 0 ? slot : current;
        ItemStack result = next < 0 ? null : toTool(server, diyNull, next, next == current ? mark.token() : UUID.randomUUID());
        hold(player, result == null ? diyNull : result);
        if (slot < 0) {
            player.connection.handlePickItemFromBlock(new ServerboundPickItemFromBlockPacket(pos, includeData));
        }
    }

    private static void hold(ServerPlayer player, ItemStack stack) {
        player.stopUsingItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    }

    // ---- keeping the DIYNull safe ----

    /** A tool form is about to break: the DIYNull stays, without that tool. */
    public static void onBreak(ItemStack tool, @Nullable LivingEntity holder) {
        ToolForm form = tool.get(ModComponents.TOOL_FORM.get());
        if (form == null || holder == null || !(holder.level() instanceof ServerLevel level)) {
            return;
        }
        DiyVault vault = DiyVaults.byId(level.getServer(), form.vault());
        if (vault == null || !vault.isOut(form.token())) {
            return;
        }
        vault.putBack(ItemStack.EMPTY);
        ItemStack diyNull = form.diyNull().create();
        DiyVaults.save(level.getServer(), diyNull, vault);
        if (holder instanceof ServerPlayer player) {
            BROKEN.computeIfAbsent(player, key -> new ArrayList<>()).add(diyNull);
        } else {
            holder.spawnAtLocation(level, diyNull);
        }
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        giveBroken(player);
        for (Slot slot : player.containerMenu.slots) {
            // Result slots only show what would be made.
            if (!(slot.container instanceof Inventory) && isForm(slot.getItem()) && slot.mayPlace(slot.getItem())) {
                slot.set(toNull(player.level().getServer(), slot.getItem()));
            }
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            giveBroken(player);
        }
    }

    private static void giveBroken(ServerPlayer player) {
        List<ItemStack> broken = BROKEN.remove(player);
        if (broken == null) {
            return;
        }
        for (ItemStack diyNull : broken) {
            if (player.isAlive() && player.getMainHandItem().isEmpty()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, diyNull);
            } else if (!player.isAlive() || !player.getInventory().add(diyNull)) {
                player.drop(diyNull, false);
            }
            player.sendOverlayMessage(Component.translatable("nullexpansion.diy.message.broke"));
        }
    }

    public static void onItemEntity(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof ItemEntity dropped && isForm(dropped.getItem())) {
            dropped.setItem(toNull(level.getServer(), dropped.getItem()));
        }
    }
}
