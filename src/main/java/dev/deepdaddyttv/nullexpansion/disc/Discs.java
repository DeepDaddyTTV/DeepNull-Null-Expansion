package dev.deepdaddyttv.nullexpansion.disc;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;

/** What a music disc says about its song. */
public final class Discs {
    private static final String SEPARATOR = " - ";

    private Discs() {
    }

    public static boolean isDisc(ItemStack stack) {
        return JukeboxSong.fromStack(stack).isPresent();
    }

    /** "Lena Raine - Pigstep", or the item's name when it has no song. */
    public static Component song(ItemStack disc) {
        return JukeboxSong.fromStack(disc).map(song -> song.value().description()).orElseGet(disc::getHoverName);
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
