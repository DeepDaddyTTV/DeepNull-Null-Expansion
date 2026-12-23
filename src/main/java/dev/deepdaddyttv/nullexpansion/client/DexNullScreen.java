package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.deepnullreforged.client.theme.ThemeSwitch;
import dev.deepdaddyttv.nullexpansion.dex.DexMenu;
import dev.deepdaddyttv.nullexpansion.dex.DexUpgrade;
import dev.deepdaddyttv.nullexpansion.dex.MobView;
import dev.deepdaddyttv.nullexpansion.dex.Mobs;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** The DexNull screen: a searchable list of the stored mobs with the selected one's details, and its upgrades. */
public class DexNullScreen extends NullScreen<DexMenu> {
    private static final int COLUMNS = 5;
    private static final int ROWS = 7;
    private static final int BACK_HEIGHT = 18;

    private final int pitch;
    private final Map<Integer, Optional<Mob>> pictures = new HashMap<>();
    private @Nullable EditBox searchBox;
    private String search = "";
    private int scrollRow;
    private boolean draggingBar;

    public DexNullScreen(DexMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, width(menu), height(menu), RailTab.INFO, RailTab.UPGRADE, RailTab.THEME);
        this.pitch = menu.layout().pitch();
        this.inventoryLabelX = menu.layout().storageX() - (legacyLayout ? 2 : 0);
        this.inventoryLabelY = menu.inventoryY() - (legacyLayout ? 11 : 10);
    }

    private static int width(DexMenu menu) {
        return menu.view() == DexMenu.View.UPGRADES ? menu.layout().width(false) : menu.layout().isLegacy() ? 244 : 222;
    }

    private static int height(DexMenu menu) {
        if (menu.view() == DexMenu.View.UPGRADES) {
            return menu.inventoryY() + 4 * menu.layout().pitch() + (menu.layout().isLegacy() ? 5 : 7);
        }
        return menu.layout().isLegacy() ? 191 : 168;
    }

    private boolean mobView() {
        return menu.view() == DexMenu.View.MOBS;
    }

    @Override
    protected void init() {
        super.init();
        if (!mobView()) {
            // Leave room for the Back button above the panel.
            topPos = Math.max(topPos, Math.min(BACK_HEIGHT + 4, height - imageHeight - 2));
            return;
        }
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
        return legacyLayout ? 107 : 102;
    }

    private Box picture() {
        return new Box(detailX(), topPos + (legacyLayout ? 20 : 18), detailWidth(), legacyLayout ? 66 : 56);
    }

    private int nameY() {
        return picture().y() + picture().height() + 5;
    }

    private Box release() {
        return new Box(detailX(), topPos + (legacyLayout ? 167 : 146), detailWidth(), legacyLayout ? 17 : 15);
    }

    private Box back() {
        return new Box(leftPos, topPos - BACK_HEIGHT - 2, 40, BACK_HEIGHT);
    }

    private Box netMode() {
        int x = menu.layout().storageX() + DexUpgrade.values().length * pitch + 4;
        return new Box(leftPos + x, topPos + (legacyLayout ? 19 : 17), imageWidth - x - (legacyLayout ? 6 : 8), 18);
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
        if (!mobView()) {
            return null;
        }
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
        if (mobView()) {
            drawList(graphics, mouseX, mouseY);
            drawDetails(graphics, mouseX, mouseY);
        } else {
            menu.slots.forEach(slot -> drawSlot(graphics, slot.x, slot.y));
            button(graphics, back(), Component.translatable("dn.back.desc"), mouseX, mouseY, true);
            if (hasNet()) {
                button(graphics, netMode(), Component.translatable("nullexpansion.dex.net", menu.netMode().label()), mouseX, mouseY, true);
            }
        }
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    private boolean hasNet() {
        return !mobView() && menu.getSlot(DexUpgrade.NET.ordinal()).hasItem();
    }

    private void drawList(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Box field = searchField();
        if (vanillaTextField()) {
            graphics.fill(field.x(), field.y(), field.x() + field.width(), field.y() + field.height(), 0xFFA0A0A0);
            graphics.fill(field.x() + 1, field.y() + 1, field.x() + field.width() - 1, field.y() + field.height() - 1, 0xFF000000);
        } else {
            well(graphics, field);
        }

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
            drawCount(graphics, mobs.get(index).count(), cell);
        }
    }

    private void drawCount(GuiGraphicsExtractor graphics, int count, Box cell) {
        String text = DeepNullCountFormatter.formatCompact(count);
        float scale = Math.min(1.0F, (cell.width() + 1) / (float) font.width(text));
        graphics.pose().pushMatrix();
        graphics.pose().translate(cell.x() + cell.width() + 1 - font.width(text) * scale, cell.y() + cell.height() + 1 - 8 * scale);
        graphics.pose().scale(scale, scale);
        graphics.text(font, text, 0, 0, 0xFFFFFFFF, true);
        graphics.pose().popMatrix();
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
        graphics.fill(detailX(), line, right, line + 1, theme.isReimagined() ? theme.accentColor() : theme.isLegacy() ? legacyOutline() : theme.lineColor());
        int step = legacyLayout ? 12 : 10;
        int y = line + 5;
        detail(graphics, new MobView.Row(Component.translatable("nullexpansion.dex.detail.stored"),
                Component.literal(DeepNullCountFormatter.formatExact(mob.count()))), y);
        for (MobView.Row row : mob.rows()) {
            y += step;
            detail(graphics, row, y);
        }
    }

    private void detail(GuiGraphicsExtractor graphics, MobView.Row row, int y) {
        int labelWidth = font.width(row.label());
        graphics.text(font, row.label(), detailX(), y, theme.textColor(), false);
        fitted(graphics, row.value(), detailX() + labelWidth + 6, y, detailWidth() - labelWidth - 6, true);
    }

    /** Text that shrinks, then is cut, to stay within a width. */
    private void fitted(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, boolean alignRight) {
        float scale = Mth.clamp(width / (float) Math.max(1, font.width(text)), 0.6F, 1.0F);
        String shown = font.plainSubstrByWidth(text.getString(), (int) Math.ceil(width / scale));
        graphics.pose().pushMatrix();
        graphics.pose().translate(alignRight ? x + width - font.width(shown) * scale : x, y + font.lineHeight * (1.0F - scale) / 2.0F);
        graphics.pose().scale(scale, scale);
        graphics.text(font, shown, 0, 0, theme.textColor(), false);
        graphics.pose().popMatrix();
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
        InventoryScreen.renderEntityInInventoryFollowsAngle(graphics, box.x(), box.y(), box.x() + box.width(), box.y() + box.height(),
                Math.max(1, Math.round(size)), 0.03F, 1.6F, -0.5F, mob);
    }

    @Override
    protected Component shownTitle() {
        return mobView() ? title : Component.translatable("nullexpansion.dex.upgrades");
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, shownTitle(), titleLabelX, titleLabelY, theme.titleColor(), false);
        if (!mobView()) {
            graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, theme.titleColor(), false);
        }
    }

    /** An empty upgrade slot shows, faded, the upgrade that goes in it. */
    @Override
    protected void extractSlots(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractSlots(graphics, mouseX, mouseY);
        if (mobView()) {
            return;
        }
        for (DexUpgrade upgrade : DexUpgrade.values()) {
            Slot slot = menu.getSlot(upgrade.ordinal());
            if (!slot.hasItem()) {
                graphics.fakeItem(icon(upgrade), slot.x, slot.y);
            }
        }
        graphics.nextStratum();
        for (DexUpgrade upgrade : DexUpgrade.values()) {
            Slot slot = menu.getSlot(upgrade.ordinal());
            if (!slot.hasItem()) {
                graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, theme.panelFillColor() & 0xFFFFFF | 0xB0000000);
            }
        }
    }

    private static ItemStack icon(DexUpgrade upgrade) {
        return new ItemStack(ModItems.DEX_UPGRADES.get(upgrade).get());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        List<Component> tooltip = tooltipAt(mouseX, mouseY);
        if (!tooltip.isEmpty()) {
            graphics.setTooltipForNextFrame(font, tooltip.stream().flatMap(line -> font.split(line, 200).stream()).toList(), mouseX, mouseY);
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
        if (tab != null) {
            return List.of(tab == RailTab.THEME ? ThemeSwitch.tooltip(theme)
                    : Component.translatable("nullexpansion.dex.upgrades"));
        }
        MobView mob = mobAt(mouseX, mouseY);
        if (mob != null) {
            return List.of(mob.name(), Component.translatable("nullexpansion.dex.stored", DeepNullCountFormatter.formatExact(mob.count())));
        }
        if (hasNet() && netMode().contains(mouseX, mouseY)) {
            return List.of(Component.translatable("nullexpansion.dex.net." + menu.netMode().getSerializedName() + ".tooltip"));
        }
        if (hoveredSlot instanceof DexMenu.UpgradeSlot slot && !slot.hasItem()) {
            ItemStack icon = icon(slot.upgrade());
            return List.of(icon.getHoverName(), Component.translatable(icon.getItem().getDescriptionId() + ".desc"));
        }
        return List.of();
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (searchBox != null && searchBox.isFocused() && !searchField().contains(event.x(), event.y())) {
            setFocused(null);
        }
        if (event.button() == 0 && clickPart(event.x(), event.y())) {
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private boolean clickPart(double x, double y) {
        RailTab tab = railAt(x, y);
        if (tab == RailTab.INFO) {
            return true;
        }
        if (tab == RailTab.THEME) {
            nextTheme();
            return press(DexMenu.BUTTON_VIEW + menu.view().ordinal());
        }
        if (tab == RailTab.UPGRADE) {
            return press(DexMenu.BUTTON_VIEW + (mobView() ? DexMenu.View.UPGRADES : DexMenu.View.MOBS).ordinal());
        }
        if (!mobView()) {
            return back().contains(x, y) ? press(DexMenu.BUTTON_VIEW + DexMenu.View.MOBS.ordinal())
                    : hasNet() && netMode().contains(x, y) && press(DexMenu.BUTTON_NET);
        }
        MobView mob = mobAt(x, y);
        if (mob != null) {
            clickSound();
            menu.select(mob.id());
            ClientPacketDistributor.sendToServer(new ModPayloads.PickMob(menu.containerId, mob.id(), false));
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

    private boolean press(int button) {
        clickSound();
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        return true;
    }

    private void letOut(MobView mob) {
        ClientPacketDistributor.sendToServer(new ModPayloads.PickMob(menu.containerId, mob.id(), true));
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
        if (mobView() && maxScroll() > 0 && x < detailX()) {
            scrollRow = Mth.clamp(scrollRow - (int) Math.signum(scrollY), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return railAt(mouseX, mouseY) == null && super.hasClickedOutside(mouseX, mouseY, left, top)
                && !(!mobView() && back().contains(mouseX, mouseY));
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
        if (mobView() && minecraft.options.keyDrop.matches(event)) {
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
