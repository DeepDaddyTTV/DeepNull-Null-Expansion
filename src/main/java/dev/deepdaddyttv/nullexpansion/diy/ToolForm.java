package dev.deepdaddyttv.nullexpansion.diy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.Optional;
import java.util.UUID;

/**
 * Marks a tool that a DIYNull has turned into. The stack is the stored tool itself, so it does everything the tool does.
 *
 * @param token  matches the vault only for the latest change, so a copied stack can't put its tool back twice
 * @param diyNull the DIYNull to turn back into
 * @param fuel    how the tool burns. A wooden tool is fuel, but the DIYNull behind it is not, so the stack goes without it.
 */
public record ToolForm(UUID vault, UUID token, ItemStackTemplate diyNull, Optional<CookingFuel> fuel) {
    public static final Codec<ToolForm> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("vault").forGetter(ToolForm::vault),
            UUIDUtil.STRING_CODEC.fieldOf("token").forGetter(ToolForm::token),
            ItemStackTemplate.CODEC.fieldOf("null").forGetter(ToolForm::diyNull),
            CookingFuel.CODEC.optionalFieldOf("fuel").forGetter(ToolForm::fuel)
    ).apply(instance, ToolForm::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, ToolForm> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ToolForm::vault,
            UUIDUtil.STREAM_CODEC, ToolForm::token,
            ItemStackTemplate.STREAM_CODEC, ToolForm::diyNull,
            ByteBufCodecs.optional(CookingFuel.STREAM_CODEC), ToolForm::fuel,
            ToolForm::new);
}
