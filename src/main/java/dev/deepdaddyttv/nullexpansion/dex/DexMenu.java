package dev.deepdaddyttv.nullexpansion.dex;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.menu.MenuOpening;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import java.util.List;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** A DexNull's screen: the list of stored mobs with the selected one's details. */
public class DexMenu extends NullMenu {
    public static final int BUTTON_REOPEN = 0;

    /** What the Farm and Duplicator Upgrades do with the selected mob. */
    public enum Work { NONE, FARMING, COPYING, UNDOCKED, NO_ENERGY, NO_XP, NO_ROOM }

    private final @Nullable DexVault vault;
    private final ContainerData data;
    private int ticks;
    private int sentRevision = -1;

    // What the client was last told
    private List<MobView> mobs = List.of();
    private int selected = -1;

    public DexMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, DeepNullTier.byId(buffer.readVarInt()), buffer.readVarInt(), null, null, NullLayout.client());
    }

    private DexMenu(int containerId, Inventory inventory, DeepNullTier tier, int lockedSlot, @Nullable NullPlace place,
                    @Nullable DexVault vault, NullLayout layout) {
        super(ModMenus.DEX_NULL.get(), containerId, inventory, tier, lockedSlot, place, layout);
        this.vault = vault;
        this.data = new SimpleContainerData(2);
        addDataSlots(data);
    }

    public static void open(ServerPlayer player, NullPlace place) {
        ItemStack stack = place.stack();
        DexVault vault = DexVaults.open(player.level().getServer(), stack);
        if (vault == null) {
            return;
        }
        place.changed();
        DeepNullTier tier = ((DexNullItem) stack.getItem()).tier();
        MenuOpening.open(player, new SimpleMenuProvider((containerId, inventory, ignored) ->
                new DexMenu(containerId, inventory, tier, place.lockedSlot(), place, vault, NullLayout.LEGACY), stack.getHoverName()), buffer -> {
            buffer.writeVarInt(tier.ordinalId());
            buffer.writeVarInt(place.lockedSlot());
        });
    }

    // ---- state ----

    public Work work() {
        return Work.values()[Math.floorMod(data.get(0), Work.values().length)];
    }

    /** Mobs farmed or copied in a second. */
    public int speed() {
        return data.get(1);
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
        if (vault != null && ticks++ % 10 == 0) {
            data.set(0, DexWork.work(vault, (DexNullItem) place.stack().getItem(), place).ordinal());
            data.set(1, (work() == Work.COPYING ? NullExpansionConfig.DEX_DUPLICATOR_SPEED : NullExpansionConfig.DEX_FARM_SPEED).ofOrNone(tier()));
        }
        super.broadcastChanges();
        if (vault != null && player instanceof ServerPlayer serverPlayer && sentRevision != vault.revision()) {
            sentRevision = vault.revision();
            List<MobView> views = vault.mobs().stream().map(mob -> Mobs.view(serverPlayer.level(), mob)).toList();
            StoredMob current = vault.selected();
            mobs = views;
            selected = current == null ? -1 : current.id();
            if (serverPlayer.connection != null && !(serverPlayer instanceof FakePlayer)) {
                ServerPlayNetworking.send(serverPlayer, new ModPayloads.MobList(containerId, selected, views));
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

    /** How many of a kind Farm leaves, or Duplicator makes; 0 turns it off. */
    public void setAmount(int entry, boolean copies, int amount) {
        StoredMob mob = vault == null ? null : vault.mob(entry);
        if (mob != null && !player.isSpectator()) {
            int kept = Math.clamp(amount, 0, 1_000_000_000);
            if (copies) {
                mob.setCopyUpTo(kept);
            } else {
                mob.setFarmAbove(kept);
            }
            vault.changed();
            save();
            ticks = 0;
        }
    }

    /** Lets one out next to the player, with the screen still open. */
    public void release(ServerPlayer releaser, int entry) {
        StoredMob mob = vault == null ? null : vault.mob(entry);
        if (mob == null || releaser.isSpectator()) {
            return;
        }
        releaser.displayClientMessage(DexNullItem.release(releaser, place.stack(), vault, tier(), mob, MobTransfer.inFrontOf(releaser), true), true);
        place.changed();
    }

    @Override
    public boolean clickMenuButton(Player clicker, int button) {
        if (!(clicker instanceof ServerPlayer serverPlayer) || vault == null) {
            return false;
        }
        if (button == BUTTON_REOPEN) {
            open(serverPlayer, place);
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        return ItemStack.EMPTY;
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
}
