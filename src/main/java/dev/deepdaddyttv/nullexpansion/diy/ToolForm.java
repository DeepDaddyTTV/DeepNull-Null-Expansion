package dev.deepdaddyttv.nullexpansion.diy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import dev.deepdaddyttv.nullexpansion.compat.ItemStackTemplate;

import java.util.UUID;

/**
 * Marks a tool that a DIYNull has turned into. The stack is the stored tool itself, so it does everything the tool does.
 *
 * @param token  matches the vault only for the latest change, so a copied stack can't put its tool back twice
 * @param diyNull the DIYNull to turn back into
 */
public record ToolForm(UUID vault, UUID token, ItemStackTemplate diyNull) {
    public static final Codec<ToolForm> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("vault").forGetter(ToolForm::vault),
            UUIDUtil.STRING_CODEC.fieldOf("token").forGetter(ToolForm::token),
            ItemStackTemplate.CODEC.fieldOf("null").forGetter(ToolForm::diyNull)
    ).apply(instance, ToolForm::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, ToolForm> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ToolForm::vault,
            UUIDUtil.STREAM_CODEC, ToolForm::token,
            ItemStackTemplate.STREAM_CODEC, ToolForm::diyNull,
            ToolForm::new);
}
