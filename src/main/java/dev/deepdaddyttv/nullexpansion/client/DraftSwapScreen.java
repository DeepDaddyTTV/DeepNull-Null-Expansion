package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.deepnullreforged.client.DeepNullCountFormatter;
import dev.deepdaddyttv.nullexpansion.draft.Build;
import dev.deepdaddyttv.nullexpansion.draft.BuildBlock;
import dev.deepdaddyttv.nullexpansion.draft.BuildRef;
import dev.deepdaddyttv.nullexpansion.draft.BuildRules;
import dev.deepdaddyttv.nullexpansion.draft.DraftMenu;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.deepnullreforged.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import dev.deepdaddyttv.deepnullreforged.client.gui.ClientPacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Turns every block of one kind in a build into another, for blocks of missing mods or just a different look. */
public class DraftSwapScreen extends DraftScreen {
    private static final int BLOCK_ROWS = 5;
    private static final int BLOCK_HEIGHT = 23;
    private static final int COLUMNS = 3;
    private static final int GRID_ROWS = 5;
    private static final int GRID_STEP = 21;

    /** One kind of block in the build. */
    private record Used(BuildBlock block, int count) {
    }

    private static boolean reopening;

    private ScrollList usedList;
    private ScrollList grid;
    private @Nullable Build shownBuild;
    private List<Used> used = List.of();
    private @Nullable ResourceLocation from;
    private @Nullable Block to;
    private List<Block> choices = List.of();

    DraftSwapScreen(DraftMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 182);
        menu.showSlots(false);
    }

    static boolean takeReopening() {
        boolean was = reopening;
        reopening = false;
        return was;
    }

    @Override
    protected void init() {
        super.init();
        usedList = scrollList(at(8, 37, 104, BLOCK_ROWS * BLOCK_HEIGHT + 1), 114, BLOCK_ROWS, () -> used.size());
        grid = scrollList(at(238 + shift(), 37, 78, GRID_ROWS * GRID_STEP), 318 + shift(), GRID_ROWS, () -> Mth.positiveCeilDiv(choices.size(), COLUMNS));
        addSearch(at(238 + shift(), 20, 88, 15));
        searched();
    }

    // ---- positions ----

    @Override
    protected int abovePanel() {
        return ShelfScreen.BACK_HEIGHT + 3;
    }

    @Override
    protected void addOutside(List<Box> boxes) {
        boxes.add(back());
    }

    @Override
    protected Box preview() {
        return at(128, 20, 104 + shift(), 133);
    }

    private Box back() {
        return new Box(leftPos, topPos - ShelfScreen.BACK_HEIGHT - 2, 40, ShelfScreen.BACK_HEIGHT);
    }

    private Box used(int row) {
        return at(9, 38 + row * BLOCK_HEIGHT, 102, BLOCK_HEIGHT - 1);
    }

    private Box choice(int index) {
        return at(239 + shift() + index % COLUMNS * GRID_STEP, 38 + index / COLUMNS * GRID_STEP, 16, 16);
    }

    private Box undo() {
        return at(8, 158, 114, 17);
    }

    private Box swap() {
        return at(128, 158, 198 + shift(), 17);
    }

    // ---- content ----

    @Override
    protected void searched() {
        String wanted = search.strip().toLowerCase(Locale.ROOT);
        choices = BuiltInRegistries.BLOCK.stream().filter(block -> block.asItem() instanceof BlockItem && !BuildRules.isLeftOut(block.defaultBlockState())
                && (wanted.isEmpty() || block.getName().getString().toLowerCase(Locale.ROOT).contains(wanted))
                && block.asItem().isEnabled(minecraft.level.enabledFeatures())).toList();
        if (grid != null) {
            grid.show(0);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        BuildRef selected = menu.selected();
        Build build = selected == null ? null : ClientBuilds.get(selected.id());
        if (build != null && build != shownBuild) {
            shownBuild = build;
            used = count(build);
            if (find(from) == null) {
                from = used.isEmpty() ? null : used.getFirst().block.id();
            }
        }
    }

    /** Blocks of missing mods first, then the most used. */
    private static List<Used> count(Build build) {
        Map<ResourceLocation, Used> found = new LinkedHashMap<>();
        int[] counts = build.counts();
        for (int kind = 1; kind < counts.length; kind++) {
            BuildBlock block = build.palette().get(kind);
            found.merge(block.id(), new Used(block, counts[kind]), (first, second) -> new Used(first.block, first.count + second.count));
        }
        List<Used> sorted = new ArrayList<>(found.values());
        sorted.sort(Comparator.comparing((Used kind) -> !kind.block.isMissing()).thenComparing(Used::count, Comparator.reverseOrder()));
        return sorted;
    }

    private @Nullable Used find(@Nullable ResourceLocation id) {
        return used.stream().filter(kind -> kind.block.id().equals(id)).findFirst().orElse(null);
    }

    private boolean canSwapNow() {
        return find(from) != null && to != null && !BuiltInRegistries.BLOCK.getKey(to).equals(from);
    }

    private static Component blocks(int count) {
        return count == 1 ? Component.translatable("nullexpansion.draft.swap.block") : Component.translatable("nullexpansion.draft.swap.blocks", DeepNullCountFormatter.formatExact(count));
    }

    // ---- drawing ----

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawShared(graphics);
        button(graphics, back(), Component.translatable("nullexpansion.draft.back"), mouseX, mouseY, true);
        drawTextField(graphics, at(238 + shift(), 20, 88, 15));
        graphics.text(font, Component.translatable("nullexpansion.draft.swap.in_build"), leftPos + 8, topPos + 23, theme.titleColor(), false);

        listWell(graphics, usedList.area());
        for (int i = 0; i < BLOCK_ROWS && usedList.first() + i < used.size(); i++) {
            Used kind = used.get(usedList.first() + i);
            Box row = used(i);
            row(graphics, row, i == 0, kind.block.id().equals(from), row.contains(mouseX, mouseY));
            ItemStack icon = kind.block.isMissing() ? ItemStack.EMPTY : icon(kind.block.state().getBlock());
            if (icon.isEmpty()) {
                missingIcon(graphics, row.x() + 2, row.y() + 3);
            } else {
                graphics.item(icon, row.x() + 2, row.y() + 3);
            }
            boolean missing = kind.block.isMissing();
            fitted(graphics, kind.block.name(), row.x() + 21, row.y() + 2, 79, false, missing ? SHORT_COLOR : listTextColor());
            fitted(graphics, missing ? Component.translatable("nullexpansion.draft.swap.missing") : blocks(kind.count), row.x() + 21, row.y() + 12, 79, false,
                    listTextColor());
        }

        for (int i = 0; i < COLUMNS * GRID_ROWS; i++) {
            Box cell = choice(i);
            drawSlot(graphics, cell.x() - leftPos, cell.y() - topPos);
            Block block = blockIn(i);
            if (block != null) {
                graphics.item(new ItemStack(block), cell.x(), cell.y());
            }
        }
        // Over the items, which are drawn on the layer below.
        graphics.nextStratum();
        for (int i = 0; i < COLUMNS * GRID_ROWS; i++) {
            Box cell = choice(i);
            Block block = blockIn(i);
            if (block != null && block == to) {
                graphics.outline(cell.x() - 1, cell.y() - 1, 18, 18, 0xFFFFFFFF);
            }
            if (block != null && cell.contains(mouseX, mouseY)) {
                graphics.fill(cell.x(), cell.y(), cell.x() + 16, cell.y() + 16, 0x40FFFFFF);
            }
        }

        button(graphics, undo(), Component.translatable("nullexpansion.draft.swap.undo"), mouseX, mouseY, menu.canUndo());
        Used kind = find(from);
        button(graphics, swap(), canSwapNow() ? Component.translatable("nullexpansion.draft.swap.do", blocks(kind.count), to.getName())
                : Component.translatable("nullexpansion.draft.swap.pick"), mouseX, mouseY, canSwapNow());
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    private static ItemStack icon(Block block) {
        return block.asItem() == Items.AIR ? ItemStack.EMPTY : new ItemStack(block);
    }

    private @Nullable Block blockIn(int cell) {
        int index = grid.first() * COLUMNS + cell;
        return index < choices.size() ? choices.get(index) : null;
    }

    @Override
    protected Component shownTitle() {
        return Component.translatable("nullexpansion.draft.swap.title");
    }

    @Override
    protected Component headerRight() {
        return Component.literal(menu.selected() == null ? "" : menu.selected().name());
    }

    @Override
    protected List<Component> info() {
        return List.of(Component.translatable("nullexpansion.draft.info.swap"));
    }

    @Override
    protected List<Component> tooltipAt(int x, int y) {
        for (int i = 0; i < COLUMNS * GRID_ROWS; i++) {
            Block block = blockIn(i);
            if (block != null && choice(i).contains(x, y)) {
                return getTooltipFromItem(minecraft, new ItemStack(block));
            }
        }
        for (int i = 0; i < BLOCK_ROWS && usedList.first() + i < used.size(); i++) {
            if (used(i).contains(x, y)) {
                Used kind = used.get(usedList.first() + i);
                return kind.block.isMissing()
                        ? List.of(Component.literal(kind.block.id().toString()), blocks(kind.count).copy().withColor(0xAAAAAA))
                        : List.of(kind.block.name(), blocks(kind.count).copy().withColor(0xAAAAAA));
            }
        }
        return List.of();
    }

    // ---- input ----

    @Override
    protected void reopen() {
        reopening = true;
        send(DraftMenu.BUTTON_REOPEN);
    }

    @Override
    protected boolean clickPart(double x, double y) {
        if (back().contains(x, y)) {
            clickSound();
            minecraft.setScreen(DraftNullScreen.list(menu, minecraft.player.getInventory(), title));
            return true;
        }
        for (int i = 0; i < BLOCK_ROWS && usedList.first() + i < used.size(); i++) {
            if (used(i).contains(x, y)) {
                from = used.get(usedList.first() + i).block.id();
                return true;
            }
        }
        for (int i = 0; i < COLUMNS * GRID_ROWS; i++) {
            if (choice(i).contains(x, y) && blockIn(i) != null) {
                to = blockIn(i);
                return true;
            }
        }
        if (menu.canUndo() && undo().contains(x, y)) {
            return press(menu.on(DraftMenu.BUTTON_UNDO));
        }
        if (canSwapNow() && swap().contains(x, y)) {
            clickSound();
            ClientPacketDistributor.sendToServer(new ModPayloads.SwapBlocks(menu.containerId, menu.subject(), from, BuiltInRegistries.BLOCK.getKey(to)));
            return true;
        }
        return false;
    }
}
