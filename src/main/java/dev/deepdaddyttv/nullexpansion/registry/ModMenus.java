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
import dev.deepdaddyttv.nullexpansion.menu.MenuOpening;
import dev.deepdaddyttv.nullexpansion.compat.DeferredHolder;
import dev.deepdaddyttv.nullexpansion.compat.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, NullExpansion.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<DripMenu>> DRIP_NULL =
            MENUS.register("drip_null", () -> MenuOpening.type(DripMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DexMenu>> DEX_NULL =
            MENUS.register("dex_null", () -> MenuOpening.type(DexMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DiyMenu>> DIY_NULL =
            MENUS.register("diy_null", () -> MenuOpening.type(DiyMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DepotMenu>> DEPOT_NULL =
            MENUS.register("depot_null", () -> MenuOpening.type(DepotMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DrinkMenu>> DRINK_NULL =
            MENUS.register("drink_null", () -> MenuOpening.type(DrinkMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DeskMenu>> DESK_NULL =
            MENUS.register("desk_null", () -> MenuOpening.type(DeskMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DrainMenu>> DRAIN_NULL =
            MENUS.register("drain_null", () -> MenuOpening.type(DrainMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DiscMenu>> DISC_NULL =
            MENUS.register("disc_null", () -> MenuOpening.type(DiscMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<DraftMenu>> DRAFT_NULL =
            MENUS.register("draft_null", () -> MenuOpening.type(DraftMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<UpgradeMenu>> UPGRADES =
            MENUS.register("upgrades", () -> MenuOpening.type(UpgradeMenu::new));

    private ModMenus() {
    }
}
