package dev.deepdaddyttv.nullexpansion.desk;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.nullexpansion.shelf.Shelf;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;

import java.util.LinkedHashMap;
import java.util.Map;

/** What a DeskNull that makes books holds next to its enchantments: plain books, a finished book, and the choices for the next one. */
public final class Desk {
    public static Codec<Desk> codec(Codec<ItemStack> items) {
        return RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.optionalFieldOf("plain_books", 0).forGetter(Desk::plainBooks),
                items.optionalFieldOf("finished", ItemStack.EMPTY).forGetter(Desk::finished)
        ).apply(instance, Desk::new));
    }

    private int plainBooks;
    private ItemStack finished;
    /** Not saved: the choices are gone when the world closes. */
    private final Map<ItemVariant, Integer> chosen = new LinkedHashMap<>();

    public Desk(int plainBooks, ItemStack finished) {
        this.plainBooks = Math.max(0, plainBooks);
        this.finished = finished;
    }

    int plainBooks() {
        return plainBooks;
    }

    void setPlainBooks(int count) {
        plainBooks = count;
    }

    ItemStack finished() {
        return finished;
    }

    void setFinished(ItemStack book) {
        finished = book;
    }

    /** The enchantments and levels for the next book, in the order they were picked. */
    Map<ItemVariant, Integer> chosen() {
        return chosen;
    }

    /** Lowers or drops choices that the stored books no longer allow. */
    void fitChoices(Shelf shelf) {
        chosen.replaceAll((key, level) -> Math.min(level, Books.highestLevel(Books.enchantment(key.toStack(1)), shelf.count(key))));
        chosen.values().removeIf(level -> level <= 0);
    }
}
