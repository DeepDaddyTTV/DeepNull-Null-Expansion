package dev.deepdaddyttv.nullexpansion.registry;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.dex.DexLink;
import dev.deepdaddyttv.nullexpansion.drip.DripLink;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModComponents {
    public static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, NullExpansion.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DripLink>> DRIP_LINK = COMPONENTS.register(
            "drip_link", () -> DataComponentType.<DripLink>builder().persistent(DripLink.CODEC).networkSynchronized(DripLink.STREAM_CODEC).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DexLink>> DEX_LINK = COMPONENTS.register(
            "dex_link", () -> DataComponentType.<DexLink>builder().persistent(DexLink.CODEC).networkSynchronized(DexLink.STREAM_CODEC).build());

    private ModComponents() {
    }
}
