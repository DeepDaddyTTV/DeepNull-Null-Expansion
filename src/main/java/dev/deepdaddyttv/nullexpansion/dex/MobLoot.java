package dev.deepdaddyttv.nullexpansion.dex;

import com.mojang.authlib.GameProfile;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.mixin.LivingEntityAccessor;
import dev.deepdaddyttv.nullexpansion.mixin.LootTableAccessor;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jetbrains.annotations.Nullable;

/** What the Farm and Duplicator Upgrades do with one stored mob. */
public final class MobLoot {
    static final GameProfile FARMER = new GameProfile(
            UUID.nameUUIDFromBytes("nullexpansion:dexnull".getBytes(StandardCharsets.UTF_8)), "[DexNull]");
    /** Mobs whose head only a charged Creeper gets in Minecraft. */
    private static final Map<EntityType<?>, Item> HEADS = Map.of(
            EntityType.ZOMBIE, Items.ZOMBIE_HEAD,
            EntityType.SKELETON, Items.SKELETON_SKULL,
            EntityType.CREEPER, Items.CREEPER_HEAD,
            EntityType.PIGLIN, Items.PIGLIN_HEAD);
    /** What a copy keeps of the mob it is made from: its looks, and nothing it could carry. */
    private static final List<String> COPIED = List.of("Size", "size", "IsBaby", "variant", "Variant", "Type");

    /** The mob whose drops are being caught right now, and what it dropped so far. */
    private static @Nullable LivingEntity farmed;
    private static final List<ItemStack> DROPS = new ArrayList<>();

    private MobLoot() {
    }

    static ServerPlayer farmer(ServerLevel level) {
        ServerPlayer farmer = FakePlayer.get(level, FARMER);
        farmer.setPos(Mobs.OUT_OF_SIGHT);
        return farmer;
    }

    static boolean isHostile(EntityType<?> type) {
        return type.getCategory() == MobCategory.MONSTER;
    }

    /** Whether the Farm Upgrade gets anything out of this mob. */
    static boolean hasDrops(ServerLevel level, StoredMob stored) {
        Boolean known = stored.hasDrops();
        if (known == null) {
            Mob mob = Mobs.create(level, stored, Mobs.OUT_OF_SIGHT);
            known = mob != null && mob.getLootTable() != BuiltInLootTables.EMPTY
                    && !((LootTableAccessor) level.getServer().reloadableRegistries().getLootTable(mob.getLootTable())).nullexpansion$pools().isEmpty();
            stored.setHasDrops(known);
        }
        return known;
    }

    /** What one of these mobs drops when a player kills it without Looting, or null when it can't be farmed now. */
    static @Nullable List<ItemStack> farm(ServerLevel level, StoredMob stored, boolean beheading) {
        Mob mob = level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT) && hasDrops(level, stored) ? Mobs.create(level, stored, Mobs.OUT_OF_SIGHT) : null;
        if (mob == null) {
            return null;
        }
        ServerPlayer farmer = farmer(level);
        DamageSource source = level.damageSources().playerAttack(farmer);
        mob.skipDropExperience();
        mob.setLastHurtByPlayer(farmer);
        // Minecraft takes the mob's age for this, which is 0 here, and then it is no player's kill.
        ((LivingEntityAccessor) mob).nullexpansion$setLastHurtByPlayerTime(100);
        List<ItemStack> drops = dropped(mob, () -> ((LivingEntityAccessor) mob).nullexpansion$dropAllDeathLoot(level, source));
        if (beheading) {
            behead(level, mob, source, drops);
        }
        return drops;
    }

    /** What a mob that isn't in the world drops while something is done to it. */
    static List<ItemStack> dropped(Mob mob, Runnable action) {
        DROPS.clear();
        farmed = mob;
        try {
            action.run();
            return new ArrayList<>(DROPS);
        } finally {
            farmed = null;
            DROPS.clear();
        }
    }

    /**
     * Heads drop 30% more often: the mob's loot is rolled again in 30% of the cases, and only a head counts. That way it
     * also works for the heads of other mods.
     */
    private static void behead(ServerLevel level, Mob mob, DamageSource source, List<ItemStack> drops) {
        Item head = HEADS.get(mob.getType());
        if (head != null) {
            if (level.getRandom().nextDouble() < NullExpansionConfig.DEX_HEAD_CHANCE.get()) {
                drops.add(new ItemStack(head));
            }
        } else if (level.getRandom().nextDouble() < NullExpansionConfig.DEX_BEHEADING.get()) {
            LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, mob)
                    .withParameter(LootContextParams.ORIGIN, mob.position()).withParameter(LootContextParams.DAMAGE_SOURCE, source)
                    .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, source.getEntity())
                    .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, source.getDirectEntity())
                    .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, (Player) source.getEntity()).create(LootContextParamSets.ENTITY);
            level.getServer().reloadableRegistries().getLootTable(mob.getLootTable()).getRandomItems(params, stack -> {
                if (stack.is(ItemTags.SKULLS)) {
                    drops.add(stack);
                }
            });
        }
    }

    /** Takes a farmed mob's drops, with what other mods added or removed, before they appear in the world. */
    public static boolean onDrop(Entity entity, ItemStack drop) {
        if (entity != farmed || drop.isEmpty()) {
            return false;
        }
        DROPS.add(drop.copy());
        return true;
    }

    /** A plain mob of the same looks, without a name, gear or anything it carries, so that no item is ever doubled. */
    static @Nullable CompoundTag copyOf(ServerLevel level, StoredMob stored) {
        CompoundTag copy = stored.copy();
        if (copy == null && stored.type() != null) {
            CompoundTag looks = new CompoundTag();
            for (String key : COPIED) {
                if (stored.data().contains(key)) {
                    looks.put(key, stored.data().get(key).copy());
                }
            }
            Mob mob = Mobs.create(level, stored.type(), looks, Mobs.OUT_OF_SIGHT);
            copy = mob == null ? null : Mobs.dataOf(mob);
            stored.setCopy(copy);
        }
        return copy;
    }
}
