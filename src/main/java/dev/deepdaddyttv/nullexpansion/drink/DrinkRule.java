package dev.deepdaddyttv.nullexpansion.drink;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;

import java.util.function.Predicate;

/** When a carried DrinkNull drinks a potion for its owner. */
public enum DrinkRule implements StringRepresentable {
    NEVER("never", player -> false),
    LOW_HEALTH("low_health", player -> player.getHealth() < 8.0F && player.getHealth() < player.getMaxHealth()),
    BURNING("burning", ServerPlayer::isOnFire),
    UNDERWATER("underwater", ServerPlayer::isUnderWater),
    FALLING("falling", player -> player.fallDistance > 3.0D && !player.onGround() && !player.isFallFlying() && !player.getAbilities().flying),
    KEEP_ACTIVE("keep_active", player -> true);

    public static final Codec<DrinkRule> CODEC = StringRepresentable.fromEnum(DrinkRule::values);

    private final String name;
    private final Predicate<ServerPlayer> now;

    DrinkRule(String name, Predicate<ServerPlayer> now) {
        this.name = name;
        this.now = now;
    }

    public boolean appliesTo(ServerPlayer player) {
        return now.test(player);
    }

    public DrinkRule next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public Component label() {
        return Component.translatable("nullexpansion.drink.rule." + name);
    }

    public Component description() {
        return Component.translatable("nullexpansion.drink.rule." + name + ".tooltip");
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
