package dev.deepdaddyttv.nullexpansion.registry;

import dev.deepdaddyttv.nullexpansion.depot.DepotMenu;
import dev.deepdaddyttv.nullexpansion.desk.DeskMenu;
import dev.deepdaddyttv.nullexpansion.dex.DexMenu;
import dev.deepdaddyttv.nullexpansion.disc.DiscMenu;
import dev.deepdaddyttv.nullexpansion.diy.DiyMenu;
import dev.deepdaddyttv.nullexpansion.draft.DraftMenu;
import dev.deepdaddyttv.nullexpansion.drain.DrainMenu;
import dev.deepdaddyttv.nullexpansion.drink.DrinkMenu;
import dev.deepdaddyttv.nullexpansion.drip.DripMenu;
import dev.deepdaddyttv.nullexpansion.menu.UpgradeMenu;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, NullExpansion.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<DripMenu>> DRIP_NULL =
            MENUS.register("drip_null", () -> IMenuTypeExtension.create(DripMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DexMenu>> DEX_NULL =
            MENUS.register("dex_null", () -> IMenuTypeExtension.create(DexMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DiyMenu>> DIY_NULL =
            MENUS.register("diy_null", () -> IMenuTypeExtension.create(DiyMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DepotMenu>> DEPOT_NULL =
            MENUS.register("depot_null", () -> IMenuTypeExtension.create(DepotMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DrinkMenu>> DRINK_NULL =
            MENUS.register("drink_null", () -> IMenuTypeExtension.create(DrinkMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DeskMenu>> DESK_NULL =
            MENUS.register("desk_null", () -> IMenuTypeExtension.create(DeskMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DrainMenu>> DRAIN_NULL =
            MENUS.register("drain_null", () -> IMenuTypeExtension.create(DrainMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DiscMenu>> DISC_NULL =
            MENUS.register("disc_null", () -> IMenuTypeExtension.create(DiscMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DraftMenu>> DRAFT_NULL =
            MENUS.register("draft_null", () -> IMenuTypeExtension.create(DraftMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<UpgradeMenu>> UPGRADES =
            MENUS.register("upgrades", () -> IMenuTypeExtension.create(UpgradeMenu::new));

    private ModMenus() {
    }
}
