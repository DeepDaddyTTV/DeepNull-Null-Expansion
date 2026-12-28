package dev.deepdaddyttv.nullexpansion.shelf;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

/** What the item of a Null with a list carries: the ID of its vault, and the few facts its tooltip shows. */
public record ShelfLink(UUID id, Component selected, int selectedCount, int total, boolean drinkable) {
    public static final Codec<ShelfLink> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(ShelfLink::id),
            ComponentSerialization.CODEC.optionalFieldOf("selected", CommonComponents.EMPTY).forGetter(ShelfLink::selected),
            Codec.INT.optionalFieldOf("selected_count", 0).forGetter(ShelfLink::selectedCount),
            Codec.INT.optionalFieldOf("total", 0).forGetter(ShelfLink::total),
            Codec.BOOL.optionalFieldOf("drinkable", false).forGetter(ShelfLink::drinkable)
    ).apply(instance, ShelfLink::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShelfLink> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ShelfLink::id,
            ComponentSerialization.STREAM_CODEC, ShelfLink::selected,
            ByteBufCodecs.VAR_INT, ShelfLink::selectedCount,
            ByteBufCodecs.VAR_INT, ShelfLink::total,
            ByteBufCodecs.BOOL, ShelfLink::drinkable,
            ShelfLink::new);

    public ShelfLink(UUID id, Component selected, int selectedCount, int total) {
        this(id, selected, selectedCount, total, false);
    }

    /** The same for a selected potion that is drunk, which the client has to know to start drinking. */
    public ShelfLink asDrinkable() {
        return new ShelfLink(id, selected, selectedCount, total, true);
    }
}
