package dev.deepdaddyttv.nullexpansion.gametest;

import dev.deepdaddyttv.nullexpansion.compat.DeferredRegister;
import dev.deepdaddyttv.nullexpansion.NullExpansion;
import net.fabricmc.fabric.api.event.registry.DynamicRegistrySetupCallback;
import net.fabricmc.fabric.api.event.registry.DynamicRegistryView;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.Registry;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.List;

public final class ModGameTests {
    private static final Identifier EMPTY_STRUCTURE = NullExpansion.id("empty");
    /** Mob tests need floor space, and distance from the next test's mobs. */
    private static final Identifier ROOM_STRUCTURE = NullExpansion.id("room");
    private static final int ROOM_PADDING = 6;
    /** A build can be 6 blocks long, with redstone at its end. */
    private static final int BUILD_PADDING = 3;
    private static final int MAX_TICKS = 200 + TestChunks.WAIT_TICKS;
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, NullExpansion.MODID);
    private static final List<Identifier> TESTS = new ArrayList<>();

    static {
        test("setup/deepnull_is_loaded", SetupGameTests::deepNullIsLoaded);
        test("shared/every_recipe_crafts", SharedGameTests::everyRecipeCrafts);
        test("shared/every_workbench_recipe_crafts", SharedGameTests::everyWorkbenchRecipeCrafts);
        test("shared/every_kind_has_its_own_frame", SharedGameTests::everyKindHasItsOwnFrame);
        test("shared/every_null_can_be_styled", SharedGameTests::everyNullCanBeStyled);
        test("shared/two_players_share_a_docked_null", SharedGameTests::twoPlayersShareADockedNull);
        test("upgrades/farm_turns_mobs_into_drops", UpgradeGameTests::farmTurnsMobsIntoDrops);
        test("upgrades/farm_waits_for_room", UpgradeGameTests::farmWaitsForRoom);
        test("upgrades/farm_pushes_out_of_the_dock", UpgradeGameTests::farmPushesOutOfTheDock);
        test("upgrades/without_energy_it_costs_xp", UpgradeGameTests::withoutEnergyItCostsXp);
        test("upgrades/duplicator_copies_hostile_mobs", UpgradeGameTests::duplicatorCopiesHostileMobs);
        test("upgrades/hostile_mobs_need_danger", UpgradeGameTests::hostileMobsNeedDanger);
        test("upgrades/beheading_drops_heads", UpgradeGameTests::beheadingDropsHeads);
        test("upgrades/the_dex_screen_sets_amounts", UpgradeGameTests::theDexScreenSetsAmounts);
        test("upgrades/cables_charge_a_docked_null", UpgradeGameTests::cablesChargeADockedNull);
        test("upgrades/deep_energy_needs_emerald", UpgradeGameTests::deepEnergyNeedsEmerald);
        test("upgrades/energy_charges_what_is_inside", UpgradeGameTests::energyChargesWhatIsInside);
        test("upgrades/energy_charges_after_a_tier_upgrade", UpgradeGameTests::energyChargesAfterATierUpgrade);
        test("upgrades/charging_can_be_turned_off", UpgradeGameTests::chargingCanBeTurnedOff);
        test("upgrades/drain_null_mends_gear", UpgradeGameTests::drainNullMendsGear);
        test("upgrades/ender_shares_contents", UpgradeGameTests::enderSharesContents);
        test("upgrades/ender_links_at_every_dock", UpgradeGameTests::enderLinksAtEveryDock);
        test("upgrades/ender_cards_stay_with_one_mod", UpgradeGameTests::enderCardsStayWithOneMod);
        test("upgrades/ender_shares_xp", UpgradeGameTests::enderSharesXp);
        test("upgrades/fuzzy_destroys_worn_junk", UpgradeGameTests::fuzzyDestroysWornJunk);
        test("upgrades/auto_brew_makes_potions", UpgradeGameTests::autoBrewMakesPotions);
        test("upgrades/linked_drink_nulls_brew_together", UpgradeGameTests::linkedDrinkNullsBrewTogether);
        test("upgrades/changing_the_potion_keeps_the_bottles", UpgradeGameTests::changingThePotionKeepsTheBottles);
        test("upgrades/every_card_is_described", UpgradeGameTests::everyCardIsDescribed);
        test("upgrades/minecrafts_potions_can_be_brewed", UpgradeGameTests::minecraftsPotionsCanBeBrewed);
        test("upgrades/auto_throw_hits_monsters", UpgradeGameTests::autoThrowHitsMonsters);
        test("upgrades/the_page_takes_and_gives_upgrades", UpgradeGameTests::thePageTakesAndGivesUpgrades);
        test("upgrades/low_tiers_have_fewer_slots", UpgradeGameTests::lowTiersHaveFewerSlots);
        test("upgrades/the_page_closes_with_the_null", UpgradeGameTests::thePageClosesWithTheNull);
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
        test("dex_null/catching_uses_bait_and_releasing_brings_the_mob_back", DexNullGameTests::catchingUsesBaitAndReleasingBringsTheMobBack);
        test("dex_null/equal_mobs_share_a_slot", DexNullGameTests::equalMobsShareASlot);
        test("dex_null/bosses_pets_and_ridden_mobs_are_refused", DexNullGameTests::bossesPetsAndRiddenMobsAreRefused);
        test("dex_null/a_donkeys_chest_is_never_copied", DexNullGameTests::aDonkeysChestIsNeverCopied);
        test("dex_null/slots_and_capacity_are_limits", DexNullGameTests::slotsAndCapacityAreLimits);
        test("dex_null/releases_next_to_a_wall", DexNullGameTests::releasesNextToAWall);
        test("dex_null/releases_when_the_wall_is_clicked", DexNullGameTests::releasesWhenTheWallIsClicked);
        test("dex_null/no_room_keeps_the_mob_inside", DexNullGameTests::noRoomKeepsTheMobInside);
        test("dex_null/menu_selects_releases_and_takes_upgrades", DexNullGameTests::menuSelectsReleasesAndTakesUpgrades);
        test("dex_null/net_catches_what_it_may_with_bait", DexNullGameTests::netCatchesWhatItMayWithBait);
        test("dex_null/claims_keep_their_mobs", DexNullGameTests::claimsKeepTheirMobs);
        test("dex_null/linked_nulls_take_turns", DexNullGameTests::linkedNullsTakeTurns);
        test("dex_null/breeding_uses_food_from_carried_deep_nulls", DexNullGameTests::breedingUsesFoodFromCarriedDeepNulls);
        test("dex_null/breeding_uses_touching_and_controller_docks", DexNullGameTests::breedingUsesTouchingAndControllerDocks);
        test("dex_null/milk_goes_into_a_damp_null", DexNullGameTests::milkGoesIntoADampNull);
        test("dex_null/other_fluids_go_into_a_damp_null_too", DexNullGameTests::otherFluidsGoIntoADampNullToo);
        test("dex_null/wool_goes_into_a_deep_null", DexNullGameTests::woolGoesIntoADeepNull);
        test("dex_null/upgrades_run_on_their_own_in_a_dock", DexNullGameTests::upgradesRunOnTheirOwnInADock);
        test("dex_null/contents_survive_saving_and_missing_mods", DexNullGameTests::contentsSurviveSavingAndMissingMods);
        test("dex_null/tier_upgrade_keeps_mobs", DexNullGameTests::tierUpgradeKeepsMobs);
        test("dex_null/everything_can_be_crafted", DexNullGameTests::everythingCanBeCrafted);
        test("dex_null/docked_screens_open_and_close_with_the_null", DexNullGameTests::dockedScreensOpenAndCloseWithTheNull);
        test("diy_null/pick_block_swaps_tools", DiyNullGameTests::pickBlockSwapsTools);
        test("diy_null/the_tool_is_the_real_one", DiyNullGameTests::theToolIsTheRealOne);
        test("diy_null/without_a_match_pick_block_is_normal", DiyNullGameTests::withoutAMatchPickBlockIsNormal);
        test("diy_null/chosen_blocks_come_first", DiyNullGameTests::chosenBlocksComeFirst);
        test("diy_null/wrenches_match_their_mod", DiyNullGameTests::wrenchesMatchTheirMod);
        test("diy_null/a_wrench_is_not_a_digging_tool", DiyNullGameTests::aWrenchIsNotADiggingTool);
        test("diy_null/right_click_and_scroll_use_the_selected_tool", DiyNullGameTests::rightClickAndScrollUseTheSelectedTool);
        test("diy_null/a_broken_tool_leaves_the_null", DiyNullGameTests::aBrokenToolLeavesTheNull);
        test("diy_null/away_from_the_player_it_is_the_null", DiyNullGameTests::awayFromThePlayerItIsTheNull);
        test("diy_null/a_furnace_never_burns_the_null", DiyNullGameTests::aFurnaceNeverBurnsTheNull);
        test("diy_null/the_tool_is_no_fuel_or_ingredient", DiyNullGameTests::theToolIsNoFuelOrIngredient);
        test("diy_null/work_stations_never_use_the_tool", DiyNullGameTests::workStationsNeverUseTheTool);
        test("diy_null/a_block_that_takes_the_tool_holds_the_null", DiyNullGameTests::aBlockThatTakesTheToolHoldsTheNull);
        test("diy_null/copies_never_store_twice", DiyNullGameTests::copiesNeverStoreTwice);
        test("diy_null/only_tools_go_in", DiyNullGameTests::onlyToolsGoIn);
        test("diy_null/menu_stores_selects_and_transforms", DiyNullGameTests::menuStoresSelectsAndTransforms);
        test("diy_null/contents_survive_saving_and_unknown_items", DiyNullGameTests::contentsSurviveSavingAndUnknownItems);
        test("diy_null/tier_upgrade_keeps_tools", DiyNullGameTests::tierUpgradeKeepsTools);
        test("depot_null/only_gear_goes_in", DepotNullGameTests::onlyGearGoesIn);
        test("depot_null/the_config_adds_and_blocks_items", DepotNullGameTests::theConfigAddsAndBlocksItems);
        test("depot_null/the_filter_upgrade_adds_and_blocks_items", DepotNullGameTests::theFilterUpgradeAddsAndBlocksItems);
        test("depot_null/the_list_takes_and_gives", DepotNullGameTests::theListTakesAndGives);
        test("depot_null/the_held_null_stays_put", DepotNullGameTests::theHeldNullStaysPut);
        test("depot_null/hoppers_use_a_docked_depot", DepotNullGameTests::hoppersUseADockedDepot);
        test("depot_null/pipes_can_change_their_mind", DepotNullGameTests::pipesCanChangeTheirMind);
        test("depot_null/dock_sides_push_and_pull", DepotNullGameTests::dockSidesPushAndPull);
        test("depot_null/a_dock_takes_the_filter_upgrade", DepotNullGameTests::aDockTakesTheFilterUpgrade);
        test("depot_null/contents_survive_saving_and_unknown_items", DepotNullGameTests::contentsSurviveSavingAndUnknownItems);
        test("depot_null/a_docked_screen_follows_the_contents", DepotNullGameTests::aDockedScreenFollowsTheContents);
        test("drink_null/only_potions_go_in", DrinkNullGameTests::onlyPotionsGoIn);
        test("drink_null/each_potion_has_its_own_room", DrinkNullGameTests::eachPotionHasItsOwnRoom);
        test("drink_null/right_click_drinks_the_selected_potion", DrinkNullGameTests::rightClickDrinksTheSelectedPotion);
        test("drink_null/creative_players_keep_their_potions", DrinkNullGameTests::creativePlayersKeepTheirPotions);
        test("drink_null/right_click_throws_splash_potions", DrinkNullGameTests::rightClickThrowsSplashPotions);
        test("drink_null/rules_drink_when_needed", DrinkNullGameTests::rulesDrinkWhenNeeded);
        test("drink_null/rules_dont_waste_running_effects", DrinkNullGameTests::rulesDontWasteRunningEffects);
        test("drink_null/the_screen_selects_drinks_and_sets_rules", DrinkNullGameTests::theScreenSelectsDrinksAndSetsRules);
        test("drink_null/rules_and_potions_are_saved", DrinkNullGameTests::rulesAndPotionsAreSaved);
        test("drink_null/pipes_fill_a_docked_drink_null", DrinkNullGameTests::pipesFillADockedDrinkNull);
        test("depot_null/two_players_cant_take_the_same_item", DepotNullGameTests::twoPlayersCantTakeTheSameItem);
        test("desk_null/gold_stores_whole_books", DeskNullGameTests::goldStoresWholeBooks);
        test("desk_null/diamond_counts_enchantments", DeskNullGameTests::diamondCountsEnchantments);
        test("desk_null/withdraw_makes_the_chosen_book", DeskNullGameTests::withdrawMakesTheChosenBook);
        test("desk_null/clashing_enchantments_are_refused", DeskNullGameTests::clashingEnchantmentsAreRefused);
        test("desk_null/deposits_always_return_their_plain_book", DeskNullGameTests::depositsAlwaysReturnTheirPlainBook);
        test("desk_null/the_plain_book_slot_gives_stacks", DeskNullGameTests::thePlainBookSlotGivesStacks);
        test("desk_null/dragging_over_the_book_slot_loses_nothing", DeskNullGameTests::draggingOverTheBookSlotLosesNothing);
        test("desk_null/the_diamond_upgrade_takes_books_apart", DeskNullGameTests::theDiamondUpgradeTakesBooksApart);
        test("desk_null/pipes_fill_a_docked_desk_null", DeskNullGameTests::pipesFillADockedDeskNull);
        test("desk_null/books_are_saved", DeskNullGameTests::booksAreSaved);
        test("drain_null/levels_and_points_agree", DrainNullGameTests::levelsAndPointsAgree);
        test("drain_null/store_and_take_move_levels", DrainNullGameTests::storeAndTakeMoveLevels);
        test("drain_null/a_full_drain_null_takes_no_more", DrainNullGameTests::aFullDrainNullTakesNoMore);
        test("drain_null/a_full_emerald_drain_null_loses_nothing", DrainNullGameTests::aFullEmeraldDrainNullLosesNothing);
        test("drain_null/the_screen_shows_what_is_stored", DrainNullGameTests::theScreenShowsWhatIsStored);
        test("drain_null/the_xp_is_in_the_world", DrainNullGameTests::theXpIsInTheWorld);
        test("drain_null/orbs_go_in_first", DrainNullGameTests::orbsGoInFirst);
        test("drain_null/mending_comes_before_the_drain_null", DrainNullGameTests::mendingComesBeforeTheDrainNull);
        test("drain_null/anvils_take_stored_xp", DrainNullGameTests::anvilsTakeStoredXp);
        test("drain_null/enchanting_tables_take_stored_xp", DrainNullGameTests::enchantingTablesTakeStoredXp);
        test("drain_null/the_rest_comes_from_the_player", DrainNullGameTests::theRestComesFromThePlayer);
        test("drain_null/pipes_fill_a_docked_drain_null", DrainNullGameTests::pipesFillADockedDrainNull);
        test("drain_null/pull_sides_empty_tanks", DrainNullGameTests::pullSidesEmptyTanks);
        test("drain_null/buckets_are_emptied_into_it", DrainNullGameTests::bucketsAreEmptiedIntoIt);
        test("drain_null/liquid_xp_comes_out", DrainNullGameTests::liquidXpComesOut);
        test("drain_null/other_rates_make_no_xp", DrainNullGameTests::otherRatesMakeNoXp);
        test("drain_null/buckets_are_filled_from_it", DrainNullGameTests::bucketsAreFilledFromIt);
        test("drain_null/another_fluid_comes_out", DrainNullGameTests::anotherFluidComesOut);
        test("drain_null/liquid_xp_is_placed_in_the_world", DrainNullGameTests::liquidXpIsPlacedInTheWorld);
        test("drain_null/liquid_xp_slows_and_carries", DrainNullGameTests::liquidXpSlowsAndCarries);
        test("drain_null/the_dock_sides_can_be_set", DrainNullGameTests::theDockSidesCanBeSet);
        test("disc_null/only_discs_go_in", DiscNullGameTests::onlyDiscsGoIn);
        test("disc_null/discs_are_called_by_their_song", DiscNullGameTests::discsAreCalledByTheirSong);
        test("disc_null/right_click_plays_and_stops", DiscNullGameTests::rightClickPlaysAndStops);
        test("disc_null/the_list_plays_through_and_stops", DiscNullGameTests::theListPlaysThroughAndStops);
        test("disc_null/shuffle_plays_each_disc_once", DiscNullGameTests::shufflePlaysEachDiscOnce);
        test("disc_null/taking_the_disc_stops_the_music", DiscNullGameTests::takingTheDiscStopsTheMusic);
        test("disc_null/the_screen_controls_the_music", DiscNullGameTests::theScreenControlsTheMusic);
        test("disc_null/nearby_players_hear_it_when_allowed", DiscNullGameTests::nearbyPlayersHearItWhenAllowed);
        test("disc_null/the_music_follows_it_into_a_dock", DiscNullGameTests::theMusicFollowsItIntoADock);
        test("disc_null/hoppers_fill_and_empty_it", DiscNullGameTests::hoppersFillAndEmptyIt);
        test("draft_null/blueprints_copy_an_area", DraftNullGameTests::blueprintsCopyAnArea);
        test("draft_null/builds_keep_their_blocks", DraftNullGameTests::buildsKeepTheirBlocks);
        test("draft_null/codes_of_today_go_both_ways", DraftNullGameTests::codesOfTodayGoBothWays);
        test("draft_null/older_codes_work_too", DraftNullGameTests::olderCodesWorkToo);
        test("draft_null/other_text_is_no_code", DraftNullGameTests::otherTextIsNoCode);
        test("draft_null/turning_moves_blocks_and_their_faces", DraftNullGameTests::turningMovesBlocksAndTheirFaces);
        test("draft_null/nothing_is_free", DraftNullGameTests::nothingIsFree);
        test("draft_null/signs_ask_for_no_text", DraftNullGameTests::signsAskForNoText);
        test("draft_null/water_plants_bring_no_water", DraftNullGameTests::waterPlantsBringNoWater);
        test("draft_null/tall_plants_are_placed", DraftNullGameTests::tallPlantsArePlaced);
        test("draft_null/preview_knows_what_powers_a_door", DraftNullGameTests::previewKnowsWhatPowersADoor);
        test("draft_null/renaming_a_changed_list_is_refused", DraftNullGameTests::renamingAChangedListIsRefused);
        test("draft_null/nothing_stays_in_use", DraftNullGameTests::nothingStaysInUse);
        test("draft_null/doors_close_without_power", DraftNullGameTests::doorsCloseWithoutPower);
        test("draft_null/placing_takes_from_inventory_and_deep_nulls", DraftNullGameTests::placingTakesFromInventoryAndDeepNulls);
        test("draft_null/blocks_in_the_way_stay", DraftNullGameTests::blocksInTheWayStay);
        test("draft_null/tiers_limit_the_size", DraftNullGameTests::tiersLimitTheSize);
        test("draft_null/ports_import_and_export", DraftNullGameTests::portsImportAndExport);
        test("draft_null/swapping_needs_diamond", DraftNullGameTests::swappingNeedsDiamond);
        test("draft_null/missing_blocks_can_be_swapped", DraftNullGameTests::missingBlocksCanBeSwapped);
        test("draft_null/the_held_menu_moves_the_preview", DraftNullGameTests::theHeldMenuMovesThePreview);
        test("draft_null/two_players_delete_one_build", DraftNullGameTests::twoPlayersDeleteOneBuild);
        test("draft_null/deleted_builds_leave_the_preview", DraftNullGameTests::deletedBuildsLeaveThePreview);
        test("draft_null/builds_are_saved", DraftNullGameTests::buildsAreSaved);
    }

    private ModGameTests() {
    }

    public static void register() {
        TEST_FUNCTIONS.register();
        DiyNullGameTests.register();
        DexNullGameTests.register();
        UpgradeGameTests.register();
        DynamicRegistrySetupCallback.EVENT.register(ModGameTests::registerGameTests);
    }

    private static void test(String path, Consumer<GameTestHelper> body) {
        TEST_FUNCTIONS.register(path, () -> helper -> TestChunks.run(helper, body));
        TESTS.add(NullExpansion.id(path));
    }

    private static void registerGameTests(DynamicRegistryView registries) {
        Registry<TestEnvironmentDefinition<?>> environments = registries.getOptional(Registries.TEST_ENVIRONMENT).orElse(null);
        Registry<GameTestInstance> tests = registries.getOptional(Registries.TEST_INSTANCE).orElse(null);
        if (environments == null || tests == null) {
            return;
        }
        Holder<TestEnvironmentDefinition<?>> environment = Registry.registerForHolder(environments, NullExpansion.id("default"), new TestEnvironmentDefinition.AllOf());
        for (Identifier id : TESTS) {
            boolean room = id.getPath().startsWith("dex_null/") || id.getPath().startsWith("diy_null/") || id.getPath().startsWith("upgrades/");
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(
                    environment, Level.OVERWORLD, room ? ROOM_STRUCTURE : EMPTY_STRUCTURE, MAX_TICKS, 0, true, Rotation.NONE, false, 1, 1, false, room ? ROOM_PADDING : id.getPath().startsWith("draft_null/") ? BUILD_PADDING : 0);
            Registry.register(tests, id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), data));
        }
    }
}
