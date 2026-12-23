package dev.deepdaddyttv.nullexpansion.dex;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.menu.VaultContainer;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A DexNull's screen: the list of stored mobs with the selected one's details, or its upgrades. */
public class DexMenu extends NullMenu {
    public enum View { MOBS, UPGRADES }

    // Menu buttons
    public static final int BUTTON_VIEW = 0;
    public static final int BUTTON_NET = 10;

    private static final int UPGRADE_SLOTS = DexUpgrade.values().length;

    private final View view;
    private final @Nullable NullPlace place;
    private final @Nullable DexVault vault;
    private final ContainerData data;
    private final int storageSlots;
    private int sentRevision = -1;

    // What the client was last told
    private List<MobView> mobs = List.of();
    private int selected = -1;

    public DexMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readEnum(View.class), DeepNullTier.byId(buffer.readVarInt()), buffer.readVarInt(), null, null, NullLayout.client());
    }

    private DexMenu(int containerId, Inventory inventory, View view, DeepNullTier tier, int lockedSlot, @Nullable NullPlace place,
                    @Nullable DexVault vault, NullLayout layout) {
        super(ModMenus.DEX_NULL.get(), containerId, inventory, tier, lockedSlot, layout);
        this.view = view;
        this.place = place;
        this.vault = vault;
        this.data = vault == null ? new SimpleContainerData(1) : new NetModeData();
        addDataSlots(data);
        if (view == View.UPGRADES) {
            int pitch = layout.pitch();
            int x = layout.storageX();
            Container upgrades = vault == null ? new SimpleContainer(UPGRADE_SLOTS) : new UpgradeContainer();
            for (DexUpgrade upgrade : DexUpgrade.values()) {
                addSlot(new UpgradeSlot(upgrades, upgrade, x + upgrade.ordinal() * pitch, layout.isLegacy() ? 20 : 18));
            }
            this.storageSlots = slots.size();
            addPlayerSlots(inventory, inventoryY());
        } else {
            this.storageSlots = 0;
        }
    }

    public static void open(ServerPlayer player, NullPlace place, View view) {
        ItemStack stack = place.stack();
        DexVault vault = DexVaults.open(player.level().getServer(), stack);
        if (vault == null) {
            return;
        }
        place.changed();
        DeepNullTier tier = ((DexNullItem) stack.getItem()).tier();
        player.openMenu(new SimpleMenuProvider((containerId, inventory, ignored) ->
                new DexMenu(containerId, inventory, view, tier, place.lockedSlot(), place, vault, NullLayout.LEGACY), stack.getHoverName()), buffer -> {
            buffer.writeEnum(view);
            buffer.writeVarInt(tier.ordinalId());
            buffer.writeVarInt(place.lockedSlot());
        });
    }

    // ---- layout ----

    public int inventoryY() {
        return (layout().isLegacy() ? 20 : 18) + layout().pitch() + 12;
    }

    // ---- state ----

    public View view() {
        return view;
    }

    public NetMode netMode() {
        return NetMode.values()[Math.floorMod(data.get(0), NetMode.values().length)];
    }

    public List<MobView> mobs() {
        return mobs;
    }

    public @Nullable MobView selected() {
        for (MobView mob : mobs) {
            if (mob.id() == selected) {
                return mob;
            }
        }
        return null;
    }

    /** Client side: takes the server's list. */
    public void receive(List<MobView> newMobs, int newSelected) {
        mobs = newMobs;
        selected = newSelected;
    }

    private void save() {
        if (vault != null && holdsThisVault() && DexVaults.save(player.level().getServer(), place.stack(), vault)) {
            place.changed();
        }
    }

    private boolean holdsThisVault() {
        DexLink link = place == null ? null : place.stack().get(ModComponents.DEX_LINK.get());
        return vault != null && link != null && link.id().equals(vault.id());
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (view == View.MOBS && vault != null && player instanceof ServerPlayer serverPlayer && sentRevision != vault.revision()) {
            sentRevision = vault.revision();
            List<MobView> views = vault.mobs().stream().map(mob -> Mobs.view(serverPlayer.level(), mob)).toList();
            StoredMob current = vault.selected();
            mobs = views;
            selected = current == null ? -1 : current.id();
            if (serverPlayer.connection != null && !serverPlayer.isFakePlayer()) {
                PacketDistributor.sendToPlayer(serverPlayer, new ModPayloads.MobList(containerId, selected, views));
            }
        }
    }

    // ---- actions ----

    public void select(int entry) {
        if (vault != null) {
            vault.select(entry);
            save();
        } else {
            selected = entry;
        }
    }

    /** Lets one out next to the player, with the screen still open. */
    public void release(ServerPlayer releaser, int entry) {
        StoredMob mob = vault == null ? null : vault.mob(entry);
        if (mob == null || releaser.isSpectator()) {
            return;
        }
        releaser.sendOverlayMessage(DexNullItem.release(releaser, place.stack(), vault, tier(), mob, MobTransfer.inFrontOf(releaser)));
        place.changed();
    }

    @Override
    public boolean clickMenuButton(Player clicker, int button) {
        if (!(clicker instanceof ServerPlayer serverPlayer) || vault == null) {
            return false;
        }
        if (button >= BUTTON_VIEW && button < BUTTON_VIEW + View.values().length) {
            open(serverPlayer, place, View.values()[button - BUTTON_VIEW]);
            return true;
        }
        if (button == BUTTON_NET && vault.has(DexUpgrade.NET)) {
            vault.setNetMode(vault.netMode().next());
            save();
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index < storageSlots ? moveItemStackTo(stack, storageSlots, slots.size(), false) : moveItemStackTo(stack, 0, storageSlots, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY, original);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public void removed(Player closer) {
        super.removed(closer);
        save();
    }

    @Override
    public boolean stillValid(Player user) {
        return vault == null || user.isAlive() && holdsThisVault() && place.reachable(user);
    }

    private final class NetModeData implements ContainerData {
        @Override
        public int get(int index) {
            return vault.netMode().ordinal();
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 1;
        }
    }

    public static final class UpgradeSlot extends Slot {
        private final DexUpgrade upgrade;

        private UpgradeSlot(Container container, DexUpgrade upgrade, int x, int y) {
            super(container, upgrade.ordinal(), x, y);
            this.upgrade = upgrade;
        }

        public DexUpgrade upgrade() {
            return upgrade;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return upgrade.matches(stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    private final class UpgradeContainer extends VaultContainer {
        private UpgradeContainer() {
            super(UPGRADE_SLOTS, DexMenu.this::save);
        }

        @Override
        public ItemStack getItem(int slot) {
            return vault.upgrade(DexUpgrade.values()[slot]);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            vault.setUpgrade(DexUpgrade.values()[slot], stack);
            setChanged();
        }
    }
}
