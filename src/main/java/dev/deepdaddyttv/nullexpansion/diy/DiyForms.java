package dev.deepdaddyttv.nullexpansion.diy;

import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import dev.deepdaddyttv.nullexpansion.compat.ItemStackTemplate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Turns a DIYNull into its tools and back. A tool form only exists on a player: dropped or put in a container, it is the
 * DIYNull again, so using up the tool in an anvil or a recipe can't take the other tools with it. That has to happen
 * before anything in the world ticks: a furnace burns its fuel long before the player's own tick.
 */
public final class DiyForms {
    /** DIYNulls whose tool just broke. The hand is only cleared after the break, so they come back at the end of the tick. */
    private static final Map<ServerPlayer, List<ItemStack>> BROKEN = new WeakHashMap<>();

    /** Blocks a player just right-clicked with a tool form, which some of them store. */
    private static final Set<GlobalPos> CLICKED = new HashSet<>();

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
        if (!player.canInteractWithBlock(pos, 1.0D) || !player.level().isLoaded(pos)) {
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
            pickItem(player, pos, state);
        }
    }

    /** What Minecraft's own pick block does, which the client has left to the server here. */
    private static void pickItem(ServerPlayer player, BlockPos pos, BlockState state) {
        ItemStack wanted = state.getCloneItemStack(new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false), player.serverLevel(), pos, player);
        Inventory inventory = player.getInventory();
        int slot = wanted.isEmpty() ? -1 : inventory.findSlotMatchingItem(wanted);
        if (wanted.isEmpty() || slot < 0 && !player.getAbilities().instabuild) {
            return;
        }
        if (player.getAbilities().instabuild) {
            inventory.setPickedItem(wanted);
        } else if (Inventory.isHotbarSlot(slot)) {
            inventory.selected = slot;
        } else {
            inventory.pickSlot(slot);
        }
        player.connection.send(new ClientboundSetCarriedItemPacket(inventory.selected));
        player.inventoryMenu.broadcastChanges();
    }

    private static void hold(ServerPlayer player, ItemStack stack) {
        player.stopUsingItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    }

    // ---- keeping the DIYNull safe ----

    /** A tool form is about to break: the DIYNull stays, without that tool. */
    public static void onBreak(ItemStack tool, @Nullable LivingEntity holder) {
        ToolForm form = tool.get(ModComponents.TOOL_FORM.get());
        if (form == null) {
            return;
        }
        if (holder == null) {
            holder = carrier(tool);
        }
        if (holder == null || !(holder.level() instanceof ServerLevel level)) {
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
            holder.spawnAtLocation(diyNull);
        }
    }

    /** Some mods wear out a tool without saying who holds it. */
    private static @Nullable ServerPlayer carrier(ItemStack tool) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !server.isSameThread()) {
            return null;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                if (player.getInventory().getItem(slot) == tool) {
                    return player;
                }
            }
        }
        return null;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            giveBroken(player);
            returnFrom(player.containerMenu);
            DiyNullItem.chargeForm(player);
        }
    }

    /** Runs after the players' clicks and before any block of the world ticks. */
    public static void onServerTick(ServerTickEvent.Pre event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            returnFrom(player.containerMenu);
        }
        if (!CLICKED.isEmpty()) {
            List<GlobalPos> clicked = List.copyOf(CLICKED);
            CLICKED.clear();
            clicked.forEach(pos -> returnFrom(event.getServer(), pos));
        }
    }

    /** Turns tool forms in a menu's own slots back. Called whenever the server sends a menu's changes, so also between two clicks. */
    public static void returnFrom(AbstractContainerMenu menu) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !server.isSameThread()) {
            return;
        }
        for (Slot slot : menu.slots) {
            // Result slots only show what would be made.
            if (!(slot.container instanceof Inventory) && isForm(slot.getItem()) && slot.mayPlace(slot.getItem())) {
                slot.set(toNull(server, slot.getItem()));
            }
        }
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel() instanceof ServerLevel level && isForm(event.getItemStack())) {
            CLICKED.add(GlobalPos.of(level.dimension(), event.getPos().immutable()));
        }
    }

    /** Turns back a tool form that a block took from a player's hand, such as a decorated pot or a mod's machine. */
    private static void returnFrom(MinecraftServer server, GlobalPos clicked) {
        ServerLevel level = server.getLevel(clicked.dimension());
        BlockPos pos = clicked.pos();
        if (level == null || !level.isLoaded(pos)) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof Container container) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                if (isForm(container.getItem(slot))) {
                    container.setItem(slot, toNull(server, container.getItem(slot)));
                }
            }
            return;
        }
        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        for (int slot = 0; items != null && slot < items.getSlots(); slot++) {
            if (!isForm(items.getStackInSlot(slot))) {
                continue;
            }
            ItemStack stored = items.extractItem(slot, 1, false);
            if (stored.isEmpty()) {
                continue;
            }
            ItemStack left = items.insertItem(slot, toNull(server, stored), false);
            if (!left.isEmpty()) {
                Block.popResource(level, pos.above(), left);
            }
        }
    }

    /** A wooden tool is fuel, but the DIYNull behind it is not. This also covers fuel burners that take it from the hand or a pipe. */
    public static void onBurnTime(FurnaceFuelBurnTimeEvent event) {
        if (isForm(event.getItemStack())) {
            event.setBurnTime(0);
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
            player.displayClientMessage(Component.translatable("nullexpansion.diy.message.broke"), true);
        }
    }

    public static void onItemEntity(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof ItemEntity dropped && isForm(dropped.getItem())) {
            dropped.setItem(toNull(level.getServer(), dropped.getItem()));
        }
    }
}
