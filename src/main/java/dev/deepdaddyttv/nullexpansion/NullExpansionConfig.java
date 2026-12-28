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

    static {
        BUILDER.comment("DepotNull: stores gear and other things that don't stack").push("depot_null");
        DEPOT_CAPACITY = new Amounts("How many items it holds in total", 64, 128, 256, 512, 1024, 4096, 4096);
        DEPOT_ACCEPT = itemList("accept", "Items every DepotNull also accepts, such as \"minecraft:ender_pearl\" or a tag, \"#minecraft:boats\"");
        DEPOT_BLOCK = itemList("block", "Items no DepotNull accepts, written the same way. This wins over the accept list and over a Filter Upgrade");
        BUILDER.pop();

        BUILDER.comment("DrinkNull: stores potions").push("drink_null");
        DRINK_CAPACITY = new Amounts("How many of each potion it holds", 64, 128, 256, 512, 1024, 4096, 4096);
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
