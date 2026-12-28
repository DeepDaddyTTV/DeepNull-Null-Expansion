package dev.deepdaddyttv.nullexpansion.drink;

import dev.deepdaddyttv.nullexpansion.shelf.Shelf;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.LingeringPotionItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.Vec3;

/** What a DrinkNull does with one of its potions. */
public final class Potions {
    /** Drinking a potion by hand takes this long, so that the DrinkNull's button and rules aren't faster. */
    static final int DRINK_TICKS = 32;
    /** A lasting effect is renewed when this little of it is left. */
    private static final int RENEW_TICKS = 100;

    private Potions() {
    }

    /** Every bottled potion, from any mod. Tipped arrows also carry an effect but stay out. */
    static boolean isPotion(ItemStack stack) {
        return stack.getItem() instanceof PotionItem
                || stack.has(DataComponents.POTION_CONTENTS) && (isDrinkable(stack) || stack.getItem() instanceof ProjectileItem && stack.getMaxStackSize() == 1);
    }

    public static boolean isDrinkable(ItemStack stack) {
        return stack.has(DataComponents.CONSUMABLE);
    }

    /** Drinks one at once, like a player who has just finished the bottle. */
    static void drink(ServerPlayer player, ShelfVault vault, Shelf.Entry entry) {
        ItemStack bottle = entry.item().toStack(1);
        ItemStack left = bottle.finishUsingItem(player.level(), player);
        if (entry.item().matches(left)) {
            return;
        }
        vault.shelf().remove(entry.item(), 1);
        if (!left.isEmpty()) {
            player.getInventory().placeItemBackInInventory(left);
        }
    }

    static void throwOne(ServerPlayer player, ShelfVault vault, Shelf.Entry entry) {
        ItemStack bottle = entry.item().toStack(1);
        if (!(bottle.getItem() instanceof ProjectileItem item)) {
            return;
        }
        ServerLevel level = player.level();
        Projectile.spawnProjectileFromRotation((in, thrower, stack) -> {
            Projectile thrown = item.asProjectile(in, new Vec3(thrower.getX(), thrower.getEyeY() - 0.1D, thrower.getZ()), stack, thrower.getDirection());
            thrown.setOwner(thrower);
            return thrown;
        }, level, bottle, player, -20.0F, 0.5F, 1.0F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                bottle.getItem() instanceof LingeringPotionItem ? SoundEvents.LINGERING_POTION_THROW : SoundEvents.SPLASH_POTION_THROW,
                SoundSource.PLAYERS, 0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        player.awardStat(Stats.ITEM_USED.get(bottle.getItem()));
        if (!player.hasInfiniteMaterials()) {
            vault.shelf().remove(entry.item(), 1);
        }
    }

    /** The first potion whose rule asks for it now, or null. */
    static Shelf.Entry wantedNow(ServerPlayer player, ShelfVault vault) {
        for (var rule : vault.drinkRules().entrySet()) {
            Shelf.Entry entry = vault.shelf().entry(rule.getKey());
            if (entry != null && rule.getValue().appliesTo(player) && isDrinkable(entry.item().toStack(1)) && helps(player, entry.item().toStack(1), rule.getValue())) {
                return entry;
            }
        }
        return null;
    }

    /** Whether the potion would change anything: an instant effect does, one that is already running doesn't. */
    private static boolean helps(ServerPlayer player, ItemStack potion, DrinkRule rule) {
        for (MobEffectInstance effect : potion.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).getAllEffects()) {
            if (effect.getEffect().value().isInstantenous()) {
                if (rule != DrinkRule.KEEP_ACTIVE) {
                    return true;
                }
                continue;
            }
            MobEffectInstance running = player.getEffect(effect.getEffect());
            if (running == null || running.getAmplifier() <= effect.getAmplifier() && !running.isInfiniteDuration()
                    && running.getDuration() <= Math.min(RENEW_TICKS, effect.getDuration() / 4)) {
                return true;
            }
        }
        return false;
    }
}
