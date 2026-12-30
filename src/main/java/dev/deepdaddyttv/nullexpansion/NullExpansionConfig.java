package dev.deepdaddyttv.nullexpansion;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.draft.Build;
import dev.deepdaddyttv.nullexpansion.drain.LiquidXpRate;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** config/nullexpansion-common.toml. On a server, the server's copy decides. */
public final class NullExpansionConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public enum CostKind { AUTO, ENERGY, XP }

    public static final Amounts DEX_FARM_SPEED;
    public static final Amounts DEX_DUPLICATOR_SPEED;
    public static final ModConfigSpec.EnumValue<CostKind> DEX_COST_KIND;
    public static final ModConfigSpec.IntValue DEX_FARM_ENERGY;
    public static final ModConfigSpec.IntValue DEX_FARM_XP;
    public static final ModConfigSpec.IntValue DEX_DUPLICATOR_ENERGY;
    public static final ModConfigSpec.IntValue DEX_DUPLICATOR_XP;
    public static final ModConfigSpec.IntValue DEX_GOLD_ENERGY;
    public static final ModConfigSpec.DoubleValue DEX_BEHEADING;
    public static final ModConfigSpec.DoubleValue DEX_HEAD_CHANCE;
    public static final Amounts DEPOT_CAPACITY;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DEPOT_ACCEPT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DEPOT_BLOCK;
    public static final Amounts DRINK_CAPACITY;
    public static final Amounts DRINK_BREW_TICKS;
    public static final Amounts DESK_CAPACITY;
    public static final ModConfigSpec.IntValue DESK_COST;
    public static final Amounts DRAIN_CAPACITY;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> LIQUID_XP;
    public static final ModConfigSpec.ConfigValue<String> LIQUID_XP_OUTPUT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> LIQUID_XP_RATES;
    public static final Amounts DISC_CAPACITY;
    public static final Amounts DRAFT_CAPACITY;
    public static final Amounts DRAFT_SIZE;
    public static final ModConfigSpec.IntValue DRAFT_SPEED;

    static {
        BUILDER.comment("DexNull: stores mobs").push("dex_null");
        DEX_FARM_SPEED = new Amounts("farm_speed", "How many mobs a second the Farm Upgrade turns into drops", 1_000, DeepNullTier.GOLD, 1, 3, 5, 5);
        DEX_DUPLICATOR_SPEED = new Amounts("duplicator_speed", "How many mobs a second the Duplicator Upgrade copies", 1_000, DeepNullTier.DIAMOND, 3, 5, 5);
        DEX_COST_KIND = BUILDER.comment("What Farm and Duplicator cost. AUTO: energy with an Energy Upgrade in the DexNull, XP from DrainNulls around the dock without one")
                .defineEnum("cost", CostKind.AUTO);
        DEX_FARM_ENERGY = cost("farm_energy", "FE for each farmed mob", 256);
        DEX_FARM_XP = cost("farm_xp", "XP points for each farmed mob", 1);
        DEX_DUPLICATOR_ENERGY = cost("duplicator_energy", "FE for each copied mob", 2_560);
        DEX_DUPLICATOR_XP = cost("duplicator_xp", "XP points for each copied mob", 10);
        DEX_GOLD_ENERGY = BUILDER.comment("How much FE an Energy Upgrade stores in a Gold DexNull. Diamond and Emerald hold as much as a DeepNull")
                .defineInRange("gold_energy", 50_000, 1, Integer.MAX_VALUE);
        DEX_BEHEADING = BUILDER.comment("How much more often farmed mobs drop their heads with the Beheading Upgrade. 0.3 is 30% more often")
                .defineInRange("beheading", 0.3, 0, 1);
        DEX_HEAD_CHANCE = BUILDER.comment("The chance for the head of a Zombie, Skeleton, Creeper or Piglin with the Beheading Upgrade. They have none without it")
                .defineInRange("beheading_head_chance", 0.0325, 0, 1);
        BUILDER.pop();

        BUILDER.comment("DepotNull: stores gear and other things that don't stack").push("depot_null");
        DEPOT_CAPACITY = new Amounts("How many items it holds in total", 64, 128, 256, 512, 1024, 4096, 4096);
        DEPOT_ACCEPT = itemList("accept", "Items every DepotNull also accepts, such as \"minecraft:ender_pearl\" or a tag, \"#minecraft:boats\"");
        DEPOT_BLOCK = itemList("block", "Items no DepotNull accepts, written the same way. This wins over the accept list and over a Filter Upgrade");
        BUILDER.pop();

        BUILDER.comment("DrinkNull: stores potions").push("drink_null");
        DRINK_CAPACITY = new Amounts("How many of each potion it holds", 64, 128, 256, 512, 1024, 4096, 4096);
        DRINK_BREW_TICKS = new Amounts("brew_ticks", "Ticks the Auto-Brew Upgrade takes for one step with 3 potions. A Brewing Stand takes 400", 72_000, DeepNullTier.DIAMOND, 267, 80, 80);
        BUILDER.pop();

        BUILDER.comment("DeskNull: stores enchanted books, and from Diamond up makes new ones").push("desk_null");
        DESK_CAPACITY = new Amounts("How many enchanted books it holds in total up to Gold, and how many plain books from Diamond", 64, 128, 256, 512, 1024, 4096, 4096);
        DESK_COST = BUILDER.comment("XP points for a level I enchantment on a new book. Level 2 costs 4 times this, level 3 costs 9 times, and so on. "
                + "Enchantments that are dearer in an anvil cost up to 4 times more. 0 makes books free").defineInRange("cost", 8, 0, 10_000);
        BUILDER.pop();

        BUILDER.comment("DrainNull: stores XP").push("drain_null");
        DRAIN_CAPACITY = new Amounts("capacity", "How many XP points it holds", Integer.MAX_VALUE, 32_000, 64_000, 128_000, 256_000, 512_000, Integer.MAX_VALUE, Integer.MAX_VALUE);
        LIQUID_XP = BUILDER.comment("Fluids it takes as XP. Those in #c:experience are 10 mB for each point, as on all of Fabric, and others 20, unless liquid_xp_rates says otherwise. Fluid IDs, or tags with a # in front")
                .defineListAllowEmpty("liquid_xp", List.of("#c:experience"), () -> "#c:experience", entry -> entry instanceof String);
        LIQUID_XP_OUTPUT = BUILDER.comment("The fluid it gives out as XP, into buckets and pipes, and shows in its tank. A fluid ID, such as another mod's liquid XP. "
                        + "It always takes this fluid too. When the game has no such fluid, it gives out Null Expansion's own Liquid XP")
                .define("liquid_xp_output", "nullexpansion:liquid_xp");
        LIQUID_XP_RATES = BUILDER.comment("Fluids with another amount of mB for each point than that, such as \"othermod:liquid_xp=10\" or \"#othermod:xp=10\". The first one that fits counts. "
                        + "The amount has to divide 20000 evenly, such as 1, 5, 8, 10, 25, 40 or 50, so that a bucket loses nothing")
                .defineListAllowEmpty("liquid_xp_rates", List.of(), () -> "othermod:liquid_xp=10", LiquidXpRate::isValid);
        BUILDER.pop();

        BUILDER.comment("DiscNull: stores and plays music discs").push("disc_null");
        DISC_CAPACITY = new Amounts("How many of each disc it holds", 64, 128, 256, 512, 1024, 4096, 4096);
        BUILDER.pop();

        BUILDER.comment("DraftNull: stores and places builds").push("draft_null");
        DRAFT_CAPACITY = new Amounts("How many builds it holds", 8, 12, 16, 32, 64, 128, 128);
        DRAFT_SIZE = new Amounts("size", "The largest build it takes: width x height x depth, empty space included. No side can be longer than 500", Build.MAX_VOLUME,
                512, 4_096, 13_824, 32_768, 64_000, 100_000, 100_000);
        DRAFT_SPEED = BUILDER.comment("How many blocks it places in a tick").defineInRange("speed", 256, 1, 100_000);
        BUILDER.pop();
    }

    static final ModConfigSpec SPEC = BUILDER.build();

    private NullExpansionConfig() {
    }

    private static ModConfigSpec.ConfigValue<List<? extends String>> itemList(String name, String comment) {
        return BUILDER.comment(comment).defineListAllowEmpty(name, List.of(), () -> "minecraft:stick", entry -> entry instanceof String);
    }

    private static ModConfigSpec.IntValue cost(String name, String comment, int amount) {
        return BUILDER.comment(comment).defineInRange(name, amount, 0, Integer.MAX_VALUE);
    }

    /** One number for each tier. */
    public static final class Amounts {
        private final Map<DeepNullTier, ModConfigSpec.IntValue> values = new EnumMap<>(DeepNullTier.class);

        private Amounts(String comment, int... defaults) {
            this("capacity", comment, 1_000_000_000, defaults);
        }

        /** For what only some tiers have; the others are left out of the config. */
        private Amounts(String name, String comment, int highest, DeepNullTier lowest, int... defaults) {
            BUILDER.comment(comment).push(name);
            for (DeepNullTier tier : DeepNullTier.values()) {
                if (tier.ordinal() >= lowest.ordinal()) {
                    values.put(tier, BUILDER.defineInRange(tier.name().toLowerCase(Locale.ROOT), defaults[tier.ordinal() - lowest.ordinal()], 1, highest));
                }
            }
            BUILDER.pop();
        }

        private Amounts(String name, String comment, int highest, int... defaults) {
            BUILDER.comment(comment).push(name);
            for (DeepNullTier tier : DeepNullTier.values()) {
                values.put(tier, BUILDER.defineInRange(tier.name().toLowerCase(Locale.ROOT), defaults[tier.ordinal()], 1, highest));
            }
            BUILDER.pop();
        }

        public int of(DeepNullTier tier) {
            return values.get(tier).get();
        }

        /** 0 for a tier that has none. */
        public int ofOrNone(DeepNullTier tier) {
            return values.containsKey(tier) ? of(tier) : 0;
        }
    }
}
