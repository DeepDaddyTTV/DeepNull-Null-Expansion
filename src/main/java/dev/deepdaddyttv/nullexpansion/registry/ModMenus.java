package dev.deepdaddyttv.nullexpansion.registry;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.dex.DexMenu;
import dev.deepdaddyttv.nullexpansion.diy.DiyMenu;
import dev.deepdaddyttv.nullexpansion.drip.DripMenu;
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

    private ModMenus() {
    }
}
