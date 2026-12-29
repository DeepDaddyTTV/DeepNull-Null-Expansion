package dev.deepdaddyttv.nullexpansion.menu;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import org.jetbrains.annotations.Nullable;

/** Opens screens that are told more than their ID and title. */
public final class MenuOpening {
    @FunctionalInterface
    public interface ClientMenu<T extends AbstractContainerMenu> {
        T create(int containerId, Inventory inventory, RegistryFriendlyByteBuf data);
    }

    private MenuOpening() {
    }

    public static <T extends AbstractContainerMenu> MenuType<T> type(ClientMenu<T> menu) {
        return new ExtendedScreenHandlerType<T, byte[]>((containerId, inventory, data) -> menu.create(containerId, inventory,
                new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), inventory.player.registryAccess())), ByteBufCodecs.BYTE_ARRAY);
    }

    public static void open(ServerPlayer player, MenuProvider menu, Consumer<RegistryFriendlyByteBuf> data) {
        player.openMenu(new ExtendedScreenHandlerFactory<byte[]>() {
            @Override
            public byte[] getScreenOpeningData(ServerPlayer opener) {
                RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), opener.registryAccess());
                try {
                    data.accept(buffer);
                    return ByteBufUtil.getBytes(buffer);
                } finally {
                    buffer.release();
                }
            }

            @Override
            public Component getDisplayName() {
                return menu.getDisplayName();
            }

            @Override
            public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player opener) {
                return menu.createMenu(containerId, inventory, opener);
            }
        });
    }
}
