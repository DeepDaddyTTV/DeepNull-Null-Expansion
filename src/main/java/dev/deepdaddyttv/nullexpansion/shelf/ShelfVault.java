package dev.deepdaddyttv.nullexpansion.shelf;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.Dynamic;
import dev.deepdaddyttv.nullexpansion.desk.Desk;
import dev.deepdaddyttv.nullexpansion.disc.DiscSettings;
import dev.deepdaddyttv.nullexpansion.drink.Brew;
import dev.deepdaddyttv.nullexpansion.drink.DrinkRule;
import dev.deepdaddyttv.nullexpansion.upgrade.Upgrades;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Everything one Null with a list of items holds. It is saved with the world; the item only carries the ID. */
public final class ShelfVault {
    /** Spaces in each filter list. */
    public static final int FILTER_SLOTS = 9;

    /** The lists of the Filter and Fuzzy Upgrades. They stay when the upgrade is taken out. */
    private record Filter(List<ItemStack> allowed, List<ItemStack> blocked, List<ItemStack> destroyed) {
        private static final Codec<Filter> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                LenientItems.CODEC.listOf().optionalFieldOf("allowed", List.of()).forGetter(Filter::allowed),
                LenientItems.CODEC.listOf().optionalFieldOf("blocked", List.of()).forGetter(Filter::blocked),
                LenientItems.CODEC.listOf().optionalFieldOf("destroyed", List.of()).forGetter(Filter::destroyed)
        ).apply(instance, Filter::new));
        private static final Filter NONE = new Filter(List.of(), List.of(), List.of());
    }

    private record RuleEntry(ItemStack potion, DrinkRule rule) {
        private static final Codec<RuleEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ItemStack.CODEC.fieldOf("potion").forGetter(RuleEntry::potion),
                DrinkRule.CODEC.fieldOf("rule").forGetter(RuleEntry::rule)
        ).apply(instance, RuleEntry::new));
        /** A rule for the potion of a removed mod is dropped instead of making the vault unreadable. */
        private static final Codec<Map<ItemResource, DrinkRule>> LIST_CODEC = Codec.either(CODEC, Codec.PASSTHROUGH).listOf().xmap(saved -> {
            Map<ItemResource, DrinkRule> rules = new LinkedHashMap<>();
            saved.forEach(entry -> entry.ifLeft(read -> rules.put(ItemResource.of(read.potion), read.rule)));
            return rules;
        }, rules -> rules.entrySet().stream().<Either<RuleEntry, Dynamic<?>>>map(entry -> Either.left(new RuleEntry(entry.getKey().toStack(1), entry.getValue()))).toList());
    }

    public static final Codec<ShelfVault> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(ShelfVault::id),
            Shelf.CODEC.optionalFieldOf("items").forGetter(vault -> Optional.of(vault.shelf)),
            Codec.INT.optionalFieldOf("selected", 0).forGetter(vault -> vault.shelf.entries().indexOf(vault.selected())),
            RuleEntry.LIST_CODEC.optionalFieldOf("drink_rules", Map.of()).forGetter(vault -> vault.drinkRules),
            Desk.codec(LenientItems.CODEC).optionalFieldOf("desk").forGetter(vault -> vault.takenApart ? Optional.of(vault.desk) : Optional.empty()),
            Filter.CODEC.optionalFieldOf("filter", Filter.NONE).forGetter(vault -> new Filter(vault.allowed, vault.blocked, vault.destroyed)),
            Upgrades.CODEC.optionalFieldOf("upgrades").forGetter(vault -> Optional.of(vault.upgrades)),
            Brew.CODEC.optionalFieldOf("brew").forGetter(vault -> Optional.of(vault.brew)),
            DiscSettings.CODEC.optionalFieldOf("discs", DiscSettings.DEFAULT).forGetter(ShelfVault::discs)
    ).apply(instance, (id, shelf, selected, rules, desk, filter, upgrades, brew, discs) -> {
        ShelfVault vault = new ShelfVault(id, shelf.orElseGet(Shelf::new), selected, rules, desk, filter, upgrades.orElseGet(Upgrades::new), brew.orElseGet(Brew::new));
        vault.discs = discs;
        return vault;
    }));

    private final UUID id;
    private final Shelf shelf;
    private int selected;
    private final Map<ItemResource, DrinkRule> drinkRules;
    private final Desk desk;
    private boolean takenApart;
    private final Upgrades upgrades;
    private final Brew brew;
    private final List<ItemStack> allowed;
    private final List<ItemStack> blocked;
    private final List<ItemStack> destroyed;
    private DiscSettings discs = DiscSettings.DEFAULT;

    public ShelfVault(UUID id) {
        this(id, new Shelf(), 0, Map.of(), Optional.empty(), Filter.NONE, new Upgrades(), new Brew());
    }

    private ShelfVault(UUID id, Shelf shelf, int selected, Map<ItemResource, DrinkRule> drinkRules, Optional<Desk> desk, Filter filter, Upgrades upgrades, Brew brew) {
        this.id = id;
        this.shelf = shelf;
        Shelf.Entry entry = shelf.slot(selected);
        this.selected = entry == null ? -1 : entry.id();
        this.drinkRules = new LinkedHashMap<>(drinkRules);
        this.takenApart = desk.isPresent();
        this.desk = desk.orElseGet(() -> new Desk(0, ItemStack.EMPTY));
        this.upgrades = upgrades;
        this.brew = brew;
        this.allowed = padded(filter.allowed);
        this.blocked = padded(filter.blocked);
        this.destroyed = padded(filter.destroyed);
    }

    private static List<ItemStack> padded(List<ItemStack> saved) {
        List<ItemStack> list = new ArrayList<>(saved);
        while (list.size() < FILTER_SLOTS) {
            list.add(ItemStack.EMPTY);
        }
        return list;
    }

    public UUID id() {
        return id;
    }

    public Shelf shelf() {
        return shelf;
    }

    // ---- selection ----

    /** The chosen kind, or the only one there is. When the chosen one runs out, nothing else takes its place unasked. */
    public Shelf.@Nullable Entry selected() {
        Shelf.Entry entry = shelf.entry(selected);
        return entry != null || shelf.kinds() != 1 ? entry : shelf.first(item -> true);
    }

    public void select(int entry) {
        if (selected != entry && shelf.entry(entry) != null) {
            selected = entry;
            shelf.changed();
        }
    }

    /** Selects the next kind, or the one before, and returns it. */
    public Shelf.@Nullable Entry cycle(boolean forward) {
        List<Shelf.Entry> entries = shelf.entries();
        if (!entries.isEmpty()) {
            int index = entries.indexOf(selected());
            select(entries.get(index < 0 ? 0 : Math.floorMod(index + (forward ? 1 : -1), entries.size())).id());
        }
        return selected();
    }

    // ---- potions ----

    /** The potions with a rule. They keep it when they run out. */
    public Map<ItemResource, DrinkRule> drinkRules() {
        return drinkRules;
    }

    public DrinkRule drinkRule(ItemResource potion) {
        return drinkRules.getOrDefault(potion, DrinkRule.NEVER);
    }

    public void setDrinkRule(ItemResource potion, DrinkRule rule) {
        if (rule == DrinkRule.NEVER) {
            drinkRules.remove(potion);
        } else {
            drinkRules.put(potion, rule);
        }
        shelf.changed();
    }

    // ---- books ----

    public Desk desk() {
        return desk;
    }

    /** Whether the books in the list are counted as enchantments, as DeskNulls that make books do. */
    public boolean takenApart() {
        return takenApart;
    }

    public void setTakenApart() {
        takenApart = true;
    }

    // ---- music ----

    public DiscSettings discs() {
        return discs;
    }

    public void setDiscs(DiscSettings settings) {
        discs = settings;
    }

    // ---- upgrades ----

    public Upgrades upgrades() {
        return upgrades;
    }

    /** What the Auto-Brew Upgrade is doing. */
    public Brew brew() {
        return brew;
    }

    // ---- filter ----

    /** What the Filter Upgrade lets in on top of the usual. Changes to the list are saved. */
    public List<ItemStack> allowed() {
        return allowed;
    }

    public List<ItemStack> blocked() {
        return blocked;
    }

    /** The items whose worn copies the Fuzzy Upgrade destroys. */
    public List<ItemStack> destroyed() {
        return destroyed;
    }
}
