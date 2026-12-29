package dev.deepdaddyttv.nullexpansion.shelf;

import net.fabricmc.fabric.api.entity.FakePlayer;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The screen of a Null with a list. The list isn't made of slots: the server sends it, then only what changes. */
public abstract class ShelfMenu extends NullMenu {
    public enum Click {
        /** Takes a stack in the hand, or puts what the hand holds in. */
        PICKUP,
        /** The same with one item, or half a stack. */
        PICKUP_HALF,
        /** Moves a stack to the player's inventory. */
        QUICK_MOVE,
        SELECT,
        /** One level more or less of an enchantment for a new book. */
        RAISE,
        LOWER
    }

    /** Keeps a full list of 4,096 kinds well below the size limit of one message. */
    private static final int VIEWS_PER_MESSAGE = 256;

    protected final @Nullable ShelfVault vault;
    private record Sent(int count, int note) {
    }

    private final Map<Integer, Sent> sent = new HashMap<>();
    private int sentRevision = -1;

    // What the client was last told
    private final Map<Integer, ShelfView> views = new LinkedHashMap<>();
    private int selected = -1;
    private int revision;

    protected ShelfMenu(MenuType<?> type, int containerId, Inventory inventory, DeepNullTier tier, int lockedSlot, @Nullable NullPlace place,
                        @Nullable ShelfVault vault, NullLayout layout) {
        super(type, containerId, inventory, tier, lockedSlot, place, layout);
        this.vault = vault;
    }

    /** Whether the list is on this view of the menu, so that the client needs it. */
    protected abstract boolean showsList();

    /** A number the client is told with each kind, for menus that need one. */
    protected int note(Shelf.Entry entry) {
        return 0;
    }

    private ShelfNullItem item() {
        return (ShelfNullItem) place.stack().getItem();
    }

    // ---- state ----

    public Collection<ShelfView> views() {
        return views.values();
    }

    public @Nullable ShelfView selected() {
        return views.get(selected);
    }

    /** The selected kind. */
    @Override
    protected int subject() {
        if (vault == null) {
            return selected + 1;
        }
        Shelf.Entry entry = vault.selected();
        return entry == null ? 0 : entry.id() + 1;
    }

    public int total() {
        return views.values().stream().mapToInt(ShelfView::count).sum();
    }

    /** Goes up when the client's list changes. */
    public int revision() {
        return revision;
    }

    /** Client side: takes the server's changes. */
    public void receive(boolean first, int newSelected, List<ShelfView> changes) {
        if (first) {
            views.clear();
        }
        for (ShelfView view : changes) {
            if (view.count() > 0) {
                views.put(view.id(), view);
            } else {
                views.remove(view.id());
            }
        }
        selected = newSelected;
        revision++;
    }

    protected void save() {
        if (vault != null && holdsThisVault() && ShelfVaults.save(player.level().getServer(), place.stack(), vault)) {
            place.changed();
        }
    }

    private boolean holdsThisVault() {
        ShelfLink link = place == null ? null : place.stack().get(ModComponents.SHELF_LINK.get());
        return vault != null && link != null && link.id().equals(vault.id());
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (vault == null || !showsList() || sentRevision == vault.shelf().revision() || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        boolean first = sentRevision == -1;
        sentRevision = vault.shelf().revision();
        List<ShelfView> changes = new ArrayList<>();
        Map<Integer, Sent> gone = new HashMap<>(sent);
        for (Shelf.Entry entry : vault.shelf().entries()) {
            gone.remove(entry.id());
            Sent now = new Sent(entry.count(), note(entry));
            if (!now.equals(sent.put(entry.id(), now))) {
                changes.add(new ShelfView(entry.id(), entry.item().toStack(1), now.count, now.note));
            }
        }
        gone.keySet().forEach(id -> {
            sent.remove(id);
            changes.add(new ShelfView(id, ItemStack.EMPTY, 0, 0));
        });
        Shelf.Entry current = vault.selected();
        int selectedId = current == null ? -1 : current.id();
        for (int from = 0; from == 0 || from < changes.size(); from += VIEWS_PER_MESSAGE) {
            var message = new ModPayloads.ShelfList(containerId, first && from == 0, selectedId,
                    changes.subList(from, Math.min(changes.size(), from + VIEWS_PER_MESSAGE)));
            receive(message.first(), message.selected(), message.changes());
            if (serverPlayer.connection != null && !(serverPlayer instanceof FakePlayer)) {
                ServerPlayNetworking.send(serverPlayer, message);
            }
        }
    }

    // ---- actions ----

    /** A click on the list; entry is -1 for an empty place in it. */
    public void click(int entryId, Click click) {
        if (vault == null || !showsList() || player.isSpectator() || !holdsThisVault()) {
            return;
        }
        Shelf.Entry entry = vault.shelf().entry(entryId);
        if (click == Click.SELECT) {
            vault.select(entryId);
        } else if (click == Click.QUICK_MOVE) {
            if (entry != null) {
                quickTake(entry);
            }
        } else if (!getCarried().isEmpty()) {
            ItemStack carried = getCarried();
            if (item().store(vault, carried, click == Click.PICKUP ? carried.getCount() : 1)) {
                setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
            }
        } else if (entry != null) {
            int stack = Math.min(entry.count(), entry.item().toStack().getMaxStackSize());
            int taken = vault.shelf().remove(entry.item(), click == Click.PICKUP ? stack : (stack + 1) / 2);
            setCarried(entry.item().toStack(taken));
        }
        save();
    }

    /** Moves as much of a stack as fits to the player's inventory. */
    protected void quickTake(Shelf.Entry entry) {
        int wanted = Math.min(entry.count(), entry.item().toStack().getMaxStackSize());
        ItemStack stack = entry.item().toStack(wanted);
        moveItemStackTo(stack, playerSlotsStart(), slots.size(), true);
        vault.shelf().remove(entry.item(), wanted - stack.getCount());
    }

    /** Index of the first slot of the player's inventory in this menu. */
    protected int playerSlotsStart() {
        return 0;
    }

    /** Shift-click in the player's inventory puts the stack in the list. */
    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        if (vault != null && showsList() && index >= playerSlotsStart() && holdsThisVault()) {
            var slot = slots.get(index);
            if (slot.mayPickup(mover) && item().store(vault, slot.getItem(), slot.getItem().getCount())) {
                slot.setChanged();
                if (slot.getItem().isEmpty()) {
                    slot.set(ItemStack.EMPTY);
                }
                save();
            }
        }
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
