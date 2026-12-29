package dev.deepdaddyttv.nullexpansion.draft;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.loader.api.FabricLoader;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.UUID;

/** Reads the builds on Building Gadgets' own templates and copy-paste gadgets, when that mod is there. */
final class GadgetTemplates {
    private static final String MOD = "buildinggadgets2";
    private static final @Nullable Reader READER = FabricLoader.getInstance().isModLoaded(MOD) ? Reader.find() : null;

    /** Building Gadgets has no API for this, so its methods are looked up by name. */
    private record Reader(MethodHandle hasCopy, MethodHandle id, MethodHandle data, MethodHandle copy, MethodHandle name) {
        private static @Nullable Reader find() {
            try {
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                Class<?> items = Class.forName("com.direwolf20.buildinggadgets2.util.GadgetNBT");
                Class<?> data = Class.forName("com.direwolf20.buildinggadgets2.common.worlddata.BG2Data");
                return new Reader(
                        lookup.findStatic(items, "hasCopyUUID", MethodType.methodType(boolean.class, ItemStack.class)),
                        lookup.findStatic(items, "getUUID", MethodType.methodType(UUID.class, ItemStack.class)),
                        lookup.findStatic(data, "get", MethodType.methodType(data, ServerLevel.class)),
                        lookup.findVirtual(data, "getCopyPasteListAsNBTMap", MethodType.methodType(CompoundTag.class, UUID.class, boolean.class)),
                        lookup.findStatic(items, "getTemplateName", MethodType.methodType(String.class, ItemStack.class)));
            } catch (ReflectiveOperationException changed) {
                NullExpansion.LOGGER.warn("This version of Building Gadgets keeps its templates in another way, so DraftNulls can't read them", changed);
                return null;
            }
        }
    }

    private GadgetTemplates() {
    }

    static boolean isTemplate(ItemStack stack) {
        try {
            return READER != null && BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(MOD) && (boolean) READER.hasCopy.invoke(stack);
        } catch (Throwable broken) {
            return false;
        }
    }

    static BuildCodes.@Nullable Named read(MinecraftServer server, ItemStack stack) {
        try {
            Object data = READER.data.invoke(server.overworld());
            // The build is saved under the item's own ID. Its copy ID only changes with every new copy.
            CompoundTag blocks = (CompoundTag) READER.copy.invoke(data, (UUID) READER.id.invoke(stack), false);
            return new BuildCodes.Named((String) READER.name.invoke(stack), BuildCodes.readTag(blocks));
        } catch (Throwable broken) {
            NullExpansion.LOGGER.warn("A template of Building Gadgets can't be read", broken);
            return null;
        }
    }
}
