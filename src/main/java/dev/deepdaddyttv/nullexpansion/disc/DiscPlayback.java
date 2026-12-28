package dev.deepdaddyttv.nullexpansion.disc;

import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.shelf.Shelf;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfLink;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVault;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfVaults;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The music of one DiscNull. The server keeps the time and tells players near it what to play; nothing of this is saved,
 * so the music ends when the DiscNull is put away or the world closes.
 */
public final class DiscPlayback {
    /** How far a jukebox is heard. */
    private static final int RANGE = 64;
    /** Players keep hearing it a little further away, so that walking along the edge doesn't restart it. */
    private static final int KEEP_RANGE = 80;
    private static final int LISTENER_INTERVAL = 10;
    private static final int NOTE_INTERVAL = 20;
    private static final int HISTORY = 100;
    /** How long a DiscNull may be nowhere, such as between an inventory and a dock. */
    private static final int LOST_AFTER = 20;

    private static final Map<UUID, DiscPlayback> PLAYING = new HashMap<>();

    /** The player who carries the DiscNull, or the dock it is in. */
    public record Source(ServerLevel level, @Nullable ServerPlayer holder, @Nullable BlockPos dock) {
        public static Source carried(ServerPlayer holder) {
            return new Source(holder.level(), holder, null);
        }

        public static Source docked(ServerLevel level, BlockPos dock) {
            return new Source(level, null, dock.immutable());
        }

        private Vec3 position() {
            return holder != null ? holder.position() : Vec3.atCenterOf(dock);
        }

        /** Whether it is the same player or dock. Players are new objects after a respawn. */
        private boolean sameAs(Source other) {
            return holder != null ? other.holder != null && holder.getUUID().equals(other.holder.getUUID())
                    : other.holder == null && dock.equals(other.dock) && level == other.level;
        }
    }

    private final UUID vaultId;
    private Source source;
    private ItemResource disc;
    private Holder<JukeboxSong> song;
    private int elapsed;
    private int seen;
    /** Who is hearing it, and in which world they started to: clients drop all sounds when they change worlds. */
    private final Map<UUID, ServerLevel> listeners = new HashMap<>();
    private final Deque<ItemResource> history = new ArrayDeque<>();
    /** The discs that had their turn in this round of a shuffle. */
    private final Set<ItemResource> played = new HashSet<>();

    private DiscPlayback(UUID vaultId, Source source) {
        this.vaultId = vaultId;
        this.source = source;
    }

    public static @Nullable DiscPlayback of(ShelfVault vault) {
        return PLAYING.get(vault.id());
    }

    public static boolean isPlaying(ShelfVault vault, Shelf.@Nullable Entry entry) {
        DiscPlayback playback = of(vault);
        return playback != null && entry != null && playback.disc.equals(entry.item());
    }

    public Set<UUID> listeners() {
        return listeners.keySet();
    }

    /** How far the song is, from 0 to 1000. */
    public int progress() {
        return Math.clamp(elapsed * 1000L / Math.max(1, song.value().lengthInTicks()), 0, 1000);
    }

    // ---- controls ----

    /** Starts this disc from the beginning. */
    public static void play(ShelfVault vault, Shelf.Entry entry, Source source) {
        Holder<JukeboxSong> song = JukeboxSong.fromStack(entry.item().toStack(1)).orElse(null);
        if (song == null) {
            return;
        }
        DiscPlayback playback = PLAYING.computeIfAbsent(vault.id(), id -> new DiscPlayback(id, source));
        playback.source = source;
        playback.seen = source.level.getServer().getTickCount();
        playback.start(vault, entry, song);
    }

    private void start(ShelfVault vault, Shelf.Entry entry, Holder<JukeboxSong> newSong) {
        disc = entry.item();
        song = newSong;
        elapsed = 0;
        played.add(disc);
        vault.select(entry.id());
        vault.shelf().changed();
        startForListeners(vault);
    }

    public static void stop(ShelfVault vault, MinecraftServer server) {
        DiscPlayback playback = PLAYING.remove(vault.id());
        if (playback != null) {
            playback.silence(server);
            vault.shelf().changed();
        }
    }

    private void silence(MinecraftServer server) {
        listeners.keySet().forEach(listener -> send(server.getPlayerList().getPlayer(listener), new ModPayloads.StopDisc(vaultId)));
        listeners.clear();
    }

    /** The next or previous disc. It plays when music is on; otherwise it is only selected. */
    public static void skip(ShelfVault vault, boolean forward) {
        DiscPlayback playback = of(vault);
        if (playback == null) {
            vault.cycle(forward);
            return;
        }
        Shelf.Entry next = playback.neighbour(vault, forward, true);
        if (next != null) {
            playback.change(vault, next, forward);
        }
    }

    private void change(ShelfVault vault, Shelf.Entry entry, boolean forward) {
        Holder<JukeboxSong> newSong = JukeboxSong.fromStack(entry.item().toStack(1)).orElse(song);
        if (forward) {
            history.addLast(disc);
            if (history.size() > HISTORY) {
                history.removeFirst();
            }
        }
        start(vault, entry, newSong);
    }

    /** The disc to play after or before this one, or null when the list has ended. */
    private Shelf.@Nullable Entry neighbour(ShelfVault vault, boolean forward, boolean byHand) {
        List<Shelf.Entry> entries = vault.shelf().entries();
        if (entries.isEmpty()) {
            return null;
        }
        boolean goesOn = byHand || vault.discs().repeat();
        if (vault.discs().shuffle()) {
            if (!forward) {
                while (!history.isEmpty()) {
                    Shelf.Entry before = vault.shelf().entry(history.removeLast());
                    if (before != null) {
                        return before;
                    }
                }
                return vault.shelf().entry(disc);
            }
            List<Shelf.Entry> left = new ArrayList<>(entries);
            left.removeIf(entry -> played.contains(entry.item()));
            if (left.isEmpty()) {
                if (!goesOn) {
                    return null;
                }
                played.clear();
                left.addAll(entries);
                if (left.size() > 1) {
                    left.removeIf(entry -> entry.item().equals(disc));
                }
            }
            return left.get(source.level.getRandom().nextInt(left.size()));
        }
        int next = entries.indexOf(vault.shelf().entry(disc)) + (forward ? 1 : -1);
        return next == entries.size() && !goesOn ? null : entries.get(Math.floorMod(next, entries.size()));
    }

    // ---- time ----

    /** Every tick, for each DiscNull in an inventory or a dock. True when the item's tooltip changed. */
    static boolean tick(ItemStack stack, Source where) {
        ShelfLink link = PLAYING.isEmpty() ? null : stack.get(ModComponents.SHELF_LINK.get());
        DiscPlayback playback = link == null ? null : PLAYING.get(link.id());
        MinecraftServer server = where.level.getServer();
        int now = server.getTickCount();
        // A copy of the item made in Creative shares the music. Only the one that plays it counts.
        if (playback == null || playback.seen == now || playback.seen >= now - 1 && !playback.source.sameAs(where)) {
            return false;
        }
        ShelfVault vault = ShelfVaults.peek(server, stack);
        if (vault == null) {
            return false;
        }
        playback.seen = now;
        playback.advance(vault, where);
        return ShelfVaults.save(server, stack, vault);
    }

    /** One tick of music. */
    public void advance(ShelfVault vault, Source where) {
        boolean moved = !source.sameAs(where) || source.level != where.level;
        source = where;
        if (vault.shelf().count(disc) == 0) {
            stop(vault, where.level.getServer());
            return;
        }
        elapsed++;
        if (song.value().hasFinished(elapsed)) {
            Shelf.Entry next = neighbour(vault, true, false);
            if (next == null) {
                stop(vault, where.level.getServer());
            } else {
                change(vault, next, true);
            }
            return;
        }
        if (moved) {
            startForListeners(vault);
        } else if (elapsed % LISTENER_INTERVAL == 0) {
            updateListeners(vault);
        }
        if (where.dock != null && elapsed % NOTE_INTERVAL == 1) {
            Vec3 above = Vec3.atBottomCenterOf(where.dock).add(0.0D, 1.2D, 0.0D);
            where.level.sendParticles(ParticleTypes.NOTE, above.x, above.y, above.z, 0, where.level.getRandom().nextInt(4) / 24.0F, 0.0D, 0.0D, 1.0D);
        }
    }

    /** Tells everyone who hears it which song plays and where, and ends the music for those who no longer do. */
    private void startForListeners(ShelfVault vault) {
        Set<UUID> before = new HashSet<>(listeners.keySet());
        listeners.clear();
        updateListeners(vault);
        before.removeAll(listeners.keySet());
        MinecraftServer server = source.level.getServer();
        before.forEach(listener -> send(server.getPlayerList().getPlayer(listener), new ModPayloads.StopDisc(vaultId)));
    }

    /** Starts the music for players who come near, and ends it for those who left. */
    void updateListeners(ShelfVault vault) {
        MinecraftServer server = source.level.getServer();
        boolean everyone = source.holder == null || vault.discs().everyone();
        listeners.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            boolean stays = player != null && player.level() == entry.getValue() && hears(player, everyone, KEEP_RANGE);
            if (!stays) {
                send(player, new ModPayloads.StopDisc(vaultId));
            }
            return !stays;
        });
        List<ServerPlayer> near = new ArrayList<>(source.level.players());
        if (source.holder != null && !near.contains(source.holder)) {
            near.add(source.holder);
        }
        for (ServerPlayer player : near) {
            if (hears(player, everyone, RANGE) && listeners.put(player.getUUID(), source.level) == null) {
                send(player, new ModPayloads.PlayDisc(vaultId, song, elapsed, source.holder == null ? -1 : source.holder.getId(),
                        source.dock == null ? source.holder.blockPosition() : source.dock));
            }
        }
    }

    private boolean hears(ServerPlayer player, boolean everyone, int range) {
        return source.holder != null && player.getUUID().equals(source.holder.getUUID())
                || everyone && player.level() == source.level && player.position().closerThan(source.position(), range);
    }

    private static void send(@Nullable ServerPlayer player, CustomPacketPayload message) {
        if (player != null && player.connection != null && !player.isFakePlayer()) {
            PacketDistributor.sendToPlayer(player, message);
        }
    }

    /** Looks after the DiscNulls that no inventory or dock has ticked. */
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        int now = server.getTickCount();
        for (DiscPlayback playback : List.copyOf(PLAYING.values())) {
            ServerPlayer holder = playback.source.holder;
            if (playback.seen == now) {
                continue;
            }
            // Picked up with the mouse, it is in no slot.
            ItemStack carried = holder == null ? ItemStack.EMPTY : holder.containerMenu.getCarried();
            ShelfLink link = carried.get(ModComponents.SHELF_LINK.get());
            if (link != null && link.id().equals(playback.vaultId) && !holder.isRemoved()) {
                tick(carried, Source.carried(holder));
            } else if (playback.seen < now - LOST_AFTER) {
                PLAYING.remove(playback.vaultId);
                playback.silence(server);
            }
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        PLAYING.clear();
    }
}
