package dev.deepdaddyttv.nullexpansion.dex;

import com.mojang.authlib.GameProfile;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.IShearable;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** What the upgrades do for a carried or docked DexNull. Work that lacks food or room simply waits for the next run. */
public final class DexWork {
    private static final double NET_RADIUS = 5.0D;
    private static final int NET_CATCHES = 2;
    private static final int BIRTHS = 8;
    private static final int BUCKETS = 8;
    private static final int SHEARED = 16;
    private static final GameProfile FARMER = new GameProfile(
            UUID.nameUUIDFromBytes("nullexpansion:dexnull".getBytes(StandardCharsets.UTF_8)), "[DexNull]");

    private DexWork() {
    }

    /**
     * Runs the upgrades that are due.
     *
     * @param player the player carrying the DexNull, or null when it is docked
     * @return true when anything in the vault changed
     */
    static boolean tick(ServerLevel level, Vec3 center, DexVault vault, DeepNullTier tier, @Nullable ServerPlayer player, Supplier<NearbyNulls> nearby) {
        boolean changed = false;
        NearbyNulls nulls = null;
        for (DexUpgrade upgrade : DexUpgrade.values()) {
            if (!vault.has(upgrade) || !vault.isDue(upgrade, level.getGameTime())) {
                continue;
            }
            nulls = nulls == null ? nearby.get() : nulls;
            changed |= run(upgrade, level, center, vault, tier, player, nulls);
        }
        return changed;
    }

    static boolean run(DexUpgrade upgrade, ServerLevel level, Vec3 center, DexVault vault, DeepNullTier tier, @Nullable ServerPlayer player, NearbyNulls nulls) {
        return switch (upgrade) {
            case NET -> net(level, center, vault, tier, player, nulls);
            case BREEDING -> breed(level, vault, tier, nulls);
            case MILK -> milk(level, vault, nulls);
            case SHEAR -> shear(level, vault, nulls);
        };
    }

    private static boolean net(ServerLevel level, Vec3 center, DexVault vault, DeepNullTier tier, @Nullable ServerPlayer player, NearbyNulls nulls) {
        if (vault.netMode() == NetMode.OFF) {
            return false;
        }
        int caught = 0;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, AABB.ofSize(center, NET_RADIUS * 2, NET_RADIUS * 2, NET_RADIUS * 2),
                mob -> isWild(mob) && netAllows(vault, mob) && mob.distanceToSqr(center) <= NET_RADIUS * NET_RADIUS)) {
            if (MobTransfer.catchMob(vault, tier, mob, null, () -> nulls.takeOne(DexWork::isBait)) == null && ++caught >= NET_CATCHES) {
                break;
            }
        }
        return caught > 0;
    }

    static boolean isBait(ItemStack stack) {
        return stack.is(ModItems.BAIT.get());
    }

    /** Nobody has tamed, named or leashed it. */
    private static boolean isWild(Mob mob) {
        return !mob.hasCustomName() && !mob.isLeashed() && !(mob instanceof OwnableEntity ownable && ownable.getOwnerReference() != null);
    }

    private static boolean netAllows(DexVault vault, Mob mob) {
        // Villagers and traders are only netted once their kind is stored, so a village isn't emptied by accident.
        return vault.netMode() == NetMode.ANY && !(mob instanceof AbstractVillager) || vault.holdsType(Mobs.typeOf(mob));
    }

    private static boolean breed(ServerLevel level, DexVault vault, DeepNullTier tier, NearbyNulls nulls) {
        if (!nulls.hasDeepNull()) {
            return false;
        }
        Map<Identifier, List<StoredMob>> adults = new HashMap<>();
        for (StoredMob stored : vault.mobs()) {
            if (isAdult(stored)) {
                adults.computeIfAbsent(stored.typeId(), type -> new ArrayList<>()).add(stored);
            }
        }
        int births = 0;
        for (List<StoredMob> kinds : adults.values()) {
            int pairs = kinds.stream().mapToInt(stored -> Math.min(stored.count(), BIRTHS * 2)).sum() / 2;
            for (int pair = 0; pair < pairs && births < BIRTHS; pair++) {
                StoredMob first = pick(level, kinds, null);
                StoredMob second = pick(level, kinds, first);
                if (!breedPair(level, vault, tier, nulls, first, second)) {
                    break;
                }
                births++;
            }
        }
        return births > 0;
    }

    /** A random one of these mobs, other than the one already picked. */
    private static StoredMob pick(ServerLevel level, List<StoredMob> kinds, @Nullable StoredMob taken) {
        long total = kinds.stream().mapToLong(StoredMob::count).sum() - (taken == null ? 0 : 1);
        long index = (long) (level.getRandom().nextDouble() * total);
        for (StoredMob stored : kinds) {
            index -= stored == taken ? stored.count() - 1 : stored.count();
            if (index < 0) {
                return stored;
            }
        }
        return kinds.getLast();
    }

    private static boolean breedPair(ServerLevel level, DexVault vault, DeepNullTier tier, NearbyNulls nulls, StoredMob first, StoredMob second) {
        if (!(Mobs.create(level, first, Mobs.OUT_OF_SIGHT) instanceof Animal mother) || !(Mobs.create(level, second, Mobs.OUT_OF_SIGHT) instanceof Animal father)) {
            return false;
        }
        mother.setInLoveTime(600);
        father.setInLoveTime(600);
        if (!mother.canMate(father)) {
            return false;
        }
        BabyEntitySpawnEvent event = new BabyEntitySpawnEvent(mother, father, mother.getBreedOffspring(level, father));
        AgeableMob child = NeoForge.EVENT_BUS.post(event).isCanceled() ? null : event.getChild();
        if (child == null) {
            return false;
        }
        // It would never grow up in here, so it is stored grown.
        child.setAge(0);
        CompoundTag data = Mobs.dataOf(child);
        Identifier type = Mobs.typeOf(child);
        if (vault.room(tier, type, data) < 1 || !nulls.take(mother::isFood, 2)) {
            return false;
        }
        vault.add(type, data, 1);
        return true;
    }

    private static boolean isAdult(StoredMob stored) {
        return stored.data().getIntOr("Age", 0) >= 0 && !stored.data().getBooleanOr("IsBaby", false);
    }

    private static boolean milk(ServerLevel level, DexVault vault, NearbyNulls nulls) {
        int buckets = nulls.hasDampNull() ? BUCKETS : 0;
        for (StoredMob stored : vault.mobs()) {
            FluidStack fluid = buckets > 0 && isAdult(stored) ? milkedFluid(level, stored) : FluidStack.EMPTY;
            if (fluid.isEmpty()) {
                continue;
            }
            // Animals that give other fluids usually need time in between, so those get one bucket a run.
            int wanted = fluid.is(net.neoforged.neoforge.common.Tags.Fluids.MILK) ? Math.min(stored.count(), buckets) : 1;
            while (wanted-- > 0 && nulls.pour(fluid)) {
                buckets--;
            }
        }
        return false;
    }

    /** The bucket of fluid this animal gives, found by using an empty bucket on it once. */
    private static FluidStack milkedFluid(ServerLevel level, StoredMob stored) {
        FluidStack fluid = stored.milkedFluid();
        if (fluid == null) {
            fluid = FluidStack.EMPTY;
            if (Mobs.create(level, stored, Mobs.OUT_OF_SIGHT) instanceof Animal animal && !(animal instanceof Bucketable)) {
                ServerPlayer farmer = new FakePlayer(level, FARMER);
                farmer.setPos(Mobs.OUT_OF_SIGHT);
                farmer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
                farmer.interactOn(animal, InteractionHand.MAIN_HAND, Vec3.ZERO);
                fluid = FluidUtil.getFluidContained(farmer.getMainHandItem()).filter(found -> found.getAmount() >= FluidType.BUCKET_VOLUME)
                        .map(found -> found.copyWithAmount(FluidType.BUCKET_VOLUME)).orElse(FluidStack.EMPTY);
            }
            stored.setMilkedFluid(fluid);
        }
        return fluid;
    }

    private static boolean shear(ServerLevel level, DexVault vault, NearbyNulls nulls) {
        int left = nulls.hasDeepNull() ? SHEARED : 0;
        for (StoredMob stored : vault.mobs()) {
            // Shearing a mooshroom turns it into a cow; that is not wool.
            if (left <= 0 || !isAdult(stored) || !(Mobs.create(level, stored, Mobs.OUT_OF_SIGHT) instanceof Animal animal)
                    || !(animal instanceof IShearable shearable) || animal instanceof MushroomCow) {
                continue;
            }
            for (int i = 0; i < stored.count() && left > 0; i++, left--) {
                if (animal instanceof Sheep sheep) {
                    // Its wool grows back between runs.
                    sheep.setSheared(false);
                }
                ItemStack shears = new ItemStack(Items.SHEARS);
                if (!shearable.isShearable(null, shears, level, BlockPos.containing(animal.position()))) {
                    break;
                }
                List<ItemStack> wool = shearable.onSheared(null, shears, level, BlockPos.containing(animal.position())).stream()
                        .filter(stack -> stack.is(ItemTags.WOOL)).toList();
                if (wool.isEmpty() || !wool.stream().allMatch(nulls::store)) {
                    return false;
                }
            }
        }
        return false;
    }
}
