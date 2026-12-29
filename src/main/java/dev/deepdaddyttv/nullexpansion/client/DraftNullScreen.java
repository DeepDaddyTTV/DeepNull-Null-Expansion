package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.nullexpansion.dex.NearbyNulls;
import dev.deepdaddyttv.nullexpansion.draft.Build;
import dev.deepdaddyttv.nullexpansion.draft.BuildBlock;
import dev.deepdaddyttv.nullexpansion.draft.BuildCodes;
import dev.deepdaddyttv.nullexpansion.draft.BuildParts;
import dev.deepdaddyttv.nullexpansion.draft.BuildRef;
import dev.deepdaddyttv.nullexpansion.draft.BuildRules;
import dev.deepdaddyttv.nullexpansion.draft.DraftMenu;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import dev.deepdaddyttv.nullexpansion.draft.DraftPlacing;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The DraftNull's builds, with a picture and the blocks each one needs, and the slots and buttons that bring builds in and out. */
public class DraftNullScreen extends DraftScreen {
    private static final int BUILD_ROWS = 3;
    private static final int BUILD_HEIGHT = 24;
    private static final int NEEDED_HEIGHT = 18;
    private static final int SEARCH_WIDTH = 114;

    /**
     * Something the selected build needs.
     *
     * @param missing the block's name when no mod here has it
     */
    record Needed(ItemStack item, @Nullable Component missing, int count, int have) {
        boolean enough() {
            return missing == null && have >= count;
        }
    }

    private ScrollList buildList;
    private ScrollList neededList;
    private boolean opened;
    private @Nullable EditBox nameBox;
    private int renamed = -1;
    private @Nullable BuildRef renaming;
    /** The build whose Delete button was clicked once. */
    private @Nullable BuildRef deleting;
    private int deletingAt;
    private @Nullable Build countedBuild;
    private List<Needed> needed = List.of();
    private int ticks;

    private DraftNullScreen(DraftMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.inventoryY() + 4 * menu.layout().pitch() + (menu.layout().isLegacy() ? 8 : 11));
        this.inventoryLabelX = 9 - (legacyLayout ? 2 : 0);
        this.inventoryLabelY = menu.inventoryY() - (legacyLayout ? 11 : 10);
        menu.showSlots(true);
    }

    /** The screen to open: after a theme change that is the one it was changed on. */
    static DraftScreen create(DraftMenu menu, Inventory inventory, Component title) {
        return DraftSwapScreen.takeReopening() ? new DraftSwapScreen(menu, inventory, title) : list(menu, inventory, title);
    }

    static DraftNullScreen list(DraftMenu menu, Inventory inventory, Component title) {
        return new DraftNullScreen(menu, inventory, title);
    }

    @Override
    protected void init() {
        super.init();
        buildList = scrollList(at(8, 37, 104, BUILD_ROWS * BUILD_HEIGHT + 1), 114, BUILD_ROWS, () -> shown().size());
        neededList = scrollList(at(238 + shift(), 37, 78, neededRows() * NEEDED_HEIGHT + (menu.canSwap() ? 1 : 4)), 318 + shift(), neededRows(), () -> needed.size());
        addSearch(at(8, 20, SEARCH_WIDTH, 15));
        nameBox = null;
        renamed = -1;
    }

    private int neededRows() {
        return menu.canSwap() ? 4 : 5;
    }

    // ---- positions ----

    @Override
    protected Box preview() {
        return at(128, 20, 104 + shift(), 90);
    }

    private Box build(int row) {
        return at(9, 38 + row * BUILD_HEIGHT, 102, BUILD_HEIGHT - 1);
    }

    private Box needed(int row) {
        return at(239 + shift(), 38 + row * NEEDED_HEIGHT, 76, NEEDED_HEIGHT - 1);
    }

    private Box rename() {
        return at(8, 114, 55, 17);
    }

    private Box delete() {
        return at(67, 114, 55, 17);
    }

    private Box place() {
        return at(128, 114, 104 + shift(), 17);
    }

    private Box swap() {
        return at(238 + shift(), 114, 88, 17);
    }

    /** Import, Paste code and Copy code. The last one ends level with the inventory. */
    private Box code(int index) {
        int step = legacyLayout || menu.layout().pitch() > 18 ? 21 : 19;
        int last = menu.inventoryY() + 3 * menu.layout().pitch() + 3;
        return at(menu.sideX(), last - (2 - index) * step, menu.width() - 8 - menu.sideX(), 17);
    }

    // ---- content ----

    /** The places in the menu's list of the builds that match the search. */
    private List<Integer> shown() {
        String wanted = search.strip().toLowerCase(Locale.ROOT);
        List<Integer> found = new ArrayList<>();
        for (int i = 0; i < menu.builds().size(); i++) {
            if (menu.builds().get(i).name().toLowerCase(Locale.ROOT).contains(wanted)) {
                found.add(i);
            }
        }
        return found;
    }

    @Override
    protected void searched() {
        finishRename();
        buildList.show(0);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (!opened && !menu.builds().isEmpty()) {
            opened = true;
            buildList.show(shown().indexOf(menu.selectedIndex()));
        }
        if (renamed >= 0 && (renamed >= menu.builds().size() || !menu.builds().get(renamed).equals(renaming))) {
            // Another player changed the list.
            renamed = menu.builds().indexOf(renaming);
            if (renamed < 0) {
                removeWidget(nameBox);
                nameBox = null;
                setFocused(null);
                say(Component.translatable("nullexpansion.draft.notice.rename_dropped"));
            }
        }
        BuildRef selected = menu.selected();
        Build build = selected == null ? null : ClientBuilds.get(selected.id());
        if (build != countedBuild || ++ticks % 10 == 0) {
            countedBuild = build;
            needed = build == null ? List.of() : countNeeded(minecraft.player, build);
        }
        if (deleting != null && deletingAt != menu.subject()) {
            deleting = null;
        }
    }

    /** Blocks of missing mods first, then what the player is short of, then the rest. */
    static List<Needed> countNeeded(Player player, Build build) {
        List<Needed> needed = new ArrayList<>();
        int[] counts = build.counts();
        Map<Component, Integer> missing = new LinkedHashMap<>();
        for (int kind = 1; kind < counts.length; kind++) {
            BuildBlock block = build.palette().get(kind);
            if (block.isMissing()) {
                missing.merge(block.name(), counts[kind], Integer::sum);
            }
        }
        missing.forEach((name, count) -> needed.add(new Needed(ItemStack.EMPTY, name, count, 0)));
        NearbyNulls carried = NearbyNulls.carriedBy(player);
        List<Needed> enough = new ArrayList<>();
        for (ItemStack stack : BuildRules.itemsFor(build)) {
            int have = player.hasInfiniteMaterials() ? stack.getCount() : carried.available(other -> DraftPlacing.isPlain(other, stack.getItem()), Integer.MAX_VALUE);
            Needed item = new Needed(stack.copyWithCount(1), null, stack.getCount(), have);
            (item.enough() ? enough : needed).add(item);
        }
        needed.addAll(enough);
        return needed;
    }

    // ---- drawing ----

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawShared(graphics);
        menu.slots.forEach(slot -> drawSlot(graphics, slot.x, slot.y));
        drawTextField(graphics, at(8, 20, SEARCH_WIDTH, 15));
        drawBuilds(graphics, mouseX, mouseY);
        drawNeeded(graphics);

        boolean selected = menu.selected() != null;
        button(graphics, rename(), Component.translatable(renamed >= 0 ? "nullexpansion.draft.rename.done" : "nullexpansion.draft.rename"), mouseX, mouseY, selected);
        button(graphics, delete(), Component.translatable(deleting != null ? "nullexpansion.draft.delete.sure" : "nullexpansion.draft.delete"), mouseX, mouseY, selected);
        button(graphics, place(), Component.translatable("nullexpansion.draft.place"), mouseX, mouseY, menu.canPlace());
        if (menu.canSwap()) {
            button(graphics, swap(), Component.translatable("nullexpansion.draft.swap"), mouseX, mouseY, countedBuild != null);
        }
        button(graphics, code(0), Component.translatable("nullexpansion.draft.import"), mouseX, mouseY, menu.canImport());
        button(graphics, code(1), Component.translatable("nullexpansion.draft.paste"), mouseX, mouseY, true);
        button(graphics, code(2), Component.translatable("nullexpansion.draft.copy"), mouseX, mouseY, selected);
        drawArrow(graphics, leftPos + menu.portX() + 8, topPos + menu.portY() + 8);
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    /** From In to Out, around its middle. */
    private void drawArrow(GuiGraphicsExtractor graphics, int x, int y) {
        if (!theme.isLegacy()) {
            theme.blit(graphics, "arrow", x - 11, y - 7, 22, 15);
            return;
        }
        graphics.fill(x - 9, y - 1, x + 4, y + 2, legacyOutline());
        for (int column = 0; column < 6; column++) {
            graphics.fill(x + 4 + column, y - 5 + column, x + 5 + column, y + 6 - column, legacyOutline());
        }
    }

    private void drawBuilds(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        listWell(graphics, buildList.area());
        List<Integer> shown = shown();
        for (int i = 0; i < BUILD_ROWS && buildList.first() + i < shown.size(); i++) {
            int index = shown.get(buildList.first() + i);
            BuildRef build = menu.builds().get(index);
            Box row = build(i);
            row(graphics, row, i == 0, index == menu.selectedIndex(), row.contains(mouseX, mouseY));
            BuildMesh mesh = BuildMesh.get(build.id(), Rotation.NONE, false);
            if (mesh != null) {
                graphics.submitPictureInPictureRenderState(BuildPicture.fitting(mesh, BuildPicture.TURN, BuildPicture.TILT,
                        row.x() + 2, row.y() + 1, row.x() + 24, row.y() + 22));
            }
            if (renamed != index) {
                fitted(graphics, Component.literal(build.name()), row.x() + 28, row.y() + 2, 72, false, listTextColor());
            }
            fitted(graphics, Component.literal(build.sizeText()), row.x() + 28, row.y() + 12, 72, false, listTextColor());
        }
        if (shown.isEmpty()) {
            Box area = buildList.area();
            graphics.textWithWordWrap(font, Component.translatable(menu.builds().isEmpty() ? "nullexpansion.draft.empty" : "nullexpansion.draft.no_matches"),
                    area.x() + 5, area.y() + 5, area.width() - 10, listTextColor(), false);
        }
    }

    private void drawNeeded(GuiGraphicsExtractor graphics) {
        graphics.text(font, Component.translatable("nullexpansion.draft.needed"), leftPos + 238 + shift(), topPos + 23, theme.titleColor(), false);
        listWell(graphics, neededList.area());
        for (int i = 0; i < neededRows() && neededList.first() + i < needed.size(); i++) {
            Needed item = needed.get(neededList.first() + i);
            Box row = needed(i);
            row(graphics, row, i == 0, false, false);
            if (item.missing() != null) {
                missingIcon(graphics, row.x() + 2, row.y());
            } else {
                graphics.item(item.item(), row.x() + 2, row.y());
            }
            String text = (item.missing() != null ? "?" : DeepNullCountFormatter.formatCompact(item.have())) + " / " + DeepNullCountFormatter.formatCompact(item.count());
            fitted(graphics, Component.literal(text), row.x() + 20, row.y() + 5, 53, true, item.enough() ? ENOUGH_COLOR : SHORT_COLOR);
        }
    }

    @Override
    protected Component shownTitle() {
        return title;
    }

    @Override
    protected Component headerRight() {
        return Component.literal(menu.builds().size() + " / " + menu.capacity());
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractLabels(graphics, mouseX, mouseY);
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, theme.titleColor(), false);
        for (int port = 0; port < 2; port++) {
            Component name = Component.translatable(port == 0 ? "nullexpansion.draft.in" : "nullexpansion.draft.out");
            graphics.text(font, name, menu.getSlot(port).x + 8 - font.width(name) / 2, inventoryLabelY, theme.titleColor(), false);
        }
    }

    @Override
    protected List<Component> info() {
        return List.of(Component.translatable("nullexpansion.draft.info.blueprint"),
                CommonComponents.SPACE,
                Component.translatable("nullexpansion.draft.info.place", DraftNullClient.MENU_KEY.getTranslatedKeyMessage()),
                CommonComponents.SPACE,
                Component.translatable("nullexpansion.draft.info.size", DeepNullCountFormatter.formatExact(menu.largest())));
    }

    @Override
    protected List<Component> tooltipAt(int x, int y) {
        List<Integer> shown = shown();
        for (int i = 0; i < BUILD_ROWS && buildList.first() + i < shown.size(); i++) {
            if (build(i).contains(x, y)) {
                BuildRef build = menu.builds().get(shown.get(buildList.first() + i));
                return List.of(Component.literal(build.name()),
                        Component.translatable("nullexpansion.draft.size", build.sizeText(), DeepNullCountFormatter.formatExact(build.blocks())).withColor(0xAAAAAA));
            }
        }
        for (int i = 0; i < neededRows() && neededList.first() + i < needed.size(); i++) {
            if (needed(i).contains(x, y)) {
                Needed item = needed.get(neededList.first() + i);
                return item.missing() != null ? List.of(Component.translatable("nullexpansion.draft.needed.missing", item.missing()))
                        : List.of(item.item().getHoverName(), Component.translatable("nullexpansion.draft.needed.count",
                        DeepNullCountFormatter.formatExact(item.have()), DeepNullCountFormatter.formatExact(item.count())).withColor(0xAAAAAA));
            }
        }
        if (menu.getSlot(0).isActive() && isHovering(menu.getSlot(0).x, menu.getSlot(0).y, 16, 16, x, y) && !menu.getSlot(0).hasItem()) {
            return List.of(Component.translatable("nullexpansion.draft.in.tooltip"));
        }
        String key = delete().contains(x, y) ? "delete.tooltip" : place().contains(x, y) ? menu.isDocked() ? "place.docked" : "place.tooltip"
                : code(0).contains(x, y) ? "import.tooltip" : code(1).contains(x, y) ? "paste.tooltip" : code(2).contains(x, y) ? "copy.tooltip" : null;
        return key == null ? List.of() : List.of(Component.translatable("nullexpansion.draft." + key));
    }

    // ---- input ----

    @Override
    protected void reopen() {
        send(DraftMenu.BUTTON_REOPEN);
    }

    @Override
    protected boolean clickPart(double x, double y) {
        boolean selected = menu.selected() != null;
        if (selected && delete().contains(x, y)) {
            if (deleting == null) {
                clickSound();
                deleting = menu.selected();
                deletingAt = menu.subject();
                return true;
            }
            deleting = null;
            return press(menu.on(DraftMenu.BUTTON_DELETE));
        }
        deleting = null;
        if (selected && rename().contains(x, y)) {
            clickSound();
            if (renamed >= 0) {
                finishRename();
            } else {
                startRename();
            }
            return true;
        }
        List<Integer> shown = shown();
        for (int i = 0; i < BUILD_ROWS && buildList.first() + i < shown.size(); i++) {
            int index = shown.get(buildList.first() + i);
            if (build(i).contains(x, y) && index != renamed) {
                finishRename();
                return index == menu.selectedIndex() || press(DraftMenu.BUTTON_SELECT + index);
            }
        }
        if (menu.canPlace() && place().contains(x, y)) {
            finishRename();
            return press(DraftMenu.BUTTON_PLACE);
        }
        if (menu.canSwap() && countedBuild != null && swap().contains(x, y)) {
            clickSound();
            minecraft.gui.setScreen(new DraftSwapScreen(menu, minecraft.player.getInventory(), title));
            return true;
        }
        if (menu.canImport() && code(0).contains(x, y)) {
            return press(DraftMenu.BUTTON_IMPORT);
        }
        if (code(1).contains(x, y)) {
            clickSound();
            paste();
            return true;
        }
        if (selected && code(2).contains(x, y)) {
            clickSound();
            copy();
            return true;
        }
        return false;
    }

    private void paste() {
        try {
            BuildCodes.Named read = BuildCodes.read(minecraft.keyboardHandler.getClipboard());
            if (Build.volume(read.build().size()) > menu.largest()) {
                say(DraftNullItem.tooLarge(read.build().size(), menu.largest()));
            } else {
                String name = StringUtil.filterText(read.name()).strip();
                String sent = name.length() > BuildRef.MAX_NAME ? name.substring(0, BuildRef.MAX_NAME) : name;
                BuildParts.split(read.build()).forEach(part -> ClientPacketDistributor.sendToServer(new ModPayloads.SendBuild(menu.containerId, sent, part)));
            }
        } catch (BuildCodes.BadCode bad) {
            say(bad.size != null ? DraftNullItem.tooLarge(bad.size, menu.largest()) : Component.translatable("nullexpansion.draft.notice.no_code"));
        }
    }

    private void copy() {
        BuildRef selected = menu.selected();
        Build build = ClientBuilds.get(selected.id());
        if (build == null) {
            say(Component.translatable("nullexpansion.draft.notice.loading"));
            return;
        }
        minecraft.keyboardHandler.setClipboard(BuildCodes.write(selected.name(), build));
        say(Component.translatable("nullexpansion.draft.notice.copied"));
    }

    // ---- renaming ----

    /** The name in the list turns into a text box. */
    private void startRename() {
        int place = shown().indexOf(menu.selectedIndex());
        if (place < 0) {
            return;
        }
        buildList.show(place);
        Box row = build(place - buildList.first());
        renamed = menu.selectedIndex();
        renaming = menu.selected();
        nameBox = textBox(new Box(row.x() + 24, row.y() - 1, 80, 13), Component.translatable("nullexpansion.draft.rename"), menu.selected().name(), text -> {
        });
        nameBox.setTextColor(listTextColor());
        nameBox.setMaxLength(BuildRef.MAX_NAME);
        setFocused(nameBox);
    }

    private void finishRename() {
        if (nameBox == null) {
            return;
        }
        String name = nameBox.getValue().strip();
        if (!name.isEmpty() && renamed < menu.builds().size() && !name.equals(menu.builds().get(renamed).name())) {
            ClientPacketDistributor.sendToServer(new ModPayloads.RenameBuild(menu.containerId, menu.subject(), renamed, name));
        }
        removeWidget(nameBox);
        nameBox = null;
        renamed = -1;
        setFocused(null);
    }

    @Override
    protected void leaveTextBox(EditBox box) {
        if (box == nameBox) {
            finishRename();
        } else {
            super.leaveTextBox(box);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        finishRename();
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public void removed() {
        finishRename();
        super.removed();
    }
}
