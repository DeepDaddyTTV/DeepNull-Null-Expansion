package dev.deepdaddyttv.nullexpansion.drip;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.nullexpansion.upgrade.Upgrades;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.function.UnaryOperator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Everything one DripNull holds. It is saved with the world; the item only carries the ID. */
public final class DripVault {
    public static final int RETURNED_SLOTS = 27;

    public static final Codec<DripVault> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(vault -> vault.id),
            Codec.INT.optionalFieldOf("selected", 0).forGetter(vault -> vault.selected),
            Codec.INT.optionalFieldOf("worn", -1).forGetter(vault -> vault.worn),
            UUIDUtil.STRING_CODEC.optionalFieldOf("wearer").forGetter(vault -> Optional.ofNullable(vault.wearer)),
            Loadout.CODEC.listOf().optionalFieldOf("loadouts", List.of()).forGetter(vault -> vault.loadouts),
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("returned", List.of()).forGetter(vault -> vault.returned),
            Upgrades.CODEC.optionalFieldOf("upgrades").forGetter(vault -> Optional.of(vault.upgrades))
    ).apply(instance, DripVault::new));

    private final UUID id;
    private int selected;
    private int worn;
    private @Nullable UUID wearer;
    private final List<Loadout> loadouts;
    private final List<ItemStack> returned;
    private final Upgrades upgrades;

    public DripVault(UUID id) {
        this(id, 0, -1, Optional.empty(), List.of(), List.of(), Optional.empty());
    }

    private DripVault(UUID id, int selected, int worn, Optional<UUID> wearer, List<Loadout> loadouts, List<ItemStack> returned, Optional<Upgrades> upgrades) {
        this.id = id;
        this.selected = selected;
        this.worn = worn;
        this.wearer = wearer.orElse(null);
        this.loadouts = new ArrayList<>(loadouts);
        this.returned = new ArrayList<>(returned);
        this.upgrades = upgrades.orElseGet(Upgrades::new);
    }

    /** Gets the vault ready for a player: enough loadouts for the tier, and nothing worn if someone else wore it. */
    void prepare(int loadoutCount, Player player) {
        prepare(loadoutCount);
        if (worn >= loadouts.size() || (worn >= 0 && !player.getUUID().equals(wearer))) {
            // The gear stayed with whoever wore it, so for this player the loadout is simply empty.
            setWorn(-1, null);
        }
    }

    void prepare(int loadoutCount) {
        while (loadouts.size() < loadoutCount) {
            loadouts.add(new Loadout());
        }
        selected = Math.clamp(selected, 0, loadoutCount - 1);
    }

    public UUID id() {
        return id;
    }

    public int selected() {
        return selected;
    }

    void select(int index) {
        selected = index;
    }

    public int worn() {
        return worn;
    }

    void setWorn(int index, @Nullable Player player) {
        worn = index;
        wearer = index < 0 || player == null ? null : player.getUUID();
    }

    public Loadout loadout(int index) {
        return loadouts.get(index);
    }

    public int size() {
        return loadouts.size();
    }

    public Upgrades upgrades() {
        return upgrades;
    }

    public ItemStack returned(int slot) {
        return slot < returned.size() ? returned.get(slot) : ItemStack.EMPTY;
    }

    public void setReturned(int slot, ItemStack stack) {
        while (returned.size() <= slot) {
            returned.add(ItemStack.EMPTY);
        }
        returned.set(slot, stack);
    }

    /** Stacks waiting in Returned Items. */
    public int returnedStacks() {
        return (int) returned.stream().filter(stack -> !stack.isEmpty()).count();
    }

    List<ItemStack> copyReturned() {
        return new ArrayList<>(returned.stream().filter(stack -> !stack.isEmpty()).map(ItemStack::copy).toList());
    }

    void replaceReturned(List<ItemStack> stacks) {
        returned.clear();
        returned.addAll(stacks);
    }

    /** Replaces every stored stack that the change gives a new one for. */
    void updateStored(UnaryOperator<ItemStack> change) {
        for (Loadout loadout : loadouts) {
            for (int slot = 0; slot < Loadout.SIZE; slot++) {
                ItemStack before = loadout.get(slot);
                ItemStack after = before.isEmpty() ? before : change.apply(before);
                if (after != before) {
                    loadout.set(slot, after);
                }
            }
        }
        returned.replaceAll(stack -> stack.isEmpty() ? stack : change.apply(stack));
    }

    /** Every stack stored here right now, for repairs. */
    List<ItemStack> storedStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        for (Loadout loadout : loadouts) {
            for (int slot = 0; slot < Loadout.SIZE; slot++) {
                stacks.add(loadout.get(slot));
            }
        }
        stacks.addAll(returned);
        return stacks;
    }
}
