package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_coordination")
@PrefixGameTestTemplate(false)
public final class WorkerCoordinationGameTests {
  @GameTest(template = "empty", timeoutTicks = 40)
  public static void full_build_load_is_shared_when_a_helper_joins(GameTestHelper h) {
    WorksiteGameTests.bulkConstructionLoad(h, false);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void oversize_build_uses_all_slots_then_collects_balance(GameTestHelper h) {
    WorksiteGameTests.bulkConstructionLoad(h, true);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void builder_keeps_its_multi_chest_load(GameTestHelper h) {
    WorksiteGameTests.builder_collects_multi_chest_load_before_returning(h);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void full_chest_preserves_builder_cargo(GameTestHelper h) {
    WorksiteGameTests.full_materials_chest_preserves_incoming_cargo_and_recovers(h);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void full_chest_preserves_surplus(GameTestHelper h) {
    WorksiteGameTests.full_materials_chest_reports_surplus_return_before_missing_materials(h);
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void builders_split_and_rejoin(GameTestHelper h) {
    WorksiteGameTests.builder_team_splits_for_new_project_then_rejoins(h);
  }

  @GameTest(template = "empty", timeoutTicks = 120)
  public static void builder_follows_player_selection(GameTestHelper h) {
    WorksiteGameTests.builder_keeps_selected_project_until_finished(h);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void builders_pay_for_separate_blocks(GameTestHelper h) {
    WorksiteGameTests.two_builders_place_separate_paid_blocks_in_same_tick(h);
  }

  @GameTest(template = "empty", timeoutTicks = 6000)
  public static void builders_finish_and_clean_up(GameTestHelper h) {
    WorksiteGameTests.two_builders_finish_shed_and_return_all_leftovers(h);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void team_save_and_release(GameTestHelper h) {
    WorksiteGameTests.project_team_survives_save_and_releases_individual_builders(h);
  }

  @GameTest(template = "mine_test", timeoutTicks = 60)
  public static void runners_reserve_separate_visits(GameTestHelper h) {
    RunnerDispatchGameTests.first_runner_fills_both_rows_and_second_takes_the_remaining_output(h);
  }

  @GameTest(template = "empty", timeoutTicks = 160)
  public static void repeated_door_goal_stop_cannot_close_an_active_shared_passage(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos door = h.absolutePos(new BlockPos(8, 2, 8));
    level.setBlock(door.below(), Blocks.STONE.defaultBlockState(), 18);
    var state = Blocks.OAK_DOOR.defaultBlockState();
    level.setBlock(door, state, 18);
    level.setBlock(door.above(), state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 18);
    List<WorkerDoorGoal> goals = new ArrayList<>();
    List<Lumberton> users = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      var w = Automatons.LUMBERTON.get().create(level);
      w.setJob(WorkerJob.RUNNERTON);
      w.setNoAi(true);
      w.setPos(Vec3.atBottomCenterOf(door.east(i == 0 ? 4 : -4)));
      users.add(w);
      goals.add(
          new WorkerDoorGoal(w) {
            {
              hasDoor = true;
              doorPos = door.above();
            }
          });
    }
    h.onEachTick(
        () -> {
          if (h.getTick() > 80) return;
          for (WorkerDoorGoal goal : goals) {
            goal.start();
            goal.stop();
          }
          h.assertTrue(
              level.getBlockState(door).getValue(DoorBlock.OPEN),
              "Goal stop bypassed the shared close delay");
          h.assertTrue(
              !users.get(0).doors.closeWhenClear(door), "Another worker closed a leased door");
        });
    h.runAfterDelay(
        125,
        () -> {
          h.assertTrue(
              users.get(1).doors.closeWhenClear(door)
                  && !level.getBlockState(door).getValue(DoorBlock.OPEN),
              "Quiet doorway never closed");
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_other_workers_bottles_are_neither_requested_nor_bulk_collected(
      GameTestHelper h) {
    RunnerSupplyGameTests.other_workers_bottles_are_neither_requested_nor_bulk_collected(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_wizard_bottle_is_physically_delivered_once_to_worker(
      GameTestHelper h) {
    RunnerSupplyGameTests.wizard_bottle_is_physically_delivered_once_to_worker(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_mixed_output_and_empty_bottles_leave_filled_bottles_in_place(
      GameTestHelper h) {
    RunnerSupplyGameTests.mixed_output_and_empty_bottles_leave_filled_bottles_in_place(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_nearby_personal_chests_and_player_backpacks_are_not_endpoints(
      GameTestHelper h) {
    RunnerSupplyGameTests.nearby_personal_chests_and_player_backpacks_are_not_endpoints(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_wizard_reassignment_revokes_old_bottle_reservations(
      GameTestHelper h) {
    RunnerSupplyGameTests.wizard_reassignment_revokes_old_bottle_reservations(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_cancelled_bottle_delivery_returns_real_cargo_to_wizard_after_reload(
      GameTestHelper h) {
    RunnerSupplyGameTests.cancelled_bottle_delivery_returns_real_cargo_to_wizard_after_reload(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_double_chest_cannot_expose_unregistered_personal_half(
      GameTestHelper h) {
    RunnerSupplyGameTests.double_chest_cannot_expose_unregistered_personal_half(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_low_charge_runner_does_not_help_itself_to_other_workers_bottles(
      GameTestHelper h) {
    RunnerSupplyGameTests.low_charge_runner_does_not_help_itself_to_other_workers_bottles(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_wizard_service_reserve_is_not_removed_for_delivery(
      GameTestHelper h) {
    RunnerSupplyGameTests.wizard_service_reserve_is_not_removed_for_delivery(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_low_charge_runner_can_refill_from_wizard(GameTestHelper h) {
    RunnerSupplyGameTests.low_charge_runner_can_refill_from_wizard(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_building_reserve_matches_workforce_and_refills_after_use(
      GameTestHelper h) {
    RunnerSupplyGameTests.building_reserve_matches_workforce_and_refills_after_use(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_building_request_has_one_courier_and_survives_reload(
      GameTestHelper h) {
    RunnerSupplyGameTests.building_request_has_one_courier_and_survives_reload(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_player_restock_during_delivery_is_rechecked_before_insertion(
      GameTestHelper h) {
    RunnerSupplyGameTests.player_restock_during_delivery_is_rechecked_before_insertion(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_workforce_count_retains_unloaded_workers_and_tracks_reassignment(
      GameTestHelper h) {
    RunnerSupplyGameTests.workforce_count_retains_unloaded_workers_and_tracks_reassignment(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_full_building_storage_keeps_cargo_until_space_returns(
      GameTestHelper h) {
    RunnerSupplyGameTests.full_building_storage_keeps_cargo_until_space_returns(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_personal_worker_bottle_is_supplied_even_with_building_reserve(
      GameTestHelper h) {
    RunnerSupplyGameTests.personal_worker_bottle_is_supplied_even_with_building_reserve(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void regression_courier_can_use_its_own_building_reserve_to_recharge(
      GameTestHelper h) {
    RunnerSupplyGameTests.courier_can_use_its_own_building_reserve_to_recharge(h);
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void regression_concurrent_door_users_share_one_close_delay(GameTestHelper h) {
    WorkerFixGameTests.concurrent_door_users_share_one_close_delay(h);
  }

  @GameTest(template = "empty", timeoutTicks = 140)
  public static void regression_wide_door_shared_hold_stationary_occupancy_and_collider(
      GameTestHelper h) {
    GuardTowerGameTests.wide_door_shared_hold_stationary_occupancy_and_collider(h);
  }

  @GameTest(template = "empty", timeoutTicks = 600)
  public static void regression_two_armored_guards_cross_in_opposite_directions(GameTestHelper h) {
    GuardTowerGameTests.two_armored_guards_cross_in_opposite_directions(h);
  }

  @GameTest(template = "empty", timeoutTicks = 2600)
  public static void regression_builder_constructs_with_exact_bill_and_reload_then_repairs_door(
      GameTestHelper h) {
    GuardTowerGameTests.builder_constructs_with_exact_bill_and_reload_then_repairs_door(h);
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void regression_doors_close_after_entry_exit_and_wait_for_other_workers(
      GameTestHelper h) {
    ShelterGameTests.doors_close_after_entry_exit_and_wait_for_other_workers(h);
  }

  @GameTest(template = "empty", timeoutTicks = 6000)
  public static void regression_first_buildington_physically_builds_shed_without_runner(
      GameTestHelper h) {
    WorksiteGameTests.first_buildington_physically_builds_shed_without_runner(h);
  }

  @GameTest(template = "empty", timeoutTicks = 6000)
  public static void regression_builder_finishes_with_materials_split_across_multiple_chests(
      GameTestHelper h) {
    WorksiteGameTests.builder_finishes_with_materials_split_across_multiple_chests(h);
  }

  @GameTest(template = "empty", timeoutTicks = 1400)
  public static void regression_builder_leaves_shed_north_both_hinges(GameTestHelper h) {
    WorksiteGameTests.builder_leaves_shed_north_both_hinges(h);
  }

  // Historical non-StripMine fixture: tracked separately from the quarry elevator release gate.
  @GameTest(template = "mine_test", timeoutTicks = 5000, required = false)
  public static void legacy_mining_top_rung_repair(GameTestHelper h) {
    BlockPos origin = h.absolutePos(BlockPos.ZERO);
    for (int x = origin.getX() >> 4; x <= (origin.getX() + 48) >> 4; x++)
      for (int z = origin.getZ() >> 4; z <= (origin.getZ() + 24) >> 4; z++)
        h.getLevel().setChunkForced(x, z, true);
    var r = MiningGameTests.rig(h, true, 20);
    var m = r.totem().mine;
    var w = r.worker();
    h.getLevel().setBlock(m.entrance, Blocks.AIR.defaultBlockState(), 3);
    h.getLevel().setBlock(m.ladder(1), Blocks.AIR.defaultBlockState(), 3);
    // The current repair policy requires solid footing beside a missing rung.
    BlockPos ledge = m.ladder(2).relative(m.forward);
    h.getLevel().setBlock(ledge.below(), Blocks.STONE.defaultBlockState(), 3);
    h.getLevel().setBlock(ledge, Blocks.AIR.defaultBlockState(), 3);
    h.getLevel().setBlock(ledge.above(), Blocks.AIR.defaultBlockState(), 3);
    w.setPos(Vec3.atBottomCenterOf(m.chamber()));
    w.cargo.setStackInSlot(
        0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 32));
    w.cargo.setStackInSlot(
        1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LADDER));
    h.succeedWhen(
        () -> {
          h.assertTrue(
              h.getLevel().getBlockState(m.ladder(1)).equals(m.ladderState()),
              "Missing rung not repaired");
          h.assertTrue(
              w.mining.carried(net.minecraft.world.item.Items.LADDER) == 0,
              "Repair did not consume ladder");
        });
  }

  @GameTest(template = "mine_test", timeoutTicks = 5000)
  public static void minington_recall_mid_descent_unchanged(GameTestHelper h) {
    MiningAccessGameTests.recall_mid_descent_reverses_without_roof_overshoot(h);
  }
}
