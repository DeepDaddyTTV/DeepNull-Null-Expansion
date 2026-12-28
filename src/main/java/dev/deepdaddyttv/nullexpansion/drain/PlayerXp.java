package dev.deepdaddyttv.nullexpansion.drain;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** XP counted in points instead of levels. */
public final class PlayerXp {
    private PlayerXp() {
    }

    /** The points it takes to go from nothing to a level. */
    public static long pointsForLevel(int level) {
        long l = level;
        return l <= 16 ? l * l + 6 * l : l <= 31 ? (5 * l * l - 81 * l + 720) / 2 : (9 * l * l - 325 * l + 4440) / 2;
    }

    /** The highest level these points reach. */
    public static int levelForPoints(long points) {
        int low = 0;
        int high = 1 << 24;
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            if (pointsForLevel(middle) <= points) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return low;
    }

    public static long points(Player player) {
        return pointsForLevel(player.experienceLevel) + Math.round(player.experienceProgress * player.getXpNeededForNextLevel());
    }

    public static void set(ServerPlayer player, long points) {
        int level = levelForPoints(points);
        player.setExperienceLevels(level);
        player.setExperiencePoints((int) (points - pointsForLevel(level)));
        player.totalExperience = (int) Math.min(Integer.MAX_VALUE, points);
    }
}
