package dev.deepdaddyttv.nullexpansion.registry;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.compat.DeferredHolder;
import dev.deepdaddyttv.nullexpansion.compat.DeferredRegister;
import dev.deepdaddyttv.nullexpansion.dex.DexLink;
import dev.deepdaddyttv.nullexpansion.diy.DiyLink;
import dev.deepdaddyttv.nullexpansion.diy.ToolForm;
import dev.deepdaddyttv.nullexpansion.draft.BuildRef;
import dev.deepdaddyttv.nullexpansion.draft.DraftLink;
import dev.deepdaddyttv.nullexpansion.drain.Drain;
import dev.deepdaddyttv.nullexpansion.drip.DripLink;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfLink;
import dev.deepdaddyttv.nullexpansion.upgrade.Ender;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;

public final class ModComponents {
    public static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, NullExpansion.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DripLink>> DRIP_LINK = COMPONENTS.register(
            "drip_link", () -> DataComponentType.<DripLink>builder().persistent(DripLink.CODEC).networkSynchronized(DripLink.STREAM_CODEC).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DexLink>> DEX_LINK = COMPONENTS.register(
            "dex_link", () -> DataComponentType.<DexLink>builder().persistent(DexLink.CODEC).networkSynchronized(DexLink.STREAM_CODEC).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DiyLink>> DIY_LINK = COMPONENTS.register(
            "diy_link", () -> DataComponentType.<DiyLink>builder().persistent(DiyLink.CODEC).networkSynchronized(DiyLink.STREAM_CODEC).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ShelfLink>> SHELF_LINK = COMPONENTS.register(
            "shelf_link", () -> DataComponentType.<ShelfLink>builder().persistent(ShelfLink.CODEC).networkSynchronized(ShelfLink.STREAM_CODEC).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Drain>> DRAIN = COMPONENTS.register(
            "drain", () -> DataComponentType.<Drain>builder().persistent(Drain.CODEC).networkSynchronized(Drain.STREAM_CODEC).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DraftLink>> DRAFT_LINK = COMPONENTS.register(
            "draft_link", () -> DataComponentType.<DraftLink>builder().persistent(DraftLink.CODEC).networkSynchronized(DraftLink.STREAM_CODEC).build());

    /** The build on a Blueprint. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BuildRef>> BLUEPRINT = COMPONENTS.register(
            "blueprint", () -> DataComponentType.<BuildRef>builder().persistent(BuildRef.CODEC).networkSynchronized(BuildRef.STREAM_CODEC).build());

    /** The first corner marked with an empty Blueprint. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> BLUEPRINT_CORNER = COMPONENTS.register(
            "blueprint_corner", () -> DataComponentType.<GlobalPos>builder().persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC).build());

    /** On a tool that is a DIYNull. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ToolForm>> TOOL_FORM = COMPONENTS.register(
            "tool_form", () -> DataComponentType.<ToolForm>builder().persistent(ToolForm.CODEC).networkSynchronized(ToolForm.STREAM_CODEC).build());

    /** On an Ender Upgrade that was linked at a Null of this mod. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Ender.Target>> ENDER_TARGET = COMPONENTS.register(
            "ender_target", () -> DataComponentType.<Ender.Target>builder().persistent(Ender.Target.CODEC).networkSynchronized(Ender.Target.STREAM_CODEC).build());
    /** The Ender Upgrade in a Null of this mod. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Ender.Installed>> ENDER_INSTALLED = COMPONENTS.register(
            "ender_installed", () -> DataComponentType.<Ender.Installed>builder().persistent(Ender.Installed.CODEC).networkSynchronized(Ender.Installed.STREAM_CODEC).build());

    private ModComponents() {
    }
}
