package dev.deepdaddyttv.nullexpansion.registry;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.compat.DeferredItem;
import dev.deepdaddyttv.nullexpansion.compat.DeferredRegister;
import dev.deepdaddyttv.nullexpansion.depot.DepotNullItem;
import dev.deepdaddyttv.nullexpansion.desk.DeskNullItem;
import dev.deepdaddyttv.nullexpansion.dex.DexNullItem;
import dev.deepdaddyttv.nullexpansion.disc.DiscNullItem;
import dev.deepdaddyttv.nullexpansion.diy.DiyNullItem;
import dev.deepdaddyttv.nullexpansion.draft.BlueprintItem;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import dev.deepdaddyttv.nullexpansion.drain.DrainNullItem;
import dev.deepdaddyttv.nullexpansion.drink.DrinkNullItem;
import dev.deepdaddyttv.nullexpansion.drip.DripNullItem;
import dev.deepdaddyttv.nullexpansion.item.DescribedItem;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;

import java.util.EnumMap;
import java.util.Map;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NullExpansion.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, NullExpansion.MODID);

    public static final Map<DeepNullTier, DeferredItem<DripNullItem>> DRIP_NULLS = new EnumMap<>(DeepNullTier.class);

    static {
        for (DeepNullTier tier : DeepNullTier.values()) {
            DRIP_NULLS.put(tier, ITEMS.registerItem("drip_null_" + tier.ordinalId(), properties -> new DripNullItem(tier, properties)));
        }
    }

    /** The upgrades of this mod, each in the order it has in {@link NullUpgrade}. */
    public static final Map<NullUpgrade, DeferredItem<Item>> UPGRADES = new EnumMap<>(NullUpgrade.class);

    static {
        for (NullUpgrade upgrade : NullUpgrade.OWN) {
            UPGRADES.put(upgrade, ITEMS.registerItem(upgrade.id(), DescribedItem::new));
        }
    }

    public static final Map<DeepNullTier, DeferredItem<DexNullItem>> DEX_NULLS = new EnumMap<>(DeepNullTier.class);

    static {
        for (DeepNullTier tier : DeepNullTier.values()) {
            DEX_NULLS.put(tier, ITEMS.registerItem("dex_null_" + tier.ordinalId(), properties -> new DexNullItem(tier, properties)));
        }
    }

    public static final DeferredItem<Item> BAIT = ITEMS.registerSimpleItem("bait");

    public static final Map<DeepNullTier, DeferredItem<DiyNullItem>> DIY_NULLS = new EnumMap<>(DeepNullTier.class);

    static {
        for (DeepNullTier tier : DeepNullTier.values()) {
            DIY_NULLS.put(tier, ITEMS.registerItem("diy_null_" + tier.ordinalId(), properties -> new DiyNullItem(tier, properties)));
        }
    }

    public static final Map<DeepNullTier, DeferredItem<DepotNullItem>> DEPOT_NULLS = new EnumMap<>(DeepNullTier.class);

    static {
        for (DeepNullTier tier : DeepNullTier.values()) {
            DEPOT_NULLS.put(tier, ITEMS.registerItem("depot_null_" + tier.ordinalId(), properties -> new DepotNullItem(tier, properties)));
        }
    }

    public static final Map<DeepNullTier, DeferredItem<DrinkNullItem>> DRINK_NULLS = new EnumMap<>(DeepNullTier.class);

    static {
        for (DeepNullTier tier : DeepNullTier.values()) {
            DRINK_NULLS.put(tier, ITEMS.registerItem("drink_null_" + tier.ordinalId(), properties -> new DrinkNullItem(tier, properties)));
        }
    }

    public static final Map<DeepNullTier, DeferredItem<DeskNullItem>> DESK_NULLS = new EnumMap<>(DeepNullTier.class);

    static {
        for (DeepNullTier tier : DeepNullTier.values()) {
            DESK_NULLS.put(tier, ITEMS.registerItem("desk_null_" + tier.ordinalId(), properties -> new DeskNullItem(tier, properties)));
        }
    }

    public static final Map<DeepNullTier, DeferredItem<DrainNullItem>> DRAIN_NULLS = new EnumMap<>(DeepNullTier.class);

    static {
        for (DeepNullTier tier : DeepNullTier.values()) {
            DRAIN_NULLS.put(tier, ITEMS.registerItem("drain_null_" + tier.ordinalId(), properties -> new DrainNullItem(tier, properties)));
        }
    }

    public static final Map<DeepNullTier, DeferredItem<DiscNullItem>> DISC_NULLS = new EnumMap<>(DeepNullTier.class);

    static {
        for (DeepNullTier tier : DeepNullTier.values()) {
            DISC_NULLS.put(tier, ITEMS.registerItem("disc_null_" + tier.ordinalId(), properties -> new DiscNullItem(tier, properties)));
        }
    }

    public static final Map<DeepNullTier, DeferredItem<DraftNullItem>> DRAFT_NULLS = new EnumMap<>(DeepNullTier.class);

    static {
        for (DeepNullTier tier : DeepNullTier.values()) {
            DRAFT_NULLS.put(tier, ITEMS.registerItem("draft_null_" + tier.ordinalId(), properties -> new DraftNullItem(tier, properties)));
        }
    }

    public static final DeferredItem<BlueprintItem> BLUEPRINT = ITEMS.registerItem("blueprint", BlueprintItem::new);

    static {
        TABS.register("main", () -> FabricCreativeModeTab.builder()
                .title(Component.translatable("itemGroup.nullexpansion"))
                .icon(() -> DRIP_NULLS.get(DeepNullTier.DIAMOND).get().getDefaultInstance())
                .displayItems((parameters, output) -> {
                    DRIP_NULLS.values().forEach(output::accept);
                    DEX_NULLS.values().forEach(output::accept);
                    output.accept(BAIT);
                    DIY_NULLS.values().forEach(output::accept);
                    DEPOT_NULLS.values().forEach(output::accept);
                    DRINK_NULLS.values().forEach(output::accept);
                    DESK_NULLS.values().forEach(output::accept);
                    DRAIN_NULLS.values().forEach(output::accept);
                    output.accept(ModFluids.LIQUID_XP_BUCKET);
                    DISC_NULLS.values().forEach(output::accept);
                    DRAFT_NULLS.values().forEach(output::accept);
                    output.accept(BLUEPRINT);
                    UPGRADES.values().forEach(output::accept);
                })
                .build());
    }

    private ModItems() {
    }
}
