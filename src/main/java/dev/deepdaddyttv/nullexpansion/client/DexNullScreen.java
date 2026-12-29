package dev.deepdaddyttv.nullexpansion.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.nullexpansion.dex.DexMenu;
import dev.deepdaddyttv.nullexpansion.dex.Mobs;
import dev.deepdaddyttv.nullexpansion.dex.MobView;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** The DexNull screen: a searchable list of the stored mobs with the selected one's details. */
public class DexNullScreen extends NullScreen<DexMenu> {
    private static final int COLUMNS = 5;
    private static final int ROWS = 7;

    private final int pitch;
    private final Map<Integer, Optional<Mob>> pictures = new HashMap<>();
    private @Nullable EditBox searchBox;
    private String search = "";
    private int scrollRow;
    private boolean draggingBar;

    public DexNullScreen(DexMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.layout().isLegacy() ? 268 : 246, menu.layout().isLegacy() ? 191 : 168, RailTab.INFO, RailTab.UPGRADE, RailTab.THEME);
        this.pitch = menu.layout().pitch();
    }

    @Override
    protected void init() {
        super.init();
        Box box = searchField();
        searchBox = addRenderableWidget(new EditBox(font, box.x() + 4, box.y() + (box.height() - 7) / 2, box.width() - 8, 10,
                Component.translatable("nullexpansion.dex.search")));
        searchBox.setBordered(false);
        searchBox.setTextShadow(false);
        searchBox.setTextColor(vanillaTextField() ? 0xFFFFFFFF : theme.textColor());
        searchBox.setHint(Component.translatable("nullexpansion.dex.search").withColor(vanillaTextField() ? 0xA0A0A0 : hintColor() & 0xFFFFFF));
        searchBox.setValue(search);
        searchBox.setResponder(text -> {
            search = text;
            scrollRow = 0;
        });
    }

    // ---- positions ----

    private Box searchField() {
        return new Box(leftPos + (legacyLayout ? 8 : 7), topPos + (legacyLayout ? 20 : 18), COLUMNS * pitch, 14);
    }

    /** Where the first cell's item would go, from the panel's corner. */
    private int gridX() {
        return legacyLayout ? 9 : 8;
    }

    private int gridY() {
        return legacyLayout ? 38 : 35;
    }

    /** A place in the visible grid, as big as its slot. */
    private Box cell(int index) {
        int inset = legacyLayout ? 1 : 0;
        return new Box(leftPos + gridX() + index % COLUMNS * pitch - inset, topPos + gridY() + index / COLUMNS * pitch - inset,
                16 + 2 * inset, 16 + 2 * inset);
    }

    private Box scrollBar() {
        return new Box(leftPos + gridX() + COLUMNS * pitch + 1, topPos + gridY() - 1, 8, ROWS * pitch - (legacyLayout ? 3 : 0));
    }

    private int detailX() {
        return leftPos + (legacyLayout ? 129 : 113);
    }

    private int detailWidth() {
        return legacyLayout ? 131 : 126;
    }

    private Box picture() {
        return new Box(detailX(), topPos + (legacyLayout ? 20 : 18), detailWidth(), legacyLayout ? 54 : 46);
    }

    private int nameY() {
        return picture().y() + picture().height() + 5;
    }

    private Box release() {
        return new Box(detailX(), topPos + (legacyLayout ? 167 : 146), detailWidth(), legacyLayout ? 17 : 15);
    }

    /** The Farm and Copy lines; a missing upgrade leaves no gap. */
    private Box limit(boolean copies) {
        int height = legacyLayout ? 13 : 12;
        int row = copies && menu.has(NullUpgrade.FARM) ? 1 : 0;
        return new Box(detailX(), limitsY() + row * (height + (legacyLayout ? 4 : 2)), detailWidth(), height);
    }

    private int limitsY() {
        return nameY() + (legacyLayout ? 30 : 27);
    }

    private Box amount(boolean copies) {
        Box limit = limit(copies);
        int width = legacyLayout ? 56 : 54;
        return new Box(limit.x() + limit.width() - width, limit.y(), width, limit.height());
    }

    private boolean hasLimits() {
        return menu.has(NullUpgrade.FARM) || menu.has(NullUpgrade.DUPLICATOR);
    }

    private static int value(MobView mob, boolean copies) {
        return copies ? mob.limits().copyUpTo() : mob.limits().farmAbove();
    }

    /** Whether the line for a limit is there and does something for this mob. */
    private boolean hasLimit(boolean copies) {
        return menu.has(copies ? NullUpgrade.DUPLICATOR : NullUpgrade.FARM);
    }

    private static boolean allows(MobView mob, boolean copies) {
        return copies ? mob.limits().copies() : mob.limits().farms();
    }

    // ---- the list ----

    private List<MobView> shownMobs() {
        String wanted = search.strip().toLowerCase(Locale.ROOT);
        return wanted.isEmpty() ? menu.mobs() : menu.mobs().stream()
                .filter(mob -> mob.name().getString().toLowerCase(Locale.ROOT).contains(wanted) || mob.type().toString().contains(wanted)).toList();
    }

    private int rows() {
        return Mth.positiveCeilDiv(menu.tier().slotCount(), COLUMNS);
    }

    private int maxScroll() {
        return Math.max(0, rows() - ROWS);
    }

    /** The stored mob drawn at the mouse, or null. */
    private @Nullable MobView mobAt(double x, double y) {
        List<MobView> mobs = shownMobs();
        for (int i = 0; i < COLUMNS * ROWS; i++) {
            int index = scrollRow * COLUMNS + i;
            if (index < mobs.size() && cell(i).contains(x, y)) {
                return mobs.get(index);
            }
        }
        return null;
    }

    private void scrollTo(double mouseY) {
        Box bar = scrollBar();
        int thumb = thumbHeight(bar);
        double part = (mouseY - bar.y() - 1 - thumb / 2.0D) / Math.max(1, bar.height() - 2 - thumb);
        scrollRow = Mth.clamp((int) Math.round(part * maxScroll()), 0, maxScroll());
    }

    private int thumbHeight(Box bar) {
        return Math.max(8, (bar.height() - 2) * ROWS / Math.max(ROWS, rows()));
    }

    // ---- drawing ----

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawFrame(graphics, true);
        drawList(graphics, mouseX, mouseY);
        drawDetails(graphics, mouseX, mouseY);
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    private void drawList(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Box field = searchField();
        drawTextField(graphics, field);

        Box bar = scrollBar();
        well(graphics, bar);
        int thumb = thumbHeight(bar);
        int top = bar.y() + 1 + (maxScroll() == 0 ? 0 : (bar.height() - 2 - thumb) * scrollRow / maxScroll());
        graphics.fill(bar.x() + 2, top + 1, bar.x() + bar.width() - 2, top + thumb - 1, maxScroll() == 0 ? hintColor() : symbolColor());

        List<MobView> mobs = shownMobs();
        MobView selected = menu.selected();
        for (int i = 0; i < COLUMNS * ROWS; i++) {
            int index = scrollRow * COLUMNS + i;
            if (index >= menu.tier().slotCount()) {
                break;
            }
            Box cell = cell(i);
            int inset = legacyLayout ? 1 : 0;
            drawSlot(graphics, cell.x() + inset - leftPos, cell.y() + inset - topPos);
            if (index < mobs.size()) {
                drawMob(graphics, mobs.get(index), cell);
            }
        }
        // Over the mobs, which are drawn on the layer below.
        graphics.nextStratum();
        for (int i = 0; i < COLUMNS * ROWS; i++) {
            int index = scrollRow * COLUMNS + i;
            if (index >= mobs.size()) {
                break;
            }
            Box cell = cell(i);
            if (cell.contains(mouseX, mouseY)) {
                graphics.fill(cell.x(), cell.y(), cell.x() + cell.width(), cell.y() + cell.height(), 0x40FFFFFF);
            }
            if (mobs.get(index) == selected) {
                int edge = legacyLayout ? 1 : 0;
                graphics.outline(cell.x() - edge, cell.y() - edge, cell.width() + 2 * edge, cell.height() + 2 * edge, 0xFFFFFFFF);
            }
            MobView mob = mobs.get(index);
            if (hasLimit(false) && allows(mob, false) && value(mob, false) > 0 || hasLimit(true) && allows(mob, true) && value(mob, true) > 0) {
                cornerMark(graphics, cell);
            }
            drawCount(graphics, mob.count(), cell);
        }
    }

    private void drawDetails(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Box picture = picture();
        well(graphics, picture);
        MobView mob = menu.selected();
        button(graphics, release(), Component.translatable("nullexpansion.dex.release"), mouseX, mouseY, mob != null);
        int right = detailX() + detailWidth();
        if (mob == null) {
            graphics.textWithWordWrap(font, Component.translatable("nullexpansion.dex.empty"), detailX(), nameY(), detailWidth(), theme.textColor(), false);
            return;
        }
        drawMob(graphics, mob, new Box(picture.x() + 1, picture.y() + 1, picture.width() - 2, picture.height() - 2));
        fitted(graphics, mob.name(), detailX(), nameY(), detailWidth(), false);
        int line = nameY() + 11;
        graphics.fill(detailX(), line, right, line + 1, dividerColor());
        int step = legacyLayout ? 12 : 10;
        int y = line + 5;
        detail(graphics, new MobView.Row(Component.translatable("nullexpansion.dex.detail.stored"),
                Component.literal(DeepNullCountFormatter.formatExact(mob.count()))), y);
        if (hasLimits()) {
            drawLimits(graphics, mob, mouseX, mouseY);
            return;
        }
        for (MobView.Row row : mob.rows()) {
            y += step;
            detail(graphics, row, y);
        }
    }

    private void drawLimits(GuiGraphicsExtractor graphics, MobView mob, int mouseX, int mouseY) {
        for (boolean copies : new boolean[]{false, true}) {
            if (!hasLimit(copies)) {
                continue;
            }
            Box line = limit(copies);
            boolean allowed = allows(mob, copies);
            boolean on = allowed && value(mob, copies) > 0;
            checkbox(graphics, new Box(line.x(), line.y() + (line.height() - 9) / 2, 9, 9), Component.empty(), on, allowed);
            fitted(graphics, Component.translatable(copies ? "nullexpansion.dex.copy_up_to" : "nullexpansion.dex.farm_above"), line.x() + 13, line.y() + (line.height() - 7) / 2,
                    line.width() - amount(copies).width() - 17, false, allowed ? theme.textColor() : hintColor());
            if (on) {
                stepper(graphics, amount(copies), value(mob, copies), mouseX, mouseY);
            }
        }
        Component status = switch (menu.work()) {
            case NONE -> Component.empty();
            case FARMING -> Component.translatable("nullexpansion.dex.work.farming", menu.speed());
            case COPYING -> Component.translatable("nullexpansion.dex.work.copying", menu.speed());
            case UNDOCKED -> Component.translatable("nullexpansion.dex.work.undocked");
            case NO_ENERGY -> Component.translatable("nullexpansion.dex.work.no_energy");
            case NO_XP -> Component.translatable("nullexpansion.dex.work.no_xp");
            case NO_ROOM -> Component.translatable("nullexpansion.dex.work.no_room");
        };
        fitted(graphics, status, detailX(), release().y() - (legacyLayout ? 13 : 11), detailWidth(), false, theme.textColor());
    }

    private void detail(GuiGraphicsExtractor graphics, MobView.Row row, int y) {
        int labelWidth = font.width(row.label());
        graphics.text(font, row.label(), detailX(), y, theme.textColor(), false);
        fitted(graphics, row.value(), detailX() + labelWidth + 6, y, detailWidth() - labelWidth - 6, true);
    }

    private void drawMob(GuiGraphicsExtractor graphics, MobView view, Box box) {
        Optional<Mob> picture = pictures.computeIfAbsent(view.id(), id -> Optional.ofNullable(minecraft.level == null ? null
                : BuiltInRegistries.ENTITY_TYPE.getOptional(view.type())
                .map(type -> Mobs.create(minecraft.level, type, view.look(), Vec3.ZERO)).orElse(null)));
        if (picture.isEmpty()) {
            graphics.centeredText(font, "?", box.x() + box.width() / 2, box.y() + box.height() / 2 - 4, 0xFFFFFFFF);
            return;
        }
        LivingEntity mob = picture.get();
        // Their heads reach above their hitbox.
        float fill = mob instanceof AbstractHorse || mob instanceof Chicken ? 0.58F : 0.78F;
        float size = Math.min(box.height() * fill / mob.getBbHeight(), box.width() * 0.62F / mob.getBbWidth());
        drawTurned(graphics, box, Math.max(1, Math.round(size)), mob);
    }

    /** As in the inventory, but always turned the same way instead of to the mouse. */
    private void drawTurned(GuiGraphicsExtractor graphics, Box box, int size, LivingEntity mob) {
        EntityRenderState state = minecraft.getEntityRenderDispatcher().getRenderer(mob).createRenderState(mob, 1.0F);
        state.shadowPieces.clear();
        state.outlineColor = 0;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180.0F + 32.0F;
            living.yRot = 32.0F;
            living.xRot = living.pose == Pose.FALL_FLYING ? 0.0F : 10.0F;
            living.boundingBoxWidth /= living.scale;
            living.boundingBoxHeight /= living.scale;
            living.scale = 1.0F;
        }
        Quaternionf camera = new Quaternionf().rotateX(-10.0F * Mth.DEG_TO_RAD);
        graphics.entity(state, size, new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + 0.03F, 0.0F),
                new Quaternionf().rotateZ(Mth.PI).mul(camera), camera, box.x(), box.y(), box.x() + box.width(), box.y() + box.height());
    }

    @Override
    protected Component shownTitle() {
        return title;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, shownTitle(), titleLabelX, titleLabelY, theme.titleColor(), false);
    }

    @Override
    protected void drawTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<Component> tooltip = tooltipAt(mouseX, mouseY);
        if (!tooltip.isEmpty()) {
            showTooltip(graphics, tooltip, mouseX, mouseY);
        }
    }

    private List<Component> tooltipAt(int mouseX, int mouseY) {
        RailTab tab = railAt(mouseX, mouseY);
        if (tab == RailTab.INFO) {
            return List.of(
                    Component.translatable("nullexpansion.dex.info.catch"),
                    CommonComponents.SPACE,
                    Component.translatable("nullexpansion.dex.info.release"),
                    CommonComponents.SPACE,
                    Component.translatable("nullexpansion.dex.info.hand"));
        }
        MobView mob = mobAt(mouseX, mouseY);
        if (mob != null) {
            List<Component> lines = new ArrayList<>(List.of(mob.name(), Component.translatable("nullexpansion.dex.stored", DeepNullCountFormatter.formatExact(mob.count())).withColor(0xAAAAAA)));
            if (hasLimits()) {
                // The limits take the place of these beside the list.
                mob.rows().forEach(row -> lines.add(Component.empty().append(row.label()).append(": ").append(row.value()).withColor(0xAAAAAA)));
            }
            return lines;
        }
        MobView selected = menu.selected();
        for (boolean copies : new boolean[]{false, true}) {
            if (selected != null && hasLimit(copies) && limit(copies).contains(mouseX, mouseY)) {
                String key = copies ? "nullexpansion.dex.copy_up_to" : "nullexpansion.dex.farm_above";
                return List.of(Component.translatable(allows(selected, copies) ? key + ".tooltip" : key + ".never", selected.name()));
            }
        }
        return List.of();
    }

    // ---- input ----

    @Override
    protected boolean click(MouseButtonEvent event, boolean doubleClick) {
        if (searchBox != null && searchBox.isFocused() && !searchField().contains(event.x(), event.y())) {
            setFocused(null);
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && clickPart(event.x(), event.y())) {
            return true;
        }
        return super.click(event, doubleClick);
    }

    private boolean clickPart(double x, double y) {
        RailTab tab = railAt(x, y);
        if (tab == RailTab.INFO) {
            return true;
        }
        if (tab == RailTab.THEME) {
            nextTheme();
            return press(DexMenu.BUTTON_REOPEN);
        }
        if (clickLimit(x, y)) {
            return true;
        }
        MobView mob = mobAt(x, y);
        if (mob != null) {
            clickSound();
            menu.select(mob.id());
            ClientPlayNetworking.send(new ModPayloads.PickMob(menu.containerId, mob.id(), false));
            return true;
        }
        if (release().contains(x, y) && menu.selected() != null) {
            clickSound();
            letOut(menu.selected());
            return true;
        }
        if (scrollBar().contains(x, y) && maxScroll() > 0) {
            draggingBar = true;
            scrollTo(y);
            return true;
        }
        return false;
    }

    private boolean clickLimit(double x, double y) {
        MobView mob = menu.selected();
        for (boolean copies : new boolean[]{false, true}) {
            if (mob == null || !hasLimit(copies) || !allows(mob, copies) || !limit(copies).contains(x, y)) {
                continue;
            }
            int now = value(mob, copies);
            int wanted = now == 0 ? 64 : amount(copies).contains(x, y) ? step(amount(copies), x, y, now, 1, 16) : 0;
            if (wanted >= 0) {
                if (now == 0 || wanted == 0) {
                    clickSound();
                }
                ClientPlayNetworking.send(new ModPayloads.SetMobAmount(menu.containerId, mob.id(), copies, wanted));
            }
            return true;
        }
        return false;
    }

    private boolean press(int button) {
        clickSound();
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        return true;
    }

    private void letOut(MobView mob) {
        ClientPlayNetworking.send(new ModPayloads.PickMob(menu.containerId, mob.id(), true));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingBar) {
            scrollTo(event.y());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingBar = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (maxScroll() > 0 && x < detailX()) {
            scrollRow = Mth.clamp(scrollRow - (int) Math.signum(scrollY), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (searchBox != null && searchBox.isFocused()) {
            if (event.isEscape() || event.isConfirmation()) {
                setFocused(null);
            } else {
                searchBox.keyPressed(event);
            }
            // Typing a search must not close the screen or let a mob out.
            return true;
        }
        if (minecraft.options.keyDrop.matches(event)) {
            double scale = minecraft.getWindow().getGuiScale();
            MobView mob = mobAt(minecraft.mouseHandler.xpos() / scale, minecraft.mouseHandler.ypos() / scale);
            if (mob != null) {
                letOut(mob);
            }
            return true;
        }
        return super.keyPressed(event);
    }
}
