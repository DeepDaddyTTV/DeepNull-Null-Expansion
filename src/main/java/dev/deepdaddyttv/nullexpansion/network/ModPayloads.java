package dev.deepdaddyttv.nullexpansion.network;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.client.DiscSounds;
import dev.deepdaddyttv.nullexpansion.client.DiyNullClient;
import dev.deepdaddyttv.nullexpansion.dex.DexMenu;
import dev.deepdaddyttv.nullexpansion.dex.DexNullItem;
import dev.deepdaddyttv.nullexpansion.dex.MobView;
import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import dev.deepdaddyttv.nullexpansion.diy.DiyNullItem;
import dev.deepdaddyttv.nullexpansion.drip.DripMenu;
import dev.deepdaddyttv.nullexpansion.drip.DripNullItem;
import dev.deepdaddyttv.nullexpansion.drip.Loadout;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfNullItem;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The mod's messages. Handlers run on the main thread, NeoForge's default. */
public final class ModPayloads {
    private ModPayloads() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(CycleSelection.TYPE, CycleSelection.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player && !player.isSpectator()) {
                if (player.getMainHandItem().getItem() instanceof DexNullItem) {
                    DexNullItem.cycle(player, payload.forward());
                } else if (player.getMainHandItem().getItem() instanceof DiyNullItem) {
                    DiyNullItem.cycle(player, payload.forward());
                } else if (player.getMainHandItem().getItem() instanceof ShelfNullItem) {
                    ShelfNullItem.cycle(player, payload.forward());
                } else {
                    DripNullItem.cycle(player, payload.forward());
                }
            }
        });
        registrar.playToServer(RenameLoadout.TYPE, RenameLoadout.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof DripMenu menu && menu.containerId == payload.containerId()
                    && menu.stillValid(context.player())) {
                menu.rename(payload.loadout(), payload.name());
            }
        });
        registrar.playToServer(PickMob.TYPE, PickMob.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof DexMenu menu
                    && menu.containerId == payload.containerId() && menu.stillValid(player)) {
                if (payload.release()) {
                    menu.release(player, payload.mob());
                } else {
                    menu.select(payload.mob());
                }
            }
        });
        registrar.playToServer(ClickShelf.TYPE, ClickShelf.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof ShelfMenu menu && menu.containerId == payload.containerId()
                    && menu.stillValid(context.player())) {
                menu.click(payload.entry(), payload.click());
            }
        });
        registrar.playToClient(ShelfList.TYPE, ShelfList.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof ShelfMenu menu && menu.containerId == payload.containerId()) {
                menu.receive(payload.first(), payload.selected(), payload.changes());
            }
        });
        registrar.playToServer(PickTool.TYPE, PickTool.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                DiyForms.pick(player, payload.block().orElse(null), payload.includeData());
            }
        });
        registrar.playToClient(ToolStrip.TYPE, ToolStrip.STREAM_CODEC, (payload, context) -> DiyNullClient.showStrip(payload.tools(), payload.selected()));
        registrar.playToClient(PlayDisc.TYPE, PlayDisc.STREAM_CODEC, (payload, context) -> DiscSounds.play(payload));
        registrar.playToClient(StopDisc.TYPE, StopDisc.STREAM_CODEC, (payload, context) -> DiscSounds.stop(payload.player()));
        registrar.playToClient(MobList.TYPE, MobList.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof DexMenu menu && menu.containerId == payload.containerId()) {
                menu.receive(payload.mobs(), payload.selected());
            }
        });
    }

    /** Shift+Scroll with one of this mod's Nulls in the main hand. */
    public record CycleSelection(boolean forward) implements CustomPacketPayload {
        public static final Type<CycleSelection> TYPE = new Type<>(NullExpansion.id("cycle_selection"));
        public static final StreamCodec<ByteBuf, CycleSelection> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, CycleSelection::forward, CycleSelection::new);

        @Override
        public Type<CycleSelection> type() {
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

    /** Selects one of the DexNull's mobs, or lets one out. */
    public record PickMob(int containerId, int mob, boolean release) implements CustomPacketPayload {
        public static final Type<PickMob> TYPE = new Type<>(NullExpansion.id("pick_mob"));
        public static final StreamCodec<ByteBuf, PickMob> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, PickMob::containerId,
                ByteBufCodecs.VAR_INT, PickMob::mob,
                ByteBufCodecs.BOOL, PickMob::release,
                PickMob::new);

        @Override
        public Type<PickMob> type() {
            return TYPE;
        }
    }

    /** What an open DexNull holds. */
    public record MobList(int containerId, int selected, List<MobView> mobs) implements CustomPacketPayload {
        public static final Type<MobList> TYPE = new Type<>(NullExpansion.id("mob_list"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MobList> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, MobList::containerId,
                ByteBufCodecs.VAR_INT, MobList::selected,
                MobView.STREAM_CODEC.apply(ByteBufCodecs.list()), MobList::mobs,
                MobList::new);

        @Override
        public Type<MobList> type() {
            return TYPE;
        }
    }

    /** A click on the list of a DepotNull or another Null with one. */
    public record ClickShelf(int containerId, int entry, ShelfMenu.Click click) implements CustomPacketPayload {
        public static final Type<ClickShelf> TYPE = new Type<>(NullExpansion.id("click_shelf"));
        public static final StreamCodec<ByteBuf, ClickShelf> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ClickShelf::containerId,
                ByteBufCodecs.VAR_INT, ClickShelf::entry,
                ByteBufCodecs.idMapper(id -> ShelfMenu.Click.values()[Math.floorMod(id, ShelfMenu.Click.values().length)], ShelfMenu.Click::ordinal), ClickShelf::click,
                ClickShelf::new);

        @Override
        public Type<ClickShelf> type() {
            return TYPE;
        }
    }

    /** What changed in the list of an open Null. The first message for a screen also clears what it had. */
    public record ShelfList(int containerId, boolean first, int selected, List<ShelfView> changes) implements CustomPacketPayload {
        public static final Type<ShelfList> TYPE = new Type<>(NullExpansion.id("shelf_list"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShelfList> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ShelfList::containerId,
                ByteBufCodecs.BOOL, ShelfList::first,
                ByteBufCodecs.VAR_INT, ShelfList::selected,
                ShelfView.STREAM_CODEC.apply(ByteBufCodecs.list()), ShelfList::changes,
                ShelfList::new);

        @Override
        public Type<ShelfList> type() {
            return TYPE;
        }
    }

    /** Pick block with a DIYNull or one of its tools in the main hand, on a block or on the air. */
    public record PickTool(Optional<BlockPos> block, boolean includeData) implements CustomPacketPayload {
        public static final Type<PickTool> TYPE = new Type<>(NullExpansion.id("pick_tool"));
        public static final StreamCodec<ByteBuf, PickTool> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.optional(BlockPos.STREAM_CODEC), PickTool::block,
                ByteBufCodecs.BOOL, PickTool::includeData,
                PickTool::new);

        @Override
        public Type<PickTool> type() {
            return TYPE;
        }
    }

    /** The tools to show above the hotbar after scrolling a DIYNull. */
    public record ToolStrip(List<ItemStack> tools, int selected) implements CustomPacketPayload {
        public static final Type<ToolStrip> TYPE = new Type<>(NullExpansion.id("tool_strip"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToolStrip> STREAM_CODEC = StreamCodec.composite(
                ItemStack.OPTIONAL_LIST_STREAM_CODEC, ToolStrip::tools,
                ByteBufCodecs.VAR_INT, ToolStrip::selected,
                ToolStrip::new);

        @Override
        public Type<ToolStrip> type() {
            return TYPE;
        }
    }

    /**
     * Music of a DiscNull that this player can hear from now on.
     *
     * @param player  the DiscNull's ID
     * @param elapsed how many ticks of the song are over
     * @param holder  the entity that carries it, or -1 when it is docked at the position
     */
    public record PlayDisc(UUID player, Holder<JukeboxSong> song, int elapsed, int holder, BlockPos pos) implements CustomPacketPayload {
        public static final Type<PlayDisc> TYPE = new Type<>(NullExpansion.id("play_disc"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PlayDisc> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, PlayDisc::player,
                JukeboxSong.STREAM_CODEC, PlayDisc::song,
                ByteBufCodecs.VAR_INT, PlayDisc::elapsed,
                ByteBufCodecs.VAR_INT, PlayDisc::holder,
                BlockPos.STREAM_CODEC, PlayDisc::pos,
                PlayDisc::new);

        @Override
        public Type<PlayDisc> type() {
            return TYPE;
        }
    }

    public record StopDisc(UUID player) implements CustomPacketPayload {
        public static final Type<StopDisc> TYPE = new Type<>(NullExpansion.id("stop_disc"));
        public static final StreamCodec<ByteBuf, StopDisc> STREAM_CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, StopDisc::player, StopDisc::new);

        @Override
        public Type<StopDisc> type() {
            return TYPE;
        }
    }
}
