package dev.deepdaddyttv.nullexpansion.compat;

import com.mojang.serialization.Codec;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** Data that is saved with the world through a codec. */
public abstract class WorldData<T extends WorldData<T>> extends SavedData {
    /** @param file the name in the world's data folder */
    public record Type<T extends WorldData<T>>(String file, Supplier<T> empty, Codec<T> codec) {
        private Factory<T> factory() {
            return new Factory<>(empty, (tag, registries) -> codec
                    .parse(registries.createSerializationContext(NbtOps.INSTANCE), tag)
                    // Thrown on purpose: Minecraft logs it. Everything that can be read on its own is kept by the codecs themselves.
                    .getOrThrow(problem -> new IllegalStateException(file + " can't be read: " + problem)), null);
        }

        public T get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(factory(), file);
        }

        public @Nullable T find(MinecraftServer server) {
            return server.overworld().getDataStorage().get(factory(), file);
        }

        public void set(MinecraftServer server, T data) {
            DimensionDataStorage storage = server.overworld().getDataStorage();
            storage.set(file, data);
        }
    }

    protected abstract Type<T> type();

    @SuppressWarnings("unchecked")
    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        Tag data = type().codec().encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), (T) this)
                .resultOrPartial(problem -> NullExpansion.LOGGER.error("{} wasn't saved completely: {}", type().file(), problem)).orElse(null);
        return data instanceof CompoundTag saved ? saved : tag;
    }
}
