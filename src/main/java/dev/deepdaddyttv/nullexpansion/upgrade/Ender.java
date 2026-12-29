package dev.deepdaddyttv.nullexpansion.upgrade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.deepdaddyttv.deepnullreforged.inventory.DisabledItems;
import dev.deepdaddyttv.deepnullreforged.item.EnderUpgradeItem;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The Ender Upgrade in a Null of this mod. The card names the Null it was linked at, and a Null with that card shows the
 * linked Null's contents. Its own contents wait until the card is taken out, so nothing is ever lost.
 */
public final class Ender {
    /** On a card: the kind of Null it was linked at, tier included, and the ID of that Null's contents. */
    public record Target(Identifier item, UUID contents) {
        public static final Codec<Target> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("item").forGetter(Target::item),
                UUIDUtil.STRING_CODEC.fieldOf("contents").forGetter(Target::contents)
        ).apply(instance, Target::new));
        public static final StreamCodec<ByteBuf, Target> STREAM_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, Target::item,
                UUIDUtil.STREAM_CODEC, Target::contents,
                Target::new);
    }

    /** On a Null: the card in it, and the ID of the contents it had before. */
    public record Installed(ItemStackTemplate card, UUID own) {
        public static final Codec<Installed> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ItemStackTemplate.CODEC.fieldOf("card").forGetter(Installed::card),
                UUIDUtil.STRING_CODEC.fieldOf("own").forGetter(Installed::own)
        ).apply(instance, Installed::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Installed> STREAM_CODEC = StreamCodec.composite(
                ItemStackTemplate.STREAM_CODEC, Installed::card,
                UUIDUtil.STREAM_CODEC, Installed::own,
                Installed::new);
    }

    private Ender() {
    }

    public static @Nullable Target target(ItemStack card) {
        return card.get(ModComponents.ENDER_TARGET.get());
    }

    public static ItemStack card(ItemStack stack) {
        Installed installed = stack.get(ModComponents.ENDER_INSTALLED.get());
        return installed == null ? ItemStack.EMPTY : installed.card().create();
    }

    /** Whether a card can go in this Null: a new one, or one linked at a Null of the same kind and tier. */
    static boolean fits(ItemStack card, Item item) {
        Target target = target(card);
        return !EnderUpgradeItem.isLinked(card) && (target == null || target.item.equals(BuiltInRegistries.ITEM.getKey(item)));
    }

    /** Links a card at a Null and says how it went. */
    static Component link(MinecraftServer server, ItemStack stack, ItemStack card) {
        // A card that a DeepNull uses may be the only way to the items on it.
        if (EnderUpgradeItem.isLinked(card)) {
            return Component.translatable("nullexpansion.ender.used_by_deepnull");
        }
        if (target(card) == null && DisabledItems.isDisabled(card)) {
            return Component.translatable("nullexpansion.ender.disabled");
        }
        write(server, stack, card);
        return Component.translatable("nullexpansion.ender.linked", stack.getItem().getName(stack));
    }

    private static void write(MinecraftServer server, ItemStack stack, ItemStack card) {
        card.set(ModComponents.ENDER_TARGET.get(), new Target(BuiltInRegistries.ITEM.getKey(stack.getItem()), ((UpgradableNull) stack.getItem()).contentsId(server, stack)));
        card.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
    }

    /** Puts a card in, linking a new one at this Null, or with an empty stack takes it out. */
    static void setCard(MinecraftServer server, ItemStack stack, ItemStack card) {
        UpgradableNull item = (UpgradableNull) stack.getItem();
        Installed before = stack.get(ModComponents.ENDER_INSTALLED.get());
        UUID own = before == null ? item.contentsId(server, stack) : before.own();
        if (card.isEmpty()) {
            if (before != null) {
                stack.remove(ModComponents.ENDER_INSTALLED.get());
                item.useContents(server, stack, own);
            }
            return;
        }
        if (before != null && !card.has(ModComponents.ENDER_TARGET.get())) {
            item.useContents(server, stack, own);
        }
        ItemStack kept = card.copyWithCount(1);
        if (target(kept) == null) {
            write(server, stack, kept);
        }
        stack.set(ModComponents.ENDER_INSTALLED.get(), new Installed(ItemStackTemplate.fromNonEmptyStack(kept), own));
        item.useContents(server, stack, target(kept).contents());
    }
}
