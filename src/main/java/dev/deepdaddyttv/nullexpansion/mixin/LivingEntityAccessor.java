package dev.deepdaddyttv.nullexpansion.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
    @Accessor("lastHurtByPlayerTime")
    void nullexpansion$setLastHurtByPlayerTime(int ticks);

    @Invoker("dropAllDeathLoot")
    void nullexpansion$dropAllDeathLoot(ServerLevel level, DamageSource source);

    @Accessor("jumping")
    boolean nullexpansion$isJumping();
}
