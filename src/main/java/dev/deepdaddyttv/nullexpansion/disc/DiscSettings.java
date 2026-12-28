package dev.deepdaddyttv.nullexpansion.disc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** How a DiscNull goes through its discs, and whether others nearby hear it while it is carried. */
public record DiscSettings(boolean shuffle, boolean repeat, boolean everyone) {
    public static final DiscSettings DEFAULT = new DiscSettings(false, false, false);
    public static final Codec<DiscSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("shuffle", false).forGetter(DiscSettings::shuffle),
            Codec.BOOL.optionalFieldOf("repeat", false).forGetter(DiscSettings::repeat),
            Codec.BOOL.optionalFieldOf("everyone", false).forGetter(DiscSettings::everyone)
    ).apply(instance, DiscSettings::new));

    public DiscSettings withShuffle(boolean on) {
        return new DiscSettings(on, repeat, everyone);
    }

    public DiscSettings withRepeat(boolean on) {
        return new DiscSettings(shuffle, on, everyone);
    }

    public DiscSettings withEveryone(boolean on) {
        return new DiscSettings(shuffle, repeat, on);
    }
}
