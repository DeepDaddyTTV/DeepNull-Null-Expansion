package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The music of the DiscNulls this player hears. */
public final class DiscSounds {
    private static final Map<UUID, DiscSound> PLAYING = new HashMap<>();
    /** A song that is further than this is joined where it is, not started over. */
    private static final int JOIN_AFTER_TICKS = 20;

    private DiscSounds() {
    }

    public static void play(ModPayloads.PlayDisc message) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean own = minecraft.player != null && message.holder() == minecraft.player.getId();
        DiscSound playing = PLAYING.get(message.player());
        if (playing != null && playing.message.song().equals(message.song()) && message.elapsed() > JOIN_AFTER_TICKS && playing.isRelative() == own
                && minecraft.getSoundManager().isActive(playing)) {
            playing.message = message;
            return;
        }
        stop(message.player());
        DiscSound sound = new DiscSound(message, own);
        PLAYING.put(message.player(), sound);
        if (own) {
            minecraft.getMusicManager().stopPlaying();
        }
        minecraft.getSoundManager().play(sound);
        if (message.elapsed() <= JOIN_AFTER_TICKS) {
            minecraft.gui.setNowPlaying(message.song().value().description());
        }
    }

    public static void stop(UUID player) {
        DiscSound sound = PLAYING.remove(player);
        if (sound != null) {
            Minecraft.getInstance().getSoundManager().stop(sound);
        }
    }

    static void clear() {
        PLAYING.clear();
    }

    /** As loud as a jukebox. The player's own DiscNull always sounds from where they are. */
    private static final class DiscSound extends AbstractTickableSoundInstance {
        private ModPayloads.PlayDisc message;

        private DiscSound(ModPayloads.PlayDisc message, boolean own) {
            super(message.song().value().soundEvent().value(), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
            this.message = message;
            this.volume = own ? 1.0F : 4.0F;
            this.relative = own;
            this.attenuation = own ? Attenuation.NONE : Attenuation.LINEAR;
            if (!own) {
                moveTo(Vec3.atCenterOf(message.pos()));
                tick();
            }
        }

        private void moveTo(Vec3 place) {
            x = place.x;
            y = place.y;
            z = place.z;
        }

        @Override
        public void tick() {
            if (relative) {
                return;
            }
            if (message.holder() < 0) {
                moveTo(Vec3.atCenterOf(message.pos()));
                return;
            }
            var level = Minecraft.getInstance().level;
            Entity holder = level == null ? null : level.getEntity(message.holder());
            if (holder != null) {
                moveTo(holder.position());
            }
        }

        /** So that turning the volume up later works. */
        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary soundBuffers, ResourceLocation sound, boolean looping) {
            CompletableFuture<AudioStream> stream = super.getAudioStream(soundBuffers, sound, looping);
            int elapsed = message.elapsed();
            return elapsed <= JOIN_AFTER_TICKS ? stream : stream.thenApply(started -> skip(started, elapsed));
        }

        /** Reads past the part that has been played. Runs on the thread that loads sounds. */
        private static AudioStream skip(AudioStream stream, int ticks) {
            var format = stream.getFormat();
            long bytes = (long) (format.getFrameRate() * ticks / 20.0F) * format.getFrameSize();
            try {
                while (bytes > 0) {
                    int read = stream.read((int) Math.min(bytes, 1 << 16)).remaining();
                    if (read == 0) {
                        break;
                    }
                    bytes -= read;
                }
            } catch (IOException exception) {
                throw new CompletionException(exception);
            }
            return stream;
        }
    }
}
