package dev.deepdaddyttv.nullexpansion.diy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/** What a DIYNull item carries: the ID of its vault, and the few facts its tooltip shows. */
public record DiyLink(UUID id, Component selected, int tools) {
    public static final Codec<DiyLink> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(DiyLink::id),
            ComponentSerialization.CODEC.optionalFieldOf("selected", CommonComponents.EMPTY).forGetter(DiyLink::selected),
            Codec.INT.optionalFieldOf("tools", 0).forGetter(DiyLink::tools)
    ).apply(instance, DiyLink::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, DiyLink> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, DiyLink::id,
            ComponentSerialization.STREAM_CODEC, DiyLink::selected,
            ByteBufCodecs.VAR_INT, DiyLink::tools,
            DiyLink::new);

    static DiyLink of(DiyVault vault) {
        ItemStack selected = vault.tool(vault.selected());
        return new DiyLink(vault.id(), selected.isEmpty() ? CommonComponents.EMPTY : selected.getHoverName(), vault.toolCount());
    }
}
