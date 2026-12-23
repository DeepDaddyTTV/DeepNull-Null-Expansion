package dev.deepdaddyttv.nullexpansion.drip;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

/** What a DripNull item carries: the ID of its vault, and the few facts its tooltip shows. */
public record DripLink(UUID id, int selected, String name, boolean worn, int returned) {
    public static final Codec<DripLink> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(DripLink::id),
            Codec.INT.optionalFieldOf("selected", 0).forGetter(DripLink::selected),
            Codec.STRING.optionalFieldOf("name", "").forGetter(DripLink::name),
            Codec.BOOL.optionalFieldOf("worn", false).forGetter(DripLink::worn),
            Codec.INT.optionalFieldOf("returned", 0).forGetter(DripLink::returned)
    ).apply(instance, DripLink::new));
    public static final StreamCodec<ByteBuf, DripLink> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, DripLink::id,
            ByteBufCodecs.VAR_INT, DripLink::selected,
            ByteBufCodecs.STRING_UTF8, DripLink::name,
            ByteBufCodecs.BOOL, DripLink::worn,
            ByteBufCodecs.VAR_INT, DripLink::returned,
            DripLink::new);

    static DripLink of(DripVault vault) {
        return new DripLink(vault.id(), vault.selected(), vault.loadout(vault.selected()).name(),
                vault.worn() == vault.selected(), vault.returnedStacks());
    }

    /** A loadout's name, or "Loadout 3" when it has none. */
    public static Component displayName(int index, String name) {
        return name.isBlank() ? Component.translatable("nullexpansion.drip.loadout", index + 1) : Component.literal(name);
    }
}
