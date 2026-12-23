package dev.deepdaddyttv.nullexpansion.network;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.drip.DripMenu;
import dev.deepdaddyttv.nullexpansion.drip.DripNullItem;
import dev.deepdaddyttv.nullexpansion.drip.Loadout;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Messages from the client. Both handlers run on the server thread, NeoForge's default. */
public final class ModPayloads {
    private ModPayloads() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(CycleLoadout.TYPE, CycleLoadout.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player && !player.isSpectator()) {
                DripNullItem.cycle(player, payload.forward());
            }
        });
        registrar.playToServer(RenameLoadout.TYPE, RenameLoadout.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof DripMenu menu && menu.containerId == payload.containerId()
                    && menu.stillValid(context.player())) {
                menu.rename(payload.loadout(), payload.name());
            }
        });
    }

    /** Shift+Scroll with a DripNull in the main hand. */
    public record CycleLoadout(boolean forward) implements CustomPacketPayload {
        public static final Type<CycleLoadout> TYPE = new Type<>(NullExpansion.id("cycle_loadout"));
        public static final StreamCodec<ByteBuf, CycleLoadout> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, CycleLoadout::forward, CycleLoadout::new);

        @Override
        public Type<CycleLoadout> type() {
            return TYPE;
        }
    }

    public record RenameLoadout(int containerId, int loadout, String name) implements CustomPacketPayload {
        public static final Type<RenameLoadout> TYPE = new Type<>(NullExpansion.id("rename_loadout"));
        public static final StreamCodec<ByteBuf, RenameLoadout> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, RenameLoadout::containerId,
                ByteBufCodecs.VAR_INT, RenameLoadout::loadout,
                ByteBufCodecs.stringUtf8(Loadout.MAX_NAME), RenameLoadout::name,
                RenameLoadout::new);

        @Override
        public Type<RenameLoadout> type() {
            return TYPE;
        }
    }
}
