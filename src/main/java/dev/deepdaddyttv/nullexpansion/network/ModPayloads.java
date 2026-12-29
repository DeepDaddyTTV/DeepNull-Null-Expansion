package dev.deepdaddyttv.nullexpansion.network;

import dev.deepdaddyttv.nullexpansion.client.ClientBuilds;
import dev.deepdaddyttv.nullexpansion.client.DiscSounds;
import dev.deepdaddyttv.nullexpansion.client.DiyNullClient;
import dev.deepdaddyttv.nullexpansion.dex.DexMenu;
import dev.deepdaddyttv.nullexpansion.dex.DexNullItem;
import dev.deepdaddyttv.nullexpansion.dex.MobView;
import dev.deepdaddyttv.nullexpansion.diy.DiyForms;
import dev.deepdaddyttv.nullexpansion.diy.DiyNullItem;
import dev.deepdaddyttv.nullexpansion.draft.BuildParts;
import dev.deepdaddyttv.nullexpansion.draft.BuildRef;
import dev.deepdaddyttv.nullexpansion.draft.DraftMenu;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import dev.deepdaddyttv.nullexpansion.drink.DrinkMenu;
import dev.deepdaddyttv.nullexpansion.drip.DripMenu;
import dev.deepdaddyttv.nullexpansion.drip.DripNullItem;
import dev.deepdaddyttv.nullexpansion.drip.Loadout;
import dev.deepdaddyttv.nullexpansion.menu.NullMenu;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfMenu;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfNullItem;
import dev.deepdaddyttv.nullexpansion.shelf.ShelfView;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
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
                if (player.getMainHandItem().getItem() instanceof DraftNullItem) {
                    DraftNullItem.cycle(player, payload.forward());
                } else if (player.getMainHandItem().getItem() instanceof DexNullItem) {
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
        registrar.playToServer(UseNull.TYPE, UseNull.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof NullMenu menu && menu.containerId == payload.containerId()) {
                menu.act(player, payload.action(), payload.value());
            }
        });
        registrar.playToClient(NullInfo.TYPE, NullInfo.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof NullMenu menu && menu.containerId == payload.containerId()) {
                menu.receiveInfo(payload.info());
            }
        });
        registrar.playToServer(SetMobAmount.TYPE, SetMobAmount.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof DexMenu menu && menu.containerId == payload.containerId() && menu.stillValid(context.player())) {
                menu.setAmount(payload.mob(), payload.copies(), payload.amount());
            }
        });
        registrar.playToServer(AskBrew.TYPE, AskBrew.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof DrinkMenu menu && menu.containerId == payload.containerId()
                    && menu.stillValid(player)) {
                menu.askBrew(player, payload.potion(), payload.amount(), payload.confirmed());
            }
        });
        registrar.playToClient(BrewNeeds.TYPE, BrewNeeds.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof DrinkMenu menu && menu.containerId == payload.containerId()) {
                menu.receiveNeeds(payload);
            }
        });
        registrar.playToClient(BrewState.TYPE, BrewState.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof DrinkMenu menu && menu.containerId == payload.containerId()) {
                menu.receiveBrew(payload);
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
        registrar.playToServer(HandleDraft.TYPE, HandleDraft.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player && !player.isSpectator()) {
                DraftNullItem.act(player, payload.action(), payload.amount());
            }
        });
        registrar.playToServer(RenameBuild.TYPE, RenameBuild.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof DraftMenu menu && menu.containerId == payload.containerId() && menu.stillValid(context.player())) {
                menu.rename(payload.revision(), payload.build(), payload.name());
            }
        });
        registrar.playToServer(SwapBlocks.TYPE, SwapBlocks.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof DraftMenu menu && menu.containerId == payload.containerId() && menu.stillValid(context.player()) && menu.subject() == payload.revision()) {
                BuiltInRegistries.BLOCK.getOptional(payload.to()).ifPresent(block -> menu.swap(payload.from(), block));
            }
        });
        registrar.playToServer(SendBuild.TYPE, SendBuild.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof DraftMenu menu && menu.containerId == payload.containerId() && menu.stillValid(context.player())) {
                menu.receivePart(payload.name(), payload.part());
            }
        });
        registrar.playToServer(AskForBuild.TYPE, AskForBuild.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                DraftNullItem.sendBuild(player, payload.build());
            }
        });
        registrar.playToClient(BuildData.TYPE, BuildData.STREAM_CODEC, (payload, context) -> ClientBuilds.receive(payload.part()));
        registrar.playToClient(DraftList.TYPE, DraftList.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof DraftMenu menu && menu.containerId == payload.containerId()) {
                menu.receive(payload.revision(), payload.builds(), payload.selected(), payload.canUndo());
            }
        });
        registrar.playToClient(DraftNotice.TYPE, DraftNotice.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof DraftMenu menu && menu.containerId == payload.containerId()) {
                menu.receiveNotice(payload.text());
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

    /** A button in the menu on the DraftNull's held key. */
    public record HandleDraft(DraftNullItem.Action action, int amount) implements CustomPacketPayload {
        public static final Type<HandleDraft> TYPE = new Type<>(NullExpansion.id("handle_draft"));
        public static final StreamCodec<ByteBuf, HandleDraft> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(id -> DraftNullItem.Action.values()[Math.floorMod(id, DraftNullItem.Action.values().length)], DraftNullItem.Action::ordinal), HandleDraft::action,
                ByteBufCodecs.VAR_INT, HandleDraft::amount,
                HandleDraft::new);

        @Override
        public Type<HandleDraft> type() {
            return TYPE;
        }
    }

    /** A new name for one of the open DraftNull's builds. */
    public record RenameBuild(int containerId, int revision, int build, String name) implements CustomPacketPayload {
        public static final Type<RenameBuild> TYPE = new Type<>(NullExpansion.id("rename_build"));
        public static final StreamCodec<ByteBuf, RenameBuild> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, RenameBuild::containerId,
                ByteBufCodecs.VAR_INT, RenameBuild::revision,
                ByteBufCodecs.VAR_INT, RenameBuild::build,
                ByteBufCodecs.stringUtf8(BuildRef.MAX_NAME), RenameBuild::name,
                RenameBuild::new);

        @Override
        public Type<RenameBuild> type() {
            return TYPE;
        }
    }

    /** Turns a block of the selected build into another. The first one can be from a missing mod. */
    public record SwapBlocks(int containerId, int revision, ResourceLocation from, ResourceLocation to) implements CustomPacketPayload {
        public static final Type<SwapBlocks> TYPE = new Type<>(NullExpansion.id("swap_blocks"));
        public static final StreamCodec<ByteBuf, SwapBlocks> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SwapBlocks::containerId,
                ByteBufCodecs.VAR_INT, SwapBlocks::revision,
                ResourceLocation.STREAM_CODEC, SwapBlocks::from,
                ResourceLocation.STREAM_CODEC, SwapBlocks::to,
                SwapBlocks::new);

        @Override
        public Type<SwapBlocks> type() {
            return TYPE;
        }
    }

    /** A piece of a build from a pasted code. */
    public record SendBuild(int containerId, String name, BuildParts.Part part) implements CustomPacketPayload {
        public static final Type<SendBuild> TYPE = new Type<>(NullExpansion.id("send_build"));
        public static final StreamCodec<ByteBuf, SendBuild> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SendBuild::containerId,
                ByteBufCodecs.stringUtf8(BuildRef.MAX_NAME), SendBuild::name,
                BuildParts.Part.STREAM_CODEC, SendBuild::part,
                SendBuild::new);

        @Override
        public Type<SendBuild> type() {
            return TYPE;
        }
    }

    /** The client wants to draw a build it doesn't have yet. */
    public record AskForBuild(UUID build) implements CustomPacketPayload {
        public static final Type<AskForBuild> TYPE = new Type<>(NullExpansion.id("ask_for_build"));
        public static final StreamCodec<ByteBuf, AskForBuild> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, AskForBuild::build,
                AskForBuild::new);

        @Override
        public Type<AskForBuild> type() {
            return TYPE;
        }
    }

    /** A piece of a build the client asked for. */
    public record BuildData(BuildParts.Part part) implements CustomPacketPayload {
        public static final Type<BuildData> TYPE = new Type<>(NullExpansion.id("build_data"));
        public static final StreamCodec<ByteBuf, BuildData> STREAM_CODEC = StreamCodec.composite(
                BuildParts.Part.STREAM_CODEC, BuildData::part,
                BuildData::new);

        @Override
        public Type<BuildData> type() {
            return TYPE;
        }
    }

    /** The builds of an open DraftNull. */
    public record DraftList(int containerId, int revision, List<BuildRef> builds, int selected, boolean canUndo) implements CustomPacketPayload {
        public static final Type<DraftList> TYPE = new Type<>(NullExpansion.id("draft_list"));
        public static final StreamCodec<ByteBuf, DraftList> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, DraftList::containerId,
                ByteBufCodecs.VAR_INT, DraftList::revision,
                BuildRef.STREAM_CODEC.apply(ByteBufCodecs.list()), DraftList::builds,
                ByteBufCodecs.VAR_INT, DraftList::selected,
                ByteBufCodecs.BOOL, DraftList::canUndo,
                DraftList::new);

        @Override
        public Type<DraftList> type() {
            return TYPE;
        }
    }

    /** Something to tell the player in the DraftNull's screen. */
    public record DraftNotice(int containerId, Component text) implements CustomPacketPayload {
        public static final Type<DraftNotice> TYPE = new Type<>(NullExpansion.id("draft_notice"));
        public static final StreamCodec<RegistryFriendlyByteBuf, DraftNotice> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, DraftNotice::containerId,
                ComponentSerialization.STREAM_CODEC, DraftNotice::text,
                DraftNotice::new);

        @Override
        public Type<DraftNotice> type() {
            return TYPE;
        }
    }

    /** A side tab, a dock popup or the Back button of any Null's screen. */
    public record UseNull(int containerId, NullMenu.Action action, int value) implements CustomPacketPayload {
        public static final Type<UseNull> TYPE = new Type<>(NullExpansion.id("use_null"));
        public static final StreamCodec<ByteBuf, UseNull> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, UseNull::containerId,
                ByteBufCodecs.idMapper(id -> NullMenu.Action.values()[Math.floorMod(id, NullMenu.Action.values().length)], NullMenu.Action::ordinal), UseNull::action,
                ByteBufCodecs.VAR_INT, UseNull::value,
                UseNull::new);

        @Override
        public Type<UseNull> type() {
            return TYPE;
        }
    }

    /** Where the Null of the open screen is, its upgrades and its energy. */
    public record NullInfo(int containerId, NullMenu.Info info) implements CustomPacketPayload {
        public static final Type<NullInfo> TYPE = new Type<>(NullExpansion.id("null_info"));
        public static final StreamCodec<ByteBuf, NullInfo> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, NullInfo::containerId,
                NullMenu.Info.STREAM_CODEC, NullInfo::info,
                NullInfo::new);

        @Override
        public Type<NullInfo> type() {
            return TYPE;
        }
    }

    /** How many of a stored mob the Farm Upgrade leaves, or the Duplicator Upgrade makes. 0 turns it off. */
    public record SetMobAmount(int containerId, int mob, boolean copies, int amount) implements CustomPacketPayload {
        public static final Type<SetMobAmount> TYPE = new Type<>(NullExpansion.id("set_mob_amount"));
        public static final StreamCodec<ByteBuf, SetMobAmount> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SetMobAmount::containerId,
                ByteBufCodecs.VAR_INT, SetMobAmount::mob,
                ByteBufCodecs.BOOL, SetMobAmount::copies,
                ByteBufCodecs.VAR_INT, SetMobAmount::amount,
                SetMobAmount::new);

        @Override
        public Type<SetMobAmount> type() {
            return TYPE;
        }
    }

    /** Asks what a potion takes to brew, or once confirmed starts it. Amount 0 stops the brewing. */
    public record AskBrew(int containerId, ItemStack potion, int amount, boolean confirmed) implements CustomPacketPayload {
        public static final Type<AskBrew> TYPE = new Type<>(NullExpansion.id("ask_brew"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AskBrew> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, AskBrew::containerId,
                ItemStack.STREAM_CODEC, AskBrew::potion,
                ByteBufCodecs.VAR_INT, AskBrew::amount,
                ByteBufCodecs.BOOL, AskBrew::confirmed,
                AskBrew::new);

        @Override
        public Type<AskBrew> type() {
            return TYPE;
        }
    }

    /**
     * What three bottles of a potion take, and how much of it is around.
     *
     * @param docked whether there is a dock to brew in
     */
    public record BrewNeeds(int containerId, ItemStack potion, boolean docked, List<Need> needs) implements CustomPacketPayload {
        /** @param water counted in millibuckets */
        public record Need(ItemStack item, boolean water, int have, int count) {
            private static final StreamCodec<RegistryFriendlyByteBuf, Need> STREAM_CODEC = StreamCodec.composite(
                    ItemStack.STREAM_CODEC, Need::item,
                    ByteBufCodecs.BOOL, Need::water,
                    ByteBufCodecs.VAR_INT, Need::have,
                    ByteBufCodecs.VAR_INT, Need::count,
                    Need::new);

            public boolean enough() {
                return have >= count;
            }
        }

        public static final Type<BrewNeeds> TYPE = new Type<>(NullExpansion.id("brew_needs"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BrewNeeds> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, BrewNeeds::containerId,
                ItemStack.STREAM_CODEC, BrewNeeds::potion,
                ByteBufCodecs.BOOL, BrewNeeds::docked,
                Need.STREAM_CODEC.apply(ByteBufCodecs.list()), BrewNeeds::needs,
                BrewNeeds::new);

        @Override
        public Type<BrewNeeds> type() {
            return TYPE;
        }
    }

    /** What the DrinkNull of the open screen brews. No potion while it brews nothing. */
    public record BrewState(int containerId, ItemStack potion, int amount, int percent, BrewStatus status) implements CustomPacketPayload {
        public static final Type<BrewState> TYPE = new Type<>(NullExpansion.id("brew_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BrewState> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, BrewState::containerId,
                ItemStack.OPTIONAL_STREAM_CODEC, BrewState::potion,
                ByteBufCodecs.VAR_INT, BrewState::amount,
                ByteBufCodecs.VAR_INT, BrewState::percent,
                BrewStatus.STREAM_CODEC, BrewState::status,
                BrewState::new);

        @Override
        public Type<BrewState> type() {
            return TYPE;
        }
    }

    public enum BrewStatus {
        BREWING, WAITING, DONE, UNDOCKED;

        private static final StreamCodec<ByteBuf, BrewStatus> STREAM_CODEC = ByteBufCodecs.idMapper(id -> values()[Math.floorMod(id, values().length)], BrewStatus::ordinal);
    }
}
