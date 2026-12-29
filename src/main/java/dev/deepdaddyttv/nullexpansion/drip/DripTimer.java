package dev.deepdaddyttv.nullexpansion.drip;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The five-second wait before gear changes. Moving, letting go, closing the screen or
 * another player choosing something else in the same docked DripNull cancels it. */
public final class DripTimer {
    public static final int TICKS = 100;
    private static final double MAX_MOVE_SQUARED = 0.04D;

    private record Pending(UUID vault, int selected, int worn, boolean held, Vec3 start, int[] ticksLeft) {
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private DripTimer() {
    }

    /** Starts the wait. {@code held} when the player is holding use, rather than pressing the screen's button. */
    public static void start(ServerPlayer player, DripVault vault, boolean held) {
        PENDING.put(player.getUUID(), new Pending(vault.id(), vault.selected(), vault.worn(), held, player.position(), new int[]{TICKS}));
    }

    public static boolean cancel(Player player) {
        return PENDING.remove(player.getUUID()) != null;
    }

    /** Seconds left for the screen's button, or 0 when nothing is waiting. */
    public static int secondsLeft(Player player) {
        Pending pending = PENDING.get(player.getUUID());
        return pending == null ? 0 : Math.max(1, (pending.ticksLeft[0] + 19) / 20);
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && PENDING.containsKey(player.getUUID())) {
            tick(player);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        cancel(event.getEntity());
    }

    static void tick(ServerPlayer player) {
        Pending pending = PENDING.get(player.getUUID());
        ItemStack stack = pending.held ? player.getUseItem()
                : player.containerMenu instanceof DripMenu menu ? menu.nullStack() : ItemStack.EMPTY;
        DripVault vault = player.isAlive() ? DripVaults.open(player, stack) : null;
        if (vault == null || !vault.id().equals(pending.vault) || vault.selected() != pending.selected || vault.worn() != pending.worn
                || player.position().distanceToSqr(pending.start) > MAX_MOVE_SQUARED) {
            cancel(player);
            if (pending.held) {
                player.stopUsingItem();
            }
            player.displayClientMessage(Component.translatable("nullexpansion.drip.cancelled"), true);
            return;
        }
        if (--pending.ticksLeft[0] > 0) {
            if (pending.held && pending.ticksLeft[0] % 10 == 9) {
                Component name = DripLink.displayName(vault.selected(), vault.loadout(vault.selected()).name());
                player.displayClientMessage(Component.translatable(vault.worn() == vault.selected()
                        ? "nullexpansion.drip.taking_off" : "nullexpansion.drip.putting_on", name, secondsLeft(player)), true);
            }
            return;
        }
        cancel(player);
        DripSwap.Result result = DripSwap.toggleSelected(player, vault);
        DripVaults.save(player, stack, vault);
        if (pending.held) {
            player.stopUsingItem();
        }
        player.displayClientMessage(result.message(), true);
    }
}
