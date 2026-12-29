package dev.deepdaddyttv.nullexpansion.dex;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.NullExpansionConfig;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.IShearable;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.function.Supplier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What the upgrades do for a carried or docked DexNull. Work that lacks food or room simply waits for the next run. */
public final class DexWork {
    private static final double NET_RADIUS = 5.0D;
    private static final int NET_CATCHES = 2;
    private static final int BIRTHS = 8;
    private static final int BUCKETS = 8;
    private static final int SHEARED = 16;

    /** The upgrades that do something by themselves. */
    private static final List<NullUpgrade> WORKING = List.of(NullUpgrade.NET, NullUpgrade.BREEDING, NullUpgrade.MILK, NullUpgrade.SHEAR,
            NullUpgrade.FARM, NullUpgrade.DUPLICATOR);

    private DexWork() {
    }

    /** Ticks between two runs. Farm and Duplicator do a second's worth at once. */
    static int interval(NullUpgrade upgrade) {
        return switch (upgrade) {
            case BREEDING -> 1200;
            case MILK -> 200;
            case SHEAR -> 600;
            default -> 20;
        };
    }

    /**
     * Runs the upgrades that are due.
     *
     * @param player the player carrying the DexNull, or null when it is docked
     * @return true when anything in the vault changed
     */
    static boolean tick(ServerLevel level, Vec3 center, DexVault vault, DexNullItem item, @Nullable ServerPlayer player, Supplier<NearbyNulls> nearby) {
        boolean changed = false;
        NearbyNulls nulls = null;
        Object place = player != null ? player.getUUID() : GlobalPos.of(level.dimension(), BlockPos.containing(center));
        for (NullUpgrade upgrade : WORKING) {
            if (!vault.has(upgrade) || !vault.isDue(upgrade, level.getGameTime(), place)) {
                continue;
            }
            nulls = nulls == null ? nearby.get() : nulls;
            nulls.takeFilled();
            boolean worked = run(upgrade, level, center, vault, item, nulls);
            changed |= worked;
            vault.ran(upgrade, place, worked | nulls.takeFilled());
        }
        return changed;
    }

    static boolean run(NullUpgrade upgrade, ServerLevel level, Vec3 center, DexVault vault, DexNullItem item, NearbyNulls nulls) {
        DeepNullTier tier = item.tier();
        return switch (upgrade) {
            case NET -> net(level, center, vault, tier, nulls);
            case BREEDING -> breed(level, vault, tier, nulls);
            case MILK -> milk(level, vault, nulls);
            case SHEAR -> shear(level, vault, nulls);
            case FARM -> farm(level, vault, item, nulls);
            case DUPLICATOR -> duplicate(level, vault, item, nulls);
            default -> false;
        };
    }

    private static boolean net(ServerLevel level, Vec3 center, DexVault vault, DeepNullTier tier, NearbyNulls nulls) {
        if (vault.netMode() == NetMode.OFF || nulls.available(DexWork::isBait, 1) < 1) {
            return false;
        }
        int caught = 0;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, AABB.ofSize(center, NET_RADIUS * 2, NET_RADIUS * 2, NET_RADIUS * 2),
                mob -> isWild(mob) && netAllows(vault, mob) && mob.distanceToSqr(center) <= NET_RADIUS * NET_RADIUS)) {
            if (MobTransfer.catchMob(vault, tier, mob, null, () -> Claims.mayCatch(level, nulls.user(), center, mob) && nulls.takeOne(DexWork::isBait)) == null && ++caught >= NET_CATCHES) {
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
                ServerPlayer farmer = MobLoot.farmer(level);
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

    // ---- Farm and Duplicator ----

    /** Turns mobs into their drops, one of each kind in turn. While any drops have no place to go, it waits. */
    private static boolean farm(ServerLevel level, DexVault vault, DexNullItem item, NearbyNulls nulls) {
        if (!nulls.isDocked()) {
            return false;
        }
        boolean changed = deliver(vault, nulls);
        int left = item.supports(NullUpgrade.FARM) ? NullExpansionConfig.DEX_FARM_SPEED.of(item.tier()) : 0;
        boolean found = true;
        while (left > 0 && found) {
            found = false;
            for (StoredMob stored : List.copyOf(vault.mobs())) {
                if (left <= 0 || !vault.waitingDrops().isEmpty()) {
                    return changed;
                }
                if (stored.farmAbove() <= 0 || stored.count() <= stored.farmAbove() || !canPay(vault, item, nulls, false)) {
                    continue;
                }
                List<ItemStack> drops = MobLoot.farm(level, stored, item.supports(NullUpgrade.BEHEADING) && vault.has(NullUpgrade.BEHEADING));
                if (drops == null) {
                    continue;
                }
                pay(vault, nulls, false);
                vault.removeOne(stored);
                vault.waitingDrops().addAll(drops);
                deliver(vault, nulls);
                changed = found = true;
                left--;
            }
        }
        return changed;
    }

    /** Sends off what farmed mobs dropped. True when anything found a place. */
    private static boolean deliver(DexVault vault, NearbyNulls nulls) {
        boolean changed = false;
        for (int index = vault.waitingDrops().size() - 1; index >= 0; index--) {
            ItemStack drop = vault.waitingDrops().get(index);
            ItemStack left = nulls.deliver(drop);
            if (left.getCount() != drop.getCount()) {
                changed = true;
                if (left.isEmpty()) {
                    vault.waitingDrops().remove(index);
                } else {
                    vault.waitingDrops().set(index, left);
                }
            }
        }
        return changed;
    }

    private static boolean duplicate(ServerLevel level, DexVault vault, DexNullItem item, NearbyNulls nulls) {
        int left = nulls.isDocked() && item.supports(NullUpgrade.DUPLICATOR) ? NullExpansionConfig.DEX_DUPLICATOR_SPEED.of(item.tier()) : 0;
        boolean changed = false;
        boolean found = true;
        while (left > 0 && found) {
            found = false;
            for (StoredMob stored : List.copyOf(vault.mobs())) {
                if (left <= 0) {
                    return changed;
                }
                CompoundTag copy = stored.copyUpTo() > 0 && canCopy(stored) && canPay(vault, item, nulls, true) ? MobLoot.copyOf(level, stored) : null;
                if (copy == null || vault.countOf(stored.typeId(), copy) >= stored.copyUpTo() || vault.room(item.tier(), stored.typeId(), copy) < 1) {
                    continue;
                }
                pay(vault, nulls, true);
                vault.add(stored.typeId(), copy, 1);
                changed = found = true;
                left--;
            }
        }
        return changed;
    }

    static boolean canCopy(StoredMob stored) {
        return stored.type() != null && MobLoot.isHostile(stored.type());
    }

    /** Energy when there is an Energy Upgrade, XP otherwise, unless the config says which. */
    static boolean usesEnergy(DexVault vault) {
        return switch (NullExpansionConfig.DEX_COST_KIND.get()) {
            case AUTO -> vault.has(NullUpgrade.ENERGY);
            case ENERGY -> true;
            case XP -> false;
        };
    }

    private static int cost(DexVault vault, boolean copying) {
        return (usesEnergy(vault) ? copying ? NullExpansionConfig.DEX_DUPLICATOR_ENERGY : NullExpansionConfig.DEX_FARM_ENERGY
                : copying ? NullExpansionConfig.DEX_DUPLICATOR_XP : NullExpansionConfig.DEX_FARM_XP).get();
    }

    static boolean canPay(DexVault vault, DexNullItem item, NearbyNulls nulls, boolean copying) {
        int cost = cost(vault, copying);
        return usesEnergy(vault) ? Math.min(vault.upgrades().energy(), item.energyCapacity(vault.upgrades())) >= cost : nulls.storedXp() >= cost;
    }

    private static void pay(DexVault vault, NearbyNulls nulls, boolean copying) {
        int cost = cost(vault, copying);
        if (usesEnergy(vault)) {
            vault.upgrades().setEnergy(vault.upgrades().energy() - cost);
            vault.changed();
        } else {
            nulls.spendXp(cost);
        }
    }

    /** What Farm and Duplicator do with the selected mob, for the screen. */
    static DexMenu.Work work(DexVault vault, DexNullItem item, NullPlace place) {
        StoredMob mob = vault.selected();
        boolean farms = mob != null && vault.has(NullUpgrade.FARM) && mob.farmAbove() > 0 && mob.count() > mob.farmAbove() && !Boolean.FALSE.equals(mob.hasDrops());
        boolean copies = mob != null && vault.has(NullUpgrade.DUPLICATOR) && mob.copyUpTo() > 0 && mob.count() < mob.copyUpTo() && canCopy(mob);
        if (!farms && !copies) {
            return DexMenu.Work.NONE;
        }
        if (!(place instanceof NullPlace.Docked docked)) {
            return DexMenu.Work.UNDOCKED;
        }
        if (farms && !vault.waitingDrops().isEmpty()) {
            return DexMenu.Work.NO_ROOM;
        }
        if (!canPay(vault, item, NearbyNulls.around(docked.dock()), copies)) {
            return usesEnergy(vault) ? DexMenu.Work.NO_ENERGY : DexMenu.Work.NO_XP;
        }
        return copies ? DexMenu.Work.COPYING : DexMenu.Work.FARMING;
    }
}
