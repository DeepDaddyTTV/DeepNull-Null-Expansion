package dev.deepdaddyttv.nullexpansion.drain;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModFluids;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.SimpleMenuProvider;
import org.jetbrains.annotations.Nullable;


public class DrainMenu extends NullMenu {
    /** The amounts the buttons move, by their place in the button IDs. The last one is everything. */
    public static final int[] LEVELS = {1, 10, 5, 100, Integer.MAX_VALUE};
    public static final int BUTTON_STORE = 10;
    public static final int BUTTON_TAKE = 20;
    public static final int BUTTON_COLLECT = 30;
    public static final int BUTTON_SPEND = 31;
    public static final int BUTTON_FILL = 32;
    public static final int BUTTON_REOPEN = 33;
    public static final int BUTTON_POUR = 34;
    private static final int BITS = 15;

    private final long capacity;
    private Drain shown = Drain.EMPTY;
    private int shownFluid = -1;

    public DrainMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, DeepNullTier.byId(buffer.readVarInt()), buffer.readVarInt(), buffer.readVarLong(), null, NullLayout.client());
    }

    private DrainMenu(int containerId, Inventory inventory, DeepNullTier tier, int lockedSlot, long capacity,
                      @Nullable NullPlace place, NullLayout layout) {
        super(ModMenus.DRAIN_NULL.get(), containerId, inventory, tier, lockedSlot, place, layout);
        this.capacity = capacity;
        addPlayerSlots(inventory, inventoryY());
        // A synced value carries 16 bits, one of them for the sign.
        for (int part = 0; part < 4; part++) {
            int shift = part * BITS;
            addDataSlot(new DataSlot() {
                @Override
                public int get() {
                    return (int) (drain().millibuckets() >> shift) & (1 << BITS) - 1;
                }

                @Override
                public void set(int value) {
                    long mask = (1L << BITS) - 1 << shift;
                    shown = shown.withMillibuckets(shown.millibuckets() & ~mask | (long) value << shift & mask);
                }
            });
        }
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return (drain().collect() ? 1 : 0) | (drain().spend() ? 2 : 0);
            }

            @Override
            public void set(int value) {
                shown = shown.withCollect((value & 1) != 0).withSpend((value & 2) != 0);
            }
        });
        // The config is the server's, so the client has to be told.
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return BuiltInRegistries.FLUID.getId(fluid());
            }

            @Override
            public void set(int value) {
                shownFluid = value;
            }
        });
    }

    static void open(ServerPlayer player, NullPlace place) {
        ItemStack stack = place.stack();
        if (!(stack.getItem() instanceof DrainNullItem item)) {
            return;
        }
        player.openMenu(new SimpleMenuProvider((containerId, inventory, ignored) ->
                new DrainMenu(containerId, inventory, item.tier(), place.lockedSlot(), item.capacity(), place, NullLayout.LEGACY),
                stack.getHoverName()), buffer -> {
            buffer.writeVarInt(item.tier().ordinalId());
            buffer.writeVarInt(place.lockedSlot());
            buffer.writeVarLong(item.capacity());
        });
    }

    public int inventoryY() {
        return layout().isLegacy() ? 127 : 122;
    }

    /** Its contents: the Null's own on the server, on the client what the server last said. */
    public Drain drain() {
        return place == null ? shown : Drain.of(place.stack());
    }

    /** The liquid XP it gives out, on the client what the server last said. */
    public Fluid fluid() {
        return place != null ? LiquidXp.output() : shownFluid < 0 ? ModFluids.LIQUID_XP.get() : BuiltInRegistries.FLUID.byId(shownFluid);
    }

    public long capacity() {
        return capacity;
    }

    @Override
    public boolean clickMenuButton(Player clicker, int button) {
        if (!(clicker instanceof ServerPlayer user) || place == null || user.isSpectator() || !stillValid(clicker)) {
            return false;
        }
        Drain drain = drain();
        if (button >= BUTTON_STORE && button < BUTTON_STORE + LEVELS.length) {
            return store(user, LEVELS[button - BUTTON_STORE]);
        } else if (button >= BUTTON_TAKE && button < BUTTON_TAKE + LEVELS.length) {
            return take(user, LEVELS[button - BUTTON_TAKE]);
        } else if (button == BUTTON_COLLECT) {
            change(drain.withCollect(!drain.collect()));
        } else if (button == BUTTON_SPEND) {
            change(drain.withSpend(!drain.spend()));
        } else if (button == BUTTON_FILL || button == BUTTON_POUR) {
            ItemStack stack = place.stack();
            DrainTank tank = new DrainTank(stack, () -> place.stack() == stack, place::changed);
            // As on a DampNull: a left click fills the container and a right click pours it in. A full one is poured either way.
            ItemStack changed = button == BUTTON_FILL ? LiquidXp.fill(getCarried(), tank) : null;
            if (changed == null) {
                changed = LiquidXp.empty(getCarried(), tank);
            }
            if (changed == null) {
                return false;
            }
            setCarried(ItemUtils.createFilledResult(getCarried(), user, changed, false));
        } else if (button == BUTTON_REOPEN) {
            open(user, place);
        } else {
            return false;
        }
        return true;
    }

    private void change(Drain drain) {
        drain.set(place.stack());
        place.changed();
    }

    /** Moves that many of the player's levels in. The part of a level on the player's bar stays as it is. */
    private boolean store(ServerPlayer user, int levels) {
        long owned = PlayerXp.points(user);
        long left = levels >= user.experienceLevel && (levels == Integer.MAX_VALUE || user.experienceLevel == 0) ? 0 : withLevel(user, Math.max(0, user.experienceLevel - levels));
        long moved = Math.min(owned - left, capacity - drain().points());
        if (moved <= 0) {
            return false;
        }
        PlayerXp.set(user, owned - moved);
        change(drain().plusPoints(moved));
        return true;
    }

    private boolean take(ServerPlayer user, int levels) {
        long owned = PlayerXp.points(user);
        long moved = levels == Integer.MAX_VALUE ? drain().points() : Math.min(drain().points(), withLevel(user, user.experienceLevel + levels) - owned);
        if (moved <= 0) {
            return false;
        }
        PlayerXp.set(user, owned + moved);
        change(drain().plusPoints(-moved));
        return true;
    }

    /** The player's points at another level, with the bar as full as it is now. */
    private static long withLevel(Player user, int level) {
        long needed = PlayerXp.pointsForLevel(level + 1) - PlayerXp.pointsForLevel(level);
        return PlayerXp.pointsForLevel(level) + Math.min(needed - 1, Math.round(user.experienceProgress * needed));
    }

    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player user) {
        return place == null || user.isAlive() && place.reachable(user) && place.stack().getItem() instanceof DrainNullItem item && item.tier() == tier();
    }
}
