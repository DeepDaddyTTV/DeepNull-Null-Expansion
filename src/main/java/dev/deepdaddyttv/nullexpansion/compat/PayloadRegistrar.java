package dev.deepdaddyttv.nullexpansion.compat;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/** Registers the mod's messages, as on NeoForge. Handlers run on the main thread. */
public final class PayloadRegistrar {
    /** Who the message is for: the player who sent it, or on the client the player there. */
    public record Context(Player player) {
    }

    @FunctionalInterface
    public interface Handler<T extends CustomPacketPayload> {
        void handle(T payload, Context context);
    }

    /** A message to the client, for the client to listen to. */
    public record ToClient<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, Handler<T> handler) {
    }

    private final List<ToClient<?>> toClient = new ArrayList<>();

    public <T extends CustomPacketPayload> void playToServer(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, Handler<T> handler) {
        PayloadTypeRegistry.serverboundPlay().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type, (payload, context) -> handler.handle(payload, new Context(context.player())));
    }

    public <T extends CustomPacketPayload> void playToClient(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, Handler<T> handler) {
        PayloadTypeRegistry.clientboundPlay().register(type, codec);
        toClient.add(new ToClient<>(type, handler));
    }

    public List<ToClient<?>> toClient() {
        return toClient;
    }
}
