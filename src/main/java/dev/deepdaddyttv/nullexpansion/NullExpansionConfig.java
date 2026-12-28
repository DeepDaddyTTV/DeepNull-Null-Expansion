package dev.deepdaddyttv.nullexpansion;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** config/nullexpansion-common.toml. On a server, the server's copy decides. */
public final class NullExpansionConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final Amounts DEPOT_CAPACITY;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DEPOT_ACCEPT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DEPOT_BLOCK;
    public static final Amounts DRINK_CAPACITY;
    public static final Amounts DESK_CAPACITY;
    public static final ModConfigSpec.IntValue DESK_COST;
    public static final Amounts DRAIN_CAPACITY;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> LIQUID_XP;
    public static final Amounts DISC_CAPACITY;

    static {
        BUILDER.comment("DepotNull: stores gear and other things that don't stack").push("depot_null");
        DEPOT_CAPACITY = new Amounts("How many items it holds in total", 64, 128, 256, 512, 1024, 4096, 4096);
        DEPOT_ACCEPT = itemList("accept", "Items every DepotNull also accepts, such as \"minecraft:ender_pearl\" or a tag, \"#minecraft:boats\"");
        DEPOT_BLOCK = itemList("block", "Items no DepotNull accepts, written the same way. This wins over the accept list and over a Filter Upgrade");
        BUILDER.pop();

        BUILDER.comment("DrinkNull: stores potions").push("drink_null");
        DRINK_CAPACITY = new Amounts("How many of each potion it holds", 64, 128, 256, 512, 1024, 4096, 4096);
        BUILDER.pop();

        BUILDER.comment("DeskNull: stores enchanted books, and from Diamond up makes new ones").push("desk_null");
        DESK_CAPACITY = new Amounts("How many enchanted books it holds in total up to Gold, and how many plain books from Diamond", 64, 128, 256, 512, 1024, 4096, 4096);
        DESK_COST = BUILDER.comment("XP points for a level I enchantment on a new book. Level 2 costs 4 times this, level 3 costs 9 times, and so on. "
                + "Enchantments that are dearer in an anvil cost up to 4 times more. 0 makes books free").defineInRange("cost", 8, 0, 10_000);
        BUILDER.pop();

        BUILDER.comment("DrainNull: stores XP").push("drain_null");
        DRAIN_CAPACITY = new Amounts("How many XP points it holds", 5_000, 10_000, 25_000, 50_000, 125_000, 1_000_000, 1_000_000);
        LIQUID_XP = BUILDER.comment("Fluids it takes as XP, 20 mB for each point. Fluid IDs, or tags with a # in front")
                .defineListAllowEmpty("liquid_xp", List.of("#c:experience"), () -> "#c:experience", entry -> entry instanceof String);
        BUILDER.pop();

        BUILDER.comment("DiscNull: stores and plays music discs").push("disc_null");
        DISC_CAPACITY = new Amounts("How many of each disc it holds", 64, 128, 256, 512, 1024, 4096, 4096);
        BUILDER.pop();
    }

    static final ModConfigSpec SPEC = BUILDER.build();

    private NullExpansionConfig() {
    }

    private static ModConfigSpec.ConfigValue<List<? extends String>> itemList(String name, String comment) {
        return BUILDER.comment(comment).defineListAllowEmpty(name, List.of(), () -> "minecraft:stick", entry -> entry instanceof String);
    }

    /** One number for each tier. */
    public static final class Amounts {
        private final Map<DeepNullTier, ModConfigSpec.IntValue> values = new EnumMap<>(DeepNullTier.class);

        private Amounts(String comment, int... defaults) {
            BUILDER.comment(comment).push("capacity");
            for (DeepNullTier tier : DeepNullTier.values()) {
                values.put(tier, BUILDER.defineInRange(tier.name().toLowerCase(Locale.ROOT), defaults[tier.ordinal()], 1, 1_000_000_000));
            }
            BUILDER.pop();
        }

        public int of(DeepNullTier tier) {
            return values.get(tier).get();
        }
    }
}
