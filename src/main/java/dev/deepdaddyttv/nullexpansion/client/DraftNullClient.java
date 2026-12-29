package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.nullexpansion.draft.Build;
import dev.deepdaddyttv.nullexpansion.draft.BuildBlock;
import dev.deepdaddyttv.nullexpansion.draft.BuildRef;
import dev.deepdaddyttv.nullexpansion.draft.DraftLink;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import dev.deepdaddyttv.nullexpansion.draft.DraftPlacing;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A DraftNull in the hand: which build it previews and where, what is in its way, and the key that opens its menu. */
final class DraftNullClient {
    private static final int COUNT_TICKS = 10;

    /** Only listens with a DraftNull in the hand. Then it takes the press from whatever else uses the same key, see {@link #claim}. */
    private static final IKeyConflictContext HOLDING = new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            return Minecraft.getInstance().gui.screen() == null && held() != null;
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return this == other;
        }
    };
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(NullExpansion.id("general"));
    static final KeyMapping MENU_KEY = new KeyMapping("key.nullexpansion.draft_menu", HOLDING, InputConstants.Type.KEYBOARD, InputConstants.KEY_G, CATEGORY);

    // The previewed build the way it is turned, kept until another one is shown
    private static @Nullable UUID turnedId;
    private static Rotation turnedRotation = Rotation.NONE;
    private static boolean turnedMirrored;
    private static @Nullable Build turnedFrom;
    private static @Nullable Build turned;

    private static int ticks;
    private static @Nullable BlockPos checkedCorner;
    private static @Nullable Build checkedBuild;
    private static List<BlockPos> blocked = List.of();
    private static int have;
    private static int needed;

    private static @Nullable DraftLink lastLink;
    private static Vec3i moved = Vec3i.ZERO;

    private DraftNullClient() {
    }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> {
            event.registerCategory(CATEGORY);
            event.register(MENU_KEY);
        });
        modEventBus.addListener((RegisterPictureInPictureRenderersEvent event) -> event.register(BuildPicture.class, BuildPicture.Renderer::new));
        modEventBus.addListener((RegisterRenderPipelinesEvent event) -> DraftPreview.PIPELINES.forEach(pipeline -> event.registerStaticPipeline(pipeline, RenderPassLayouts.COLOR_DEPTH)));
        modEventBus.addListener((RegisterHudLayersEvent event) ->
                event.registerAbove(VanillaHudLayers.SELECTED_ITEM_NAME, NullExpansion.id("draft_preview"), DraftNullClient::drawTag));
        modEventBus.addListener((TextureAtlasStitchedEvent event) -> {
            if (event.getAtlas().location().equals(TextureAtlas.LOCATION_BLOCKS)) {
                BuildMesh.clear();
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener(DraftPreview::draw);
    }

    static void clear() {
        ClientBuilds.clear();
        BuildMesh.clear();
        turnedId = null;
        turned = null;
        turnedFrom = null;
        checkedBuild = null;
        blocked = List.of();
        lastLink = null;
    }

    // ---- what is previewed ----

    /** The DraftNull in either hand, or null. */
    static @Nullable ItemStack held() {
        Player player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator()) {
            return null;
        }
        return player.getMainHandItem().getItem() instanceof DraftNullItem ? player.getMainHandItem()
                : player.getOffhandItem().getItem() instanceof DraftNullItem ? player.getOffhandItem() : null;
    }

    /** The menu's key when this press belongs to it: with a DraftNull in the hand, nothing else bound to the same key gets it. Otherwise null. */
    static @Nullable KeyMapping claim(InputConstants.Key key) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean ours = minecraft.gui.screen() == null && held() != null
                && key.equals(MENU_KEY.getKey()) && (MENU_KEY.getKeyModifier() == KeyModifier.NONE || MENU_KEY.getKeyModifier().isActive(HOLDING));
        return ours ? MENU_KEY : null;
    }

    static @Nullable DraftLink heldLink() {
        ItemStack held = held();
        return held == null ? null : held.get(ModComponents.DRAFT_LINK.get());
    }

    /** What the held DraftNull previews, or null when it previews nothing. */
    static @Nullable DraftLink placing() {
        DraftLink link = heldLink();
        return link != null && link.placing().isPresent() ? link : null;
    }

    static List<BlockPos> blocked() {
        return blocked;
    }

    static int have() {
        return have;
    }

    static int needed() {
        return needed;
    }

    /** How far the preview was moved since it was anchored. */
    static Vec3i moved() {
        return moved;
    }

    private static @Nullable Build turned(DraftLink link) {
        BuildRef ref = link.placing().orElseThrow();
        Build build = ClientBuilds.get(ref.id());
        if (build == null) {
            return null;
        }
        if (turned == null || turnedFrom != build || !ref.id().equals(turnedId) || turnedRotation != link.rotation() || turnedMirrored != link.mirrored()) {
            turned = build.turned(link.rotation(), link.mirrored());
            turnedFrom = build;
            turnedId = ref.id();
            turnedRotation = link.rotation();
            turnedMirrored = link.mirrored();
        }
        return turned;
    }

    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        while (MENU_KEY.consumeClick()) {
            DraftLink link = heldLink();
            if (minecraft.gui.screen() == null && link != null) {
                if (link.placing().isEmpty()) {
                    act(DraftNullItem.Action.SHOW, 0);
                }
                if (link.builds() > 0) {
                    minecraft.gui.setScreen(new DraftHoldScreen());
                }
            }
        }
        DraftLink link = placing();
        countMoves(link);
        Build build = link == null ? null : turned(link);
        BlockPos corner = build == null ? null : DraftNullItem.corner(minecraft.player, link);
        ticks++;
        if (corner == null) {
            blocked = List.of();
            checkedBuild = null;
        } else if (build != checkedBuild || !corner.equals(checkedCorner) || ticks % COUNT_TICKS == 0) {
            blocked = findBlocked(minecraft, build, corner);
            if (build != checkedBuild || ticks % COUNT_TICKS == 0) {
                count(minecraft.player, build);
            }
            checkedBuild = build;
            checkedCorner = corner;
        }
    }

    private static List<BlockPos> findBlocked(Minecraft minecraft, Build build, BlockPos corner) {
        List<BlockPos> found = new ArrayList<>();
        for (int cell = 0; cell < build.volume(); cell++) {
            BuildBlock block = build.palette().get(build.cell(cell));
            if (block != null) {
                BlockPos pos = corner.offset(build.position(cell));
                if (DraftPlacing.isInTheWay(minecraft.level, block, pos)) {
                    found.add(pos);
                }
            }
        }
        return found;
    }

    private static void count(Player player, Build build) {
        have = 0;
        needed = 0;
        for (DraftNullScreen.Needed item : DraftNullScreen.countNeeded(player, build)) {
            have += Math.min(item.have(), item.count());
            needed += item.count();
        }
    }

    private static void countMoves(@Nullable DraftLink link) {
        BlockPos anchor = link == null ? null : link.anchorIn(Minecraft.getInstance().level);
        BlockPos before = lastLink == null ? null : lastLink.anchorIn(Minecraft.getInstance().level);
        if (anchor == null || before == null) {
            moved = Vec3i.ZERO;
        } else if (link.size().equals(lastLink.size())) {
            // Turning shifts the corner as well, but the build stays where it is.
            moved = moved.offset(anchor.subtract(before));
        }
        lastLink = link;
    }

    static void act(DraftNullItem.Action action, int amount) {
        ClientPacketDistributor.sendToServer(new ModPayloads.HandleDraft(action, amount));
    }

    // ---- the text above the hotbar ----

    private static void drawTag(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        DraftLink link = placing();
        if (link == null || minecraft.gui.hud.isHidden() || minecraft.gui.screen() instanceof DraftHoldScreen) {
            return;
        }
        boolean nowhere = DraftNullItem.corner(minecraft.player, link) == null;
        List<Component> lines = List.of(Component.literal(link.placing().orElseThrow().name()),
                Component.translatable(nowhere ? "nullexpansion.draft.world.look" : "nullexpansion.draft.world.place"),
                Component.translatable("nullexpansion.draft.world.menu", MENU_KEY.getTranslatedKeyMessage()));
        int width = Math.max(121, lines.stream().mapToInt(minecraft.font::width).max().orElse(0) + 12);
        int x = (graphics.guiWidth() - width) / 2;
        // Above vanilla's messages and the name of the item that was just selected.
        int y = graphics.guiHeight() - 110;
        glass(graphics, x, y, width, 38);
        for (int i = 0; i < lines.size(); i++) {
            graphics.centeredText(minecraft.font, lines.get(i), graphics.guiWidth() / 2, y + 4 + i * 11, 0xFFFFFFFF);
        }
    }

    /** A see-through panel with an outline in the held DraftNull's colour. */
    static void glass(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0x90101418);
        graphics.outline(x, y, width, height, color());
    }

    static int color() {
        ItemStack held = held();
        return held == null ? 0xFFFFFFFF : DiyNullClient.tierColor(((DraftNullItem) held.getItem()).tier());
    }
}
