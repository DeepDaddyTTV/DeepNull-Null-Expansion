package dev.deepdaddyttv.nullexpansion.disc;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxPlayable;
import net.minecraft.world.item.JukeboxSong;
import net.neoforged.neoforge.common.CommonHooks;

import java.util.Optional;

/** What a music disc says about its song. */
public final class Discs {
    private static final String SEPARATOR = " - ";

    private Discs() {
    }

    /** The song on a disc, from the world that is open. */
    static Optional<Holder<JukeboxSong>> songOf(ItemStack stack) {
        JukeboxPlayable playable = stack.get(DataComponents.JUKEBOX_PLAYABLE);
        if (playable == null || playable.song().holder().isPresent()) {
            return playable == null ? Optional.empty() : playable.song().holder();
        }
        HolderLookup<JukeboxSong> songs = CommonHooks.resolveLookup(Registries.JUKEBOX_SONG);
        return songs == null ? Optional.empty() : songs.get(playable.song().key()).map(song -> song);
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
