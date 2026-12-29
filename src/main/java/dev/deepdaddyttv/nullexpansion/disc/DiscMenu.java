package dev.deepdaddyttv.nullexpansion.disc;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.MenuOpening;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import dev.deepdaddyttv.nullexpansion.shelf.Shelf;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import dev.deepdaddyttv.nullexpansion.shelf.SplitMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.SimpleMenuProvider;
import org.jetbrains.annotations.Nullable;

/** A DiscNull's screen: its discs, and the controls of its music. */
public class DiscMenu extends SplitMenu {
    public static final int BUTTON_REOPEN = 0;
    public static final int BUTTON_PLAY = 1;
    public static final int BUTTON_PREVIOUS = 2;
    public static final int BUTTON_NEXT = 3;
    public static final int BUTTON_SHUFFLE = 4;
    public static final int BUTTON_REPEAT = 5;
    public static final int BUTTON_HEARD = 6;

    private final boolean docked;
    private final ContainerData data;

    public DiscMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, DeepNullTier.byId(buffer.readVarInt()), buffer.readVarInt(), buffer.readBoolean(), null, null, NullLayout.client());
    }

    private DiscMenu(int containerId, Inventory inventory, DeepNullTier tier, int lockedSlot, boolean docked, @Nullable NullPlace place, @Nullable ShelfVault vault, NullLayout layout) {
        super(ModMenus.DISC_NULL.get(), containerId, inventory, tier, lockedSlot, place, vault, layout);
        this.docked = docked;
        this.data = vault == null ? new SimpleContainerData(4) : new PlayerData();
        addDataSlots(data);
    }

    static void open(ServerPlayer player, NullPlace place) {
        ItemStack stack = place.stack();
        if (!(stack.getItem() instanceof DiscNullItem item)) {
            return;
        }
        ShelfVault vault = ShelfVaults.open(player.level().getServer(), stack);
        place.changed();
        boolean docked = place instanceof NullPlace.Docked;
        MenuOpening.open(player, new SimpleMenuProvider((containerId, inventory, ignored) ->
                new DiscMenu(containerId, inventory, item.tier(), place.lockedSlot(), docked, place, vault, NullLayout.LEGACY), stack.getHoverName()), buffer -> {
            buffer.writeVarInt(item.tier().ordinalId());
            buffer.writeVarInt(place.lockedSlot());
            buffer.writeBoolean(docked);
        });
    }

    private final class PlayerData implements ContainerData {
        @Override
        public int get(int index) {
            DiscPlayback playback = DiscPlayback.of(vault);
            return switch (index) {
                case 0 -> vault.discs().shuffle() ? 1 : 0;
                case 1 -> vault.discs().repeat() ? 1 : 0;
                case 2 -> vault.discs().everyone() ? 1 : 0;
                default -> playback == null ? 0 : playback.progress();
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 4;
        }
    }

    public boolean docked() {
        return docked;
    }

    public DiscSettings settings() {
        return new DiscSettings(data.get(0) != 0, data.get(1) != 0, data.get(2) != 0);
    }

    /** How far the song is, from 0 to 1000. */
    public int progress() {
        return data.get(3);
    }

    /** The client learns which disc plays from its note. */
    @Override
    protected int note(Shelf.Entry entry) {
        return DiscPlayback.isPlaying(vault, entry) ? 1 : 0;
    }

    private DiscPlayback.Source source() {
        return place instanceof NullPlace.Docked(var dock, var ignored) ? DiscPlayback.Source.docked((ServerLevel) dock.getLevel(), dock.getBlockPos())
                : DiscPlayback.Source.carried((ServerPlayer) player);
    }

    @Override
    public boolean clickMenuButton(Player clicker, int sent) {
        if (!(clicker instanceof ServerPlayer serverPlayer) || vault == null || serverPlayer.isSpectator() || !stillValid(clicker)) {
            return false;
        }
        DiscSettings settings = vault.discs();
        int button = button(sent);
        switch (button) {
            case BUTTON_REOPEN -> {
                open(serverPlayer, place);
                return true;
            }
            case BUTTON_PLAY -> {
                Shelf.Entry selected = vault.selected();
                if (selected == null || !isCurrent(sent)) {
                    return false;
                }
                DiscNullItem.playOrStop(vault, selected, source());
            }
            case BUTTON_PREVIOUS, BUTTON_NEXT -> DiscPlayback.skip(vault, button == BUTTON_NEXT);
            case BUTTON_SHUFFLE -> vault.setDiscs(settings.withShuffle(!settings.shuffle()));
            case BUTTON_REPEAT -> vault.setDiscs(settings.withRepeat(!settings.repeat()));
            case BUTTON_HEARD -> {
                if (docked) {
                    return false;
                }
                vault.setDiscs(settings.withEveryone(!settings.everyone()));
                DiscPlayback playback = DiscPlayback.of(vault);
                if (playback != null) {
                    playback.updateListeners(vault);
                }
            }
            default -> {
                return false;
            }
        }
        save();
        return true;
    }
}
