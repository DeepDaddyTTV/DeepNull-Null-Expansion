package dev.deepdaddyttv.nullexpansion.drink;

import dev.deepdaddyttv.nullexpansion.shelf.Shelf;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;

/** The Auto-Throw Upgrade: throws splash and lingering potions by their rules, without hitting friends. */
final class AutoThrow {
    private static final double RANGE = 8.0D;
    /** How far a splash reaches. */
    private static final double SPLASH = 4.0D;

    private AutoThrow() {
    }

    /** Throws the first potion whose rule asks for it now. Returns what to tell the player, or null when nothing was thrown. */
    static @Nullable Component tick(ServerPlayer player, ShelfVault vault) {
        for (var rule : vault.drinkRules().entrySet()) {
            Shelf.Entry entry = rule.getValue().isForThrowing() ? vault.shelf().entry(rule.getKey()) : null;
            if (entry == null) {
                continue;
            }
            ItemStack potion = entry.item().toStack(1);
            Component name = potion.getHoverName();
            if (rule.getValue() == DrinkRule.AT_FEET) {
                if (DrinkRule.AT_FEET.appliesTo(player) && !hurts(player, potion) && Potions.helps(player, potion, DrinkRule.AT_FEET)) {
                    Potions.throwAt(player, vault, entry, player.position());
                    return Component.translatable("nullexpansion.drink.message.threw_feet", name, entry.count());
                }
                continue;
            }
            Mob monster = target(player, potion);
            if (monster != null) {
                Potions.throwAt(player, vault, entry, monster.position().add(monster.getDeltaMovement()).add(0.0D, monster.getBbHeight() * 0.3D, 0.0D));
                return Component.translatable("nullexpansion.drink.message.threw", name, monster.getName(), entry.count());
            }
        }
        return null;
    }

    /** The nearest monster that is after the player, that the potion hurts and that can be hit without hitting a friend. */
    private static @Nullable Mob target(ServerPlayer player, ItemStack potion) {
        return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(RANGE), mob -> mob instanceof Enemy && mob.isAlive()
                        && mob.getTarget() == player && mob.distanceTo(player) <= RANGE && mob.distanceTo(player) > SPLASH && player.hasLineOfSight(mob)
                        && hurts(mob, potion) && !friendsNear(player, mob.position()))
                .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
    }

    private static boolean friendsNear(ServerPlayer player, Vec3 position) {
        return !player.level().getEntitiesOfClass(LivingEntity.class, net.minecraft.world.phys.AABB.ofSize(position, SPLASH * 2, SPLASH * 2, SPLASH * 2),
                other -> other instanceof Player someone && !someone.isSpectator() || other instanceof AbstractVillager
                        || other instanceof OwnableEntity pet && pet.getOwnerReference() != null).isEmpty();
    }

    /** Whether a potion does this mob harm, no good, and more than it already has. Undead mobs take Healing as harm and Harming as healing. */
    private static boolean hurts(LivingEntity mob, ItemStack potion) {
        boolean hurts = false;
        for (MobEffectInstance effect : potion.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).getAllEffects()) {
            boolean health = effect.is(MobEffects.INSTANT_HEALTH) || effect.is(MobEffects.INSTANT_DAMAGE);
            boolean harmful = effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL;
            if (health && mob.isInvertedHealAndHarm()) {
                harmful = !harmful;
            }
            if (effect.getEffect().value().getCategory() == MobEffectCategory.BENEFICIAL && !harmful || health && !harmful) {
                return false;
            }
            hurts |= harmful && (health || mob.canBeAffected(effect) && !mob.hasEffect(effect.getEffect()));
        }
        return hurts;
    }
}
