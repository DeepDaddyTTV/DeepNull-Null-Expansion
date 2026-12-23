package dev.deepdaddyttv.nullexpansion.dex;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/** What the Net Upgrade catches. */
public enum NetMode implements StringRepresentable {
    OFF, STORED, ANY;

    public static final Codec<NetMode> CODEC = StringRepresentable.fromEnum(NetMode::values);

    public NetMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public Component label() {
        return Component.translatable("nullexpansion.dex.net." + getSerializedName());
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
