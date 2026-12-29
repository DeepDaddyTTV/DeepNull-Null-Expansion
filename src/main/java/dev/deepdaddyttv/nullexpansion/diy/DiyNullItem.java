package dev.deepdaddyttv.nullexpansion.diy;

import dev.deepdaddyttv.deepnullreforged.api.DockableNull;
import dev.deepdaddyttv.deepnullreforged.api.StyleableNull;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.nullexpansion.item.FrameColors;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.network.ModPayloads;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.upgrade.NullEnergy;
import dev.deepdaddyttv.nullexpansion.upgrade.NullUpgrade;
import dev.deepdaddyttv.nullexpansion.upgrade.UpgradableNull;
import dev.deepdaddyttv.nullexpansion.upgrade.Upgrades;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Holds tools and turns into them. */
public class DiyNullItem extends Item implements DockableNull, StyleableNull, UpgradableNull {
    private static final List<NullUpgrade> UPGRADES = List.of(NullUpgrade.MEND, NullUpgrade.ENERGY);
    private static final int CHARGE_INTERVAL = 10;

    private final DeepNullTier tier;

    public DiyNullItem(DeepNullTier tier, Properties properties) {
        super(properties.stacksTo(1).rarity(tier.rarity()));
        this.tier = tier;
    }

    public DeepNullTier tier() {
        return tier;
    }

    @Override
    public DeepNullTier styleTier(ItemStack stack) {
        return tier;
    }

    @Override
    public int styleFrameColor(ItemStack stack) {
        return FrameColors.DIY;
    }

    public static int slots(DeepNullTier tier) {
        return switch (tier) {
            case REDSTONE -> 3;
            case LAPIS -> 5;
            case IRON -> 7;
            case GOLD -> 10;
            case DIAMOND -> 15;
            case EMERALD, CREATIVE -> DiyVault.MAX_SLOTS;
        };
    }

    // ---- upgrades ----

    @Override
    public List<NullUpgrade> upgradeSlots() {
        return UPGRADES;
    }

    @Override
    public @Nullable Upgrades upgrades(MinecraftServer server, ItemStack stack, boolean create) {
        DiyVault vault = create ? DiyVaults.open(server, stack) : DiyVaults.peek(server, stack);
        return vault == null ? null : vault.upgrades();
    }

    @Override
    public void open(ServerPlayer player, NullPlace place) {
        DiyMenu.open(player, place);
    }

    @Override
    public void upgradesChanged(MinecraftServer server, ItemStack stack) {
        DiyVaults.get(server).setDirty();
    }

    @Override
    public UUID contentsId(MinecraftServer server, ItemStack stack) {
        return DiyVaults.open(server, stack).id();
    }

    /** It takes no Ender Upgrade: the tool in the hand is the real one, so a second DIYNull could copy it. */
    @Override
    public void useContents(MinecraftServer server, ItemStack stack, UUID id) {
    }

    @Override
    public InteractionResult useItemOnDocked(Player user, InteractionHand hand, ItemStack held, DeepNullDockBlockEntity dock) {
        return installDocked(user, held, dock);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level instanceof ServerLevel serverLevel) {
            carriedTick(stack, serverLevel, holder);
        }
    }

    private void carriedTick(ItemStack stack, ServerLevel level, Entity holder) {
        if (level.getGameTime() % CHARGE_INTERVAL == 0) {
            charge(level.getServer(), DiyVaults.peek(level.getServer(), stack));
        }
    }

    @Override
    public void dockedTick(ServerLevel level, BlockPos pos, DeepNullDockBlockEntity dock, ItemStack docked) {
        if (level.getGameTime() % CHARGE_INTERVAL == 0) {
            charge(level.getServer(), DiyVaults.peek(level.getServer(), docked));
        }
    }

    @Override
    public boolean chargesContents() {
        return true;
    }

    /** The Energy Upgrade: charges the tools inside. */
    private void charge(MinecraftServer server, @Nullable DiyVault vault) {
        if (vault == null || !vault.upgrades().charging() || vault.upgrades().energy() <= 0 || energyCapacity(vault.upgrades()) <= 0) {
            return;
        }
        for (int slot = 0; slot < DiyVault.MAX_SLOTS; slot++) {
            ItemStack tool = vault.tool(slot);
            ItemStack charged = NullEnergy.charge(this, vault.upgrades(), tool, CHARGE_INTERVAL);
            if (charged != tool) {
                vault.setTool(slot, charged);
                DiyVaults.get(server).setDirty();
            }
        }
    }

    /** Charges the tool that a DIYNull has turned into, and the ones left inside. Called for the tool in the main hand. */
    static void chargeForm(ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        ToolForm form = held.get(ModComponents.TOOL_FORM.get());
        if (form == null || player.level().getGameTime() % CHARGE_INTERVAL != 0 || player.isUsingItem()
                || !(form.diyNull().create().getItem() instanceof DiyNullItem item)) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        DiyVault vault = DiyVaults.byId(server, form.vault());
        if (vault == null || !vault.isOut(form.token()) || !vault.upgrades().charging()) {
            return;
        }
        item.charge(server, vault);
        ItemStack charged = NullEnergy.charge(item, vault.upgrades(), held, CHARGE_INTERVAL);
        if (charged != held) {
            held.applyComponents(charged.getComponentsPatch());
            DiyVaults.get(server).setDirty();
        }
    }

    /** Right-click turns it into the selected tool; crouching opens its screen. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        // The hand is asked afterwards, since the click can change what it holds.
        InteractionResult result = click(level, user, hand);
        return new InteractionResultHolder<>(result, user.getItemInHand(hand));
    }

    private InteractionResult click(Level level, Player user, InteractionHand hand) {
        if (user instanceof ServerPlayer player) {
            if (player.isShiftKeyDown()) {
                int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
                DiyMenu.open(player, new NullPlace.Held(player, slot));
                return InteractionResult.SUCCESS;
            }
            ItemStack held = player.getItemInHand(hand);
            MinecraftServer server = player.level().getServer();
            DiyVault vault = DiyVaults.open(server, held);
            if (vault.tool(vault.selected()).isEmpty()) {
                vault.cycle(true);
            }
            ItemStack tool = DiyForms.toTool(server, held, vault.selected());
            if (tool == null) {
                player.displayClientMessage(Component.translatable("nullexpansion.diy.message.empty"), true);
                return InteractionResult.SUCCESS;
            }
            // The result carries what the hand holds now: the game puts the used stack back otherwise.
            player.setItemInHand(hand, tool);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.SUCCESS;
    }

    /** Selects the next or previous tool of the DIYNull in the main hand and shows them above the hotbar. */
    public static void cycle(ServerPlayer player, boolean forward) {
        ItemStack stack = player.getMainHandItem();
        MinecraftServer server = player.level().getServer();
        DiyVault vault = DiyVaults.open(server, stack);
        if (vault == null) {
            return;
        }
        if (vault.toolCount() == 0) {
            player.displayClientMessage(Component.translatable("nullexpansion.diy.message.empty"), true);
            return;
        }
        vault.cycle(forward);
        DiyVaults.save(server, stack, vault);
        List<ItemStack> tools = new ArrayList<>();
        int selected = 0;
        for (int slot = 0; slot < DiyVault.MAX_SLOTS; slot++) {
            if (!vault.tool(slot).isEmpty()) {
                selected = slot == vault.selected() ? tools.size() : selected;
                tools.add(vault.tool(slot).copy());
            }
        }
        if (!(player instanceof FakePlayer)) {
            ServerPlayNetworking.send(player, new ModPayloads.ToolStrip(tools, selected));
        }
    }

    @Override
    public void openDocked(ServerPlayer player, DeepNullDockBlockEntity dock, @Nullable BlockPos controllerPos) {
        DiyMenu.open(player, new NullPlace.Docked(dock, controllerPos));
    }

    /** The link's tooltip facts change while it is held; that should not replay the equip animation. */
    @Override
    public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
        return !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> builder, TooltipFlag flag) {
        DiyLink link = stack.get(ModComponents.DIY_LINK.get());
        if (link == null || link.tools() == 0) {
            builder.add(Component.translatable("nullexpansion.diy.tooltip.new", slots(tier)).withStyle(ChatFormatting.GRAY));
        } else {
            if (!link.selected().getString().isEmpty()) {
                builder.add(Component.translatable("nullexpansion.diy.tooltip.selected", link.selected()).withStyle(ChatFormatting.GRAY));
            }
            builder.add(Component.translatable("nullexpansion.diy.tooltip.tools", link.tools(), slots(tier)).withStyle(ChatFormatting.GRAY));
        }
        if (link != null && flag.isAdvanced()) {
            builder.add(Component.translatable("nullexpansion.drip.tooltip.id", link.id().toString().substring(0, 8)).withStyle(ChatFormatting.DARK_GRAY));
        }
        builder.add(Component.translatable("nullexpansion.diy.tooltip.pick").withStyle(ChatFormatting.DARK_GRAY));
        builder.add(Component.translatable("nullexpansion.diy.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
        builder.add(Component.translatable("nullexpansion.drip.tooltip.open").withStyle(ChatFormatting.DARK_GRAY));
    }
}
