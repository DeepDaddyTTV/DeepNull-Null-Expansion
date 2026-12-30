package dev.deepdaddyttv.nullexpansion.dex;

import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalEntityTypeTags;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Moves mobs from the world into a DexNull and back out. Each method returns why it couldn't, or null when it did. */
public final class MobTransfer {
    private MobTransfer() {
    }

    /** Why this mob can never be caught by this player, or null when it can. */
    static @Nullable Component refusal(Mob mob, @Nullable ServerPlayer player) {
        EntityType<?> type = mob.getType();
        if (!mob.isAlive() || mob.isRemoved()) {
            return message("not_catchable", mob.getName());
        }
        if (mob.is(ConventionalEntityTypeTags.BOSSES)) {
            return message("boss", mob.getName());
        }
        boolean creative = player != null && player.hasInfiniteMaterials();
        if (mob.is(ConventionalEntityTypeTags.CAPTURING_NOT_SUPPORTED) || !type.canSerialize() || mob.isInvulnerable() && !creative) {
            return message("not_catchable", mob.getName());
        }
        if (mob instanceof OwnableEntity ownable && ownable.getOwnerReference() != null
                && (player == null || !ownable.getOwnerReference().getUUID().equals(player.getUUID()))) {
            return message("not_yours", mob.getName());
        }
        if (mob.isPassenger() || mob.isVehicle()) {
            return message("riding", mob.getName());
        }
        return null;
    }

    /**
     * Catches a mob.
     *
     * @param takeBait uses up one Bait, or returns false when there is none; only called once the mob can be stored
     */
    static @Nullable Component catchMob(DexVault vault, DeepNullTier tier, Mob mob, @Nullable ServerPlayer player, BooleanSupplier takeBait) {
        Component refusal = refusal(mob, player);
        if (refusal != null) {
            return refusal;
        }
        if (MobLoot.isHostile(mob.getType()) && !vault.has(NullUpgrade.DANGER)) {
            return message("hostile", mob.getName());
        }
        ServerLevel level = (ServerLevel) mob.level();
        if (player != null && !level.mayInteract(player, mob.blockPosition())) {
            return message("not_catchable", mob.getName());
        }
        Identifier type = Mobs.typeOf(mob);
        CompoundTag data = Mobs.dataOf(mob);
        if (vault.room(tier, type, data) < 1) {
            return message("full");
        }
        if (!takeBait.getAsBoolean()) {
            return message("no_bait");
        }
        mob.dropLeash();
        if (mob instanceof Villager villager) {
            // Otherwise its bed and workstation stay claimed.
            villager.releasePoi(MemoryModuleType.HOME);
            villager.releasePoi(MemoryModuleType.JOB_SITE);
            villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
            villager.releasePoi(MemoryModuleType.MEETING_POINT);
        }
        StoredMob stored = vault.add(type, data, 1);
        level.playSound(null, mob.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.4F, 0.8F);
        mob.discard();
        // A donkey's chest or a villager's trades may be open; what is in them was just stored.
        for (ServerPlayer viewer : level.players()) {
            if (viewer.containerMenu != viewer.inventoryMenu && !viewer.containerMenu.stillValid(viewer)) {
                viewer.closeContainer();
            }
        }
        if (player != null) {
            vault.select(stored.id());
        }
        return null;
    }

    /**
     * Lets one mob out with its feet at a position, or up to a block above it when the floor is in the way.
     *
     * @param inFront the position is {@link #inFrontOf} the player, so the mob may also come out closer to them
     */
    static @Nullable Component release(DexVault vault, DeepNullTier tier, StoredMob stored, ServerPlayer player, Vec3 position, boolean inFront) {
        ServerLevel level = player.level();
        EntityType<?> type = stored.type();
        Component name = Mobs.view(level, stored).name();
        if (type == null) {
            return message("mod_missing", stored.typeId().getNamespace());
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL && !type.isAllowedInPeaceful()) {
            return message("peaceful", name);
        }
        if (!level.isLoaded(BlockPos.containing(position))) {
            return message("no_room", name);
        }
        Mob mob = Mobs.create(level, stored, position);
        if (mob == null) {
            return message("not_released", name);
        }
        float facing = player.getYRot() + 180.0F;
        if (!fits(level, mob, position, facing) && !(inFront && fitsCloser(level, mob, player, position, facing)) && !fitsBeside(level, mob, position, facing)) {
            return message("no_room", name);
        }
        mob.setYHeadRot(facing);
        mob.setYBodyRot(facing);
        mob.setPersistenceRequired();
        if (!Claims.mayRelease(player, mob)) {
            return message("not_allowed", name);
        }
        if (!level.addFreshEntity(mob)) {
            return message("not_released", name);
        }
        level.playSound(null, mob.blockPosition(), SoundEvents.CHICKEN_EGG, SoundSource.NEUTRAL, 0.5F, 1.0F);
        level.gameEvent(player, GameEvent.ENTITY_PLACE, mob.position());
        if (!tier.creative()) {
            vault.removeOne(stored);
        }
        return null;
    }

    private static boolean fits(ServerLevel level, Mob mob, Vec3 position, float facing) {
        for (double up = 0.0D; up <= 1.0D; up += 0.25D) {
            mob.snapTo(position.x, position.y + up, position.z, facing, 0.0F);
            if (level.noCollision(mob, mob.getBoundingBox())) {
                return true;
            }
        }
        return false;
    }

    /** At a slant to a wall, or with a wide mob, the spot in front of the player can be too close to it. */
    private static boolean fitsCloser(ServerLevel level, Mob mob, ServerPlayer player, Vec3 position, float facing) {
        Vec3 back = player.position().subtract(position);
        double distance = back.length();
        for (double closer = 0.25D; closer < distance; closer += 0.25D) {
            if (fits(level, mob, position.add(back.scale(closer / distance)), facing)) {
                return true;
            }
        }
        return fits(level, mob, player.position(), facing);
    }

    /** The middle of a block next to a wall is too close to it for a wide mob. It moves over by half its width at most, and never through anything. */
    private static boolean fitsBeside(ServerLevel level, Mob mob, Vec3 position, float facing) {
        int most = Mth.ceil(mob.getBbWidth() * 2.0F);
        List<Vec3> spots = new ArrayList<>();
        for (int x = -most; x <= most; x++) {
            for (int z = -most; z <= most; z++) {
                spots.add(new Vec3(x * 0.25D, 0.0D, z * 0.25D));
            }
        }
        spots.sort(Comparator.comparingDouble(Vec3::lengthSqr));
        Vec3 middle = position.add(0.0D, 0.5D, 0.0D);
        for (Vec3 spot : spots) {
            BlockHitResult between = level.clip(new ClipContext(middle, middle.add(spot), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
            if (between.getType() == HitResult.Type.MISS && fits(level, mob, position.add(spot), facing)) {
                return true;
            }
        }
        return false;
    }

    /** Up to 2.5 blocks in front of the player, on this side of any wall. */
    static Vec3 inFrontOf(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0D, look.z);
        flat = flat.lengthSqr() < 1.0E-4D ? Vec3.directionFromRotation(0.0F, player.getYRot()) : flat.normalize();
        Vec3 eyes = player.getEyePosition();
        BlockHitResult wall = player.level().clip(new ClipContext(eyes, eyes.add(flat.scale(3.0D)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double distance = Math.max(0.0D, wall.getLocation().distanceTo(eyes) - 0.5D);
        return player.position().add(flat.scale(distance));
    }

    static Component message(String key, Object... arguments) {
        return Component.translatable("nullexpansion.dex.message." + key, arguments);
    }
}
