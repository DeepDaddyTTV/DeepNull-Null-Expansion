package dev.deepdaddyttv.nullexpansion.dex;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;

import java.util.UUID;

/** What a DexNull item carries: the ID of its vault, and the few facts its tooltip shows. */
public record DexLink(UUID id, Component selected, int selectedCount, int kinds) {
    public static final Codec<DexLink> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(DexLink::id),
            ComponentSerialization.CODEC.optionalFieldOf("selected", CommonComponents.EMPTY).forGetter(DexLink::selected),
            Codec.INT.optionalFieldOf("selected_count", 0).forGetter(DexLink::selectedCount),
            Codec.INT.optionalFieldOf("kinds", 0).forGetter(DexLink::kinds)
    ).apply(instance, DexLink::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, DexLink> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, DexLink::id,
            ComponentSerialization.STREAM_CODEC, DexLink::selected,
            ByteBufCodecs.VAR_INT, DexLink::selectedCount,
            ByteBufCodecs.VAR_INT, DexLink::kinds,
            DexLink::new);

    static DexLink of(MinecraftServer server, DexVault vault) {
        StoredMob selected = vault.selected();
        return selected == null ? new DexLink(vault.id(), CommonComponents.EMPTY, 0, 0)
                : new DexLink(vault.id(), Mobs.view(server.overworld(), selected).name(), selected.count(), vault.mobs().size());
    }
}
