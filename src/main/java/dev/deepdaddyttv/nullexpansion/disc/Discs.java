package dev.deepdaddyttv.nullexpansion.disc;

import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;
import java.util.function.Supplier;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxPlayable;
import net.minecraft.world.item.JukeboxSong;

/** What a music disc says about its song. */
public final class Discs {
    private static final String SEPARATOR = " - ";

    private Discs() {
    }

    /** The registries of the server the game is connected to, set by the client. */
    private static Supplier<HolderLookup.@Nullable Provider> clientRegistries = () -> null;

    public static void setClientRegistries(Supplier<HolderLookup.@Nullable Provider> registries) {
        clientRegistries = registries;
    }

    /** The song on a disc, from the world that is open. */
    static Optional<Holder<JukeboxSong>> songOf(ItemStack stack) {
        JukeboxPlayable playable = stack.get(DataComponents.JUKEBOX_PLAYABLE);
        if (playable == null || playable.song().holder().isPresent()) {
            return playable == null ? Optional.empty() : playable.song().holder();
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        HolderLookup.Provider registries = server == null ? clientRegistries.get() : server.registryAccess();
        return registries == null ? Optional.empty() : registries.lookupOrThrow(Registries.JUKEBOX_SONG).get(playable.song().key()).map(song -> song);
    }

    public static boolean isDisc(ItemStack stack) {
        return songOf(stack).isPresent();
    }

    /** "Lena Raine - Pigstep", or the item's name when it has no song. */
    public static Component song(ItemStack disc) {
        return songOf(disc).map(song -> song.value().description()).orElseGet(disc::getHoverName);
    }

    public static String title(ItemStack disc) {
        String song = song(disc).getString();
        int split = song.indexOf(SEPARATOR);
        return split < 0 ? song : song.substring(split + SEPARATOR.length());
    }

    /** Empty when the song doesn't name one. */
    public static String artist(ItemStack disc) {
        String song = song(disc).getString();
        int split = song.indexOf(SEPARATOR);
        return split < 0 ? "" : song.substring(0, split);
    }
}
