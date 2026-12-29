package dev.deepdaddyttv.nullexpansion.draft;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.menu.NullLayout;
import dev.deepdaddyttv.nullexpansion.menu.MenuOpening;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.menu.VaultContainer;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModMenus;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.IntSupplier;
import java.util.List;
import java.util.UUID;

/** A DraftNull's screen: its builds, the In and Out slots for Blueprints, and swapping blocks. */
public class DraftMenu extends NullMenu {
    // Menu buttons
    public static final int BUTTON_REOPEN = 0;
    public static final int BUTTON_IMPORT = 1;
    public static final int BUTTON_DELETE = 2;
    public static final int BUTTON_PLACE = 3;
    public static final int BUTTON_UNDO = 4;
    public static final int BUTTON_SELECT = 100;

    public static final int WIDTH = 334;
    /** Asks the client how wide its window lets the screen be. */
    private static volatile IntSupplier clientWidth = () -> WIDTH;

    private static final int MAX_UNDO = 50;
    private static final int IN = 0;
    private static final int OUT = 1;

    private final @Nullable DraftVault vault;
    private final int capacity;
    private final int largest;
    private final int width;
    private int sentRevision = -1;
    /** What the selected build was before each swap. */
    private final Deque<BuildRef> undo = new ArrayDeque<>();
    /** The build that the last swap or undo here made. Another player can have selected or changed another since. */
    private @Nullable UUID swapped;
    private final BuildParts upload = new BuildParts();
    /** The client hides the slots while blocks are swapped. */
    private boolean slotsShown = true;

    // What the client was last told
    private List<BuildRef> builds = List.of();
    private int selected;
    private int listRevision;
    private boolean canUndo;
    private Component notice = Component.empty();
    private int notices;

    public DraftMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, DeepNullTier.byId(buffer.readVarInt()), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), null, null, NullLayout.client());
    }

    private DraftMenu(int containerId, Inventory inventory, DeepNullTier tier, int lockedSlot, int capacity, int largest, @Nullable NullPlace place,
                      @Nullable DraftVault vault, NullLayout layout) {
        super(ModMenus.DRAFT_NULL.get(), containerId, inventory, tier, lockedSlot, place, layout);
        this.vault = vault;
        this.capacity = capacity;
        this.largest = largest;
        this.width = vault == null ? clientWidth.getAsInt() : WIDTH;
        Container ports = vault == null ? new SimpleContainer(2) : new Ports();
        addSlot(new PortSlot(ports, IN, portX() - 23, portY()));
        addSlot(new PortSlot(ports, OUT, portX() + 24, portY()));
        addPlayerSlots(inventory, 9, inventoryY());
    }

    public static void open(ServerPlayer player, NullPlace place) {
        ItemStack stack = place.stack();
        DraftVault vault = DraftVaults.open(player.level().getServer(), stack);
        if (vault == null) {
            return;
        }
        place.changed();
        DeepNullTier tier = ((DraftNullItem) stack.getItem()).tier();
        int capacity = NullExpansionConfig.DRAFT_CAPACITY.of(tier);
        int largest = NullExpansionConfig.DRAFT_SIZE.of(tier);
        MenuOpening.open(player, new SimpleMenuProvider((containerId, inventory, ignored) ->
                new DraftMenu(containerId, inventory, tier, place.lockedSlot(), capacity, largest, place, vault, NullLayout.LEGACY), stack.getHoverName()), buffer -> {
            buffer.writeVarInt(tier.ordinalId());
            buffer.writeVarInt(place.lockedSlot());
            buffer.writeVarInt(capacity);
            buffer.writeVarInt(largest);
        });
    }

    // ---- layout ----

    public static void setClientWidth(IntSupplier width) {
        clientWidth = width;
    }

    public int width() {
        return width;
    }

    public int inventoryY() {
        return 146;
    }

    /** The right half beside the inventory, where the ports and code buttons are, starts here. */
    public int sideX() {
        return 9 + 9 * layout().pitch() + 8;
    }


    /** The left edge of an item halfway between the ports. */
    public int portX() {
        return (sideX() + width() - 8) / 2 - 8;
    }

    public int portY() {
        return inventoryY();
    }

    // ---- state ----

    @Override
    public boolean usesDockSides() {
        return false;
    }

    public List<BuildRef> builds() {
        return builds;
    }

    public int selectedIndex() {
        return selected;
    }

    public @Nullable BuildRef selected() {
        return selected < builds.size() ? builds.get(selected) : null;
    }

    public int capacity() {
        return capacity;
    }

    /** The most positions a build can have here. */
    public int largest() {
        return largest;
    }

    public boolean canUndo() {
        return canUndo;
    }

    /** The last thing the server had to say, such as why a build wasn't stored. */
    public Component notice() {
        return notice;
    }

    /** Goes up with every notice. */
    public int notices() {
        return notices;
    }

    public void receiveNotice(Component text) {
        notice = text;
        notices++;
    }

    public void receive(int revision, List<BuildRef> newBuilds, int newSelected, boolean newCanUndo) {
        listRevision = revision;
        builds = newBuilds;
        selected = newSelected;
        canUndo = newCanUndo;
    }

    /** The version of the list, so that deleting and the like never hit a build the player hasn't seen selected. */
    @Override
    public int subject() {
        return vault == null ? listRevision : vault.revision();
    }

    /** A docked DraftNull has no hand to place from. */
    public boolean isDocked() {
        return lockedSlot() < 0;
    }

    public boolean canPlace() {
        return !isDocked() && selected() != null;
    }

    public boolean canImport() {
        return isFilled(getSlot(IN).getItem());
    }

    public boolean canSwap() {
        return DraftNullItem.canSwap(tier());
    }

    /** Client side: the slots make room for the blocks to pick from. */
    public void showSlots(boolean shown) {
        slotsShown = shown;
    }

    @Override
    protected boolean showsSlots() {
        return slotsShown;
    }

    private MinecraftServer server() {
        return player.level().getServer();
    }

    private void save() {
        if (vault != null && holdsThisVault() && DraftVaults.save(server(), place.stack(), vault)) {
            place.changed();
        }
    }

    private boolean holdsThisVault() {
        DraftLink link = place == null ? null : place.stack().get(ModComponents.DRAFT_LINK.get());
        return vault != null && link != null && link.id().equals(vault.id());
    }

    private void tell(Component text) {
        receiveNotice(text);
        send(new ModPayloads.DraftNotice(containerId, text));
    }

    private void send(CustomPacketPayload payload) {
        if (player instanceof ServerPlayer serverPlayer && serverPlayer.connection != null && !(serverPlayer instanceof FakePlayer)) {
            ServerPlayNetworking.send(serverPlayer, payload);
        }
    }

    @Override
    public void broadcastChanges() {
        if (vault != null && holdsThisVault()) {
            copyToPaper();
            if (sentRevision != vault.revision()) {
                sentRevision = vault.revision();
                receive(sentRevision, List.copyOf(vault.builds()), vault.selectedIndex(), canUndoNow());
                send(new ModPayloads.DraftList(containerId, sentRevision, builds, selected, canUndo));
            }
        }
        super.broadcastChanges();
    }

    private boolean canUndoNow() {
        return !undo.isEmpty() && vault.selected() != null && vault.selected().id().equals(swapped);
    }

    // ---- ports ----

    /** Whether a build can be read from this item. */
    private static boolean isFilled(ItemStack stack) {
        return stack.has(ModComponents.BLUEPRINT.get()) || GadgetTemplates.isTemplate(stack);
    }

    /** Paper in In becomes a Blueprint of the selected build in Out. */
    private void copyToPaper() {
        if (vault.in().is(Items.PAPER) && vault.out().isEmpty() && vault.selected() != null) {
            vault.in().shrink(1);
            vault.setIn(vault.in().isEmpty() ? ItemStack.EMPTY : vault.in());
            vault.setOut(BlueprintItem.of(vault.selected()));
            save();
        }
    }

    private void importBlueprint() {
        ItemStack in = vault.in();
        if (!isFilled(in)) {
            return;
        }
        if (!vault.out().isEmpty()) {
            tell(Component.translatable("nullexpansion.draft.notice.out"));
            return;
        }
        BuildRef build = in.get(ModComponents.BLUEPRINT.get());
        if (build == null) {
            BuildCodes.Named read = GadgetTemplates.read(server(), in);
            if (read == null) {
                tell(Component.translatable("nullexpansion.draft.notice.unreadable"));
            } else if (store(read.name(), read.build())) {
                // Building Gadgets' own item comes back as it was.
                vault.setOut(in);
                vault.setIn(ItemStack.EMPTY);
                save();
            }
        } else if (hasRoom(build.size())) {
            Component name = in.get(DataComponents.CUSTOM_NAME);
            String shown = name != null ? name.getString() : build.name();
            vault.add(build.named(shown.isBlank() ? freeName() : shown));
            undo.clear();
            vault.setIn(ItemStack.EMPTY);
            vault.setOut(new ItemStack(Items.PAPER));
            save();
        }
    }

    // ---- actions ----

    private String freeName() {
        return vault.freeName(Component.translatable("nullexpansion.draft.new_name", "%d").getString());
    }

    private boolean hasRoom(Vec3i size) {
        if (!DraftNullItem.fits(tier(), size)) {
            tell(DraftNullItem.tooLarge(size, largest));
            return false;
        }
        if (vault.builds().size() >= capacity) {
            tell(Component.translatable("nullexpansion.draft.notice.full", capacity));
            return false;
        }
        return true;
    }

    private boolean store(String name, Build build) {
        if (build.blocks() == 0) {
            tell(Component.translatable("nullexpansion.draft.notice.unreadable"));
            return false;
        }
        if (!hasRoom(build.size())) {
            return false;
        }
        vault.add(Builds.save(server(), name.isBlank() ? freeName() : name.strip(), build));
        undo.clear();
        save();
        return true;
    }

    /** A piece of a build whose code the player pasted. */
    public void receivePart(String name, BuildParts.Part part) {
        if (vault == null || !holdsThisVault() || player.isSpectator()) {
            return;
        }
        byte[] packed = upload.add(part);
        if (packed != null) {
            try {
                store(name, Build.unpack(packed));
            } catch (IOException broken) {
                tell(Component.translatable("nullexpansion.draft.notice.unreadable"));
            }
        }
    }

    /** @param revision the list the player saw; another player may have changed it on the way */
    public void rename(int revision, int index, String name) {
        if (vault != null && revision != subject()) {
            tell(Component.translatable("nullexpansion.draft.notice.rename_dropped"));
        } else if (vault != null && holdsThisVault() && !name.isBlank() && index >= 0 && index < vault.builds().size()) {
            vault.replace(index, vault.builds().get(index).named(name.strip()));
            save();
        }
    }

    /** Turns every block of one kind in the selected build into another. */
    public void swap(Identifier from, Block to) {
        BuildRef before = vault == null || !holdsThisVault() || !canSwap() || BuildRules.isLeftOut(to.defaultBlockState()) ? null : vault.selected();
        Build build = before == null ? null : Builds.load(server(), before.id());
        if (build != null) {
            BuildRef after = Builds.save(server(), before.name(), build.swap(from, to));
            if (!after.id().equals(before.id())) {
                if (!before.id().equals(swapped)) {
                    undo.clear();
                }
                undo.push(before);
                if (undo.size() > MAX_UNDO) {
                    undo.removeLast();
                }
                change(after);
            }
        }
    }

    /** Puts another version in the selected build's place, also in the preview. */
    private void change(BuildRef after) {
        BuildRef before = vault.selected();
        swapped = after.id();
        vault.replace(vault.selectedIndex(), after);
        DraftLink link = place.stack().get(ModComponents.DRAFT_LINK.get());
        if (link.placing().filter(before::equals).isPresent()) {
            place.stack().set(ModComponents.DRAFT_LINK.get(), link.withPlacing(after));
        }
        save();
    }

    @Override
    public boolean clickMenuButton(Player clicker, int sent) {
        if (!(clicker instanceof ServerPlayer serverPlayer) || vault == null) {
            return false;
        }
        int button = button(sent);
        if (button == BUTTON_REOPEN) {
            open(serverPlayer, place);
            return true;
        }
        if (button >= BUTTON_SELECT && button < BUTTON_SELECT + vault.builds().size()) {
            undo.clear();
            vault.select(button - BUTTON_SELECT);
            save();
            return true;
        }
        BuildRef build = vault.selected();
        switch (button) {
            case BUTTON_IMPORT -> importBlueprint();
            case BUTTON_DELETE -> {
                if (build != null && isCurrent(sent)) {
                    undo.clear();
                    vault.remove(vault.selectedIndex());
                    save();
                }
            }
            case BUTTON_UNDO -> {
                if (canUndoNow() && isCurrent(sent)) {
                    // The build may have been renamed since.
                    change(undo.pop().named(build.name()));
                }
            }
            case BUTTON_PLACE -> {
                if (build != null && !isDocked()) {
                    ItemStack stack = place.stack();
                    DraftLink link = stack.get(ModComponents.DRAFT_LINK.get());
                    boolean shown = link.placing().filter(build::equals).isPresent();
                    stack.set(ModComponents.DRAFT_LINK.get(), shown ? link : link.stopped().withPlacing(build));
                    serverPlayer.closeContainer();
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(mover)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index <= OUT ? !moveItemStackTo(stack, OUT + 1, slots.size(), true) : !moveItemStackTo(stack, IN, IN + 1, false)) {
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

    private final class PortSlot extends Slot {
        private PortSlot(Container container, int index, int x, int y) {
            super(container, index, x, y, index == IN ? Section.INPUT : Section.RESULT);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return getContainerSlot() == IN && (isFilled(stack) || stack.is(Items.PAPER));
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean isActive() {
            return showsSlots();
        }
    }

    private final class Ports extends VaultContainer {
        private Ports() {
            super(2, DraftMenu.this::save);
        }

        @Override
        public ItemStack getItem(int slot) {
            return slot == IN ? vault.in() : vault.out();
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot == IN) {
                vault.setIn(stack);
            } else {
                vault.setOut(stack);
            }
            setChanged();
        }
    }
}
