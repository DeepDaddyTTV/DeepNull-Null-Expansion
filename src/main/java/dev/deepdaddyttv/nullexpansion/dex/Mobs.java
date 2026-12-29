package dev.deepdaddyttv.nullexpansion.dex;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Turns live mobs into stored kinds and back. */
public final class Mobs {
    /** Where stored mobs are brought to life for a moment, far from any player who could hear them. */
    static final Vec3 OUT_OF_SIGHT = new Vec3(0.5D, -4096.0D, 0.5D);

    private static final Identifier RANDOM_SPAWN_BONUS = Identifier.withDefaultNamespace("random_spawn_bonus");
    private static final int MAX_ROWS = 5;
    private static final int MAX_LOOK_BYTES = 8192;

    /** What the mob was doing, rather than what it is. Left out so that equal mobs share a slot. */
    private static final Set<String> MOMENTARY = Set.of(
            "id", "UUID", "Pos", "Motion", "Rotation", "Health", "HurtTime", "HurtByTimestamp", "DeathTime", "AbsorptionAmount",
            "fall_distance", "Fire", "Air", "OnGround", "PortalCooldown", "TicksFrozen", "HasVisualFire", "FallFlying", "Brain",
            "current_impulse_context_reset_grace_time", "current_explosion_impact_pos", "sleeping_pos", "last_hurt_by_player",
            "last_hurt_by_player_memory_time", "last_hurt_by_mob", "ticks_since_last_hurt_by_mob", "LeftHanded", "leash", "home_pos",
            "home_radius", "PersistenceRequired", "neoforge:spawn_type", "InLove", "LoveCause", "ForcedAge", "anger_end_time", "angry_at",
            "hive_pos", "flower_pos", "TicksSincePollination", "CannotEnterHiveTicks", "CropsGrownSincePollination", "EggLayTime",
            "LastPoseTick", "DarkTicksRemaining", "Moistness", "scute_time", "MoreCarrotTicks", "EatingHaystack", "BatFlags", "PuffState",
            "patrol_target", "anchor_pos", "bound_pos", "wander_target", "AttackTick", "StunTick", "RoarTick", "SpellTicks", "wasOnGround",
            "anger", "listener", "InWaterTime");

    /** A villager's daily routine, which only matters once it has trades. */
    private static final Set<String> TRADING_ROUTINE = Set.of("Gossips", "LastRestock", "LastGossipDecay", "RestocksToday", "FoodLevel");

    /** Data that doesn't change a mob's picture. */
    private static final Set<String> NOT_VISIBLE = Set.of("attributes", "active_effects", "Offers", "Gossips", "Inventory", "Items",
            "NeoForgeData", "neoforge:attachments", "data", "drop_chances", "DeathLootTable", "Tags");

    private Mobs() {
    }

    public static Identifier typeOf(Mob mob) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
    }

    /** A mob's data without what differs between two equal mobs, such as health and position. */
    public static CompoundTag dataOf(Mob mob) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, mob.registryAccess());
        mob.saveWithoutId(output);
        CompoundTag data = output.buildResult();
        MOMENTARY.forEach(data::remove);
        boolean tame = mob instanceof OwnableEntity ownable && ownable.getOwnerReference() != null;
        if (!tame) {
            // Each wild cow, pig, wolf and so on rolls its own voice; it would keep them all apart.
            data.remove("sound_variant");
            data.remove("Sitting");
        }
        if (mob instanceof Fox) {
            data.remove("Sleeping");
            data.remove("Crouching");
        }
        if (mob instanceof AgeableMob) {
            data.putInt("Age", mob.isBaby() ? AgeableMob.BABY_START_AGE : 0);
        }
        if (!data.contains("Offers")) {
            TRADING_ROUTINE.forEach(data::remove);
        }
        if (mob.getActiveEffects().stream().noneMatch(MobEffectInstance::isInfiniteDuration)) {
            data.remove("active_effects");
        }
        data.remove("attributes");
        List<AttributeInstance.Packed> attributes = unusualAttributes(mob);
        if (!attributes.isEmpty()) {
            HolderLookup.Provider registries = mob.registryAccess();
            AttributeInstance.Packed.LIST_CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), attributes)
                    .ifSuccess(tag -> data.put("attributes", tag));
        }
        return data;
    }

    /** The attributes that differ from the type's own, without the small random bonuses every mob spawns with. */
    @SuppressWarnings("unchecked")
    private static List<AttributeInstance.Packed> unusualAttributes(Mob mob) {
        AttributeSupplier defaults = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) mob.getType());
        List<AttributeInstance.Packed> unusual = new ArrayList<>();
        for (AttributeInstance.Packed attribute : mob.getAttributes().pack()) {
            if (attribute.attribute().is(Attributes.SPAWN_REINFORCEMENTS_CHANCE)) {
                continue;
            }
            List<AttributeModifier> modifiers = attribute.modifiers().stream().filter(modifier -> !modifier.is(RANDOM_SPAWN_BONUS)).toList();
            boolean usualBase = defaults.hasAttribute(attribute.attribute()) && defaults.getBaseValue(attribute.attribute()) == attribute.baseValue();
            if (!usualBase || !modifiers.isEmpty()) {
                unusual.add(new AttributeInstance.Packed(attribute.attribute(), attribute.baseValue(), modifiers));
            }
        }
        unusual.sort(Comparator.comparing(attribute -> attribute.attribute().getRegisteredName()));
        return unusual;
    }

    /** Brings one stored mob to life at a position, healthy and with an identity of its own. It is not in the world yet. */
    static @Nullable Mob create(Level level, StoredMob stored, Vec3 position) {
        EntityType<?> type = stored.type();
        if (type == null) {
            return null;
        }
        return create(level, type, stored.data(), position);
    }

    public static @Nullable Mob create(Level level, EntityType<?> type, CompoundTag data, Vec3 position) {
        try {
            CompoundTag placed = data.copy();
            Vec3.CODEC.encodeStart(NbtOps.INSTANCE, position).ifSuccess(tag -> placed.put("Pos", tag));
            Entity entity = type.create(level, EntitySpawnReason.LOAD);
            if (!(entity instanceof Mob mob)) {
                return null;
            }
            if (level.isClientSide()) {
                // Only entities in the world get an ID there, and drawing one asks for it.
                mob.setId(-1);
            }
            mob.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), placed));
            mob.setHealth(mob.getMaxHealth());
            return mob;
        } catch (RuntimeException exception) {
            NullExpansion.LOGGER.error("Could not bring back a stored {}", BuiltInRegistries.ENTITY_TYPE.getKey(type), exception);
            return null;
        }
    }

    // ---- what the screen shows ----

    static MobView view(Level level, StoredMob stored) {
        MobView view = stored.view();
        if (view == null) {
            view = describe(level, stored);
            stored.setView(view);
        }
        return view.with(stored.count(), new MobView.Limits(stored.farmAbove(), stored.copyUpTo(),
                level instanceof ServerLevel serverLevel && MobLoot.hasDrops(serverLevel, stored), DexWork.canCopy(stored)));
    }

    private static MobView describe(Level level, StoredMob stored) {
        Mob mob = create(level, stored, OUT_OF_SIGHT);
        if (mob == null) {
            return new MobView(stored.id(), stored.typeId(), stored.count(), Component.literal(stored.typeId().toString()),
                    List.of(new MobView.Row(label("missing"), Component.literal(stored.typeId().getNamespace()))), new CompoundTag(), MobView.Limits.NONE);
        }
        List<MobView.Row> rows = new ArrayList<>();
        if (mob.hasCustomName()) {
            rows.add(new MobView.Row(label("kind"), mob.getType().getDescription()));
        }
        if (mob instanceof AgeableMob || mob.isBaby()) {
            rows.add(new MobView.Row(label("age"), Component.translatable(mob.isBaby() ? "nullexpansion.dex.baby" : "nullexpansion.dex.adult")));
        }
        Component name = mob.getName();
        if (mob instanceof Sheep sheep) {
            Component color = Component.translatable("color.minecraft." + sheep.getColor().getName());
            rows.add(new MobView.Row(label("wool"), Component.translatable(sheep.isSheared() ? "nullexpansion.dex.sheared" : "nullexpansion.dex.full")));
            rows.add(new MobView.Row(label("color"), color));
            if (!mob.hasCustomName()) {
                name = Component.translatable("nullexpansion.dex.colored", color, name);
            }
        }
        if (mob instanceof Villager villager) {
            rows.add(new MobView.Row(label("job"), villager.getVillagerData().profession().value().name()));
            rows.add(new MobView.Row(label("level"), Component.translatable("merchant.level." + villager.getVillagerData().level())));
        } else {
            variant(stored.data()).ifPresent(variant -> rows.add(new MobView.Row(label("variant"), Component.literal(variant))));
        }
        if (mob instanceof Slime slime) {
            rows.add(new MobView.Row(label("size"), Component.literal(Integer.toString(slime.getSize()))));
        }
        if (mob instanceof OwnableEntity ownable && ownable.getOwnerReference() != null) {
            LivingEntity owner = ownable.getOwner();
            rows.add(new MobView.Row(label("owner"), owner != null ? owner.getName() : CommonComponents.GUI_YES));
        } else if (mob instanceof TamableAnimal tamable && tamable.isTame()) {
            rows.add(new MobView.Row(label("tame"), CommonComponents.GUI_YES));
        }
        if (mob instanceof AbstractChestedHorse horse && horse.hasChest()) {
            rows.add(new MobView.Row(label("chest"), CommonComponents.GUI_YES));
        }
        int gear = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            gear += mob.getItemBySlot(slot).isEmpty() ? 0 : 1;
        }
        if (gear > 0) {
            rows.add(new MobView.Row(label("gear"), Component.literal(Integer.toString(gear))));
        }
        CompoundTag look = stored.data().copy();
        NOT_VISIBLE.forEach(look::remove);
        if (look.sizeInBytes() > MAX_LOOK_BYTES) {
            look = new CompoundTag();
        }
        return new MobView(stored.id(), stored.typeId(), stored.count(), name, List.copyOf(rows.subList(0, Math.min(rows.size(), MAX_ROWS - 1))), look, MobView.Limits.NONE);
    }

    private static Component label(String key) {
        return Component.translatable("nullexpansion.dex.detail." + key);
    }

    /** A variant saved by name, such as {@code minecraft:warm}, as words. */
    private static java.util.Optional<String> variant(CompoundTag data) {
        for (String key : List.of("variant", "Variant", "Type", "type")) {
            Tag tag = data.get(key);
            if (tag != null && tag.asString().isPresent()) {
                String path = tag.asString().get();
                String words = path.substring(path.indexOf(':') + 1).replace('_', ' ').replace('/', ' ');
                return words.isEmpty() ? java.util.Optional.empty()
                        : java.util.Optional.of(Character.toUpperCase(words.charAt(0)) + words.substring(1));
            }
        }
        return java.util.Optional.empty();
    }
}
