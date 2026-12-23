package dev.deepdaddyttv.nullexpansion.gametest;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class ModGameTests {
    private static final Identifier EMPTY_STRUCTURE = NullExpansion.id("empty");
    private static final int MAX_TICKS = 200;
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, NullExpansion.MODID);
    private static final List<Identifier> TESTS = new ArrayList<>();

    static {
        test("setup/deepnull_is_loaded", SetupGameTests::deepNullIsLoaded);
        test("drip_null/saving_keeps_gear_on_and_taking_off_stores_it", DripNullGameTests::savingKeepsGearOnAndTakingOffStoresIt);
        test("drip_null/new_loadout_while_another_is_worn_keeps_both", DripNullGameTests::newLoadoutWhileAnotherIsWornKeepsBoth);
        test("drip_null/items_in_the_way_are_returned", DripNullGameTests::itemsInTheWayAreReturned);
        test("drip_null/full_returned_items_stops_the_change", DripNullGameTests::fullReturnedItemsStopsTheChange);
        test("drip_null/binding_curse_stops_the_change", DripNullGameTests::bindingCurseStopsTheChange);
        test("drip_null/drip_null_in_the_way_keeps_the_item_inside", DripNullGameTests::dripNullInTheWayKeepsTheItemInside);
        test("drip_null/another_player_does_not_lose_gear", DripNullGameTests::anotherPlayerDoesNotLoseGear);
        test("drip_null/menu_edits_worn_and_stored_gear", DripNullGameTests::menuEditsWornAndStoredGear);
        test("drip_null/worn_hotbar_never_duplicates", DripNullGameTests::wornHotbarNeverDuplicates);
        test("drip_null/null_cannot_move_while_open", DripNullGameTests::nullCannotMoveWhileOpen);
        test("drip_null/closing_an_old_screen_leaves_another_null_alone", DripNullGameTests::closingAnOldScreenLeavesAnotherNullAlone);
        test("drip_null/turning_parts_on_and_off_loses_nothing", DripNullGameTests::turningPartsOnAndOffLosesNothing);
        test("drip_null/change_waits_and_moving_cancels", DripNullGameTests::changeWaitsAndMovingCancels);
        test("drip_null/mend_upgrade_repairs_stored_gear", DripNullGameTests::mendUpgradeRepairsStoredGear);
        test("drip_null/contents_survive_saving_and_unknown_items", DripNullGameTests::contentsSurviveSavingAndUnknownItems);
        test("drip_null/tier_upgrade_keeps_contents", DripNullGameTests::tierUpgradeKeepsContents);
    }

    private ModGameTests() {
    }

    public static void register(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(ModGameTests::registerGameTests);
    }

    private static void test(String path, Consumer<GameTestHelper> body) {
        TEST_FUNCTIONS.register(path, () -> body);
        TESTS.add(NullExpansion.id(path));
    }

    private static void registerGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
                NullExpansion.id("default"), new TestEnvironmentDefinition.AllOf());
        for (Identifier id : TESTS) {
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(
                    environment, EMPTY_STRUCTURE, MAX_TICKS, 0, true, Rotation.NONE, false, 1, 1, false, 0);
            event.registerTest(id, testData ->
                    new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), testData), data);
        }
    }
}
