package dev.deepdaddyttv.nullexpansion.menu;

import net.fabricmc.fabric.api.entity.FakePlayer;
import dev.deepdaddyttv.deepnullreforged.block.DockFace;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.controller.ControllerMenu;
import dev.deepdaddyttv.deepnullreforged.controller.NullControllerBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullInventory;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.deepnullreforged.network.DeepNullPayloads;
import dev.deepdaddyttv.nullexpansion.diy.DiyNullItem;
import dev.deepdaddyttv.nullexpansion.drip.DripNullItem;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import dev.deepdaddyttv.nullexpansion.upgrade.UpgradableNull;
import dev.deepdaddyttv.nullexpansion.upgrade.Upgrades;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/** A screen of a carried or docked Null. A carried one can't leave its inventory slot while the screen is open. */
public abstract class NullMenu extends AbstractContainerMenu {
    /** What the player can do on every Null's screen, apart from what is on it. */
    public enum Action { OPEN, OPEN_UPGRADES, BACK, SIDE, SIDE_BACK, ACCESS, UNLINK, CHARGING }

    /**
     * What the client is told about the Null itself.
     *
     * @param dock       the dock it is in, if it is in one
     * @param controller the Null Controller the screen was opened from
     * @param upgrades   a bit for each installed upgrade
     * @param capacity   the most energy it stores, 0 without an Energy Upgrade
     * @param charging   whether it charges what is inside, or empty when it has nothing to charge or no Energy Upgrade
     * @param glass      the colour of its glass, or -1 when it has the usual one
     */
    public record Info(Optional<BlockPos> dock, Optional<BlockPos> controller, int upgrades, int energy, int capacity, Optional<Boolean> charging, int glass) {
        private static final Info NONE = new Info(Optional.empty(), Optional.empty(), 0, 0, 0, Optional.empty(), -1);
        public static final StreamCodec<ByteBuf, Info> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC.apply(ByteBufCodecs::optional), Info::dock,
                BlockPos.STREAM_CODEC.apply(ByteBufCodecs::optional), Info::controller,
                ByteBufCodecs.VAR_INT, Info::upgrades,
                ByteBufCodecs.VAR_INT, Info::energy,
                ByteBufCodecs.VAR_INT, Info::capacity,
                ByteBufCodecs.BOOL.apply(ByteBufCodecs::optional), Info::charging,
                ByteBufCodecs.VAR_INT, Info::glass,
                Info::new);
    }

    private static final int BUTTON_BITS = 10;
    private static final int SUBJECTS = 0xFFFFF;

    protected final Player player;
    /** Where the Null is; only the server knows. */
    protected final @Nullable NullPlace place;
    private @Nullable Info info;
    private final DeepNullTier tier;
    private final int lockedSlot;
    private final NullLayout layout;

    /**
     * What the buttons change, such as the selected item, as a number both sides know. Players with the same docked Null
     * open share the selection, so a click also tells the server what the player saw.
     */
    protected int subject() {
        return 0;
    }

    /** The number to send for a button that only counts for what is shown right now. */
    public final int on(int button) {
        return button | (subject() & SUBJECTS) << BUTTON_BITS;
    }

    protected static int button(int sent) {
        return sent & (1 << BUTTON_BITS) - 1;
    }

    /** Whether the player saw what the server has now. */
    protected final boolean isCurrent(int sent) {
        return sent >>> BUTTON_BITS == (subject() & SUBJECTS);
    }

    protected NullMenu(MenuType<?> type, int containerId, Inventory inventory, DeepNullTier tier, int lockedSlot, @Nullable NullPlace place, NullLayout layout) {
        super(type, containerId);
        this.player = inventory.player;
        this.place = place;
        this.tier = tier;
        this.lockedSlot = lockedSlot;
        this.layout = layout;
    }

    public NullLayout layout() {
        return layout;
    }

    public DeepNullTier tier() {
        return tier;
    }

    /** The player inventory slot of a carried Null, or -1. */
    protected int lockedSlot() {
        return lockedSlot;
    }

    // ---- the Null itself ----

    public Info info() {
        return info == null ? Info.NONE : info;
    }

    public void receiveInfo(Info told) {
        info = told;
    }

    /** Whether an upgrade is installed. */
    public boolean has(NullUpgrade upgrade) {
        return ((place == null ? info() : currentInfo()).upgrades() & 1 << upgrade.ordinal()) != 0;
    }

    /** Whether pipes, hoppers or cables have any use for it in a dock. */
    public boolean usesDockSides() {
        return true;
    }

    /** A DripNull and a DIYNull only take energy there, so they need a tier with the Energy Upgrade. */
    protected static boolean usesDockSides(Item item) {
        return !(item instanceof DripNullItem || item instanceof DiyNullItem) || ((UpgradableNull) item).supports(NullUpgrade.ENERGY);
    }

    private Info currentInfo() {
        Optional<BlockPos> dock = Optional.empty();
        Optional<BlockPos> controller = Optional.empty();
        if (place instanceof NullPlace.Docked docked) {
            dock = Optional.of(docked.dock().getBlockPos());
            controller = Optional.ofNullable(docked.controllerPos());
        }
        int installed = 0;
        int energy = 0;
        int capacity = 0;
        Optional<Boolean> charging = Optional.empty();
        ItemStack stack = place.stack();
        if (stack.getItem() instanceof UpgradableNull item) {
            MinecraftServer server = player.level().getServer();
            for (NullUpgrade upgrade : item.upgradeSlots()) {
                if (!item.upgrade(server, stack, upgrade).isEmpty()) {
                    installed |= 1 << upgrade.ordinal();
                }
            }
            Upgrades upgrades = item.upgrades(server, stack, false);
            if (upgrades != null) {
                capacity = item.energyCapacity(upgrades);
                energy = Math.min(capacity, upgrades.energy());
                charging = item.chargesContents() && capacity > 0 ? Optional.of(upgrades.charging()) : charging;
            }
        }
        return new Info(dock, controller, installed, energy, capacity, charging, DeepNullInventory.getGlassOverride(stack));
    }

    /** Tells the client about the Null when that changed. */
    private void sendInfo() {
        if (place == null) {
            return;
        }
        Info now = currentInfo();
        if (!now.equals(info)) {
            info = now;
            if (player instanceof ServerPlayer serverPlayer && serverPlayer.connection != null && !(serverPlayer instanceof FakePlayer)) {
                ServerPlayNetworking.send(serverPlayer, new ModPayloads.NullInfo(containerId, now));
            }
        }
    }

    @Override
    public void sendAllDataToRemote() {
        super.sendAllDataToRemote();
        sendInfo();
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        sendInfo();
    }

    /** Does what a side tab, a dock popup or the Back button asks for. */
    public void act(ServerPlayer user, Action action, int value) {
        if (place == null || user.isSpectator() || !stillValid(user)) {
            return;
        }
        if (action == Action.OPEN || action == Action.OPEN_UPGRADES) {
            if (place.stack().getItem() instanceof UpgradableNull item) {
                if (action == Action.OPEN) {
                    item.open(user, place);
                } else if (!item.shownUpgrades().isEmpty()) {
                    UpgradeMenu.open(user, place);
                }
            }
        } else if (action == Action.CHARGING) {
            ItemStack stack = place.stack();
            MinecraftServer server = user.level().getServer();
            if (currentInfo().charging().isPresent() && stack.getItem() instanceof UpgradableNull item) {
                item.upgrades(server, stack, true).setCharging(value != 0);
                item.upgradesChanged(server, stack);
                place.changed();
            }
        } else if (place instanceof NullPlace.Docked(DeepNullDockBlockEntity dock, BlockPos controllerPos)) {
            switch (action) {
                case BACK -> {
                    if (controllerPos != null && user.level().getBlockEntity(controllerPos) instanceof NullControllerBlockEntity controller
                            && controller.canUse(user.getUUID()) && user.distanceToSqr(Vec3.atCenterOf(controllerPos)) <= 64.0D) {
                        ControllerMenu.open(user, controller);
                    }
                }
                case SIDE, SIDE_BACK -> {
                    if (usesDockSides() && value >= 0 && value < DockFace.values().length) {
                        dock.cycleSideMode(DockFace.byId(value), action == Action.SIDE);
                    }
                }
                case ACCESS -> DeepNullPayloads.applyDockAccess(dock, user, DeepNullPayloads.MenuDockAccessPayload.SET_ACCESS, value);
                case UNLINK -> DeepNullPayloads.applyDockAccess(dock, user, DeepNullPayloads.MenuDockAccessPayload.UNLINK, 0);
                default -> {
                }
            }
        }
    }

    // ---- slots ----

    /** Adds the player's inventory and hotbar, in that order. */
    protected void addPlayerSlots(Inventory inventory, int y) {
        addPlayerSlots(inventory, layout.storageX(), y);
    }

    protected void addPlayerSlots(Inventory inventory, int x, int y) {
        int pitch = layout.pitch();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new PlayerSlot(inventory, 9 + row * 9 + column, x + column * pitch, y + row * pitch));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new PlayerSlot(inventory, column, x + column * pitch, y + 3 * pitch + 4));
        }
    }

    /** Client side: a view without slots can hide them. */
    protected boolean showsSlots() {
        return true;
    }

    @Override
    public void clicked(int slotIndex, int button, ContainerInput input, Player clicker) {
        if (input == ContainerInput.SWAP && button == lockedSlot) {
            return;
        }
        super.clicked(slotIndex, button, input, clicker);
    }

    private final class PlayerSlot extends Slot {
        private PlayerSlot(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y, index < 9 ? Section.HOTBAR : Section.INVENTORY);
        }

        @Override
        public boolean isActive() {
            return showsSlots();
        }

        @Override
        public boolean mayPickup(Player user) {
            return getContainerSlot() != lockedSlot;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return getContainerSlot() != lockedSlot;
        }
    }
}
