package dev.deepdaddyttv.nullexpansion.gametest;

import com.mojang.serialization.JsonOps;
import dev.deepdaddyttv.deepnullreforged.block.entity.DeepNullDockBlockEntity;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullInventory;
import dev.deepdaddyttv.deepnullreforged.inventory.DeepNullTier;
import dev.deepdaddyttv.deepnullreforged.registry.ModBlocks;
import dev.deepdaddyttv.nullexpansion.draft.BlueprintItem;
import dev.deepdaddyttv.nullexpansion.draft.Build;
import dev.deepdaddyttv.nullexpansion.draft.BuildCodes;
import dev.deepdaddyttv.nullexpansion.draft.BuildParts;
import dev.deepdaddyttv.nullexpansion.draft.BuildPower;
import dev.deepdaddyttv.nullexpansion.draft.BuildRef;
import dev.deepdaddyttv.nullexpansion.draft.BuildRules;
import dev.deepdaddyttv.nullexpansion.draft.Builds;
import dev.deepdaddyttv.nullexpansion.draft.DraftLink;
import dev.deepdaddyttv.nullexpansion.draft.DraftMenu;
import dev.deepdaddyttv.nullexpansion.draft.DraftNullItem;
import dev.deepdaddyttv.nullexpansion.draft.DraftPlacing;
import dev.deepdaddyttv.nullexpansion.draft.DraftVault;
import dev.deepdaddyttv.nullexpansion.draft.DraftVaults;
import dev.deepdaddyttv.nullexpansion.menu.NullPlace;
import dev.deepdaddyttv.nullexpansion.registry.ModComponents;
import dev.deepdaddyttv.nullexpansion.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class DraftNullGameTests {
    /** A shortened build from Minecraft 1.12: planks and stairs of vanilla, and a block of a mod that isn't here. */
    private static final String CODE_1_12 = "{stateIntArray:[I;1,2,3,4],dim:0,posIntArray:[I;16711680,16711936,257,0],startPos:{X:-5029,Y:95,Z:-4984},mapIntState:["
            + "{mapSlot:1s,mapState:{Properties:{half:\"top\",shape:\"straight\",facing:\"east\"},Name:\"minecraft:quartz_stairs\"}},"
            + "{mapSlot:2s,mapState:{Name:\"wizardry:wisdom_wood_planks\"}},"
            + "{mapSlot:3s,mapState:{Properties:{variant:\"spruce\"},Name:\"minecraft:planks\"}},"
            + "{mapSlot:4s,mapState:{Properties:{snowy:\"false\"},Name:\"minecraft:grass\"}}],endPos:{X:-5030,Y:96,Z:-4983}}";

    private DraftNullGameTests() {
    }

    private static ItemStack draft(DeepNullTier tier) {
        return new ItemStack(ModItems.DRAFT_NULLS.get(tier).get());
    }

    private static DraftVault vault(GameTestHelper helper, ItemStack stack) {
        return DraftVaults.open(helper.getLevel().getServer(), stack);
    }

    private static ServerPlayer holding(GameTestHelper helper, ItemStack stack) {
        ServerPlayer player = SharedGameTests.player(helper, "Draft");
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return player;
    }

    /** The build between two places in the test, after putting blocks there. */
    private static Build copied(GameTestHelper helper, Vec3i size, Consumer<BlockPos> blocks) {
        blocks.accept(new BlockPos(1, 1, 1));
        Build build = Build.copy(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), size);
        BlockPos.betweenClosed(new BlockPos(1, 1, 1), new BlockPos(1, 1, 1).offset(size).offset(-1, -1, -1))
                .forEach(pos -> helper.setBlock(pos, Blocks.AIR));
        return build;
    }

    /** Two planks, a stair and a door on a 2 x 3 x 2 area. */
    private static Build hut(GameTestHelper helper) {
        return copied(helper, new Vec3i(2, 3, 2), corner -> {
            helper.setBlock(corner, Blocks.OAK_PLANKS);
            helper.setBlock(corner.east(), Blocks.OAK_PLANKS);
            helper.setBlock(corner.south(), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
            BlockState door = Blocks.OAK_DOOR.defaultBlockState();
            helper.getLevel().setBlock(helper.absolutePos(corner.above()), door, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            helper.getLevel().setBlock(helper.absolutePos(corner.above(2)),
                    door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        });
    }

    private static BuildRef store(GameTestHelper helper, ItemStack stack, String name, Build build) {
        DraftVault vault = vault(helper, stack);
        BuildRef ref = Builds.save(helper.getLevel().getServer(), name, build);
        vault.add(ref);
        DraftVaults.save(helper.getLevel().getServer(), stack, vault);
        return ref;
    }

    /** Puts the preview of the selected build at a place of the test. */
    private static void anchor(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
        DraftLink link = player.getMainHandItem().get(ModComponents.DRAFT_LINK.get());
        player.getMainHandItem().set(ModComponents.DRAFT_LINK.get(), new DraftLink(link.id(), link.builds(),
                Optional.of(vault(helper, player.getMainHandItem()).selected()), link.rotation(), link.mirrored(),
                Optional.of(GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(pos)))));
    }

    private static void rightClick(GameTestHelper helper, ServerPlayer player) {
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
    }

    private static DraftMenu menu(ServerPlayer player) {
        return (DraftMenu) player.containerMenu;
    }

    private static DraftMenu opened(GameTestHelper helper, ServerPlayer player) {
        player.setShiftKeyDown(true);
        rightClick(helper, player);
        player.setShiftKeyDown(false);
        menu(player).broadcastChanges();
        return menu(player);
    }

    private static int needed(Build build, Item item) {
        return BuildRules.itemsFor(build).stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    static void blueprintsCopyAnArea(GameTestHelper helper) {
        BlockPos corner = new BlockPos(1, 1, 1);
        helper.setBlock(corner, Blocks.STONE);
        helper.setBlock(corner.offset(2, 1, 1), Blocks.CHEST);
        helper.setBlock(corner.offset(1, 0, 0), Blocks.WATER);
        ServerPlayer player = holding(helper, new ItemStack(ModItems.BLUEPRINT.get(), 3));
        for (BlockPos pos : new BlockPos[]{corner.offset(2, 1, 1), corner}) {
            ItemStack stack = player.getMainHandItem();
            stack.getItem().onItemUseFirst(stack, new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, stack,
                    BlockHitResult.miss(Vec3.atCenterOf(helper.absolutePos(pos)), Direction.UP, helper.absolutePos(pos))));
        }
        helper.assertTrue(player.containerMenu == player.inventoryMenu, "The chest stays closed");
        ItemStack filled = player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.has(ModComponents.BLUEPRINT.get())).findFirst().orElse(ItemStack.EMPTY);
        BuildRef build = filled.get(ModComponents.BLUEPRINT.get());
        helper.assertTrue(build != null && build.size().equals(new Vec3i(3, 2, 2)) && build.blocks() == 2, "Two blocks and no water, got " + build);
        helper.assertTrue(player.getMainHandItem().getCount() == 2 && !player.getMainHandItem().has(ModComponents.BLUEPRINT_CORNER.get()), "The other two stay empty");
        player.setItemInHand(InteractionHand.MAIN_HAND, filled);
        player.setShiftKeyDown(true);
        rightClick(helper, player);
        helper.assertFalse(filled.has(ModComponents.BLUEPRINT.get()), "Crouching clears it");
        helper.succeed();
    }

    static void buildsKeepTheirBlocks(GameTestHelper helper) {
        Build build = hut(helper);
        try {
            Build again = Build.unpack(build.pack());
            helper.assertTrue(again.blocks() == 5 && again.size().equals(build.size()) && again.palette().equals(build.palette()), "Packing keeps all of it");
        } catch (IOException broken) {
            helper.fail("It can be read again: " + broken);
        }
        BuildParts parts = new BuildParts();
        byte[] bytes = new byte[70_001];
        bytes[70_000] = 7;
        byte[] all = null;
        for (BuildParts.Part part : BuildParts.split(new UUID(1, 2), bytes)) {
            helper.assertTrue(all == null, "Only the last part completes it");
            all = parts.add(part);
        }
        helper.assertTrue(Arrays.equals(all, bytes), "Long builds arrive in parts");
        for (byte[] damaged : new byte[][]{{}, {1, 2, 3}, Arrays.copyOf(build.pack(), 30)}) {
            try {
                Build.unpack(damaged);
                helper.fail("Damaged bytes are refused");
            } catch (IOException expected) {
                // As it should be
            }
        }
        helper.succeed();
    }

    static void codesOfTodayGoBothWays(GameTestHelper helper) {
        Build build = hut(helper);
        try {
            BuildCodes.Named read = BuildCodes.read(BuildCodes.write("Hut", build));
            helper.assertTrue(read.name().equals("Hut") && Arrays.equals(read.build().pack(), build.pack()), "The same build comes back");
            // As Building Gadgets writes it, corners the other way round and an old block name
            BuildCodes.Named other = BuildCodes.read("""
                    {"name":"Lawn","statePosArrayList":"{blockstatemap:[{Name:\\"minecraft:air\\"},{Name:\\"minecraft:grass\\"},{Name:\\"minecraft:oak_log\\",Properties:{axis:\\"x\\"}}],endpos:{X:0,Y:0,Z:0},startpos:{X:2,Y:0,Z:0},statelist:[I;1,0,2]}","requiredItems":{}}""");
            helper.assertTrue(other.build().palette().get(1).state().is(Blocks.SHORT_GRASS), "Grass is called short grass now");
            helper.assertTrue(other.build().palette().get(2).state().getValue(BlockStateProperties.AXIS) == Direction.Axis.X && other.build().cell(1, 0, 0) == 0, "Air stays air");
        } catch (BuildCodes.BadCode bad) {
            helper.fail("Both codes are fine: " + bad);
        }
        helper.succeed();
    }

    static void olderCodesWorkToo(GameTestHelper helper) {
        try {
            Build old = BuildCodes.read(CODE_1_12).build();
            helper.assertTrue(old.size().equals(new Vec3i(2, 2, 2)) && old.blocks() == 4, "Four blocks from 1.12, got " + old.blocks() + " in " + old.size());
            BlockState stairs = old.palette().get(old.cell(0, 0, 0)).state();
            helper.assertTrue(stairs != null && stairs.is(Blocks.QUARTZ_STAIRS) && stairs.getValue(BlockStateProperties.HALF)
                    == Half.TOP, "Quartz stairs upside down at the west");
            helper.assertTrue(old.palette().get(old.cell(1, 0, 0)).state().is(Blocks.GRASS_BLOCK), "Grass was the whole block then");
            helper.assertTrue(old.palette().get(old.cell(1, 1, 1)).state().is(Blocks.SPRUCE_PLANKS), "Planks have names of their own now");

            CompoundTag body = TagParser.parseCompoundFully(
                    "{pos:[L;" + (1L << 40 | 2L << 24 | 1L << 16 | 3L) + "L,0L],data:[{state:{Name:\"minecraft:cobblestone_wall\",Properties:{north:\"true\",east:\"false\",south:\"false\",west:\"false\",up:\"true\",waterlogged:\"false\"}}},{state:{Name:\"othermod:lamp\"}}]}");
            // Building Gadgets wrote a list of longs
            ListTag positions = new ListTag();
            for (long pos : body.getLongArray("pos").orElseThrow()) {
                positions.add(LongTag.valueOf(pos));
            }
            body.put("pos", positions);
            var bytes = new ByteArrayOutputStream();
            NbtIo.writeCompressed(body, bytes);
            String code = "{\"header\":{\"name\":\"Wall\",\"bounding_box\":{\"min_x\":0,\"min_y\":0,\"min_z\":0,\"max_x\":2,\"max_y\":1,\"max_z\":3}},\"body\":\""
                    + Base64.getEncoder().encodeToString(bytes.toByteArray()) + "\"}";
            BuildCodes.Named wall = BuildCodes.read(code);
            helper.assertTrue(wall.name().equals("Wall") && wall.build().size().equals(new Vec3i(3, 2, 4)) && wall.build().blocks() == 2, "Two blocks from 1.16");
            BlockState state = wall.build().palette().get(wall.build().cell(0, 0, 0)).state();
            helper.assertTrue(state.is(Blocks.COBBLESTONE_WALL) && state.getValue(BlockStateProperties.NORTH_WALL) == WallSide.LOW, "Walls are low or tall now");
            helper.assertTrue(wall.build().palette().get(wall.build().cell(2, 1, 3)).isMissing(), "The other mod's lamp is at the far corner");
        } catch (Exception broken) {
            helper.fail("Older codes can be read: " + broken);
        }
        helper.succeed();
    }

    static void otherTextIsNoCode(GameTestHelper helper) {
        for (String text : new String[]{"", "hello", "{}", "[]", "{\"statePosArrayList\":\"{}\"}", "{\"header\":{},\"body\":\"AAAA\"}", "{posIntArray:[I;1]}", "{\"name\":{}}",
                "{\"statePosArrayList\":\"{blockstatemap:[{Name:'a'}],startpos:{X:0,Y:0,Z:0},endpos:{X:5,Y:0,Z:0},statelist:[I;0]}\"}"}) {
            try {
                BuildCodes.read(text);
                helper.fail("This is not a code: " + text);
            } catch (BuildCodes.BadCode expected) {
                helper.assertTrue(expected.size == null, "It isn't about the size");
            }
        }
        try {
            BuildCodes.read("{\"statePosArrayList\":\"{blockstatemap:[],startpos:{X:0,Y:0,Z:0},endpos:{X:600,Y:0,Z:0},statelist:[I;]}\"}");
            helper.fail("Too long");
        } catch (BuildCodes.BadCode expected) {
            helper.assertTrue(new Vec3i(601, 1, 1).equals(expected.size), "It says how large it is");
        }
        helper.succeed();
    }

    static void turningMovesBlocksAndTheirFaces(GameTestHelper helper) {
        Build build = copied(helper, new Vec3i(3, 1, 2), corner -> {
            helper.setBlock(corner, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
            helper.setBlock(corner.offset(2, 0, 1), Blocks.STONE);
        });
        Build turned = build.turned(Rotation.CLOCKWISE_90, false);
        helper.assertTrue(turned.size().equals(new Vec3i(2, 1, 3)), "Width and depth change places");
        helper.assertTrue(turned.palette().get(turned.cell(1, 0, 0)).state().getValue(StairBlock.FACING) == Direction.SOUTH, "The stair turned along");
        helper.assertTrue(turned.palette().get(turned.cell(0, 0, 2)).state().is(Blocks.STONE), "The stone is at the opposite corner");
        Build mirrored = build.turned(Rotation.NONE, true);
        helper.assertTrue(mirrored.palette().get(mirrored.cell(2, 0, 0)).state().getValue(StairBlock.FACING) == Direction.WEST, "Mirrored from side to side");
        Build around = build;
        for (int turn = 0; turn < 4; turn++) {
            around = around.turned(Rotation.CLOCKWISE_90, false);
        }
        helper.assertTrue(Arrays.equals(around.pack(), build.pack()), "Four turns change nothing");
        helper.succeed();
    }

    static void nothingIsFree(GameTestHelper helper) {
        Build build = copied(helper, new Vec3i(4, 2, 1), corner -> {
            Block[] row = {Blocks.OAK_SLAB, Blocks.POTTED_POPPY, Blocks.LAVA_CAULDRON, Blocks.SEA_PICKLE};
            for (int x = 0; x < row.length; x++) {
                BlockState state = row[x].defaultBlockState();
                state = state.trySetValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE).trySetValue(BlockStateProperties.PICKLES, 3);
                helper.getLevel().setBlock(helper.absolutePos(corner.east(x)), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            helper.setBlock(corner.above(), Blocks.BEDROCK);
        });
        helper.assertTrue(build.blocks() == 4, "Bedrock is left out");
        helper.assertTrue(needed(build, Items.OAK_SLAB) == 2 && needed(build, Items.POPPY) == 1 && needed(build, Items.FLOWER_POT) == 1 && needed(build, Items.SEA_PICKLE) == 3
                && needed(build, Items.CAULDRON) == 1 && needed(build, Items.LAVA_BUCKET) == 0, "Every item counts, got " + BuildRules.itemsFor(build));
        ServerPlayer player = holding(helper, draft(DeepNullTier.IRON));
        store(helper, player.getMainHandItem(), "Row", build);
        helper.setBlock(new BlockPos(4, 0, 1), Blocks.STONE);
        for (Item item : new Item[]{Items.OAK_SLAB, Items.POPPY, Items.FLOWER_POT, Items.SEA_PICKLE, Items.CAULDRON}) {
            player.getInventory().add(new ItemStack(item, 8));
        }
        anchor(helper, player, new BlockPos(1, 1, 1));
        rightClick(helper, player);
        helper.succeedWhen(() -> {
            helper.assertFalse(DraftPlacing.isPlacing(player), "Done");
            helper.assertBlockPresent(Blocks.CAULDRON, new BlockPos(3, 1, 1));
            helper.assertBlockPresent(Blocks.POTTED_POPPY, new BlockPos(2, 1, 1));
            helper.assertTrue(player.getInventory().countItem(Items.OAK_SLAB) == 6 && player.getInventory().countItem(Items.SEA_PICKLE) == 5
                    && player.getInventory().countItem(Items.POPPY) == 7 && player.getInventory().countItem(Items.CAULDRON) == 7,
                    "It took what it placed, left " + player.getInventory().getNonEquipmentItems());
        });
    }

    static void signsAskForNoText(GameTestHelper helper) {
        Build build = copied(helper, new Vec3i(2, 1, 1), corner -> {
            helper.setBlock(corner, Blocks.OAK_SIGN);
            helper.setBlock(corner.east(), Blocks.OAK_SIGN);
        });
        ServerPlayer player = holding(helper, draft(DeepNullTier.IRON));
        store(helper, player.getMainHandItem(), "Signs", build);
        helper.setBlock(new BlockPos(1, 0, 1), Blocks.STONE);
        helper.setBlock(new BlockPos(2, 0, 1), Blocks.STONE);
        player.getInventory().add(new ItemStack(Items.OAK_SIGN, 4));
        anchor(helper, player, new BlockPos(1, 1, 1));
        rightClick(helper, player);
        helper.succeedWhen(() -> {
            helper.assertFalse(DraftPlacing.isPlacing(player), "Done");
            for (int x = 1; x <= 2; x++) {
                helper.assertBlockPresent(Blocks.OAK_SIGN, new BlockPos(x, 1, 1));
            }
            helper.assertFalse(player.entityTags().contains(SharedGameTests.SIGN_OPENED), "Placing a build opens no sign for writing");
        });
    }

    static void waterPlantsBringNoWater(GameTestHelper helper) {
        Build build = copied(helper, new Vec3i(3, 1, 1), corner -> {
            Block[] row = {Blocks.KELP, Blocks.SEAGRASS, Blocks.SEAGRASS};
            for (int x = 0; x < row.length; x++) {
                helper.getLevel().setBlock(helper.absolutePos(corner.east(x)), row[x].defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        });
        ServerPlayer player = holding(helper, draft(DeepNullTier.IRON));
        store(helper, player.getMainHandItem(), "Reef", build);
        player.getInventory().add(new ItemStack(Items.KELP, 4));
        player.getInventory().add(new ItemStack(Items.SEAGRASS, 4));
        for (int x = 1; x <= 3; x++) {
            helper.setBlock(new BlockPos(x, 0, 1), Blocks.DIRT);
        }
        // Water for the last one only
        for (BlockPos wall : new BlockPos[]{new BlockPos(4, 1, 1), new BlockPos(3, 1, 0), new BlockPos(3, 1, 2)}) {
            helper.setBlock(wall, Blocks.STONE);
        }
        helper.getLevel().setBlock(helper.absolutePos(new BlockPos(3, 1, 1)), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        anchor(helper, player, new BlockPos(1, 1, 1));
        rightClick(helper, player);
        helper.succeedWhen(() -> {
            helper.assertFalse(DraftPlacing.isPlacing(player), "Done");
            helper.assertBlockPresent(Blocks.SEAGRASS, new BlockPos(3, 1, 1));
            helper.assertTrue(helper.getBlockState(new BlockPos(1, 1, 1)).getFluidState().isEmpty() && !helper.getBlockState(new BlockPos(1, 1, 1)).is(Blocks.KELP)
                    && !helper.getBlockState(new BlockPos(2, 1, 1)).is(Blocks.SEAGRASS), "Nothing grows on dry land");
            helper.assertTrue(player.getInventory().countItem(Items.KELP) == 4 && player.getInventory().countItem(Items.SEAGRASS) == 3, "Only the placed one is paid for");
        });
    }

    /** Their lower or upper parts have no item of their own. */
    static void tallPlantsArePlaced(GameTestHelper helper) {
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        BlockState[][] columns = {
                {Blocks.KELP_PLANT.defaultBlockState(), Blocks.KELP_PLANT.defaultBlockState(), Blocks.KELP.defaultBlockState()},
                {Blocks.TALL_SEAGRASS.defaultBlockState(), Blocks.TALL_SEAGRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)},
                {},
                {Blocks.WEEPING_VINES.defaultBlockState(), Blocks.WEEPING_VINES_PLANT.defaultBlockState(), Blocks.WEEPING_VINES_PLANT.defaultBlockState()}};
        Build build = copied(helper, new Vec3i(4, 3, 1), corner -> {
            for (int x = 0; x < columns.length; x++) {
                for (int y = 0; y < columns[x].length; y++) {
                    helper.getLevel().setBlock(helper.absolutePos(corner.offset(x, y, 0)), columns[x][y], flags);
                }
            }
        });
        helper.assertTrue(needed(build, Items.KELP) == 3 && needed(build, Items.SEAGRASS) == 2 && needed(build, Items.WEEPING_VINES) == 3, "Every part is needed: " + BuildRules.itemsFor(build));
        for (int y = 0; y <= 3; y++) {
            for (int x = 0; x <= 3; x++) {
                for (int z = 0; z <= 2; z++) {
                    boolean water = y > 0 && z == 1 && (x == 1 || x == 2);
                    helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, y, z)), (water ? Blocks.WATER : Blocks.STONE).defaultBlockState(), flags);
                }
            }
        }
        helper.setBlock(new BlockPos(4, 4, 1), Blocks.NETHERRACK);
        ServerPlayer player = holding(helper, draft(DeepNullTier.IRON));
        store(helper, player.getMainHandItem(), "Plants", build);
        player.getInventory().add(new ItemStack(Items.KELP, 4));
        player.getInventory().add(new ItemStack(Items.SEAGRASS, 4));
        player.getInventory().add(new ItemStack(Items.WEEPING_VINES, 4));
        anchor(helper, player, new BlockPos(1, 1, 1));
        rightClick(helper, player);
        helper.succeedWhen(() -> {
            helper.assertFalse(DraftPlacing.isPlacing(player), "Done");
            for (int x = 0; x < columns.length; x++) {
                for (int y = 0; y < columns[x].length; y++) {
                    helper.assertBlockPresent(columns[x][y].getBlock(), new BlockPos(1 + x, 1 + y, 1));
                }
            }
            helper.assertTrue(player.getInventory().countItem(Items.KELP) == 1 && player.getInventory().countItem(Items.SEAGRASS) == 2
                    && player.getInventory().countItem(Items.WEEPING_VINES) == 1, "All of them are paid for");
        });
    }

    /** The preview shows a door as it will stand. */
    static void previewKnowsWhatPowersADoor(GameTestHelper helper) {
        BlockState door = Blocks.IRON_DOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true).setValue(BlockStateProperties.POWERED, true);
        BlockState gate = Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(BlockStateProperties.OPEN, true).setValue(BlockStateProperties.POWERED, true);
        BlockState wire = Blocks.REDSTONE_WIRE.defaultBlockState().setValue(BlockStateProperties.POWER, 15)
                .setValue(BlockStateProperties.EAST_REDSTONE, RedstoneSide.SIDE).setValue(BlockStateProperties.WEST_REDSTONE, RedstoneSide.SIDE);
        BlockState lever = Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR).setValue(BlockStateProperties.POWERED, true);
        BlockState button = Blocks.STONE_BUTTON.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR).setValue(BlockStateProperties.POWERED, true);
        BlockState[][] rows = {{gate, wire, wire, lever}, {gate, wire, wire}, {gate, button}, {gate.setValue(BlockStateProperties.POWERED, false)}, {door, lever}};
        // Wires would work out their power again when they are placed
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
        boolean[] open = {true, false, false, true, true};
        for (int row = 0; row < rows.length; row++) {
            BlockState[] blocks = rows[row];
            Build build = copied(helper, new Vec3i(4, 2, 1), corner -> {
                for (int x = 0; x < blocks.length; x++) {
                    helper.setBlock(corner.offset(x, -1, 0), Blocks.STONE);
                    helper.getLevel().setBlock(helper.absolutePos(corner.offset(x, 0, 0)), blocks[x], flags);
                }
                if (blocks[0].is(Blocks.IRON_DOOR)) {
                    helper.getLevel().setBlock(helper.absolutePos(corner.above()), blocks[0].setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), flags);
                }
            });
            BuildPower power = new BuildPower(build);
            for (int y = 0; y <= (blocks[0].is(Blocks.IRON_DOOR) ? 1 : 0); y++) {
                BlockPos pos = new BlockPos(0, y, 0);
                helper.assertValueEqual(power.settled(pos, power.getBlockState(pos)).getValue(BlockStateProperties.OPEN), open[row], "Open in row " + row + " at height " + y);
            }
        }
        helper.succeed();
    }

    static void renamingAChangedListIsRefused(GameTestHelper helper) {
        ItemStack stack = draft(DeepNullTier.REDSTONE);
        ServerPlayer player = holding(helper, stack);
        store(helper, stack, "Hut", hut(helper));
        store(helper, stack, "Shed", hut(helper));
        DraftMenu menu = opened(helper, player);
        int seen = menu.subject();
        menu.clickMenuButton(player, menu.on(DraftMenu.BUTTON_DELETE));
        menu.rename(seen, 0, "Castle");
        helper.assertTrue(vault(helper, stack).builds().size() == 1 && !vault(helper, stack).builds().getFirst().name().equals("Castle"), "Another build never gets the name");
        helper.assertTrue(menu.notice().getString().equals(Component.translatable("nullexpansion.draft.notice.rename_dropped").getString()), "The player is told: " + menu.notice());
        menu.rename(menu.subject(), 0, "Castle");
        helper.assertTrue(vault(helper, stack).builds().getFirst().name().equals("Castle"), "With the new list it works");
        helper.succeed();
    }

    static void nothingStaysInUse(GameTestHelper helper) {
        BlockState bed = Blocks.BED.blue().defaultBlockState().setValue(BlockStateProperties.OCCUPIED, true);
        helper.assertFalse(BuildRules.placed(bed).getValue(BlockStateProperties.OCCUPIED), "Nobody sleeps in the new bed");
        helper.assertFalse(BuildRules.placed(Blocks.STONE_BUTTON.defaultBlockState().setValue(BlockStateProperties.POWERED, true)).getValue(BlockStateProperties.POWERED), "The button isn't pressed");
        helper.assertTrue(BuildRules.placed(Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.POWERED, true)).getValue(BlockStateProperties.POWERED), "A lever stays on");
        helper.assertFalse(BuildRules.placed(Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, true)).getValue(BlockStateProperties.LIT), "The furnace is out");
        helper.assertTrue(BuildRules.placed(Blocks.CAMPFIRE.defaultBlockState()).getValue(BlockStateProperties.LIT), "A campfire burns");
        Build build = copied(helper, new Vec3i(4, 2, 2), corner -> {
            BlockState[] row = {bed, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(BlockStateProperties.LIT, true),
                    Blocks.REDSTONE_WIRE.defaultBlockState().setValue(BlockStateProperties.POWER, 15),
                    Blocks.IRON_DOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true).setValue(BlockStateProperties.POWERED, true)};
            for (int x = 0; x < row.length; x++) {
                helper.setBlock(corner.offset(x, -1, 1), Blocks.STONE);
                helper.getLevel().setBlock(helper.absolutePos(corner.offset(x, 0, 1)), row[x], Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        });
        ServerPlayer player = holding(helper, draft(DeepNullTier.IRON));
        store(helper, player.getMainHandItem(), "Room", build);
        for (Item item : new Item[]{Items.BED.blue(), Items.REDSTONE_LAMP, Items.REDSTONE, Items.IRON_DOOR}) {
            player.getInventory().add(new ItemStack(item));
        }
        for (BlockPos floor : BlockPos.betweenClosed(1, 0, 1, 4, 0, 2)) {
            helper.setBlock(floor.immutable(), Blocks.STONE);
        }
        anchor(helper, player, new BlockPos(1, 1, 1));
        rightClick(helper, player);
        helper.succeedWhen(() -> {
            helper.assertFalse(DraftPlacing.isPlacing(player), "Done");
            helper.assertBlockPresent(Blocks.BED.blue(), new BlockPos(1, 1, 2));
            helper.assertBlockPresent(Blocks.REDSTONE_LAMP, new BlockPos(2, 1, 2));
            helper.assertBlockPresent(Blocks.REDSTONE_WIRE, new BlockPos(3, 1, 2));
            helper.assertBlockPresent(Blocks.IRON_DOOR, new BlockPos(4, 1, 2));
            helper.assertFalse(helper.getBlockState(new BlockPos(1, 1, 2)).getValue(BlockStateProperties.OCCUPIED), "The bed is free");
            helper.assertFalse(helper.getBlockState(new BlockPos(2, 1, 2)).getValue(BlockStateProperties.LIT), "The lamp has no power");
            helper.assertTrue(helper.getBlockState(new BlockPos(3, 1, 2)).getValue(BlockStateProperties.POWER) == 0, "The wire has no power");
            helper.assertFalse(helper.getBlockState(new BlockPos(4, 1, 2)).getValue(BlockStateProperties.OPEN), "The iron door closed");
        });
    }

    static void doorsCloseWithoutPower(GameTestHelper helper) {
        BlockState open = Blocks.IRON_DOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true);
        BlockState oak = Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true);
        // No other block tells the first two about a change. They were open from power, one by hand, and one has its power in the build.
        BlockState[] row = {open.setValue(BlockStateProperties.POWERED, true), null, oak.setValue(BlockStateProperties.POWERED, true), oak,
                open.setValue(BlockStateProperties.POWERED, true), Blocks.REDSTONE_BLOCK.defaultBlockState()};
        Build build = copied(helper, new Vec3i(6, 2, 1), corner -> {
            for (int x = 0; x < row.length; x++) {
                if (row[x] != null) {
                    helper.setBlock(corner.offset(x, -1, 0), Blocks.STONE);
                    helper.getLevel().setBlock(helper.absolutePos(corner.offset(x, 0, 0)), row[x], Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    if (row[x].hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                        helper.getLevel().setBlock(helper.absolutePos(corner.offset(x, 1, 0)), row[x].setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER),
                                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
        });
        ServerPlayer player = holding(helper, draft(DeepNullTier.IRON));
        store(helper, player.getMainHandItem(), "Doors", build);
        player.getInventory().add(new ItemStack(Items.IRON_DOOR, 2));
        player.getInventory().add(new ItemStack(Items.OAK_DOOR, 2));
        player.getInventory().add(new ItemStack(Items.REDSTONE_BLOCK));
        for (int x = 1; x <= 6; x++) {
            helper.setBlock(new BlockPos(x, 0, 1), Blocks.STONE);
        }
        anchor(helper, player, new BlockPos(1, 1, 1));
        rightClick(helper, player);
        helper.succeedWhen(() -> {
            helper.assertFalse(DraftPlacing.isPlacing(player), "Done");
            for (int y = 1; y <= 2; y++) {
                int[] at = {1, 3, 4, 5};
                boolean[] isOpen = {false, false, true, true};
                boolean[] powered = {false, false, false, true};
                for (int door = 0; door < 4; door++) {
                    BlockState state = helper.getBlockState(new BlockPos(at[door], y, 1));
                    helper.assertTrue(state.getBlock() instanceof DoorBlock && state.getValue(BlockStateProperties.OPEN) == isOpen[door]
                            && state.getValue(BlockStateProperties.POWERED) == powered[door], "Door " + door + " at height " + y + ": " + state);
                }
            }
        });
    }

    static void placingTakesFromInventoryAndDeepNulls(GameTestHelper helper) {
        ItemStack stack = draft(DeepNullTier.REDSTONE);
        ServerPlayer player = holding(helper, stack);
        store(helper, stack, "Hut", hut(helper));
        ItemStack deepNull = new ItemStack(dev.deepdaddyttv.deepnullreforged.registry.ModItems.IRON_DEEP_NULL.get());
        DeepNullInventory inventory = new DeepNullInventory(DeepNullTier.IRON, deepNull, helper.getLevel().registryAccess(), null);
        inventory.insertForAutomation(new ItemStack(Items.OAK_PLANKS, 20), false);
        player.getInventory().setItem(5, deepNull);
        player.getInventory().setItem(6, new ItemStack(Items.OAK_DOOR));
        ItemStack named = new ItemStack(Items.OAK_STAIRS);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Mine"));
        player.getInventory().setItem(7, named);
        anchor(helper, player, new BlockPos(1, 1, 1));
        rightClick(helper, player);
        helper.succeedWhen(() -> {
            helper.assertFalse(DraftPlacing.isPlacing(player), "Done");
            helper.assertBlockPresent(Blocks.OAK_PLANKS, new BlockPos(1, 1, 1));
            helper.assertBlockPresent(Blocks.OAK_PLANKS, new BlockPos(2, 1, 1));
            helper.assertBlockPresent(Blocks.OAK_DOOR, new BlockPos(1, 2, 1));
            helper.assertBlockPresent(Blocks.OAK_DOOR, new BlockPos(1, 3, 1));
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(1, 1, 2));
            helper.assertTrue(player.getInventory().getItem(6).isEmpty() && player.getInventory().getItem(7).getCount() == 1, "One door for both halves, and the named stair is kept");
            DeepNullInventory left = new DeepNullInventory(DeepNullTier.IRON, deepNull, helper.getLevel().registryAccess(), null);
            int planks = 0;
            for (int slot = 0; slot < left.getSlots(); slot++) {
                planks += left.getStackInSlot(slot).is(Items.OAK_PLANKS) ? left.getStackInSlot(slot).getCount() : 0;
            }
            helper.assertTrue(planks == 18, "The DeepNull gave two planks, has " + planks);
        });
    }

    static void blocksInTheWayStay(GameTestHelper helper) {
        ItemStack stack = draft(DeepNullTier.REDSTONE);
        ServerPlayer player = holding(helper, stack);
        player.setGameMode(GameType.CREATIVE);
        store(helper, stack, "Hut", hut(helper));
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.GOLD_BLOCK);
        helper.setBlock(new BlockPos(1, 3, 1), Blocks.DIAMOND_BLOCK);
        anchor(helper, player, new BlockPos(1, 1, 1));
        rightClick(helper, player);
        helper.succeedWhen(() -> {
            helper.assertFalse(DraftPlacing.isPlacing(player), "Done");
            helper.assertBlockPresent(Blocks.GOLD_BLOCK, new BlockPos(1, 1, 1));
            helper.assertBlockPresent(Blocks.DIAMOND_BLOCK, new BlockPos(1, 3, 1));
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(1, 2, 1));
            helper.assertBlockPresent(Blocks.OAK_PLANKS, new BlockPos(2, 1, 1));
            helper.assertBlockPresent(Blocks.OAK_STAIRS, new BlockPos(1, 1, 2));
        });
    }

    static void tiersLimitTheSize(GameTestHelper helper) {
        helper.assertTrue(DraftNullItem.fits(DeepNullTier.REDSTONE, new Vec3i(64, 8, 1)), "Long and thin fits");
        helper.assertFalse(DraftNullItem.fits(DeepNullTier.REDSTONE, new Vec3i(8, 8, 9)), "More than 512 doesn't");
        helper.assertTrue(DraftNullItem.fits(DeepNullTier.EMERALD, new Vec3i(500, 2, 100)), "100,000 is the most");
        helper.assertFalse(DraftNullItem.fits(DeepNullTier.EMERALD, new Vec3i(501, 1, 1)), "No side over 500");
        ItemStack stack = draft(DeepNullTier.REDSTONE);
        ServerPlayer player = holding(helper, stack);
        Build large = copied(helper, new Vec3i(1, 1, 1), corner -> helper.setBlock(corner, Blocks.STONE));
        try {
            large = BuildCodes.read("{\"statePosArrayList\":\"{blockstatemap:[{Name:'minecraft:stone'}],startpos:{X:0,Y:0,Z:0},endpos:{X:19,Y:29,Z:0},statelist:[I;"
                    + "0,".repeat(599) + "0]}\"}").build();
        } catch (BuildCodes.BadCode bad) {
            helper.fail("600 blocks is a fine code");
        }
        DraftMenu menu = opened(helper, player);
        for (BuildParts.Part part : BuildParts.split(large)) {
            menu.receivePart("Wall", part);
        }
        helper.assertTrue(vault(helper, stack).builds().isEmpty() && menu.notices() == 1, "The screen says why it isn't stored");
        Build small = hut(helper);
        for (int count = 0; count < 9; count++) {
            BuildParts.split(small).forEach(part -> menu.receivePart("", part));
        }
        menu.broadcastChanges();
        helper.assertTrue(menu.builds().size() == 8 && menu.notices() == 2, "A redstone one holds 8");
        helper.assertTrue(menu.builds().stream().map(BuildRef::name).distinct().count() == 8, "New builds get their own names");
        helper.succeed();
    }

    static void portsImportAndExport(GameTestHelper helper) {
        ItemStack stack = draft(DeepNullTier.GOLD);
        ServerPlayer player = holding(helper, stack);
        BuildRef ref = Builds.save(helper.getLevel().getServer(), "Hut", hut(helper));
        player.getInventory().setItem(9, BlueprintItem.of(ref));
        player.getInventory().setItem(10, new ItemStack(Items.PAPER, 5));
        DraftMenu menu = opened(helper, player);
        menu.clicked(2, 0, ContainerInput.QUICK_MOVE, player);
        helper.assertTrue(menu.canImport() && vault(helper, stack).builds().isEmpty(), "It waits for the button");
        menu.clickMenuButton(player, DraftMenu.BUTTON_IMPORT);
        menu.broadcastChanges();
        helper.assertTrue(menu.builds().equals(List.of(ref)) && menu.getSlot(0).getItem().isEmpty() && menu.getSlot(1).getItem().is(Items.PAPER), "Stored, and paper comes out");
        menu.clicked(1, 0, ContainerInput.QUICK_MOVE, player);
        menu.clicked(3, 0, ContainerInput.QUICK_MOVE, player);
        menu.broadcastChanges();
        helper.assertTrue(menu.getSlot(0).getItem().isEmpty() && ref.equals(menu.getSlot(1).getItem().get(ModComponents.BLUEPRINT.get())) && menu.builds().size() == 1,
                "Paper becomes a Blueprint of the selected build, which stays");
        helper.assertTrue(player.getInventory().countItem(Items.PAPER) == 5, "One paper was used, and one came from the import");
        helper.assertFalse(menu.getSlot(1).mayPlace(new ItemStack(Items.PAPER)) || menu.getSlot(0).mayPlace(new ItemStack(Items.STONE)), "Nothing else goes in");
        helper.succeed();
    }

    static void swappingNeedsDiamond(GameTestHelper helper) {
        for (DeepNullTier tier : new DeepNullTier[]{DeepNullTier.GOLD, DeepNullTier.DIAMOND}) {
            ItemStack stack = draft(tier);
            ServerPlayer player = holding(helper, stack);
            BuildRef before = store(helper, stack, "Hut", hut(helper));
            anchor(helper, player, new BlockPos(1, 1, 1));
            DraftMenu menu = opened(helper, player);
            menu.swap(Identifier.withDefaultNamespace("oak_stairs"), Blocks.SPRUCE_STAIRS);
            BuildRef after = vault(helper, stack).selected();
            if (tier == DeepNullTier.GOLD) {
                helper.assertTrue(after.equals(before), "Gold can't swap");
                continue;
            }
            Build swapped = Builds.load(helper.getLevel().getServer(), after.id());
            BlockState stairs = swapped.palette().get(swapped.cell(0, 0, 1)).state();
            helper.assertTrue(stairs.is(Blocks.SPRUCE_STAIRS) && stairs.getValue(StairBlock.FACING) == Direction.EAST, "Another wood, the same way round");
            helper.assertTrue(after.name().equals("Hut") && after.equals(stack.get(ModComponents.DRAFT_LINK.get()).placing().orElse(null)), "The preview shows it too");
            menu.swap(Identifier.withDefaultNamespace("oak_planks"), Blocks.WATER);
            helper.assertTrue(after.equals(vault(helper, stack).selected()), "Water isn't a block to build with");
            menu.rename(menu.subject(), 0, "  Cabin ");
            menu.clickMenuButton(player, menu.on(DraftMenu.BUTTON_UNDO));
            menu.broadcastChanges();
            helper.assertTrue(menu.selected().equals(before.named("Cabin")) && !menu.canUndo(), "Undo keeps the new name");
        }
        helper.succeed();
    }

    static void missingBlocksCanBeSwapped(GameTestHelper helper) {
        ItemStack stack = draft(DeepNullTier.EMERALD);
        ServerPlayer player = holding(helper, stack);
        try {
            store(helper, stack, "Tower", BuildCodes.read(CODE_1_12).build());
        } catch (BuildCodes.BadCode bad) {
            helper.fail("The code is fine");
        }
        Identifier missing = Identifier.parse("wizardry:wisdom_wood_planks");
        opened(helper, player).swap(missing, Blocks.GLASS);
        Build build = Builds.load(helper.getLevel().getServer(), vault(helper, stack).selected().id());
        helper.assertTrue(build.palette().stream().skip(1).noneMatch(block -> block.isMissing()) && needed(build, Items.GLASS) == 1, "Glass takes its place");
        helper.succeed();
    }

    static void theHeldMenuMovesThePreview(GameTestHelper helper) {
        ItemStack stack = draft(DeepNullTier.REDSTONE);
        ServerPlayer player = holding(helper, stack);
        store(helper, stack, "Hut", hut(helper));
        BuildRef line = store(helper, stack, "Line", copied(helper, new Vec3i(4, 1, 1), corner -> helper.setBlock(corner, Blocks.STONE)));
        DraftMenu menu = opened(helper, player);
        menu.clickMenuButton(player, DraftMenu.BUTTON_PLACE);
        helper.assertTrue(player.containerMenu == player.inventoryMenu, "Place closes the screen");
        Supplier<DraftLink> link = () -> stack.get(ModComponents.DRAFT_LINK.get());
        helper.assertTrue(link.get().placing().orElseThrow().equals(line) && link.get().anchor().isEmpty(), "It follows the crosshair first");
        DraftNullItem.act(player, DraftNullItem.Action.MOVE_X, 1);
        helper.assertTrue(link.get().anchor().isEmpty(), "Nothing to move yet");
        BlockPos floor = helper.absolutePos(new BlockPos(3, 1, 3));
        helper.setBlock(new BlockPos(3, 1, 3), Blocks.STONE);
        player.snapTo(floor.getX() + 0.5, floor.getY() + 3.0, floor.getZ() + 0.5, 0.0F, 90.0F);
        DraftNullItem.act(player, DraftNullItem.Action.ANCHOR, 0);
        BlockPos anchored = link.get().anchorIn(helper.getLevel());
        helper.assertTrue(floor.above().west(2).equals(anchored), "Centred on the block below, got " + anchored + " for " + floor);
        DraftNullItem.act(player, DraftNullItem.Action.MOVE_Y, 100);
        DraftNullItem.act(player, DraftNullItem.Action.MOVE_X, -1);
        helper.assertTrue(anchored.offset(-1, 5, 0).equals(link.get().anchorIn(helper.getLevel())), "Never more than 5 at a time");
        DraftNullItem.act(player, DraftNullItem.Action.ROTATE, 0);
        helper.assertTrue(link.get().size().equals(new Vec3i(1, 1, 4)) && link.get().anchorIn(helper.getLevel()).equals(anchored.offset(0, 5, -2)), "Turned around its middle");
        DraftNullItem.act(player, DraftNullItem.Action.MIRROR, 0);
        DraftNullItem.act(player, DraftNullItem.Action.MIRROR, 0);
        helper.assertTrue(link.get().rotation() == Rotation.CLOCKWISE_90 && !link.get().mirrored(), "Mirroring twice changes nothing");
        DraftNullItem.act(player, DraftNullItem.Action.NEXT, 0);
        helper.assertTrue(link.get().placing().orElseThrow().name().equals("Hut") && link.get().anchor().isPresent(), "The next build stands at the same place");
        DraftNullItem.act(player, DraftNullItem.Action.STOP, 0);
        helper.assertTrue(link.get().placing().isEmpty() && link.get().anchor().isEmpty(), "Stopped");
        rightClick(helper, player);
        helper.assertTrue(player.containerMenu instanceof DraftMenu, "Without a preview a right-click opens it");
        player.closeContainer();
        DraftNullItem.act(player, DraftNullItem.Action.SHOW, 0);
        helper.assertTrue(link.get().placing().orElseThrow().name().equals("Hut"), "The menu's key shows the selected build again");
        helper.succeed();
    }

    /** Two players with the same docked DraftNull open. */
    static void twoPlayersDeleteOneBuild(GameTestHelper helper) {
        ItemStack stack = draft(DeepNullTier.EMERALD);
        BuildRef hut = store(helper, stack, "Hut", hut(helper));
        BuildRef line = store(helper, stack, "Line", copied(helper, new Vec3i(4, 1, 1), corner -> helper.setBlock(corner, Blocks.STONE)));
        BuildRef copy = store(helper, stack, "Line", copied(helper, new Vec3i(4, 1, 1), corner -> helper.setBlock(corner, Blocks.STONE)));
        helper.setBlock(new BlockPos(1, 1, 1), ModBlocks.DEEP_NULL_DOCK.get());
        var dock = helper.getBlockEntity(new BlockPos(1, 1, 1), DeepNullDockBlockEntity.class);
        dock.setStoredDeepNull(stack);
        DraftVault vault = vault(helper, dock.getStoredDeepNull());
        ServerPlayer first = SharedGameTests.player(helper, "First");
        ServerPlayer second = SharedGameTests.player(helper, "Second");
        for (ServerPlayer player : List.of(first, second)) {
            player.snapTo(Vec3.atCenterOf(dock.getBlockPos()));
            DraftMenu.open(player, new NullPlace.Docked(dock, null));
            menu(player).broadcastChanges();
        }
        int delete = menu(first).on(DraftMenu.BUTTON_DELETE);
        helper.assertTrue(delete == menu(second).on(DraftMenu.BUTTON_DELETE), "Both see the same");
        menu(first).clickMenuButton(first, delete);
        menu(second).clickMenuButton(second, delete);
        helper.assertTrue(vault.builds().equals(List.of(hut, line)), "Only one is deleted, even with an equal one next to it: " + vault.builds() + copy);

        Identifier stone = Identifier.withDefaultNamespace("stone");
        menu(first).swap(stone, Blocks.DIRT);
        menu(first).broadcastChanges();
        helper.assertTrue(menu(first).canUndo(), "The first player can undo the swap");
        menu(second).clickMenuButton(second, DraftMenu.BUTTON_SELECT);
        menu(first).broadcastChanges();
        menu(first).clickMenuButton(first, menu(first).on(DraftMenu.BUTTON_UNDO));
        helper.assertTrue(!menu(first).canUndo() && vault.builds().getFirst().equals(hut), "Undo leaves the build the other player selected alone");
        menu(second).clickMenuButton(second, DraftMenu.BUTTON_SELECT + 1);
        menu(first).broadcastChanges();
        menu(first).clickMenuButton(first, menu(first).on(DraftMenu.BUTTON_UNDO));
        helper.assertTrue(vault.builds().equals(List.of(hut, line)), "With the swapped build selected it works again");
        helper.succeed();
    }

    static void deletedBuildsLeaveThePreview(GameTestHelper helper) {
        ItemStack stack = draft(DeepNullTier.REDSTONE);
        ServerPlayer player = holding(helper, stack);
        store(helper, stack, "Hut", hut(helper));
        anchor(helper, player, new BlockPos(1, 1, 1));
        DraftMenu menu = opened(helper, player);
        menu.rename(menu.subject(), 0, "Shed");
        helper.assertTrue(stack.get(ModComponents.DRAFT_LINK.get()).placing().orElseThrow().name().equals("Shed"), "The preview has the new name");
        menu.clickMenuButton(player, menu.on(DraftMenu.BUTTON_DELETE));
        menu.broadcastChanges();
        helper.assertTrue(menu.builds().isEmpty() && stack.get(ModComponents.DRAFT_LINK.get()).placing().isEmpty(), "Gone from both");
        helper.succeed();
    }

    static void buildsAreSaved(GameTestHelper helper) {
        ItemStack stack = draft(DeepNullTier.IRON);
        BuildRef ref = store(helper, stack, "Hut", hut(helper));
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var codec = DraftVaults.TYPE.codecFactory().create(helper.getLevel());
        var vaults = helper.getLevel().getServer().overworld().getDataStorage().get(DraftVaults.TYPE);
        var saved = codec.encodeStart(ops, vaults).getOrThrow();
        helper.assertTrue(codec.parse(ops, saved).isSuccess() && saved.toString().contains(ref.id().toString()), "The list is saved with the world");
        ItemStack copy = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, stack).getOrThrow()).getOrThrow();
        helper.assertTrue(vault(helper, copy).builds().contains(ref), "The item finds it again");
        helper.succeed();
    }
}
